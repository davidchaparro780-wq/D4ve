package com.auraplayer.data.repository

import android.content.Context
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.model.inferAudioFormat
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID

/**
 * Repositorio dual de Soulseek para DaVE Player:
 * 1. Modo Directo P2P (protocolo binario TCP contra server.slsknet.org:2242, cero servidores externos).
 * 2. Modo API REST de slskd (para usuarios con servidor slskd propio en PC/NAS/Docker/Termux).
 */
class SoulseekRepository(private val context: Context? = null) {

    companion object {
        private const val TAG = "SoulseekRepo"
        private val AUDIO_EXTENSIONS = DirectSoulseek.formats
        // A second login would disconnect any transfer using the same account.
        private val session = Mutex()

        // applicationContext: instancia única durante toda la vida del proceso.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var INSTANCE: SoulseekRepository? = null

        fun getInstance(context: Context? = null): SoulseekRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SoulseekRepository(context?.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private fun settings(): SettingsManager? {
        return context?.let { SettingsManager.getInstance(it) } ?: SettingsManager.instance
    }

    suspend fun search(query: String, limit: Int = 25): List<OnlineTrack> = withContext(Dispatchers.IO) {
        val cfg = settings()
        check(cfg != null && cfg.soulseekEnabled) { "Activa Soulseek en Ajustes" }
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        if (cfg.soulseekMode == "slskd") {
            check(cfg.slskdUrl.isNotBlank()) { "Configura la URL de slskd" }
            return@withContext searchViaSlskd(trimmed, cfg.slskdUrl, cfg.slskdApiKey, limit)
        }
        session.withLock {
            SoulseekHub.client(cfg.soulseekUsername, cfg.soulseekPassword).let { client ->
                runInterruptible {
                    client.search(trimmed, limit).map { file ->
                        val (artist, title, album) = parseTrackMetadataFromPath(file.path, file.user)
                        val peer = URLEncoder.encode(file.user, "UTF-8")
                        val path = URLEncoder.encode(file.path, "UTF-8")
                        val url = "slsk://$peer/$path?size=${file.size}"
                        OnlineTrack(
                            id = "slsk_${UUID.nameUUIDFromBytes(url.toByteArray())}",
                            artist = artist, title = title, album = album, durationSec = file.duration,
                            audioUrl = url, coverUrl = "", format = file.path.substringAfterLast('.').uppercase(),
                            bitrateKbps = file.bitrate, source = "Soulseek", license = "P2P (${file.user})",
                            isDownloadable = true,
                            realSourceName = "soulseek",
                            rawTrackId = file.path,
                            streamUrl = url,
                            isPreview = false,
                            audioFormat = inferAudioFormat(file.path.substringAfterLast('.').uppercase(), url)
                        )
                    }
                }
            }
        }
    }

    suspend fun testConnection(
        mode: String,
        username: String,
        password: String,
        slskdUrl: String,
        slskdApiKey: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (mode == "slskd") {
            if (slskdUrl.isBlank()) return@withContext false to "Ingresa la URL del servidor slskd"
            return@withContext try {
                val base = slskdUrl.trim().trimEnd('/')
                val conn = (URL("$base/api/v0/session").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    requestMethod = "GET"
                    if (slskdApiKey.isNotBlank()) {
                        setRequestProperty("X-API-Key", slskdApiKey.trim())
                    }
                }
                if (conn.responseCode in 200..299) {
                    true to "Conectado a slskd correctamente"
                } else {
                    false to "Error HTTP ${conn.responseCode} al conectar con slskd"
                }
            } catch (t: Throwable) {
                false to "No se pudo conectar a slskd: ${t.localizedMessage ?: "Error de red"}"
            }
        } else {
            return@withContext try {
                session.withLock {
                    SoulseekHub.client(username.trim(), password)
                }
                true to "Conectado a Soulseek P2P"
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                false to "Soulseek: ${e.message}"
            }
        }
    }

    suspend fun downloadTrackToStream(
        audioUrl: String,
        outputStream: OutputStream,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        return@withContext when {
            audioUrl.startsWith("slskd://") -> downloadViaSlskd(audioUrl, outputStream, onProgress)
            audioUrl.startsWith("slsk://") -> session.withLock {
                val cfg = settings()
                check(cfg != null && cfg.soulseekEnabled) { "Activa Soulseek en Ajustes" }
                val ref = audioUrl.removePrefix("slsk://")
                val file = PeerFile(
                    URLDecoder.decode(ref.substringBefore('/'), "UTF-8"),
                    URLDecoder.decode(ref.substringAfter('/').substringBefore("?size="), "UTF-8"),
                    ref.substringAfter("?size=", "").toLongOrNull()?.takeIf { it > 0 }
                        ?: error("Repite la búsqueda para verificar el tamaño del archivo")
                )
                val client = SoulseekHub.client(cfg.soulseekUsername, cfg.soulseekPassword)
                runInterruptible {
                    client.download(file, outputStream, onProgress)
                }
                true
            }
            else -> false
        }
    }

    private fun searchViaSlskd(
        query: String,
        baseUrl: String,
        apiKey: String,
        limit: Int
    ): List<OnlineTrack> {
        val list = mutableListOf<OnlineTrack>()
        val cleanBase = baseUrl.trim().trimEnd('/')
        try {
            val searchId = UUID.randomUUID().toString()
            val bodyJson = JSONObject().apply {
                put("id", searchId)
                put("searchText", query)
                put("searchTimeout", 5000)
                put("filterResponses", true)
                put("maximumPeerQueueLength", 50)
                put("minimumPeerUploadSpeed", 0)
            }
            val postConn = (URL("$cleanBase/api/v0/searches").openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (apiKey.isNotBlank()) setRequestProperty("X-API-Key", apiKey)
            }
            postConn.outputStream.use { it.write(bodyJson.toString().toByteArray(Charsets.UTF_8)) }
            if (postConn.responseCode !in 200..299) {
                AppLog.w(TAG, "slskd POST /searches devolvió ${postConn.responseCode}")
                return list
            }

            // Poll responses up to ~4.5s
            var responsesArr: JSONArray? = null
            for (attempt in 0 until 6) {
                Thread.sleep(750)
                val getConn = (URL("$cleanBase/api/v0/searches/$searchId?includeResponses=true").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 3500
                    requestMethod = "GET"
                    if (apiKey.isNotBlank()) setRequestProperty("X-API-Key", apiKey)
                }
                if (getConn.responseCode in 200..299) {
                    val obj = JSONObject(getConn.inputStream.bufferedReader().use { it.readText() })
                    val arr = obj.optJSONArray("responses")
                    if (arr != null && arr.length() > 0) {
                        responsesArr = arr
                        if (obj.optBoolean("isComplete", false) || arr.length() >= 8) break
                    }
                }
            }

            val responses = responsesArr ?: return list
            for (i in 0 until responses.length()) {
                val resp = responses.getJSONObject(i)
                val peerUser = resp.optString("username", "peer")
                val files = resp.optJSONArray("files") ?: continue
                for (f in 0 until files.length()) {
                    val fileObj = files.getJSONObject(f)
                    val filename = fileObj.optString("filename", "")
                    val size = fileObj.optLong("size", 0L)
                    val ext = filename.substringAfterLast('.', "").lowercase()
                    if (ext !in AUDIO_EXTENSIONS || size < 100_000L) continue

                    val bitrate = fileObj.optInt("bitRate", if (ext == "flac") 1411 else 320)
                    val duration = fileObj.optInt("length", 0)
                    val (artist, title, album) = parseTrackMetadataFromPath(filename, peerUser)
                    val encodedUser = URLEncoder.encode(peerUser, "UTF-8")
                    val encodedPath = URLEncoder.encode(filename, "UTF-8")
                    val id = "slskd_${peerUser.hashCode()}_${filename.hashCode()}"

                    list.add(
                        OnlineTrack(
                            id = id,
                            title = title,
                            artist = artist,
                            album = album,
                            durationSec = duration,
                            audioUrl = "slskd://$encodedUser/$encodedPath",
                            coverUrl = "",
                            format = ext.uppercase(),
                            bitrateKbps = bitrate,
                            license = "slskd ($peerUser)",
                            source = "Soulseek",
                            isDownloadable = true,
                            realSourceName = "soulseek",
                            rawTrackId = id,
                            streamUrl = "slskd://$encodedUser/$encodedPath",
                            isPreview = false,
                            audioFormat = inferAudioFormat(ext.uppercase(), "slskd://$encodedUser/$encodedPath")
                        )
                    )
                    if (list.size >= limit * 2) break
                }
                if (list.size >= limit * 2) break
            }
        } catch (t: Throwable) {
            AppLog.w(TAG, "Error consultando slskd REST API: ${t.message}")
        }
        return list
            .distinctBy { "${it.title.lowercase()}_${it.artist.lowercase()}_${it.format}" }
            .sortedWith(compareByDescending<OnlineTrack> { it.format == "FLAC" }.thenByDescending { it.bitrateKbps })
            .take(limit)
    }

    private fun downloadViaSlskd(
        audioUrl: String,
        outputStream: OutputStream,
        onProgress: (Long, Long) -> Unit
    ): Boolean {
        val cfg = settings() ?: return false
        val cleanBase = cfg.slskdUrl.trim().trimEnd('/')
        val apiKey = cfg.slskdApiKey
        if (cleanBase.isBlank()) return false

        val stripped = audioUrl.removePrefix("slskd://")
        val slashIdx = stripped.indexOf('/')
        if (slashIdx <= 0) return false
        val peerUser = URLDecoder.decode(stripped.substring(0, slashIdx), "UTF-8")
        val remotePath = URLDecoder.decode(stripped.substring(slashIdx + 1), "UTF-8")

        return try {
            val payload = JSONArray().apply {
                put(JSONObject().apply {
                    put("filename", remotePath)
                    put("size", 0)
                })
            }
            val encodedUser = URLEncoder.encode(peerUser, "UTF-8")
            val enqueueConn = (URL("$cleanBase/api/v0/transfers/downloads/$encodedUser").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (apiKey.isNotBlank()) setRequestProperty("X-API-Key", apiKey)
            }
            enqueueConn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            if (enqueueConn.responseCode !in 200..299) return false

            // Poll transfer status in slskd until completed
            var completedFilePath: String? = null
            var totalBytes = -1L
            for (i in 0 until 60) {
                Thread.sleep(1500)
                val statusConn = (URL("$cleanBase/api/v0/transfers/downloads/$encodedUser").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                    requestMethod = "GET"
                    if (apiKey.isNotBlank()) setRequestProperty("X-API-Key", apiKey)
                }
                if (statusConn.responseCode !in 200..299) continue
                val userObj = JSONObject(statusConn.inputStream.bufferedReader().use { it.readText() })
                val dirs = userObj.optJSONArray("directories") ?: continue
                for (d in 0 until dirs.length()) {
                    val dirObj = dirs.getJSONObject(d)
                    val files = dirObj.optJSONArray("files") ?: continue
                    for (f in 0 until files.length()) {
                        val fObj = files.getJSONObject(f)
                        if (fObj.optString("filename") == remotePath) {
                            val state = fObj.optString("state", "")
                            totalBytes = fObj.optLong("size", -1L)
                            val transferred = fObj.optLong("bytesTransferred", 0L)
                            if (totalBytes > 0) onProgress(transferred / 2, totalBytes)
                            if (state.contains("Succeeded", ignoreCase = true)) {
                                completedFilePath = remotePath
                                break
                            }
                            if (state.contains("Errored", ignoreCase = true) || state.contains("Rejected", ignoreCase = true)) {
                                return false
                            }
                        }
                    }
                    if (completedFilePath != null) break
                }
                if (completedFilePath != null) break
            }

            if (completedFilePath == null) return false

            // Fetch downloaded bytes from slskd files endpoint
            val relName = remotePath.replace("\\", "/").substringAfterLast('/')
            val encodedFile = URLEncoder.encode(relName, "UTF-8")
            val dlConn = (URL("$cleanBase/api/v0/files/downloads/$encodedFile").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 20000
                requestMethod = "GET"
                if (apiKey.isNotBlank()) setRequestProperty("X-API-Key", apiKey)
            }
            if (dlConn.responseCode !in 200..299) return false
            val len = dlConn.contentLengthLong
            val buf = ByteArray(16384)
            var copied = 0L
            dlConn.inputStream.use { inp ->
                while (true) {
                    val n = inp.read(buf)
                    if (n <= 0) break
                    outputStream.write(buf, 0, n)
                    copied += n
                    onProgress(copied, len)
                }
            }
            outputStream.flush()
            copied > 32_768L
        } catch (t: Throwable) {
            AppLog.w(TAG, "Error descargando desde slskd: ${t.message}")
            false
        }
    }

    // =========================================================================
    // BINARY HELPERS
    // =========================================================================

    private fun parseTrackMetadataFromPath(fullPath: String, fallbackArtist: String): Triple<String, String, String> {
        val normalized = fullPath.replace("\\", "/")
        val fileName = normalized.substringAfterLast('/').substringBeforeLast('.')
        val parentFolder = normalized.substringBeforeLast('/', "").substringAfterLast('/', "Soulseek")
        val cleaned = fileName.replace(Regex("^\\d{1,2}[.\\-\\s]+"), "").trim()
        return if (cleaned.contains(" - ")) {
            val parts = cleaned.split(" - ", limit = 2)
            Triple(parts[0].trim().ifBlank { fallbackArtist }, parts[1].trim().ifBlank { cleaned }, parentFolder)
        } else {
            val artistGuess = normalized.split('/').let { segs ->
                if (segs.size >= 3) segs[segs.size - 3].ifBlank { fallbackArtist } else fallbackArtist
            }
            Triple(artistGuess, cleaned.ifBlank { fileName }, parentFolder)
        }
    }
}
