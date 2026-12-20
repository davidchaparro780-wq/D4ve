package com.auraplayer.data.repository

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Repositorio oficial público de ccMixter (https://ccmixter.org/api/query).
 * Música bajo licencias Creative Commons, sin login ni scraping.
 * Nota: la descarga/streaming en ccmixter.org/content/ requiere cabecera Referer: https://ccmixter.org/.
 */
class CcMixterRepository {

    companion object {
        private const val TAG = "CcMixterRepository"
        const val API_BASE = "https://ccmixter.org/api/query"
        const val REFERER_HEADER = "https://ccmixter.org/"
        const val USER_AGENT = "DaVEPlayer/6.6.1"

        fun isCcMixterUrl(url: String): Boolean =
            url.contains("ccmixter.org", ignoreCase = true)

        /** ccmixter.org/content exige Referer oficial para permitir streaming/descarga. */
        fun requestHeadersFor(url: String): Map<String, String> =
            if (isCcMixterUrl(url)) mapOf("Referer" to REFERER_HEADER) else emptyMap()

        fun parseTracks(json: String): List<OnlineTrack> {
            val list = mutableListOf<OnlineTrack>()
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val uploadId = obj.optString("upload_id", "").trim()
                val title = obj.optString("upload_name", "").trim()
                if (uploadId.isBlank() || title.isBlank()) continue
                val artist = obj.optString("user_real_name", "").trim()
                    .ifBlank { obj.optString("user_name", "Artista ccMixter").trim() }
                val license = obj.optString("license_name", "Creative Commons").trim()
                    .ifBlank { "Creative Commons" }
                val files = obj.optJSONArray("files") ?: continue
                var bestUrl = ""
                var durationSec = 0
                for (fIdx in 0 until files.length()) {
                    val fileObj = files.optJSONObject(fIdx) ?: continue
                    val dlUrl = fileObj.optString("download_url", "").trim()
                    val fmtInfo = fileObj.optJSONObject("file_format_info")
                    val mime = fmtInfo?.optString("mime_type", "") ?: ""
                    if (dlUrl.isNotBlank() && (dlUrl.endsWith(".mp3", true) || mime.contains("mpeg", true))) {
                        bestUrl = dlUrl.replace("http://", "https://")
                        durationSec = AlternativeMusicRepository.parseDurationSeconds(fmtInfo?.optString("ps", ""))
                        break
                    }
                }
                if (bestUrl.isBlank()) continue
                list.add(
                    OnlineTrack(
                        id = "cc_$uploadId",
                        title = title,
                        artist = artist,
                        album = "ccMixter",
                        durationSec = durationSec,
                        audioUrl = bestUrl,
                        coverUrl = "",
                        format = "MP3 CC",
                        bitrateKbps = 192,
                        license = license,
                        source = "ccMixter",
                        isDownloadable = true,
                        realSourceName = "ccmixter",
                        rawTrackId = uploadId,
                        streamUrl = bestUrl,
                        isPreview = false,
                        audioFormat = "mp3"
                    )
                )
            }
            return list
        }
    }

    @Volatile
    var lastError: String? = null
        private set

    suspend fun searchTracks(query: String, limit: Int = 12): List<OnlineTrack> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        if (!SourceChainConfig.isEnabled("ccMixter") || SourceChainConfig.isInCooldown("ccMixter")) {
            return@withContext emptyList()
        }
        val safeLimit = limit.coerceIn(1, 20)
        val encoded = URLEncoder.encode(trimmed.lowercase().replace(Regex("\\s+"), "_"), "UTF-8")
        val encodedSearch = URLEncoder.encode(trimmed, "UTF-8")

        // 1. Try tag query first (fast and clean)
        val byTag = fetch("$API_BASE?tags=$encoded&limit=$safeLimit&f=json")
        if (byTag.isNotEmpty()) return@withContext byTag

        // 2. Try free-text search query
        fetch("$API_BASE?search=$encodedSearch&limit=$safeLimit&f=json")
    }

    suspend fun getTrending(genre: String = "ambient", limit: Int = 12): List<OnlineTrack> = withContext(Dispatchers.IO) {
        if (!SourceChainConfig.isEnabled("ccMixter") || SourceChainConfig.isInCooldown("ccMixter")) {
            return@withContext emptyList()
        }
        val tag = when (genre.lowercase().trim()) {
            "", "trending", "todas", "tiktok" -> "electronic"
            else -> genre.lowercase().trim()
        }
        val encoded = URLEncoder.encode(tag, "UTF-8")
        fetch("$API_BASE?tags=$encoded&limit=${limit.coerceIn(1, 20)}&f=json")
    }

    private fun fetch(urlString: String): List<OnlineTrack> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2800
                readTimeout = 3000
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            when {
                code == 200 -> {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    lastError = null
                    val parsed = parseTracks(body)
                    if (parsed.isNotEmpty()) SourceChainConfig.recordSourceUsed("ccMixter")
                    parsed
                }
                code == 429 || code == 403 -> {
                    val cooldown = YouTubeMusicRepository.parseRetryAfterMs(conn.getHeaderField("Retry-After"))
                    SourceChainConfig.setCooldown("ccMixter", cooldown, "HTTP $code")
                    lastError = "ccMixter limitó temporalmente las solicitudes (HTTP $code)."
                    emptyList()
                }
                else -> {
                    lastError = "ccMixter respondió con código HTTP $code."
                    emptyList()
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            lastError = "No se pudo conectar con ccMixter."
            runCatching { AppLog.w(TAG, "Fallo ccMixter: ${e.message}") }
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }
}
