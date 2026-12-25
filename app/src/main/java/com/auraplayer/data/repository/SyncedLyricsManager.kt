package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.auraplayer.data.model.MediaModel
import com.auraplayer.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer

/** Alias de compatibilidad: la fuente de verdad de una línea es [LyricLine]. */
typealias LrcLine = LyricLine

/** Origen de un documento de letra. */
enum class LyricsSource {
    OFFLINE_SIDECAR,
    CACHE,
    LRCLIB_GET,
    LRCLIB_SEARCH,
    MANUAL
}

/**
 * Documento de letra listo para la UI.
 *
 * - [lines]: líneas sincronizadas ordenadas por tiempo (vacío si solo hay texto plano).
 * - [plainLines]: texto plano de respaldo cuando no hay marcas LRC válidas.
 * - [isSynced]: true solo si [lines] contiene marcas de tiempo utilizables.
 * - [source]: procedencia real de la letra (offline, caché, LRCLIB, manual).
 */
data class LyricsDocument(
    val lines: List<LyricLine> = emptyList(),
    val plainLines: List<String> = emptyList(),
    val isSynced: Boolean = false,
    val source: LyricsSource? = null,
    val metadata: Map<String, String> = emptyMap(),
    val offsetMs: Long = 0L,
    val rawSynced: String? = null
) {
    val isEmpty: Boolean get() = lines.isEmpty() && plainLines.isEmpty()
    val hasTimedLines: Boolean get() = isSynced && lines.isNotEmpty()

    companion object {
        val EMPTY = LyricsDocument()
    }
}

/** Respuesta cruda de un proveedor remoto de letras. */
data class RemoteLyrics(
    val syncedLyrics: String? = null,
    val plainLyrics: String? = null
)

/** Contrato mínimo del cliente remoto para poder mockearlo en tests JVM. */
interface LrcRemoteClient {
    suspend fun getByTrack(title: String, artist: String, durationSec: Long): RemoteLyrics?
    suspend fun search(query: String): RemoteLyrics?

    /**
     * Búsqueda con contexto de pista para elegir la mejor coincidencia.
     * Por defecto delega en [search] para no romper clientes personalizados.
     */
    suspend fun searchBest(artist: String, title: String, durationSec: Long): RemoteLyrics? =
        search(listOf(artist.trim(), title.trim()).filter { it.isNotEmpty() }.joinToString(" "))
}

/**
 * Cliente real de LRCLIB (API pública sin key): `/api/get` con duración exacta
 * y fallback `/api/search`. Timeouts cortos y errores absorbidos limpiamente.
 */
