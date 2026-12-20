package com.auraplayer.data.repository

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.network.OkHttpDownloader
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicBoolean

data class AdaptiveMediaPair(
    val videoUrl: String,
    val audioUrl: String,
    val userAgent: String,
    val qualityLabel: String = ""
)

class YouTubeMusicRepository {

    companion object {
        private const val TAG = "YouTubeMusicRepository"
        const val CURRENT_NEWPIPE_VERSION = "v0.27.1"
        const val ANDROID_CLIENT_VERSION = "20.10.38"
        const val ANDROID_USER_AGENT = "com.google.android.youtube/20.10.38 (Linux; U; Android 11) gzip"
        const val IOS_CLIENT_VERSION = "20.10.4"
        const val IOS_USER_AGENT = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        const val WEB_CLIENT_VERSION = "2.20261201.00.00"
        const val WEB_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        const val RATE_LIMIT_COOLDOWN_MS = 300_000L

        fun isBotBlockOrRateLimit(message: String?, httpCode: Int = 0): Boolean {
            if (httpCode == 429 || httpCode == 403) return true
            val m = message?.lowercase() ?: return false
            return m.contains("429") ||
                m.contains("403") ||
                m.contains("login_required") ||
                m.contains("not a bot") ||
                m.contains("no eres un bot") ||
                m.contains("sign in to confirm") ||
                m.contains("inicia sesión") ||
                m.contains("too many requests")
        }

        fun parseRetryAfterMs(headerValue: String?): Long {
            val seconds = headerValue?.trim()?.toLongOrNull() ?: return RATE_LIMIT_COOLDOWN_MS
            return (seconds * 1000L).coerceIn(30_000L, 1_800_000L)
        }

        fun formatUserFriendlyBlockMessage(reason: String?): String {
            val r = reason?.lowercase() ?: ""
            return when {
                r.contains("429") || r.contains("too many") ->
                    "YouTube limitó temporalmente las solicitudes (HTTP 429). Prueba Audius, Jamendo o Internet Archive."
                r.contains("login_required") || r.contains("bot") || r.contains("sign in") || r.contains("inicia sesión") ->
                    "YouTube solicitó verificación o inicio de sesión. No se omite esta protección; usa Audius, Jamendo o Internet Archive."
                r.contains("403") ->
                    "YouTube denegó el acceso (HTTP 403). Prueba Audius, Jamendo o Internet Archive."
                else ->
                    "YouTube no está disponible en este momento. Prueba Audius, Jamendo o Internet Archive."
            }
        }

        private val isInitialized = AtomicBoolean(false)
        @Volatile
        private var lastExtractorCheckMs = 0L
        @Volatile
        var latestAvailableExtractorVersion: String? = null
            private set

        fun initNewPipe() {
            if (isInitialized.compareAndSet(false, true)) {
                try {
                    NewPipe.init(OkHttpDownloader.instance, Localization.DEFAULT, ContentCountry("US"))
                } catch (e: Exception) {
                    try {
                        NewPipe.init(OkHttpDownloader.instance)
                    } catch (e2: Exception) {
                        isInitialized.set(false)
                        AppLog.e(TAG, "Fallo al inicializar NewPipeExtractor $CURRENT_NEWPIPE_VERSION", e2)
                    }
                }
            }
        }

        /**
         * Comprueba de forma no bloqueante (máximo 1 vez cada 24h) si existe una versión
         * más reciente de TeamNewPipe/NewPipeExtractor en GitHub Releases.
         */
        fun checkExtractorUpdateIfNeeded() {
            val now = System.currentTimeMillis()
            if (now - lastExtractorCheckMs < 86_400_000L) return
            lastExtractorCheckMs = now
            try {
                val conn = (URL("https://api.github.com/repos/TeamNewPipe/NewPipeExtractor/releases/latest").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3000
                    readTimeout = 3000
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "DaVE-Player")
                }
                if (conn.responseCode == 200) {
                    val tag = JSONObject(conn.inputStream.bufferedReader().use { it.readVideoResponse() }).optString("tag_name")
                    if (tag.isNotBlank()) {
                        latestAvailableExtractorVersion = tag
                        if (tag != CURRENT_NEWPIPE_VERSION) {
                            AppLog.w(TAG, "Actualización de extractor disponible: instalada=$CURRENT_NEWPIPE_VERSION, última=$tag")
                        }
                    }
                }
                conn.disconnect()
            } catch (e: Exception) {
                AppLog.d(TAG, "No se pudo verificar versión de NewPipeExtractor: ${e.message}")
            }
        }
    }

    init {
        initNewPipe()
    }

    private var cobaltMirrors = listOf(
        "https://api.cobalt.tools"
    )

    private var invidiousMirrors = listOf(
        "https://yt.chocolatemoo53.com",
        "https://inv.nadeko.net",
        "https://invidious.nerdvpn.de",
        "https://invidious.tiekoetter.com"
    )

    var onYouTubeApiChangedDetected: (() -> Unit)? = null

    /**
     * Estado de cooldown compartido con SourceChainConfig (misma fuente de verdad
     * que usa el banner de DiscoverScreen y el Panel del Creador).
     */
    val lastBlockReason: String?
        get() = SourceChainConfig.youtubeCooldownReason()

    private var lastConfigFetchTime = 0L

    internal fun isInCooldown(key: String, nowMs: Long = System.currentTimeMillis()): Boolean =
        SourceChainConfig.isInCooldown(key, nowMs)

    internal fun recordCooldown(
        key: String,
        durationMs: Long = RATE_LIMIT_COOLDOWN_MS,
        reason: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        SourceChainConfig.setCooldown(key, durationMs, reason, nowMs)
        runCatching { AppLog.w(TAG, "Cooldown activo para $key durante ${durationMs / 1000}s: $reason") }
    }

    internal fun clearCooldowns() {
        SourceChainConfig.clearYouTubeCooldowns()
    }

    private fun refreshRemoteConfigIfNeeded() {
        val now = System.currentTimeMillis()
        if (now - lastConfigFetchTime < 3600_000L) return
        lastConfigFetchTime = now

        try {
            val url = URL("https://raw.githubusercontent.com/davidchaparro780-wq/D4ve/main/api-config.json")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
                requestMethod = "GET"
            }
            if (conn.responseCode == 200) {
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readVideoResponse() })
                val cList = json.optJSONArray("cobaltInstances")
                if (cList != null && cList.length() > 0) {
                    val list = mutableListOf<String>()
                    for (i in 0 until cList.length()) list.add(cList.getString(i))
                    cobaltMirrors = list
                }
                val iList = json.optJSONArray("invidiousInstances")
                if (iList != null && iList.length() > 0) {
                    val list = mutableListOf<String>()
                    for (i in 0 until iList.length()) list.add(iList.getString(i))
                    invidiousMirrors = list
                }
            }
            conn.disconnect()
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo refrescar la config remota de instancias", e)
        }
        checkExtractorUpdateIfNeeded()
    }

    /**
     * Búsqueda confiable multi-capa:
     *  1) InnerTube WEB v2.20261201 (rápido, sin bot check).
     *  2) NewPipeExtractor v0.27.1 nativo (YouTube Music / YouTube search).
     *  3) Mirrors activos de Invidious (/api/v1/search).
     */
    suspend fun searchYouTube(query: String): List<OnlineTrack> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val trimmed = query.trim()

        // 1. Primary: InnerTube WEB search (skipped while in rate-limit/auth cooldown)
        if (!isInCooldown("youtube_search")) {
            val innerTubeResults = searchViaInnerTube(trimmed)
            if (innerTubeResults.isNotEmpty()) {
                return@withContext innerTubeResults
            }
        } else {
            AppLog.d(TAG, "YouTube search en cooldown; evitando reintentos repetidos.")
            return@withContext emptyList()
        }

        // 2. Secondary: NewPipeExtractor v0.27.1 native YouTube Music & YouTube Search
        val newPipeResults = searchViaNewPipe(trimmed)
        if (newPipeResults.isNotEmpty()) {
            AppLog.d(TAG, "Búsqueda resuelta vía NewPipeExtractor ($CURRENT_NEWPIPE_VERSION): ${newPipeResults.size} resultados")
            return@withContext newPipeResults
        }

        // 3. Tertiary: Active Invidious mirrors
        refreshRemoteConfigIfNeeded()
        val invidiousResults = searchViaInvidious(trimmed)
        if (invidiousResults.isNotEmpty()) {
            AppLog.d(TAG, "Búsqueda resuelta vía Invidious: ${invidiousResults.size} resultados")
            return@withContext invidiousResults
        }

        try {
            onYouTubeApiChangedDetected?.invoke()
        } catch (_: Exception) {}

        emptyList()
    }

    private fun searchViaInnerTube(query: String): List<OnlineTrack> {
        val list = mutableListOf<OnlineTrack>()
        var request: HttpURLConnection? = null
        try {
            val url = URL("https://www.youtube.com/youtubei/v1/search")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                request = this
                connectTimeout = 6000
                readTimeout = 7000
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", WEB_USER_AGENT)
                setRequestProperty("X-YouTube-Client-Name", "1")
                setRequestProperty("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                setRequestProperty("Origin", "https://www.youtube.com")
                doOutput = true
            }

            val payload = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "WEB")
                        put("clientVersion", WEB_CLIENT_VERSION)
                        put("hl", "es")
                        put("gl", "US")
                    })
                })
                put("query", query)
            }

            connection.outputStream.use { it.write(payload.toString().toByteArray()) }

            if (connection.responseCode == 200) {
                val jsonStr = connection.inputStream.bufferedReader().use { it.readVideoResponse() }
                val root = JSONObject(jsonStr)
                val sections = root.optJSONObject("contents")
                    ?.optJSONObject("twoColumnSearchResultsRenderer")
                    ?.optJSONObject("primaryContents")
                    ?.optJSONObject("sectionListRenderer")
                    ?.optJSONArray("contents")

                if (sections != null) {
                    for (s in 0 until sections.length()) {
                        val itemSection = sections.optJSONObject(s)?.optJSONObject("itemSectionRenderer") ?: continue
                        val items = itemSection.optJSONArray("contents") ?: continue

                        for (i in 0 until items.length()) {
                            val video = items.optJSONObject(i)?.optJSONObject("videoRenderer") ?: continue
                            val videoId = video.optString("videoId")
                            if (videoId.isBlank() || list.any { it.id == "yt_$videoId" }) continue

                            val title = video.optJSONObject("title")
                                ?.optJSONArray("runs")
                                ?.optJSONObject(0)
                                ?.optString("text") ?: "Canción"

                            val author = video.optJSONObject("ownerText")
                                ?.optJSONArray("runs")
                                ?.optJSONObject(0)
                                ?.optString("text") ?: "Artista"

                            val durationStr = video.optJSONObject("lengthText")
                                ?.optString("simpleText", "0:00") ?: "0:00"

                            val thumbArray = video.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                            val rawCover = if (thumbArray != null && thumbArray.length() > 0) {
                                thumbArray.optJSONObject(thumbArray.length() - 1)?.optString("url") ?: ""
                            } else ""
                            val coverUrl = normalizeCoverUrl(rawCover, videoId)

                            val parts = durationStr.split(":")
                            val durationSec = when (parts.size) {
                                2 -> (parts[0].toIntOrNull() ?: 0) * 60 + (parts[1].toIntOrNull() ?: 0)
                                3 -> (parts[0].toIntOrNull() ?: 0) * 3600 + (parts[1].toIntOrNull() ?: 0) * 60 + (parts[2].toIntOrNull() ?: 0)
                                else -> 180
                            }

                            list.add(
                                OnlineTrack(
                                    id = "yt_$videoId",
                                    realSourceName = "youtube",
                                    rawTrackId = videoId,
                                    title = title,
                                    artist = author,
                                    album = "YouTube Music",
                                    durationSec = durationSec,
                                    audioUrl = "https://www.youtube.com/watch?v=$videoId",
                                    coverUrl = coverUrl,
                                    format = "M4A HQ",
                                    bitrateKbps = 256,
                                    license = "YouTube",
                                    source = "YouTube",
                                    isDownloadable = true
                                )
                            )
                        }
                    }
                }
            } else {
                val code = connection.responseCode
                AppLog.w(TAG, "InnerTube search respondió HTTP $code para query=$query")
                if (code == 429 || code == 403) {
                    val cooldownMs = parseRetryAfterMs(connection.getHeaderField("Retry-After"))
                    recordCooldown("youtube_search", cooldownMs, "HTTP $code")
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo en InnerTube search para query=$query: ${e.message}")
        } finally {
            request?.disconnect()
        }
        return list
    }

    private fun searchViaNewPipe(query: String): List<OnlineTrack> {
        val list = mutableListOf<OnlineTrack>()
        initNewPipe()
        val filtersToTry = listOf(listOf("music_songs"), emptyList())
        for (filters in filtersToTry) {
            try {
                val extractor = if (filters.isNotEmpty()) {
                    ServiceList.YouTube.getSearchExtractor(query, filters, "")
                } else {
                    ServiceList.YouTube.getSearchExtractor(query)
                }
                extractor.fetchPage()
                val items = extractor.initialPage?.items ?: continue
                for (item in items) {
                    if (item is StreamInfoItem) {
                        val itemUrl = item.url ?: continue
                        val videoId = extractVideoIdFromUrl(itemUrl) ?: continue
                        if (list.any { it.id == "yt_$videoId" }) continue
                        val thumb = item.thumbnails?.maxByOrNull { it.height }?.url ?: ""
                        list.add(
                            OnlineTrack(
                                id = "yt_$videoId",
                                realSourceName = "youtube",
                                rawTrackId = videoId,
                                title = item.name ?: "Canción",
                                artist = item.uploaderName ?: "Artista",
                                album = if (filters.isNotEmpty()) "YouTube Music" else "YouTube",
                                durationSec = item.duration.toInt().coerceAtLeast(0),
                                audioUrl = "https://www.youtube.com/watch?v=$videoId",
                                coverUrl = normalizeCoverUrl(thumb, videoId),
                                format = "M4A HQ",
                                bitrateKbps = 256,
                                license = "YouTube",
                                source = "YouTube",
                                isDownloadable = true
                            )
                        )
                    }
                }
                if (list.isNotEmpty()) return list
            } catch (e: Exception) {
                AppLog.w(TAG, "NewPipeExtractor search falló (filters=$filters): ${e.message}")
            }
        }
        return list
    }

    private fun searchViaInvidious(query: String): List<OnlineTrack> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        for (mirror in invidiousMirrors.take(3)) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$mirror/api/v1/search?q=$encoded&type=video").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 4000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", WEB_USER_AGENT)
                }
                if (conn.responseCode == 200) {
                    val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readVideoResponse() })
                    val list = mutableListOf<OnlineTrack>()
                    for (i in 0 until minOf(arr.length(), 25)) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val videoId = obj.optString("videoId")
                        if (videoId.isBlank()) continue
                        val thumbs = obj.optJSONArray("videoThumbnails")
                        val rawThumb = thumbs?.optJSONObject(0)?.optString("url") ?: ""
                        list.add(
                            OnlineTrack(
                                id = "yt_$videoId",
                                realSourceName = "youtube",
                                rawTrackId = videoId,
                                title = obj.optString("title", "Canción"),
                                artist = obj.optString("author", "Artista"),
                                album = "YouTube Music",
                                durationSec = obj.optInt("lengthSeconds", 180),
                                audioUrl = "https://www.youtube.com/watch?v=$videoId",
                                coverUrl = normalizeCoverUrl(rawThumb, videoId),
                                format = "M4A HQ",
                                bitrateKbps = 256,
                                license = "YouTube",
                                source = "YouTube",
                                isDownloadable = true
                            )
                        )
                    }
                    if (list.isNotEmpty()) return list
                }
            } catch (e: Exception) {
                AppLog.d(TAG, "Invidious search falló en $mirror: ${e.message}")
            } finally {
                conn?.disconnect()
            }
        }
        return emptyList()
    }

    /**
     * Resuelve URL directa de audio puro (`bestaudio/best`, priorizando M4A/AAC y Opus):
     *  1) InnerTube ANDROID 20.10.38 (verificado HTTP 206 directo).
     *  2) InnerTube IOS 20.10.4 (verificado HTTP 206 directo).
     *  3) NewPipeExtractor v0.27.1 (`audioStream.content`).
     *  4) Invidious mirrors activos (`yt.chocolatemoo53.com`, etc.).
     *  5) Cobalt API fallback.
     */
    suspend fun resolveAudioStream(videoId: String): String? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        if (isInCooldown("youtube_player")) {
            AppLog.d(TAG, "YouTube player en cooldown ($lastBlockReason); omitiendo reintentos para $videoId")
            return@withContext null
        }
        refreshRemoteConfigIfNeeded()

        // 1. Primary: InnerTube ANDROID 20.10.38 (adaptive audio direct URLs)
        try {
            val androidUrl = queryInnerTube(
                videoId = videoId,
                clientName = "ANDROID",
                clientVersion = ANDROID_CLIENT_VERSION,
                userAgent = ANDROID_USER_AGENT,
                isVideo = false
            )
            if (!androidUrl.isNullOrBlank()) {
                AppLog.d(TAG, "Audio resuelto vía InnerTube ANDROID $ANDROID_CLIENT_VERSION")
                return@withContext androidUrl
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo InnerTube ANDROID $ANDROID_CLIENT_VERSION para $videoId: ${e.message}")
        }

        // 2. Secondary: InnerTube IOS 20.10.4 (skipped if already blocked/rate-limited)
        if (isInCooldown("youtube_player")) {
            return@withContext null
        }
        try {
            val iosUrl = queryInnerTube(
                videoId = videoId,
                clientName = "IOS",
                clientVersion = IOS_CLIENT_VERSION,
                userAgent = IOS_USER_AGENT,
                deviceModel = "iPhone16,2",
                isVideo = false
            )
            if (!iosUrl.isNullOrBlank()) {
                AppLog.d(TAG, "Audio resuelto vía InnerTube IOS $IOS_CLIENT_VERSION")
                return@withContext iosUrl
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo InnerTube IOS $IOS_CLIENT_VERSION para $videoId: ${e.message}")
        }

        // 3. Tertiary: NewPipeExtractor v0.27.1 native audio-only stream
        try {
            initNewPipe()
            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
            val extractor = ServiceList.YouTube.getStreamExtractor(watchUrl)
            extractor.fetchPage()
            val audioStreams: List<AudioStream>? = extractor.audioStreams
            if (!audioStreams.isNullOrEmpty()) {
                val chosenStream = audioStreams.filter {
                    it.format?.name?.contains("M4A", ignoreCase = true) == true
                }.maxByOrNull { it.averageBitrate }
                    ?: audioStreams.maxByOrNull { it.averageBitrate }
                val directUrl = chosenStream?.content
                if (!directUrl.isNullOrBlank()) {
                    AppLog.d(TAG, "Audio resuelto vía NewPipeExtractor $CURRENT_NEWPIPE_VERSION")
                    return@withContext directUrl
                }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo NewPipeExtractor audio para $videoId: ${e.message}")
        }

        // 4. Quaternary: Active Invidious mirrors
        for (mirror in invidiousMirrors.take(4)) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$mirror/api/v1/videos/$videoId").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 4000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", WEB_USER_AGENT)
                }
                if (conn.responseCode == 200) {
                    val root = JSONObject(conn.inputStream.bufferedReader().use { it.readVideoResponse() })
                    val formats = root.optJSONArray("adaptiveFormats") ?: root.optJSONArray("formatStreams")
                    if (formats != null) {
                        var bestM4a: String? = null
                        var bestAny: String? = null
                        for (i in 0 until formats.length()) {
                            val fmt = formats.getJSONObject(i)
                            val type = fmt.optString("type", "")
                            val u = fmt.optString("url", "")
                            if (u.isNotBlank() && type.contains("audio", ignoreCase = true)) {
                                if (type.contains("mp4", ignoreCase = true)) bestM4a = u
                                if (bestAny == null) bestAny = u
                            }
                        }
                        val chosen = bestM4a ?: bestAny
                        if (!chosen.isNullOrBlank()) {
                            AppLog.d(TAG, "Audio resuelto vía Invidious $mirror")
                            return@withContext chosen
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.d(TAG, "Fallo mirror Invidious $mirror para $videoId: ${e.message}")
            } finally {
                conn?.disconnect()
            }
        }

        // 5. Fallback: Cobalt API
        try {
            val cobaltUrl = queryCobaltApi(videoId, isVideo = false)
            if (!cobaltUrl.isNullOrBlank()) {
                return@withContext cobaltUrl
            }
        } catch (e: Exception) {
            AppLog.d(TAG, "Fallo Cobalt API audio para $videoId: ${e.message}")
        }

        try {
            onYouTubeApiChangedDetected?.invoke()
        } catch (_: Exception) {}

        null
    }

    /**
     * Resuelve un par adaptativo video/mp4 (H.264/AVC1 <=720p) + audio/mp4 (AAC/M4A)
     * para combinarlos sin pérdida con Android MediaMuxer en un MP4 final reproducible.
     */
    suspend fun resolveAdaptiveVideoAudioPair(videoId: String): AdaptiveMediaPair? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        refreshRemoteConfigIfNeeded()

        val clients = listOf(
            Triple("ANDROID", ANDROID_CLIENT_VERSION, ANDROID_USER_AGENT),
            Triple("IOS", IOS_CLIENT_VERSION, IOS_USER_AGENT)
        )
        for ((name, ver, ua) in clients) {
            try {
                val pair = queryInnerTubeAdaptivePair(
                    videoId = videoId,
                    clientName = name,
                    clientVersion = ver,
                    userAgent = ua,
                    deviceModel = if (name == "IOS") "iPhone16,2" else null
                )
                if (pair != null) {
                    AppLog.d(TAG, "Par adaptativo MP4+M4A resuelto vía $name $ver (${pair.qualityLabel})")
                    return@withContext pair
                }
            } catch (e: Exception) {
                AppLog.w(TAG, "Fallo par adaptativo $name $ver para $videoId: ${e.message}")
            }
        }

        // Fallback: NewPipeExtractor v0.27.1 adaptive videoOnly + audio streams
        try {
            initNewPipe()
            val extractor = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$videoId")
            extractor.fetchPage()
            val videoOnly = extractor.videoOnlyStreams?.filter {
                it.format?.name?.contains("MP4", ignoreCase = true) == true
            }.orEmpty()
            val chosenVideo = videoOnly.firstOrNull { it.resolution?.contains("720") == true }
                ?: videoOnly.firstOrNull { it.resolution?.contains("480") == true }
                ?: videoOnly.firstOrNull { it.resolution?.contains("360") == true }
                ?: videoOnly.firstOrNull()
            val audioList = extractor.audioStreams?.filter {
                it.format?.name?.contains("M4A", ignoreCase = true) == true
            }.orEmpty()
            val chosenAudio = audioList.maxByOrNull { it.averageBitrate }
            val vUrl = chosenVideo?.content
            val aUrl = chosenAudio?.content
            if (!vUrl.isNullOrBlank() && !aUrl.isNullOrBlank()) {
                AppLog.d(TAG, "Par adaptativo MP4+M4A resuelto vía NewPipeExtractor $CURRENT_NEWPIPE_VERSION")
                return@withContext AdaptiveMediaPair(
                    videoUrl = vUrl,
                    audioUrl = aUrl,
                    userAgent = ANDROID_USER_AGENT,
                    qualityLabel = chosenVideo.resolution ?: ""
                )
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo par adaptativo NewPipe para $videoId: ${e.message}")
        }

        // Fallback: Invidious adaptiveFormats
        for (mirror in invidiousMirrors.take(3)) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$mirror/api/v1/videos/$videoId").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 4000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", WEB_USER_AGENT)
                }
                if (conn.responseCode == 200) {
                    val root = JSONObject(conn.inputStream.bufferedReader().use { it.readVideoResponse() })
                    val adaptive = root.optJSONArray("adaptiveFormats") ?: continue
                    var bestVideo: String? = null
                    var bestVideoScore = -1
                    var bestAudio: String? = null
                    var bestAudioBitrate = -1
                    for (i in 0 until adaptive.length()) {
                        val fmt = adaptive.getJSONObject(i)
                        val mime = fmt.optString("type", "")
                        val u = fmt.optString("url", "")
                        if (u.isBlank()) continue
                        if (mime.contains("video/mp4", true) && mime.contains("avc1", true)) {
                            val label = fmt.optString("qualityLabel", "")
                            val score = when {
                                label.contains("720") -> 720
                                label.contains("480") -> 480
                                label.contains("360") -> 360
                                else -> 240
                            }
                            if (score > bestVideoScore) {
                                bestVideoScore = score
                                bestVideo = u
                            }
                        } else if (mime.contains("audio/mp4", true)) {
                            val br = fmt.optString("bitrate").toIntOrNull() ?: fmt.optInt("bitrate", 0)
                            if (br >= bestAudioBitrate) {
                                bestAudioBitrate = br
                                bestAudio = u
                            }
                        }
                    }
                    if (!bestVideo.isNullOrBlank() && !bestAudio.isNullOrBlank()) {
                        AppLog.d(TAG, "Par adaptativo MP4+M4A resuelto vía Invidious $mirror")
                        return@withContext AdaptiveMediaPair(bestVideo, bestAudio, WEB_USER_AGENT, "${bestVideoScore}p")
                    }
                }
            } catch (e: Exception) {
                AppLog.d(TAG, "Fallo par adaptativo Invidious $mirror: ${e.message}")
            } finally {
                conn?.disconnect()
            }
        }
        null
    }

    /**
     * Resolves video MP4 stream (muxed if available, otherwise adaptive video/mp4 for muted video covers).
     */
    suspend fun resolveVideoStream(videoId: String): String? =
        resolveVideoStreamWithAgent(videoId)?.first

    suspend fun resolveVideoStreamWithAgent(videoId: String): Pair<String, String>? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        refreshRemoteConfigIfNeeded()

        // 1. InnerTube ANDROID 20.10.38 (muxed if present, else adaptive MP4)
        try {
            val url = queryInnerTube(
                videoId = videoId,
                clientName = "ANDROID",
                clientVersion = ANDROID_CLIENT_VERSION,
                userAgent = ANDROID_USER_AGENT,
                isVideo = true
            )
            if (!url.isNullOrBlank()) return@withContext Pair(url, ANDROID_USER_AGENT)
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo InnerTube ANDROID video para $videoId: ${e.message}")
        }

        // 2. InnerTube IOS 20.10.4
        try {
            val url = queryInnerTube(
                videoId = videoId,
                clientName = "IOS",
                clientVersion = IOS_CLIENT_VERSION,
                userAgent = IOS_USER_AGENT,
                deviceModel = "iPhone16,2",
                isVideo = true
            )
            if (!url.isNullOrBlank()) return@withContext Pair(url, IOS_USER_AGENT)
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo InnerTube IOS video para $videoId: ${e.message}")
        }

        // 3. NewPipeExtractor v0.27.1 muxed MP4
        try {
            initNewPipe()
            val extractor = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$videoId")
            extractor.fetchPage()
            val videoStreams: List<VideoStream>? = extractor.videoStreams
            if (!videoStreams.isNullOrEmpty()) {
                val mp4Streams = videoStreams.filter { it.format?.name?.contains("MP4", ignoreCase = true) == true }
                val chosen = mp4Streams.firstOrNull { it.resolution?.contains("720") == true }
                    ?: mp4Streams.firstOrNull { it.resolution?.contains("480") == true }
                    ?: mp4Streams.firstOrNull { it.resolution?.contains("360") == true }
                    ?: mp4Streams.firstOrNull()
                val directUrl = chosen?.content
                if (!directUrl.isNullOrBlank()) {
                    return@withContext Pair(directUrl, WEB_USER_AGENT)
                }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo NewPipe video para $videoId: ${e.message}")
        }

        // 4. Invidious mirrors
        for (mirror in invidiousMirrors.take(3)) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$mirror/api/v1/videos/$videoId").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 4000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", WEB_USER_AGENT)
                }
                if (conn.responseCode == 200) {
                    val root = JSONObject(conn.inputStream.bufferedReader().use { it.readVideoResponse() })
                    val formats = root.optJSONArray("formatStreams") ?: root.optJSONArray("adaptiveFormats")
                    if (formats != null) {
                        for (i in 0 until formats.length()) {
                            val fmt = formats.getJSONObject(i)
                            val u = fmt.optString("url", "")
                            val mime = fmt.optString("type", "")
                            val container = fmt.optString("container", "")
                            if (u.isNotBlank() && (container.contains("mp4", true) || mime.contains("video/mp4", true))) {
                                return@withContext Pair(u, WEB_USER_AGENT)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.d(TAG, "Fallo Invidious video $mirror: ${e.message}")
            } finally {
                conn?.disconnect()
            }
        }

        // 5. Cobalt fallback
        try {
            val cobaltUrl = queryCobaltApi(videoId, isVideo = true)
            if (!cobaltUrl.isNullOrBlank()) {
                return@withContext Pair(cobaltUrl, WEB_USER_AGENT)
            }
        } catch (_: Exception) {}

        null
    }

    /**
     * Resolves stream URL via Cobalt API gateway.
     */
    fun queryCobaltApi(videoId: String, isVideo: Boolean): String? {
        val targets = cobaltMirrors.ifEmpty { listOf("https://api.cobalt.tools") }
        val videoUrl = "https://www.youtube.com/watch?v=$videoId"

        for (host in targets) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(host.trimEnd('/')).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 7000
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", WEB_USER_AGENT)
                    doOutput = true
                }

                val payload = JSONObject().apply {
                    put("url", videoUrl)
                    if (isVideo) {
                        put("downloadMode", "auto")
                        put("videoQuality", "720")
                    } else {
                        put("downloadMode", "audio")
                        put("audioFormat", "m4a")
                    }
                }

                conn.outputStream.use { it.write(payload.toString().toByteArray()) }

                if (conn.responseCode in 200..299) {
                    val root = JSONObject(conn.inputStream.bufferedReader().use { it.readVideoResponse() })
                    val status = root.optString("status")
                    var resultUrl = root.optString("url")
                    if (resultUrl.isBlank() && status == "picker") {
                        val picker = root.optJSONArray("picker")
                        if (picker != null && picker.length() > 0) {
                            resultUrl = picker.getJSONObject(0).optString("url")
                        }
                    }
                    if (resultUrl.isNotBlank() && status in setOf("stream", "tunnel", "redirect", "success", "picker")) {
                        return resultUrl
                    }
                }
            } catch (e: Exception) {
                AppLog.d(TAG, "Cobalt mirror $host no disponible: ${e.message}")
            } finally {
                conn?.disconnect()
            }
        }
        return null
    }

    private fun fetchInnerTubePlayerJson(
        videoId: String,
        clientName: String,
        clientVersion: String,
        userAgent: String,
        deviceModel: String? = null
    ): JSONObject? {
        if (isInCooldown("youtube_player")) return null
        val url = URL("https://www.youtube.com/youtubei/v1/player")
        val clientNumber = when (clientName) {
            "ANDROID" -> "3"
            "IOS" -> "5"
            "ANDROID_VR" -> "28"
            "VISIONOS" -> "101"
            else -> "1"
        }
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 7000
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("X-YouTube-Client-Name", clientNumber)
            setRequestProperty("X-YouTube-Client-Version", clientVersion)
            setRequestProperty("Origin", "https://www.youtube.com")
            setRequestProperty("Accept", "*/*")
            doOutput = true
        }
        try {
            val clientObj = JSONObject().apply {
                put("clientName", clientName)
                put("clientVersion", clientVersion)
                put("hl", "en")
                put("gl", "US")
                when (clientName) {
                    "ANDROID" -> {
                        put("androidSdkVersion", 30)
                        put("osName", "Android")
                        put("osVersion", "11")
                        put("platform", "MOBILE")
                    }
                    "IOS" -> {
                        put("deviceMake", "Apple")
                        put("deviceModel", deviceModel ?: "iPhone16,2")
                        put("osName", "iOS")
                        put("osVersion", "18.3.2.22D82")
                        put("platform", "MOBILE")
                    }
                }
            }
            val payload = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", clientObj)
                    put("user", JSONObject().apply { put("lockedSafetyMode", false) })
                })
                put("videoId", videoId)
                put("racyCheckOk", true)
                put("contentCheckOk", true)
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray()) }
            val code = conn.responseCode
            if (code == 200) {
                val root = JSONObject(conn.inputStream.bufferedReader().use { it.readVideoResponse() })
                val playability = root.optJSONObject("playabilityStatus")
                val status = playability?.optString("status") ?: ""
                val reason = playability?.optString("reason") ?: ""
                if (status != "OK") {
                    AppLog.w(TAG, "InnerTube $clientName $clientVersion playabilityStatus=$status ($reason) para $videoId")
                    if (isBotBlockOrRateLimit("$status $reason")) {
                        recordCooldown("youtube_player", RATE_LIMIT_COOLDOWN_MS, "$status: $reason")
                    }
                    return null
                }
                return root
            } else if (code == 429 || code == 403) {
                val cooldownMs = parseRetryAfterMs(conn.getHeaderField("Retry-After"))
                recordCooldown("youtube_player", cooldownMs, "HTTP $code")
            }
        } finally {
            conn.disconnect()
        }
        return null
    }

    private fun queryInnerTubeAdaptivePair(
        videoId: String,
        clientName: String,
        clientVersion: String,
        userAgent: String,
        deviceModel: String? = null
    ): AdaptiveMediaPair? {
        val root = fetchInnerTubePlayerJson(videoId, clientName, clientVersion, userAgent, deviceModel) ?: return null
        val adaptive = root.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats") ?: return null

        var bestVideoUrl: String? = null
        var bestVideoScore = -1
        var bestQualityLabel = ""
        var bestAudioUrl: String? = null
        var bestAudioBitrate = -1

        for (i in 0 until adaptive.length()) {
            val fmt = adaptive.getJSONObject(i)
            val mime = fmt.optString("mimeType", "")
            val streamUrl = fmt.optString("url", "")
            if (streamUrl.isBlank()) continue

            if (mime.contains("video/mp4", ignoreCase = true) && mime.contains("avc1", ignoreCase = true)) {
                val height = fmt.optInt("height", 0)
                val label = fmt.optString("qualityLabel", "${height}p")
                val score = when {
                    height in 600..720 -> 720
                    height in 400..599 -> 480
                    height in 300..399 -> 360
                    height in 100..299 -> 240
                    else -> if (height > 720) 500 else 100
                }
                if (score > bestVideoScore) {
                    bestVideoScore = score
                    bestVideoUrl = streamUrl
                    bestQualityLabel = label
                }
            } else if (mime.contains("audio/mp4", ignoreCase = true)) {
                val bitrate = fmt.optInt("bitrate", 0)
                if (bitrate >= bestAudioBitrate) {
                    bestAudioBitrate = bitrate
                    bestAudioUrl = streamUrl
                }
            }
        }

        return if (!bestVideoUrl.isNullOrBlank() && !bestAudioUrl.isNullOrBlank()) {
            AdaptiveMediaPair(bestVideoUrl, bestAudioUrl, userAgent, bestQualityLabel)
        } else {
            null
        }
    }

    private fun queryInnerTube(
        videoId: String,
        clientName: String,
        clientVersion: String,
        userAgent: String,
        deviceModel: String? = null,
        isVideo: Boolean = false
    ): String? {
        val root = fetchInnerTubePlayerJson(videoId, clientName, clientVersion, userAgent, deviceModel) ?: return null
        val streamingData = root.optJSONObject("streamingData") ?: return null

        if (isVideo) {
            val muxedFormats = streamingData.optJSONArray("formats")
            if (muxedFormats != null && muxedFormats.length() > 0) {
                var bestMuxedUrl: String? = null
                var bestScore = -1
                for (i in 0 until muxedFormats.length()) {
                    val fmt = muxedFormats.getJSONObject(i)
                    val streamUrl = fmt.optString("url", "")
                    val quality = fmt.optString("qualityLabel", "")
                    if (streamUrl.isNotBlank()) {
                        val score = when {
                            quality.contains("720") -> 720
                            quality.contains("480") -> 480
                            quality.contains("360") -> 360
                            quality.contains("1080") -> 1080
                            else -> 240
                        }
                        if (score > bestScore) {
                            bestScore = score
                            bestMuxedUrl = streamUrl
                        }
                    }
                }
                if (!bestMuxedUrl.isNullOrBlank()) return bestMuxedUrl
            }
            // Adaptive video fallback (e.g., muted VideoCoverSurface)
            val adaptive = streamingData.optJSONArray("adaptiveFormats")
            if (adaptive != null) {
                var bestUrl: String? = null
                var bestScore = -1
                for (i in 0 until adaptive.length()) {
                    val fmt = adaptive.getJSONObject(i)
                    val mime = fmt.optString("mimeType", "")
                    val streamUrl = fmt.optString("url", "")
                    if (streamUrl.isNotBlank() && mime.contains("video/mp4", true) && mime.contains("avc1", true)) {
                        val h = fmt.optInt("height", 0)
                        val score = if (h in 360..720) h else 200
                        if (score > bestScore) {
                            bestScore = score
                            bestUrl = streamUrl
                        }
                    }
                }
                if (!bestUrl.isNullOrBlank()) return bestUrl
            }
        } else {
            val adaptiveFormats = streamingData.optJSONArray("adaptiveFormats")
            if (adaptiveFormats != null) {
                var bestAacUrl: String? = null
                var bestAacBitrate = 0
                var bestAnyUrl: String? = null
                var highestBitrate = 0

                for (i in 0 until adaptiveFormats.length()) {
                    val fmt = adaptiveFormats.getJSONObject(i)
                    val mime = fmt.optString("mimeType", "")
                    val streamUrl = fmt.optString("url", "")
                    val bitrate = fmt.optInt("bitrate", 0)

                    if (mime.contains("audio", ignoreCase = true) && streamUrl.isNotBlank()) {
                        if (mime.contains("mp4", true) || mime.contains("m4a", true)) {
                            if (bitrate >= bestAacBitrate) {
                                bestAacBitrate = bitrate
                                bestAacUrl = streamUrl
                            }
                        }
                        if (bitrate >= highestBitrate) {
                            highestBitrate = bitrate
                            bestAnyUrl = streamUrl
                        }
                    }
                }
                val chosen = bestAacUrl ?: bestAnyUrl
                if (!chosen.isNullOrBlank()) return chosen
            }

            // Fallback to muxed format if adaptive audio is absent
            val muxedFormats = streamingData.optJSONArray("formats")
            if (muxedFormats != null) {
                for (i in 0 until muxedFormats.length()) {
                    val streamUrl = muxedFormats.getJSONObject(i).optString("url", "")
                    if (streamUrl.isNotBlank()) return streamUrl
                }
            }
        }
        return null
    }

    /**
     * Extracts an entire playlist or album of videos from YouTube by playlist ID.
     */
    suspend fun extractPlaylist(playlistId: String): List<OnlineTrack> = withContext(Dispatchers.IO) {
        val cleanId = playlistId.trim().removePrefix("VL")
        if (cleanId.isBlank()) return@withContext emptyList()
        val list = mutableListOf<OnlineTrack>()

        // 1. Primary: InnerTube Browse API
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("https://www.youtube.com/youtubei/v1/browse").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", WEB_USER_AGENT)
                setRequestProperty("X-YouTube-Client-Name", "1")
                setRequestProperty("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                doOutput = true
            }

            val payload = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "WEB")
                        put("clientVersion", WEB_CLIENT_VERSION)
                        put("hl", "es")
                        put("gl", "US")
                    })
                })
                put("browseId", "VL$cleanId")
            }

            conn.outputStream.use { it.write(payload.toString().toByteArray()) }

            if (conn.responseCode == 200) {
                val root = JSONObject(conn.inputStream.bufferedReader().use { it.readVideoResponse() })

                fun parseVideoItem(item: JSONObject) {
                    val video = item.optJSONObject("playlistVideoRenderer")
                        ?: item.optJSONObject("musicResponsiveListItemRenderer")
                        ?: if (item.has("videoId")) item else null
                        ?: return
                    val videoId = video.optString("videoId")
                    if (videoId.isBlank()) return

                    val title = video.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                        ?: video.optJSONObject("title")?.optString("simpleText")
                        ?: video.optString("title", "Canción")

                    val author = video.optJSONObject("shortBylineText")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                        ?: video.optJSONObject("ownerText")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                        ?: video.optJSONObject("subtitle")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                        ?: "Artista"

                    val lengthSec = video.optString("lengthSeconds").toIntOrNull()
                        ?: run {
                            val durText = video.optJSONObject("lengthText")?.optString("simpleText", "") ?: ""
                            val parts = durText.split(":")
                            when (parts.size) {
                                2 -> (parts[0].toIntOrNull() ?: 0) * 60 + (parts[1].toIntOrNull() ?: 0)
                                3 -> (parts[0].toIntOrNull() ?: 0) * 3600 + (parts[1].toIntOrNull() ?: 0) * 60 + (parts[2].toIntOrNull() ?: 0)
                                else -> 180
                            }
                        }

                    val thumbArray = video.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                    val rawCover = if (thumbArray != null && thumbArray.length() > 0) {
                        thumbArray.optJSONObject(thumbArray.length() - 1)?.optString("url") ?: ""
                    } else ""

                    list.add(
                        OnlineTrack(
                            id = "yt_$videoId",
                            realSourceName = "youtube",
                            rawTrackId = videoId,
                            title = title,
                            artist = author,
                            album = "Álbum Completo",
                            durationSec = lengthSec,
                            audioUrl = "https://www.youtube.com/watch?v=$videoId",
                            coverUrl = normalizeCoverUrl(rawCover, videoId),
                            format = "M4A HQ",
                            bitrateKbps = 256,
                            license = "YouTube",
                            source = "YouTube",
                            isDownloadable = true
                        )
                    )
                }

                fun findVideoRenderers(node: Any?) {
                    when (node) {
                        is JSONObject -> {
                            if (node.has("playlistVideoRenderer") || node.has("musicResponsiveListItemRenderer")) {
                                parseVideoItem(node)
                            } else {
                                val keys = node.keys()
                                while (keys.hasNext()) {
                                    findVideoRenderers(node.opt(keys.next()))
                                }
                            }
                        }
                        is JSONArray -> {
                            for (i in 0 until node.length()) findVideoRenderers(node.opt(i))
                        }
                    }
                }
                findVideoRenderers(root)
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo al extraer playlist $playlistId vía InnerTube: ${e.message}")
        } finally {
            conn?.disconnect()
        }

        if (list.isNotEmpty()) return@withContext list.distinctBy { it.id }

        // 2. Secondary: NewPipeExtractor v0.27.1 playlist extractor
        try {
            initNewPipe()
            val extractor = ServiceList.YouTube.getPlaylistExtractor("https://www.youtube.com/playlist?list=$cleanId")
            extractor.fetchPage()
            val plName = extractor.name ?: "Playlist"
            for (item in extractor.initialPage?.items.orEmpty()) {
                if (item is StreamInfoItem) {
                    val videoId = extractVideoIdFromUrl(item.url ?: "") ?: continue
                    val thumb = item.thumbnails?.maxByOrNull { it.height }?.url ?: ""
                    list.add(
                        OnlineTrack(
                            id = "yt_$videoId",
                            realSourceName = "youtube",
                            rawTrackId = videoId,
                            title = item.name ?: "Canción",
                            artist = item.uploaderName ?: "Artista",
                            album = plName,
                            durationSec = item.duration.toInt().coerceAtLeast(0),
                            audioUrl = "https://www.youtube.com/watch?v=$videoId",
                            coverUrl = normalizeCoverUrl(thumb, videoId),
                            format = "M4A HQ",
                            bitrateKbps = 256,
                            license = "YouTube",
                            source = "YouTube",
                            isDownloadable = true
                        )
                    )
                }
            }
            if (list.isNotEmpty()) return@withContext list.distinctBy { it.id }
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo NewPipe playlist $playlistId: ${e.message}")
        }

        // 3. Tertiary: Invidious mirrors
        for (mirror in invidiousMirrors) {
            var invConn: HttpURLConnection? = null
            try {
                invConn = (URL("$mirror/api/v1/playlists/$cleanId").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", WEB_USER_AGENT)
                }
                if (invConn.responseCode == 200) {
                    val root = JSONObject(invConn.inputStream.bufferedReader().use { it.readVideoResponse() })
                    val videos = root.optJSONArray("videos") ?: continue
                    for (i in 0 until videos.length()) {
                        val v = videos.getJSONObject(i)
                        val videoId = v.optString("videoId")
                        if (videoId.isNotBlank()) {
                            list.add(
                                OnlineTrack(
                                    id = "yt_$videoId",
                                    realSourceName = "youtube",
                                    rawTrackId = videoId,
                                    title = v.optString("title", "Canción"),
                                    artist = v.optString("author", "Artista"),
                                    album = root.optString("title", "Álbum Completo"),
                                    durationSec = v.optInt("lengthSeconds", 180),
                                    audioUrl = "https://www.youtube.com/watch?v=$videoId",
                                    coverUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                                    format = "M4A HQ",
                                    bitrateKbps = 256,
                                    license = "YouTube",
                                    source = "YouTube",
                                    isDownloadable = true
                                )
                            )
                        }
                    }
                    if (list.isNotEmpty()) return@withContext list.distinctBy { it.id }
                }
            } catch (e: Exception) {
                AppLog.d(TAG, "Fallo playlist Invidious $mirror: ${e.message}")
            } finally {
                invConn?.disconnect()
            }
        }

        list.distinctBy { it.id }
    }

    /**
     * Extracts metadata for a single YouTube video using InnerTube ANDROID 20.10.38 -> NewPipe -> oEmbed.
     */
    suspend fun extractSingleVideo(videoId: String): OnlineTrack? = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim()
        if (cleanId.isBlank()) return@withContext null

        // 1. InnerTube ANDROID 20.10.38
        try {
            val root = fetchInnerTubePlayerJson(cleanId, "ANDROID", ANDROID_CLIENT_VERSION, ANDROID_USER_AGENT)
            val videoDetails = root?.optJSONObject("videoDetails")
            if (videoDetails != null) {
                val thumbs = videoDetails.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                val rawCover = if (thumbs != null && thumbs.length() > 0) {
                    thumbs.optJSONObject(thumbs.length() - 1)?.optString("url") ?: ""
                } else ""
                return@withContext OnlineTrack(
                    id = "yt_$cleanId",
                    realSourceName = "youtube",
                    rawTrackId = cleanId,
                    title = videoDetails.optString("title", "Canción YouTube"),
                    artist = videoDetails.optString("author", "YouTube"),
                    album = "YouTube Track",
                    durationSec = videoDetails.optString("lengthSeconds", "0").toIntOrNull() ?: 0,
                    audioUrl = "https://www.youtube.com/watch?v=$cleanId",
                    coverUrl = normalizeCoverUrl(rawCover, cleanId),
                    format = "M4A HQ",
                    bitrateKbps = 256,
                    license = "YouTube",
                    source = "YouTube",
                    isDownloadable = true
                )
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo InnerTube metadata para $cleanId: ${e.message}")
        }

        // 2. NewPipeExtractor v0.27.1
        try {
            initNewPipe()
            val extractor = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$cleanId")
            extractor.fetchPage()
            val thumb = extractor.thumbnails?.maxByOrNull { it.height }?.url ?: ""
            return@withContext OnlineTrack(
                id = "yt_$cleanId",
                realSourceName = "youtube",
                rawTrackId = cleanId,
                title = extractor.name ?: "Canción YouTube",
                artist = extractor.uploaderName ?: "YouTube",
                album = "YouTube Track",
                durationSec = extractor.length.toInt().coerceAtLeast(0),
                audioUrl = "https://www.youtube.com/watch?v=$cleanId",
                coverUrl = normalizeCoverUrl(thumb, cleanId),
                format = "M4A HQ",
                bitrateKbps = 256,
                license = "YouTube",
                source = "YouTube",
                isDownloadable = true
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo NewPipe metadata para $cleanId: ${e.message}")
        }

        // 3. oEmbed fallback
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=$cleanId&format=json").openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                requestMethod = "GET"
                setRequestProperty("User-Agent", WEB_USER_AGENT)
            }
            if (conn.responseCode == 200) {
                val root = JSONObject(conn.inputStream.bufferedReader().use { it.readVideoResponse() })
                return@withContext OnlineTrack(
                    id = "yt_$cleanId",
                    realSourceName = "youtube",
                    rawTrackId = cleanId,
                    title = root.optString("title", "Canción YouTube"),
                    artist = root.optString("author_name", "YouTube"),
                    album = "YouTube Track",
                    durationSec = 0,
                    audioUrl = "https://www.youtube.com/watch?v=$cleanId",
                    coverUrl = root.optString("thumbnail_url", "https://i.ytimg.com/vi/$cleanId/hqdefault.jpg"),
                    format = "M4A HQ",
                    bitrateKbps = 256,
                    license = "YouTube",
                    source = "YouTube",
                    isDownloadable = true
                )
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo oEmbed para $cleanId: ${e.message}")
        } finally {
            conn?.disconnect()
        }

        OnlineTrack(
            id = "yt_$cleanId",
            realSourceName = "youtube",
            rawTrackId = cleanId,
            title = "YouTube Audio",
            artist = "YouTube",
            album = "YouTube Track",
            durationSec = 0,
            audioUrl = "https://www.youtube.com/watch?v=$cleanId",
            coverUrl = "https://i.ytimg.com/vi/$cleanId/hqdefault.jpg",
            format = "M4A HQ",
            bitrateKbps = 256,
            license = "YouTube",
            source = "YouTube",
            isDownloadable = true
        )
    }

    private fun normalizeCoverUrl(raw: String, videoId: String): String = when {
        raw.startsWith("//") -> "https:$raw"
        raw.startsWith("http") -> raw
        else -> "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
    }

    private fun extractVideoIdFromUrl(url: String): String? {
        return when {
            url.contains("v=") -> url.substringAfter("v=").substringBefore("&").substringBefore("#").takeIf { it.isNotBlank() }
            url.contains("youtu.be/") -> url.substringAfter("youtu.be/").substringBefore("?").substringBefore("#").takeIf { it.isNotBlank() }
            url.contains("/shorts/") -> url.substringAfter("/shorts/").substringBefore("?").substringBefore("#").takeIf { it.isNotBlank() }
            else -> null
        }
    }
}