class LrclibClient(
    private val baseUrl: String = "https://lrclib.net",
    private val connectTimeoutMs: Int = 6000,
    private val readTimeoutMs: Int = 6000,
    private val userAgent: String = "DaVEPlayer/7.3 (Android)"
) : LrcRemoteClient {

    override suspend fun getByTrack(title: String, artist: String, durationSec: Long): RemoteLyrics? =
        withContext(Dispatchers.IO) {
            currentCoroutineContext().ensureActive()
            val cleanTitle = cleanText(title)
            val cleanArtist = cleanText(artist)
            if (cleanTitle.isBlank() && cleanArtist.isBlank()) return@withContext null
            val query = buildString {
                append("track_name=").append(encode(cleanTitle))
                append("&artist_name=").append(encode(cleanArtist))
                if (durationSec > 0L) append("&duration=").append(durationSec)
            }
            val body = httpGetText("$baseUrl/api/get?$query")
            currentCoroutineContext().ensureActive()
            if (body.isNullOrBlank()) return@withContext null
            try {
                parseRemote(JSONObject(body))
            } catch (_: Exception) {
                null
            }
        }

    override suspend fun search(query: String): RemoteLyrics? = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val q = query.trim()
        if (q.isBlank()) return@withContext null
        val body = httpGetText("$baseUrl/api/search?q=${encode(q)}")
        currentCoroutineContext().ensureActive()
        if (body.isNullOrBlank()) return@withContext null
        try {
            val array = JSONArray(body)
            var plainFallback: RemoteLyrics? = null
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val parsed = parseRemote(obj) ?: continue
                if (!parsed.syncedLyrics.isNullOrBlank()) return@withContext parsed
                if (plainFallback == null && !parsed.plainLyrics.isNullOrBlank()) plainFallback = parsed
            }
            plainFallback
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun searchBest(artist: String, title: String, durationSec: Long): RemoteLyrics? =
        withContext(Dispatchers.IO) {
            currentCoroutineContext().ensureActive()
            val cleanTitle = cleanText(title)
            val cleanArtist = cleanText(artist)
            val query = listOf(cleanArtist, cleanTitle).filter { it.isNotBlank() }.joinToString(" ")
            if (query.isBlank()) return@withContext null
            val body = httpGetText("$baseUrl/api/search?q=${encode(query)}")
            currentCoroutineContext().ensureActive()
            if (body.isNullOrBlank()) return@withContext null
            try {
                val array = JSONArray(body)
                var best: Pair<RemoteLyrics, Int>? = null
                var bestIndex = Int.MAX_VALUE
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val parsed = parseRemote(obj) ?: continue
                    val score = LyricsMatchScorer.score(
                        candidateTitle = obj.optString("trackName", ""),
                        candidateArtist = obj.optString("artistName", ""),
                        candidateDurationSec = obj.optLong("duration", 0L),
                        candidateSynced = !parsed.syncedLyrics.isNullOrBlank(),
                        queryTitle = title,
                        queryArtist = artist,
                        queryDurationSec = durationSec
                    )
                    val current = best
                    val better = current == null ||
                        score > current.second ||
                        (score == current.second && i < bestIndex)
                    if (better) {
                        best = parsed to score
                        bestIndex = i
                    }
                }
                best?.first
            } catch (_: Exception) {
                null
            }
        }

    private fun httpGetText(url: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                requestMethod = "GET"
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            try {
                conn?.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

        fun cleanText(raw: String): String {
            if (raw.isBlank()) return ""
            var text = raw
                .replace(Regex("(?i)\\([^)]*\\)|\\[[^\\]]*\\]|\\{[^}]*\\}"), " ")
                .replace(Regex("(?i)\\s+(?:feat\\.?|ft\\.?|featuring)\\s+.*$"), " ")
            val separator = Regex("\\s+[-–—|/]\\s+")
            val match = separator.find(text)
            if (match != null) {
                val suffix = text.substring(match.range.last + 1)
                if (isQualifierSuffix(suffix)) {
                    text = text.substring(0, match.range.first)
                }
            }
            // Colas sin guion: "Tema Official Video", "Tema Remastered 2011", "Tema Live".
            text = text.replace(
                Regex(
                    "(?i)\\s+(?:(?:19|20)\\d{2}\\s+)?" +
                        "(?:remaster(?:ed)?|live|en\\s+vivo|official\\s+(?:audio|video)|" +
                        "video\\s+oficial|audio\\s+oficial|lyrics?|lyric\\s+video|radio\\s+edit|" +
                        "version|versión)(?:\\s+(?:19|20)\\d{2})?\\s*$"
                ),
                " "
            )
            return text.replace(Regex("\\s+"), " ").trim().trim('-', '–', '—', '|', '/').trim()
        }

        private fun isQualifierSuffix(suffix: String): Boolean {
            val s = suffix.lowercase()
            val keys = listOf(
                "feat", "ft", "featuring", "remaster", "live", "en vivo",
                "official audio", "official video", "video oficial", "audio oficial",
                "lyric", "lyrics", "version", "versión", "radio edit", "acoustic"
            )
            return keys.any { key ->
                Regex("(^|\\b)" + Regex.escape(key) + "(\\b|$)").containsMatchIn(s)
            }
        }

        fun parseRemote(obj: JSONObject): RemoteLyrics? {
            val synced = if (obj.has("syncedLyrics") && !obj.isNull("syncedLyrics")) {
                obj.optString("syncedLyrics", "").takeIf { it.isNotBlank() }
            } else null
            val plain = if (obj.has("plainLyrics") && !obj.isNull("plainLyrics")) {
                obj.optString("plainLyrics", "").takeIf { it.isNotBlank() }
            } else null
            return if (synced == null && plain == null) null else RemoteLyrics(synced, plain)
        }
    }
}

/** Política pura de caducidad y límite para la caché de letras en disco. */
object LyricsCachePolicy {
    const val MAX_AGE_MS: Long = 30L * 24L * 60L * 60L * 1000L
    const val MAX_FILES: Int = 160
    const val MAX_TOTAL_BYTES: Long = 4L * 1024L * 1024L

    data class Entry(val file: File, val savedAt: Long, val sizeBytes: Long)

    fun isExpired(savedAt: Long, nowMs: Long, maxAgeMs: Long = MAX_AGE_MS): Boolean =
        savedAt > 0L && nowMs > savedAt && (nowMs - savedAt) > maxAgeMs

    /**
     * Elige archivos a borrar: primero los caducados y luego los más antiguos
     * hasta respetar [maxFiles] y [maxBytes].
     */
    fun selectForDeletion(
        entries: List<Entry>,
        nowMs: Long,
        maxFiles: Int = MAX_FILES,
        maxBytes: Long = MAX_TOTAL_BYTES,
        maxAgeMs: Long = MAX_AGE_MS
    ): List<File> {
        val newestFirst = entries.sortedWith(
            compareByDescending<Entry> { it.savedAt }.thenBy { it.file.name }
        )
        val delete = mutableListOf<File>()
        var kept = 0
        var totalBytes = 0L
        newestFirst.forEach { entry ->
            val expired = isExpired(entry.savedAt, nowMs, maxAgeMs)
            val overFiles = kept >= maxFiles.coerceAtLeast(0)
            val overBytes = totalBytes + entry.sizeBytes > maxBytes.coerceAtLeast(0L)
            if (expired || overFiles || overBytes) {
                delete += entry.file
            } else {
                kept++
                totalBytes += entry.sizeBytes
            }
        }
        return delete
    }
}

/** Puntuación pura de candidatos de letra para preferir la versión correcta. */
object LyricsMatchScorer {
    private val VERSION_TAGS = listOf(
        "remix", "live", "en vivo", "acoustic", "acústica", "version", "versión",
        "cover", "karaoke", "instrumental", "sped up", "slowed"
    )

    private fun norm(raw: String): String {
        val decomposed = java.text.Normalizer.normalize(
            LrclibClient.cleanText(raw).lowercase(),
            java.text.Normalizer.Form.NFD
        )
        return decomposed.replace(Regex("\\p{M}+"), "").replace(Regex("\\s+"), " ").trim()
    }

    private fun hasVersionTag(text: String): Boolean {
        val lower = text.lowercase()
        return VERSION_TAGS.any { lower.contains(it) }
    }

    fun score(
        candidateTitle: String,
        candidateArtist: String,
        candidateDurationSec: Long,
        candidateSynced: Boolean,
        queryTitle: String,
        queryArtist: String,
        queryDurationSec: Long
    ): Int {
        var score = 0
        val candTitle = norm(candidateTitle)
        val queryNormTitle = norm(queryTitle)
        if (candTitle.isNotBlank() && queryNormTitle.isNotBlank()) {
            score += when {
                candTitle == queryNormTitle -> 60
                candTitle.contains(queryNormTitle) || queryNormTitle.contains(candTitle) -> 32
                else -> -40
            }
        }
        val candArtist = norm(candidateArtist)
        val queryNormArtist = norm(queryArtist)
        if (candArtist.isNotBlank() && queryNormArtist.isNotBlank()) {
            score += when {
                candArtist == queryNormArtist -> 25
                candArtist.contains(queryNormArtist) || queryNormArtist.contains(candArtist) -> 14
                else -> -20
            }
        }
        if (candidateDurationSec > 0L && queryDurationSec > 0L) {
            val delta = kotlin.math.abs(candidateDurationSec - queryDurationSec)
            score += when {
                delta <= 2L -> 25
                delta <= 5L -> 15
                delta <= 10L -> 5
                delta > 15L -> -20
                else -> 0
            }
        }
        if (candidateSynced) score += 12
        val queryHasTag = hasVersionTag(queryTitle)
        val candidateHasTag = hasVersionTag(candidateTitle)
        if (!queryHasTag && candidateHasTag) score -= 25
        if (queryHasTag && candidateHasTag) score += 8
        return score
    }
}

/**
 * Repositorio de letras LRC "Página del Cuaderno".
 *
 * Prioridad de resolución:
 * 1. `.lrc` sidecar junto al audio local (`song.path`) o junto al archivo
 *    descargado según [OfflineDownloadIndex] (offline primero).
 * 2. Caché persistente local (legado `lrc_<songId>.lrc` y por
 *    fingerprint de pista + fuente `lyrics_<fingerprint>_<fuente>.json`).
 * 3. LRCLIB `/api/get` y fallback `/api/search` (si hay red).
 * 4. Texto plano de respaldo si no existen líneas sincronizadas válidas.
 *
 * Las dependencias de disco/red son inyectables para tests JVM deterministas.
 */
class SyncedLyricsManager(
    private val context: Context,
    cacheDir: File? = null,
    private val offlineRecordsProvider: (() -> List<OfflineDownloadRecord>)? = null,
    private val remoteClient: LrcRemoteClient = LrclibClient(),
    prefs: SharedPreferences? = null
) {
    private val TAG = "SyncedLyricsManager"
    private val lyricsDir: File = (cacheDir ?: File(context.filesDir, "synced_lyrics")).apply { mkdirs() }
    private val legacyJsonDir: File = File(context.filesDir, "lyrics")
    private val downloadPrefs: SharedPreferences? = prefs ?: runCatching {
        context.getSharedPreferences("dave_download_registry", Context.MODE_PRIVATE)
    }.getOrNull()

    // ---------------------------------------------------------------------
    // Parseo y API histórica
    // ---------------------------------------------------------------------

    fun parseLrc(lrcText: String): List<LrcLine> = LrcParser.parse(lrcText).lines

    fun getLocalSyncedLyrics(songId: Long): List<LrcLine>? {
        if (songId <= 0L) return null
        val file = legacyCacheFile(songId)
        if (!file.exists() || file.length() <= 0L) return null
        return try {
            parseLrc(file.readText()).takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    fun saveSyncedLyrics(songId: Long, lrcContent: String) {
        // Las pistas online comparten id = -1: nunca escribir un lrc_-1.lrc global
        // que contaminaría las letras de otras canciones.
        if (songId <= 0L) return
        try {
            legacyCacheFile(songId).writeText(lrcContent)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo guardar LRC en caché legado", e)
        }
    }

    /** Compatibilidad con consumidores antiguos: devuelve líneas (sincronizadas o pseudo-plano). */
    suspend fun fetchSyncedLyrics(song: MediaModel): List<LrcLine>? {
        val doc = fetchLyricsDocument(song)
        if (doc.lines.isNotEmpty()) return doc.lines
        if (doc.plainLines.isNotEmpty()) {
            return doc.plainLines.mapIndexed { idx, text -> LyricLine(idx * 3500L, text) }
        }
        return null
    }

    suspend fun searchByText(artist: String, title: String): List<LrcLine>? {
        val doc = searchLyricsDocument(artist, title)
        if (doc.lines.isNotEmpty()) return doc.lines
        if (doc.plainLines.isNotEmpty()) {
            return doc.plainLines.mapIndexed { idx, text -> LyricLine(idx * 3500L, text) }
        }
        return null
    }

    // ---------------------------------------------------------------------
    // Resolución principal
    // ---------------------------------------------------------------------

    /**
     * Resuelve la letra de [song] respetando la prioridad offline → caché → online.
     * Con [forceRefresh] se omite la caché (pero nunca el sidecar offline).
     */
    suspend fun fetchLyricsDocument(
        song: MediaModel,
        forceRefresh: Boolean = false
    ): LyricsDocument = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()

        // 1. Sidecar .lrc junto al audio local directo.
        readSidecar(song.path)?.let { raw ->
            val doc = documentFromSynced(raw, null, LyricsSource.OFFLINE_SIDECAR)
            if (!doc.isEmpty) {
                persistDocument(song, doc, raw, null)
                return@withContext doc
            }
        }

        // 1.5. Sidecar junto al audio descargado resuelto vía OfflineDownloadIndex.
        val record = findOfflineRecord(song)
        if (record != null) {
            val candidates = listOf(record.localPath, filePathOf(record.localUri), record.localUri)
                .filterNotNull()
                .filter { it.isNotBlank() }
                .distinct()
            for (candidate in candidates) {
                readSidecar(candidate)?.let { raw ->
                    val doc = documentFromSynced(raw, null, LyricsSource.OFFLINE_SIDECAR)
                    if (!doc.isEmpty) {
                        persistDocument(song, doc, raw, null)
                        return@withContext doc
                    }
                }
            }
        }

        currentCoroutineContext().ensureActive()

        // 2. Caché persistente (legado + fingerprint/fuente).
        if (!forceRefresh) {
            getCachedDocument(song)?.let { return@withContext it }
        }

        // 3. LRCLIB online: /api/get y fallback /api/search.
        val cleanTitle = LrclibClient.cleanText(song.title)
        val cleanArtist = LrclibClient.cleanText(song.artist)
        val durationSec = (song.duration / 1000L).coerceAtLeast(0L)
        var remoteDoc: LyricsDocument? = null
        try {
            val direct = remoteClient.getByTrack(cleanTitle, cleanArtist, durationSec)
            currentCoroutineContext().ensureActive()
            if (direct != null) {
                val doc = documentFromRemote(direct, LyricsSource.LRCLIB_GET)
                if (!doc.isEmpty) remoteDoc = doc
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo en LRCLIB /api/get; se intentará /api/search", e)
        }
        if (remoteDoc == null || !remoteDoc.isSynced) {
            try {
                val query = listOf(cleanArtist, cleanTitle)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                if (query.isNotBlank()) {
                    val searched = remoteClient.searchBest(cleanArtist, cleanTitle, durationSec)
                    currentCoroutineContext().ensureActive()
                    if (searched != null) {
                        val searchDoc = documentFromRemote(searched, LyricsSource.LRCLIB_SEARCH)
                        if (!searchDoc.isEmpty && (remoteDoc == null || searchDoc.isSynced)) {
                            remoteDoc = searchDoc
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(TAG, "Fallo en LRCLIB /api/search", e)
            }
        }

        val resolved = remoteDoc ?: return@withContext LyricsDocument()
        val rawSynced = resolved.rawSynced
        val rawPlain = resolved.plainLines.takeIf { it.isNotEmpty() }?.joinToString("\n")
        persistDocument(song, resolved, rawSynced, rawPlain)
        if (resolved.isSynced && rawSynced != null) {
            writeSidecarIfLocal(song, rawSynced)
        }
        resolved
    }

    /** Guarda una letra elegida manualmente para que la pista la recuerde. */
    fun cacheManualDocument(song: MediaModel, doc: LyricsDocument) {
        if (doc.isEmpty) return
        val rawSynced = doc.rawSynced
        val rawPlain = doc.plainLines.takeIf { it.isNotEmpty() }?.joinToString("\n")
        persistDocument(song, doc.copy(source = LyricsSource.MANUAL), rawSynced, rawPlain)
    }

    /** Búsqueda manual por texto (artista/título) con rescate en caché si no hay red. */
    suspend fun searchLyricsDocument(artist: String, title: String): LyricsDocument =
        withContext(Dispatchers.IO) {
            currentCoroutineContext().ensureActive()
            val cleanArtist = LrclibClient.cleanText(artist)
            val cleanTitle = LrclibClient.cleanText(title)
            val query = listOf(cleanArtist, cleanTitle)
                .filter { it.isNotBlank() }
                .joinToString(" ")
            if (query.isBlank()) return@withContext LyricsDocument()
            try {
                val remote = remoteClient.search(query)
                currentCoroutineContext().ensureActive()
                if (remote != null) {
                    val doc = documentFromRemote(remote, LyricsSource.MANUAL)
                    if (!doc.isEmpty) return@withContext doc
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(TAG, "Fallo en búsqueda manual de letras; se intentará caché local", e)
            }
            findCachedByMetadata(artist = cleanArtist, title = cleanTitle) ?: LyricsDocument()
        }

    /** Busca en la caché local por título/artista normalizados (funciona sin conexión). */
    private fun findCachedByMetadata(artist: String, title: String): LyricsDocument? {
        val normTitle = normalizeKeyPart(title)
        if (normTitle.isBlank()) return null
        val normArtist = normalizeKeyPart(artist)
        val files = lyricsDir.listFiles { file ->
            file.isFile && file.name.startsWith("lyrics_") && file.name.endsWith(".json")
        }?.toList().orEmpty()
        if (files.isEmpty()) return null
        val candidates = mutableListOf<Pair<Int, LyricsDocument>>()
        files.forEach { file ->
            try {
                val obj = JSONObject(file.readText())
                if (isCacheEntryExpired(obj)) return@forEach
                val storedTitle = normalizeKeyPart(obj.optString("title", ""))
                if (storedTitle.isBlank() || storedTitle != normTitle) return@forEach
                val storedArtist = normalizeKeyPart(obj.optString("artist", ""))
                if (normArtist.isNotBlank() && storedArtist.isNotBlank() && storedArtist != normArtist) {
                    return@forEach
                }
                val synced = obj.optString("syncedLyrics", "").ifBlank { null }
                val plain = obj.optString("plainLyrics", "").ifBlank { null }
                val sourceName = obj.optString("source", "")
                val source = runCatching { LyricsSource.valueOf(sourceName) }.getOrNull() ?: LyricsSource.CACHE
                val doc = if (synced != null) {
                    documentFromSynced(synced, plain, source)
                } else {
                    documentFromPlain(plain, source)
                }
                if (!doc.isEmpty) candidates += sourcePriority(source) to doc
            } catch (_: Exception) {
            }
        }
        return bestCachedCandidate(candidates)
    }

    // ---------------------------------------------------------------------
    // Caché persistente por fingerprint + fuente
    // ---------------------------------------------------------------------

    fun fingerprintFor(song: MediaModel): String =
        fingerprint(song.title, song.artist, song.duration)

    fun fingerprint(title: String, artist: String, durationMs: Long): String {
        val normalized = "${normalizeKeyPart(title)}|${normalizeKeyPart(artist)}|${(durationMs / 1000L).coerceAtLeast(0L)}"
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    /** Lee la caché persistente para [song] sin tocar red ni sidecars. */
    fun getCachedDocument(song: MediaModel): LyricsDocument? {
        // 1. Caché por fingerprint + fuente (conserva la procedencia real).
        val fp = fingerprintFor(song)
        val files = lyricsDir.listFiles { file ->
            file.isFile && file.name.startsWith("lyrics_${fp}_") && file.name.endsWith(".json")
        }?.toList().orEmpty()
        val candidates = mutableListOf<Pair<Int, LyricsDocument>>()
        files.forEach { file ->
            readCachedCandidate(file)?.let { candidates += it }
        }
        bestCachedCandidate(candidates)?.let { return it }

        // 1.5. Rescate cercano: misma pista con duración ligeramente distinta
        // (p. ej. precache al descargar vs. duración reportada por MediaStore).
        findNearbyCachedDocument(song)?.let { return it }

        // 2. Legado: lrc_<id>.lrc (solo ids locales positivos).
        if (song.id > 0L) {
            val legacy = legacyCacheFile(song.id)
            if (legacy.exists() && legacy.length() > 0L) {
                try {
                    val raw = legacy.readText()
                    val doc = documentFromSynced(raw, null, LyricsSource.CACHE)
                    if (!doc.isEmpty) return doc
                } catch (_: Exception) {
                }
            }
        }

        // 3. Legado v7.4/v7.5.5: files/lyrics/<id>.json (solo ids locales positivos).
        if (song.id > 0L) {
            val oldJson = File(legacyJsonDir, "${song.id}.json")
            if (oldJson.exists() && oldJson.length() > 0L) {
                try {
                    val obj = JSONObject(oldJson.readText())
                    val source = LyricsSource.CACHE
                    val synced = obj.optString("syncedLyrics", "").ifBlank { null }
                    val plain = obj.optString("plainLyrics", "").ifBlank { null }
                    val doc = if (synced != null) {
                        documentFromSynced(synced, plain, source)
                    } else {
                        documentFromPlain(plain, source)
                    }
                    if (!doc.isEmpty) return doc
                } catch (_: Exception) {
                }
            }
        }
        return null
    }

    private fun readCachedCandidate(file: File): Pair<Int, LyricsDocument>? {
        return try {
            val obj = JSONObject(file.readText())
            if (isCacheEntryExpired(obj)) return null
            val synced = obj.optString("syncedLyrics", "").ifBlank { null }
            val plain = obj.optString("plainLyrics", "").ifBlank { null }
            val sourceName = obj.optString("source", "")
            val source = runCatching { LyricsSource.valueOf(sourceName) }.getOrNull() ?: LyricsSource.CACHE
            val doc = if (synced != null) {
                documentFromSynced(synced, plain, source)
            } else {
                documentFromPlain(plain, source)
            }
            if (doc.isEmpty) null else sourcePriority(source) to doc
        } catch (_: Exception) {
            null
        }
    }

    private fun bestCachedCandidate(candidates: List<Pair<Int, LyricsDocument>>): LyricsDocument? {
        if (candidates.isEmpty()) return null
        return candidates
            .sortedWith(compareBy<Pair<Int, LyricsDocument>> { it.first }.thenByDescending { it.second.isSynced })
            .firstOrNull { it.second.isSynced }?.second
            ?: candidates.minByOrNull { it.first }?.second
    }

    private fun findNearbyCachedDocument(song: MediaModel): LyricsDocument? {
        val normTitle = normalizeKeyPart(song.title)
        if (normTitle.isBlank()) return null
        val normArtist = normalizeKeyPart(song.artist)
        val files = lyricsDir.listFiles { file ->
            file.isFile && file.name.startsWith("lyrics_") && file.name.endsWith(".json")
        }?.toList().orEmpty()
        if (files.isEmpty()) return null
        val candidates = mutableListOf<Pair<Int, LyricsDocument>>()
        files.forEach { file ->
            try {
                val obj = JSONObject(file.readText())
                if (isCacheEntryExpired(obj)) return@forEach
                val storedTitle = normalizeKeyPart(obj.optString("title", ""))
                if (storedTitle.isBlank() || storedTitle != normTitle) return@forEach
                val storedArtist = normalizeKeyPart(obj.optString("artist", ""))
                if (storedArtist.isNotBlank() && normArtist.isNotBlank() && storedArtist != normArtist) return@forEach
                val storedDuration = obj.optLong("durationMs", 0L)
                if (storedDuration > 0L && song.duration > 0L &&
                    kotlin.math.abs(storedDuration - song.duration) > 5000L
                ) return@forEach
                val synced = obj.optString("syncedLyrics", "").ifBlank { null }
                val plain = obj.optString("plainLyrics", "").ifBlank { null }
                val sourceName = obj.optString("source", "")
                val source = runCatching { LyricsSource.valueOf(sourceName) }.getOrNull() ?: LyricsSource.CACHE
                val doc = if (synced != null) {
                    documentFromSynced(synced, plain, source)
                } else {
                    documentFromPlain(plain, source)
                }
                if (!doc.isEmpty) candidates += sourcePriority(source) to doc
            } catch (_: Exception) {
            }
        }
        return bestCachedCandidate(candidates)
    }

    private fun persistDocument(
        song: MediaModel,
        doc: LyricsDocument,
        syncedRaw: String?,
        plainRaw: String?
    ) {
        try {
            lyricsDir.mkdirs()
            val fp = fingerprintFor(song)
            val source = doc.source ?: LyricsSource.CACHE
            val json = JSONObject().apply {
                put("syncedLyrics", syncedRaw ?: doc.rawSynced ?: "")
                put("plainLyrics", plainRaw ?: doc.plainLines.joinToString("\n"))
                put("source", source.name)
                put("fingerprint", fp)
                put("title", song.title)
                put("artist", song.artist)
                put("durationMs", song.duration)
                put("offsetMs", doc.offsetMs)
                put("savedAt", System.currentTimeMillis())
            }
            File(lyricsDir, "lyrics_${fp}_${source.name.lowercase()}.json").writeText(json.toString())
            if (!syncedRaw.isNullOrBlank() && song.id > 0L) {
                saveSyncedLyrics(song.id, syncedRaw)
            }
            pruneCache()
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo persistir la letra en caché", e)
        }
    }

    private fun isCacheEntryExpired(obj: JSONObject, nowMs: Long = System.currentTimeMillis()): Boolean {
        val savedAt = obj.optLong("savedAt", 0L)
        return LyricsCachePolicy.isExpired(savedAt, nowMs)
    }

    /**
     * Poda la caché de letras: elimina entradas caducadas y respeta el límite
     * de archivos y bytes totales. Devuelve cuántos archivos se borraron.
     */
    fun pruneCache(
        nowMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = LyricsCachePolicy.MAX_AGE_MS,
        maxFiles: Int = LyricsCachePolicy.MAX_FILES,
        maxBytes: Long = LyricsCachePolicy.MAX_TOTAL_BYTES
    ): Int {
        return try {
            val files = lyricsDir.listFiles { file ->
                file.isFile && (
                    (file.name.startsWith("lyrics_") && file.name.endsWith(".json")) ||
                        (file.name.startsWith("lrc_") && file.name.endsWith(".lrc"))
                    )
            }?.toList().orEmpty()
            if (files.isEmpty()) return 0
            val entries = files.map { file ->
                val savedAt = if (file.name.endsWith(".json")) {
                    runCatching { JSONObject(file.readText()).optLong("savedAt", 0L) }.getOrDefault(0L)
                        .takeIf { it > 0L } ?: file.lastModified()
                } else {
                    file.lastModified()
                }
                LyricsCachePolicy.Entry(file = file, savedAt = savedAt, sizeBytes = file.length())
            }
            val toDelete = LyricsCachePolicy.selectForDeletion(
                entries = entries,
                nowMs = nowMs,
                maxFiles = maxFiles,
                maxBytes = maxBytes,
                maxAgeMs = maxAgeMs
            )
            var removed = 0
            toDelete.forEach { file -> if (runCatching { file.delete() }.getOrDefault(false)) removed++ }
            removed
        } catch (_: Exception) {
            0
        }
    }

    private fun legacyCacheFile(songId: Long): File = File(lyricsDir, "lrc_$songId.lrc")

    // ---------------------------------------------------------------------
    // Offline / sidecars
    // ---------------------------------------------------------------------

    private fun loadOfflineRecords(): List<OfflineDownloadRecord> {
        try {
            val indexFile = File(context.filesDir, "offline_library/index.json")
            if (indexFile.exists() && indexFile.length() > 0L) {
                val decoded = OfflineIndexCodec.decode(indexFile.readText())
                if (decoded.isNotEmpty()) return decoded
            }
        } catch (_: Exception) {
        }
        return try {
            OfflineIndexCodec.decode(downloadPrefs?.getString("offline_index_v1", null))
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun findOfflineRecord(song: MediaModel): OfflineDownloadRecord? {
        val records = try {
            offlineRecordsProvider?.invoke() ?: loadOfflineRecords()
        } catch (_: Exception) {
            emptyList()
        }
        if (records.isEmpty()) return null
        val raw = song.rawTrackId.trim()
        val idStr = song.id.toString()
        val path = song.path.trim()
        val fileName = path.substringAfterLast('/').substringAfterLast('\\')
        val normTitle = normalizeKeyPart(song.title)
        val normArtist = normalizeKeyPart(song.artist)
        return records.firstOrNull { r ->
            (raw.isNotBlank() && (r.trackId == raw || r.rawTrackId == raw)) ||
                (idStr.isNotBlank() && r.trackId == idStr) ||
                (path.isNotBlank() && (
                    r.localPath == path ||
                        r.localUri == path ||
                        filePathOf(r.localUri) == path ||
                        (r.localPath.isNotBlank() && r.localPath.substringAfterLast('/') == fileName)
                    )) ||
                (fileName.isNotBlank() && r.fileName == fileName)
        } ?: records.firstOrNull { r ->
            normTitle.isNotBlank() &&
                normalizeKeyPart(r.title) == normTitle &&
                (normArtist.isBlank() || normalizeKeyPart(r.artist) == normArtist)
        }
    }

    private fun readSidecar(audioPath: String): String? {
        val path = filePathOf(audioPath) ?: return null
        if (path.isBlank()) return null
        return try {
            val audio = File(path)
            if (!audio.isAbsolute) return null
            val parent = audio.parentFile ?: return null
            val lrc = File(parent, "${audio.nameWithoutExtension}.lrc")
            if (lrc.exists() && lrc.isFile && lrc.length() > 0L) lrc.readText() else null
        } catch (_: Exception) {
            null
        }
    }

    private fun writeSidecarIfLocal(song: MediaModel, lrcContent: String) {
        try {
            val path = filePathOf(song.path) ?: return
            val audio = File(path)
            if (!audio.isAbsolute || !audio.exists()) return
            val parent = audio.parentFile ?: return
            if (!parent.exists() || !parent.canWrite()) return
            val lrc = File(parent, "${audio.nameWithoutExtension}.lrc")
            if (!lrc.exists()) {
                lrc.writeText(lrcContent)
            }
        } catch (_: Exception) {
            // Best-effort: en Android 10+ el audio puede estar en MediaStore sin ruta escribible.
        }
    }

    private fun filePathOf(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        return try {
            if (trimmed.startsWith("file://")) {
                File(URI(trimmed)).absolutePath
            } else if (trimmed.startsWith("content://")) {
                null
            } else {
                trimmed
            }
        } catch (_: Exception) {
            null
        }
    }

    // ---------------------------------------------------------------------
    // Conversión a documento
    // ---------------------------------------------------------------------

    private fun documentFromRemote(remote: RemoteLyrics, source: LyricsSource): LyricsDocument {
        val synced = remote.syncedLyrics?.takeIf { it.isNotBlank() }
        val plain = remote.plainLyrics?.takeIf { it.isNotBlank() }
        return if (synced != null) {
            documentFromSynced(synced, plain, source)
        } else {
            documentFromPlain(plain, source)
        }
    }

    private fun documentFromSynced(
        syncedRaw: String?,
        plainRaw: String?,
        source: LyricsSource
    ): LyricsDocument {
        val parsed = LrcParser.parse(syncedRaw)
        if (parsed.lines.isNotEmpty()) {
            return LyricsDocument(
                lines = parsed.lines,
                plainLines = emptyList(),
                isSynced = true,
                source = source,
                metadata = parsed.metadata,
                offsetMs = parsed.offsetMs,
                rawSynced = syncedRaw
            )
        }
        val plainLines = when {
            !plainRaw.isNullOrBlank() -> plainRaw.lines().map { it.trim() }.filter { it.isNotEmpty() }
            parsed.plainLines.isNotEmpty() -> parsed.plainLines
            !syncedRaw.isNullOrBlank() -> syncedRaw.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("[") }
            else -> emptyList()
        }
        if (plainLines.isEmpty()) return LyricsDocument()
        return LyricsDocument(
            lines = emptyList(),
            plainLines = plainLines,
            isSynced = false,
            source = source,
            metadata = parsed.metadata,
            offsetMs = parsed.offsetMs,
            rawSynced = syncedRaw
        )
    }

    private fun documentFromPlain(plainRaw: String?, source: LyricsSource): LyricsDocument {
        val plainLines = plainRaw.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (plainLines.isEmpty()) return LyricsDocument()
        return LyricsDocument(
            lines = emptyList(),
            plainLines = plainLines,
            isSynced = false,
            source = source
        )
    }

    private fun sourcePriority(source: LyricsSource): Int = when (source) {
        LyricsSource.OFFLINE_SIDECAR -> 0
        LyricsSource.MANUAL -> 1
        LyricsSource.LRCLIB_GET -> 2
        LyricsSource.LRCLIB_SEARCH -> 3
        LyricsSource.CACHE -> 4
    }

    companion object {
        // applicationContext: instancia única durante toda la vida del proceso.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: SyncedLyricsManager? = null

        fun getInstance(context: Context): SyncedLyricsManager {
            return instance ?: synchronized(this) {
                instance ?: SyncedLyricsManager(context.applicationContext).also { instance = it }
            }
        }

        fun normalizeKeyPart(raw: String): String {
            val cleaned = LrclibClient.cleanText(raw)
            val decomposed = Normalizer.normalize(cleaned, Normalizer.Form.NFD)
            return decomposed
                .replace(Regex("\\p{M}+"), "")
                .lowercase()
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}
