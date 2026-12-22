package com.auraplayer.data.repository

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.network.OkHttpDownloader
import com.auraplayer.util.AppLog
import com.auraplayer.util.MediaTitleCleaner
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

class YouTubeMusicRepository(
    private val innerTubeClient: YouTubeInnerTubeClient = YouTubeInnerTubeClient(),
    private val streamValidator: StreamUrlValidator = StreamUrlValidator()
) {

    companion object {
        private const val TAG = "YouTubeMusicRepository"
        const val CURRENT_NEWPIPE_VERSION = "v0.27.1"
        const val ANDROID_CLIENT_VERSION = YouTubeInnerTubeClient.ANDROID_CLIENT_VERSION
        const val ANDROID_USER_AGENT = YouTubeInnerTubeClient.ANDROID_USER_AGENT
        const val IOS_CLIENT_VERSION = YouTubeInnerTubeClient.IOS_CLIENT_VERSION
        const val IOS_USER_AGENT = YouTubeInnerTubeClient.IOS_USER_AGENT
        const val WEB_CLIENT_VERSION = YouTubeInnerTubeClient.WEB_CLIENT_VERSION
        const val WEB_USER_AGENT = YouTubeInnerTubeClient.WEB_USER_AGENT
        const val RATE_LIMIT_COOLDOWN_MS = YouTubeBlockPolicy.DEFAULT_COOLDOWN_MS

        fun isBotBlockOrRateLimit(message: String?, httpCode: Int = 0): Boolean =
            YouTubeBlockPolicy.isBotBlockOrRateLimit(message, httpCode)

        fun parseRetryAfterMs(
            headerValue: String?,
            nowMs: Long = System.currentTimeMillis()
        ): Long = YouTubeBlockPolicy.parseRetryAfterMs(headerValue, nowMs)

        fun formatUserFriendlyBlockMessage(reason: String?): String =
            YouTubeBlockPolicy.formatUserFriendlyBlockMessage(reason)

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

    private var pipedMirrors = listOf(
        "https://pipedapi.kavin.rocks"
    )

    // Caché de URLs ya verificadas por sonda Range: evita re-resolver/reprobar durante
    // unos minutos y revalida con una nueva sonda cuando el TTL expira.
    private val audioUrlCache = VerifiedUrlCache<String>(ttlMs = 5 * 60_000L, maxEntries = 64)
    private val adaptivePairCache = VerifiedUrlCache<AdaptiveMediaPair>(ttlMs = 5 * 60_000L, maxEntries = 32)
    private val videoStreamCache = VerifiedUrlCache<Pair<String, String>>(ttlMs = 5 * 60_000L, maxEntries = 32)

    /** Invalida las URLs verificadas de un video (p. ej. tras un 403/416 al descargar). */
    fun invalidateVerifiedStreamCaches(videoId: String) {
        val clean = videoId.trim()
        if (clean.isBlank()) return
        audioUrlCache.invalidate(clean)
        adaptivePairCache.invalidate(clean)
        videoStreamCache.invalidate(clean)
        videoStreamCache.invalidate("muxed:$clean")
    }

    internal fun setMirrorsForTest(
        invidious: List<String> = invidiousMirrors,
        cobalt: List<String> = cobaltMirrors,
        piped: List<String> = pipedMirrors
    ) {
        invidiousMirrors = invidious
        cobaltMirrors = cobalt
        pipedMirrors = piped
    }

    internal fun verifiedCacheSizes(): Triple<Int, Int, Int> =
        Triple(audioUrlCache.size(), adaptivePairCache.size(), videoStreamCache.size())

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
                val pList = json.optJSONArray("pipedInstances")
                if (pList != null && pList.length() > 0) {
                    val list = mutableListOf<String>()
                    for (i in 0 until pList.length()) list.add(pList.getString(i))
                    pipedMirrors = list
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
        if (!SourceChainConfig.isEnabled("YouTube")) {
            AppLog.d(TAG, "YouTube desactivado por SourceChainConfig; búsqueda omitida.")
            return@withContext emptyList()
        }
        val trimmed = query.trim()

        // 1. Primary: InnerTube WEB search (se omite solo mientras esté en cooldown;
        // NewPipe/Invidious pueden seguir respondiendo aunque InnerTube esté limitado)
        if (!isInCooldown("youtube_search")) {
            val innerTubeResults = searchViaInnerTube(trimmed)
            if (innerTubeResults.isNotEmpty()) {
                return@withContext innerTubeResults
            }
        } else {
            AppLog.d(TAG, "InnerTube search en cooldown; se intentan capas NewPipe/Invidious.")
        }

        if (!SourceChainConfig.isEnabled("YouTube")) return@withContext emptyList()

        // 2. Secondary: NewPipeExtractor v0.27.1 native YouTube Music & YouTube Search
        val newPipeResults = searchViaNewPipe(trimmed)
        if (newPipeResults.isNotEmpty()) {
            AppLog.d(TAG, "Búsqueda resuelta vía NewPipeExtractor ($CURRENT_NEWPIPE_VERSION): ${newPipeResults.size} resultados")
            return@withContext newPipeResults
        }

        if (!SourceChainConfig.isEnabled("YouTube")) return@withContext emptyList()

        // 3. Tertiary: Active Invidious mirrors
        refreshRemoteConfigIfNeeded()
        val invidiousResults = searchViaInvidious(trimmed)
        if (invidiousResults.isNotEmpty()) {
            AppLog.d(TAG, "Búsqueda resuelta vía Invidious: ${invidiousResults.size} resultados")
            return@withContext invidiousResults
        }

        if (!SourceChainConfig.isEnabled("YouTube")) return@withContext emptyList()

        // 4. Piped mirrors (/search?q=...&filter=videos)
        val pipedResults = searchViaPiped(trimmed)
        if (pipedResults.isNotEmpty()) {
            AppLog.d(TAG, "Búsqueda resuelta vía Piped: ${pipedResults.size} resultados")
            return@withContext pipedResults
        }

        try {
            onYouTubeApiChangedDetected?.invoke()
        } catch (_: Exception) {}

        emptyList()
    }

    private fun searchViaInnerTube(query: String): List<OnlineTrack> {
        if (!SourceChainConfig.isEnabled("YouTube") || isInCooldown("youtube_search")) return emptyList()
        val result = try {
            innerTubeClient.search(query)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo en InnerTube search para query=$query: ${e.message}")
            return emptyList()
        }
        if (result.skipped) {
            AppLog.d(TAG, "InnerTube search omitido (${result.skipReason})")
            return emptyList()
        }
        if (result.blocked) {
            AppLog.w(TAG, "InnerTube search bloqueado: ${result.error}")
            return emptyList()
        }
        val json = result.json ?: return emptyList()
        val tracks = YouTubeInnerTubeClient.parseSearchResults(json)
        return tracks.map { it.toOnlineTrack(albumFallback = "YouTube Music") }
    }

    internal fun InnerTubeTrack.toOnlineTrack(albumFallback: String = album.ifBlank { "YouTube" }): OnlineTrack =
        OnlineTrack(
            id = "yt_$videoId",
            realSourceName = realSourceName,
            rawTrackId = videoId,
            title = MediaTitleCleaner.cleanTitle(title, artist),
            artist = MediaTitleCleaner.cleanArtist(title, artist),
            album = album.ifBlank { albumFallback },
            durationSec = durationSec.coerceAtLeast(0),
            audioUrl = "https://www.youtube.com/watch?v=$videoId",
            coverUrl = YouTubeInnerTubeClient.normalizeThumbnailUrl(thumbnailUrl, videoId),
            format = "M4A",
            bitrateKbps = 0,
            license = "YouTube",
            source = source.ifBlank { "YouTube" },
            isDownloadable = true
        )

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
                                title = MediaTitleCleaner.cleanTitle(item.name, item.uploaderName),
                                artist = MediaTitleCleaner.cleanArtist(item.name, item.uploaderName),
                                album = if (filters.isNotEmpty()) "YouTube Music" else "YouTube",
                                durationSec = item.duration.toInt().coerceAtLeast(0),
                                audioUrl = "https://www.youtube.com/watch?v=$videoId",
                                coverUrl = normalizeCoverUrl(thumb, videoId),
                                format = "M4A",
                                bitrateKbps = 0,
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
        for (mirror in StreamSourceHealth.orderedMirrors("invidious", invidiousMirrors).take(3)) {
            val startedAt = System.currentTimeMillis()
            var mirrorOk = false
            var failureReason = "respuesta vacía"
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
                                title = MediaTitleCleaner.cleanTitle(obj.optString("title"), obj.optString("author")),
                                artist = MediaTitleCleaner.cleanArtist(obj.optString("title"), obj.optString("author")),
                                album = "YouTube Music",
                                durationSec = obj.optInt("lengthSeconds", 180),
                                audioUrl = "https://www.youtube.com/watch?v=$videoId",
                                coverUrl = normalizeCoverUrl(rawThumb, videoId),
                                format = "M4A",
                                bitrateKbps = 0,
                                license = "YouTube",
                                source = "YouTube",
                                isDownloadable = true
                            )
                        )
                    }
                    if (list.isNotEmpty()) {
                        mirrorOk = true
                        StreamSourceHealth.recordSuccess(
                            source = "invidious",
                            mirror = mirror,
                            latencyMs = System.currentTimeMillis() - startedAt
                        )
                        return list
                    }
                } else {
                    failureReason = "HTTP ${conn.responseCode}"
                }
            } catch (e: Exception) {
                failureReason = e.message ?: "error"
                AppLog.d(TAG, "Invidious search falló en $mirror: ${e.message}")
            } finally {
                conn?.disconnect()
                if (!mirrorOk) {
                    StreamSourceHealth.recordFailure("invidious", mirror, failureReason)
                }
            }
        }
        return emptyList()
    }

    private fun searchViaPiped(query: String): List<OnlineTrack> {
        for (mirror in StreamSourceHealth.orderedMirrors("piped", pipedMirrors).take(3)) {
            val startedAt = System.currentTimeMillis()
            var mirrorOk = false
            var failureReason = "respuesta vacía"
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(PipedResponseParser.searchUrl(mirror, query)).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 4500
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", WEB_USER_AGENT)
                }
                if (conn.responseCode == 200) {
                    val raw = conn.inputStream.bufferedReader().use { it.readVideoResponse() }
                    val items = PipedResponseParser.parseSearch(raw)
                    val tracks = PipedResponseParser.searchItemsToTracks(items).take(25)
                    if (tracks.isNotEmpty()) {
                        mirrorOk = true
                        StreamSourceHealth.recordSuccess(
                            source = "piped",
                            mirror = mirror,
                            latencyMs = System.currentTimeMillis() - startedAt
                        )
                        return tracks
                    }
                } else {
                    failureReason = "HTTP ${conn.responseCode}"
                }
            } catch (e: Exception) {
                failureReason = e.message ?: "error"
                AppLog.d(TAG, "Piped search falló en $mirror: ${e.message}")
            } finally {
                conn?.disconnect()
                if (!mirrorOk) {
                    StreamSourceHealth.recordFailure("piped", mirror, failureReason)
                }
            }
        }
        return emptyList()
    }

    /**
     * Resuelve URL directa de audio puro (`bestaudio/best`, priorizando M4A/AAC y Opus):
     *  1) InnerTube ANDROID 20.10.38 con rotación y validación real de URL.
     *  2) (rotación IOS/TV/WEB integrada en InnerTube).
     *  3) NewPipeExtractor v0.27.1 (`audioStream.content`).
     *  4) Invidious mirrors activos con `local=true` (URLs proxeadas reproducibles).
     *  5) Cobalt API fallback.
     */
    private fun userAgentForStream(url: String, fallback: String = WEB_USER_AGENT): String {
        val lower = url.lowercase()
        return when {
            lower.contains("c=android_vr") ->
                "Mozilla/5.0 (Linux; Android 12; Quest 3) AppleWebKit/537.36"
            lower.contains("c=visionos") ->
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3 Safari/605.1.15"
            lower.contains("c=android") -> ANDROID_USER_AGENT
            lower.contains("c=ios") -> IOS_USER_AGENT
            lower.contains("c=tvhtml5") -> YouTubeInnerTubeClient.TV_USER_AGENT
            fallback.isNotBlank() -> fallback
            lower.contains("googlevideo.com") -> ANDROID_USER_AGENT
            else -> WEB_USER_AGENT
        }
    }

    private fun validateCandidate(label: String, url: String, userAgent: String): StreamProbeResult {
        val result = streamValidator.validate(url, userAgent)
        val host = runCatching { URL(url).host }.getOrDefault("stream")
        if (result.ok) {
            AppLog.d(TAG, "$label verificada ($host HTTP ${result.statusCode})")
        } else {
            val code = if (result.statusCode > 0) "HTTP ${result.statusCode} " else ""
            AppLog.w(TAG, "$label descartada ($host): $code${result.reason}".trim())
        }
        return result
    }

    private fun firstValidUrl(
        label: String,
        candidates: List<String>,
        maxProbes: Int = 2,
        userAgent: (String) -> String = { userAgentForStream(it) }
    ): String? {
        var probed = 0
        val seen = mutableSetOf<String>()
        for (url in candidates) {
            if (url.isBlank() || !seen.add(url)) continue
            if (probed >= maxProbes) break
            probed++
            if (validateCandidate(label, url, userAgent(url)).ok) return url
        }
        return null
    }

    /** Elige un par video/audio adaptativo verificando ambas URLs antes de aceptarlo. */
    private fun selectValidAdaptivePair(
        data: InnerTubePlayerData,
        fallbackUa: String
    ): AdaptiveMediaPair? {
        val videoFormats = data.adaptiveVideoFormats().take(2)
        val audioFormats = data.adaptiveAudioMp4Formats().take(2)
        if (videoFormats.isEmpty() || audioFormats.isEmpty()) return null
        val pairUa = userAgentForStream(videoFormats.first().url, fallbackUa)
        var chosenAudio: InnerTubeStreamFormat? = null
        for (audio in audioFormats) {
            if (validateCandidate("Audio adaptativo", audio.url, pairUa).ok) {
                chosenAudio = audio
                break
            }
        }
        if (chosenAudio == null) return null
        for (video in videoFormats) {
            if (validateCandidate("Video adaptativo", video.url, pairUa).ok) {
                return AdaptiveMediaPair(
                    videoUrl = video.url,
                    audioUrl = chosenAudio.url,
                    userAgent = pairUa,
                    qualityLabel = video.qualityLabel.ifBlank { "${video.height}p" }
                )
            }
        }
        return null
    }

    private fun selectValidExternalAdaptivePair(
        labelPrefix: String,
        videoCandidates: List<Pair<String, String>>,
        audioCandidates: List<String>,
        fallbackUa: String
    ): AdaptiveMediaPair? {
        val videos = videoCandidates.take(2)
        val audios = audioCandidates.take(2)
        if (videos.isEmpty() || audios.isEmpty()) return null
        val chosenAudio = firstValidUrl(
            label = "Audio adaptativo $labelPrefix",
            candidates = audios,
            maxProbes = 2
        ) { url -> userAgentForStream(url, fallbackUa) } ?: return null
        val pairUa = userAgentForStream(chosenAudio, fallbackUa)
        val chosenVideo = firstValidUrl(
            label = "Video adaptativo $labelPrefix",
            candidates = videos.map { it.first },
            maxProbes = 2
        ) { pairUa } ?: return null
        val quality = videos.firstOrNull { it.first == chosenVideo }?.second.orEmpty()
        return AdaptiveMediaPair(
            videoUrl = chosenVideo,
            audioUrl = chosenAudio,
            userAgent = pairUa,
            qualityLabel = quality.ifBlank { "MP4" }
        )
    }

    suspend fun resolveAudioStream(videoId: String): String? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        if (!SourceChainConfig.isEnabled("YouTube")) {
            AppLog.d(TAG, "YouTube desactivado por SourceChainConfig; resolución omitida para $videoId")
            return@withContext null
        }
        refreshRemoteConfigIfNeeded()

        // 0. Caché de URLs ya verificadas por sonda Range. Si expiró el TTL se
        // revalida con una nueva sonda y solo se conserva si sigue respondiendo.
        val cachedAudio = audioUrlCache.getOrRevalidate(videoId) { cachedUrl ->
            validateCandidate("Audio en caché", cachedUrl, userAgentForStream(cachedUrl)).ok
        }
        if (!cachedAudio.isNullOrBlank()) {
            AppLog.d(TAG, "Audio resuelto desde caché verificada para $videoId")
            return@withContext cachedAudio
        }

        // 1. Primary: InnerTube con rotación acotada ANDROID -> IOS -> TV -> WEB.
        // Cada URL candidata se valida con una sonda Range antes de aceptarla.
        try {
            var chosenUrl: String? = null
            val result = innerTubeClient.player(videoId) { json, spec ->
                val data = YouTubeInnerTubeClient.parsePlayer(json)
                val fallbackUa = userAgentForClient(spec.clientName)
                val valid = firstValidUrl(
                    label = "Audio InnerTube ${spec.clientName}",
                    candidates = data.audioCandidates(),
                    maxProbes = 2
                ) { url -> userAgentForStream(url, fallbackUa) }
                if (valid != null) {
                    chosenUrl = valid
                    true
                } else false
            }
            val picked = chosenUrl
            if (!result.skipped && !result.blocked && !picked.isNullOrBlank()) {
                audioUrlCache.put(videoId, picked)
                AppLog.d(TAG, "Audio resuelto vía InnerTube ${result.clientName} (URL verificada)")
                return@withContext picked
            } else {
                AppLog.w(TAG, "InnerTube player no disponible para $videoId (${result.skipReason ?: result.error}); probando NewPipe/Invidious/Cobalt")
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo InnerTube player para $videoId: ${e.message}")
        }

        if (!SourceChainConfig.isEnabled("YouTube")) return@withContext null

        // 3. Tertiary: NewPipeExtractor v0.27.1 native audio-only stream
        val newPipeStartedAt = System.currentTimeMillis()
        try {
            initNewPipe()
            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
            val extractor = ServiceList.YouTube.getStreamExtractor(watchUrl)
            extractor.fetchPage()
            val audioStreams: List<AudioStream>? = extractor.audioStreams
            val ordered = audioStreams.orEmpty()
                .filter { !it.content.isNullOrBlank() }
                .sortedWith(
                    compareByDescending<AudioStream> {
                        it.format?.name?.contains("M4A", ignoreCase = true) == true
                    }.thenByDescending { it.averageBitrate }
                )
            val chosen = firstValidUrl(
                label = "Audio NewPipe",
                candidates = ordered.map { it.content.orEmpty() },
                maxProbes = 2
            ) { url -> userAgentForStream(url, ANDROID_USER_AGENT) }
            if (!chosen.isNullOrBlank()) {
                audioUrlCache.put(videoId, chosen)
                StreamSourceHealth.recordSuccess(
                    source = "newpipe",
                    mirror = "newpipe",
                    latencyMs = System.currentTimeMillis() - newPipeStartedAt
                )
                AppLog.d(TAG, "Audio resuelto vía NewPipeExtractor $CURRENT_NEWPIPE_VERSION (URL verificada)")
                return@withContext chosen
            }
            StreamSourceHealth.recordFailure("newpipe", "newpipe", "sin candidato de audio válido")
        } catch (e: Exception) {
            StreamSourceHealth.recordFailure("newpipe", "newpipe", e.message ?: "error")
            AppLog.w(TAG, "Fallo NewPipeExtractor audio para $videoId: ${e.message}")
        }

        // 4. Quaternary: Active Invidious mirrors (local=true reescribe a URLs reproducibles)
        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext null
        }
        val invidiousOrdered = StreamSourceHealth.orderedMirrors("invidious", invidiousMirrors).take(4)
        for (mirror in invidiousOrdered) {
            val startedAt = System.currentTimeMillis()
            var mirrorOk = false
            var failureReason = "sin URL de audio válida"
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$mirror/api/v1/videos/$videoId?local=true").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 4000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", WEB_USER_AGENT)
                }
                if (conn.responseCode == 200) {
                    val root = JSONObject(conn.inputStream.bufferedReader().use { it.readVideoResponse() })
                    val adaptive = root.optJSONArray("adaptiveFormats")
                    val formatStreams = root.optJSONArray("formatStreams")
                    val audioCandidates = mutableListOf<Triple<String, String, Int>>()
                    for (array in listOfNotNull(adaptive, formatStreams)) {
                        for (i in 0 until array.length()) {
                            val fmt = array.optJSONObject(i) ?: continue
                            val type = fmt.optString("type", "")
                            val u = fmt.optString("url", "")
                            if (u.isNotBlank() && type.contains("audio", ignoreCase = true)) {
                                audioCandidates.add(Triple(u, type, fmt.optString("bitrate").toIntOrNull() ?: fmt.optInt("bitrate", 0)))
                            }
                        }
                        if (audioCandidates.isNotEmpty()) break
                    }
                    val orderedUrls = audioCandidates
                        .sortedWith(
                            compareByDescending<Triple<String, String, Int>> { it.second.contains("mp4", ignoreCase = true) }
                                .thenByDescending { it.third }
                        )
                        .map { it.first }
                    val chosen = firstValidUrl(
                        label = "Audio Invidious $mirror",
                        candidates = orderedUrls,
                        maxProbes = 2
                    ) { url -> userAgentForStream(url, WEB_USER_AGENT) }
                    if (!chosen.isNullOrBlank()) {
                        mirrorOk = true
                        audioUrlCache.put(videoId, chosen)
                        StreamSourceHealth.recordSuccess(
                            source = "invidious",
                            mirror = mirror,
                            latencyMs = System.currentTimeMillis() - startedAt
                        )
                        AppLog.d(TAG, "Audio resuelto vía Invidious $mirror (URL verificada)")
                        return@withContext chosen
                    }
                } else {
                    failureReason = "HTTP ${conn.responseCode}"
                }
            } catch (e: Exception) {
                failureReason = e.message ?: "error"
                AppLog.d(TAG, "Fallo mirror Invidious $mirror para $videoId: ${e.message}")
            } finally {
                conn?.disconnect()
                if (!mirrorOk) {
                    StreamSourceHealth.recordFailure("invidious", mirror, failureReason)
                }
            }
        }

        // 4.5. Piped mirrors (/streams/{id}, audioStreams priorizando M4A/AAC)
        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext null
        }
        val pipedOrdered = StreamSourceHealth.orderedMirrors("piped", pipedMirrors).take(4)
        for (mirror in pipedOrdered) {
            val startedAt = System.currentTimeMillis()
            var mirrorOk = false
            var failureReason = "sin URL de audio válida"
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(PipedResponseParser.streamsUrl(mirror, videoId)).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 4500
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", WEB_USER_AGENT)
                }
                if (conn.responseCode == 200) {
                    val raw = conn.inputStream.bufferedReader().use { it.readVideoResponse() }
                    val streams = PipedResponseParser.parseStreams(raw)
                    val chosen = firstValidUrl(
                        label = "Audio Piped $mirror",
                        candidates = streams.audioUrls,
                        maxProbes = 2
                    ) { url -> userAgentForStream(url, WEB_USER_AGENT) }
                    if (!chosen.isNullOrBlank()) {
                        mirrorOk = true
                        audioUrlCache.put(videoId, chosen)
                        StreamSourceHealth.recordSuccess(
                            source = "piped",
                            mirror = mirror,
                            latencyMs = System.currentTimeMillis() - startedAt
                        )
                        AppLog.d(TAG, "Audio resuelto vía Piped $mirror (URL verificada)")
                        return@withContext chosen
                    }
                } else {
                    failureReason = "HTTP ${conn.responseCode}"
                }
            } catch (e: Exception) {
                failureReason = e.message ?: "error"
                AppLog.d(TAG, "Fallo mirror Piped $mirror para $videoId: ${e.message}")
            } finally {
                conn?.disconnect()
                if (!mirrorOk) {
                    StreamSourceHealth.recordFailure("piped", mirror, failureReason)
                }
            }
        }

        // 5. Fallback: Cobalt API
        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext null
        }
        try {
            val cobaltUrl = queryCobaltApi(videoId, isVideo = false)
            if (!cobaltUrl.isNullOrBlank()) {
                val ua = userAgentForStream(cobaltUrl, WEB_USER_AGENT)
                if (validateCandidate("Audio Cobalt", cobaltUrl, ua).ok) {
                    audioUrlCache.put(videoId, cobaltUrl)
                    return@withContext cobaltUrl
                }
            }
        } catch (e: Exception) {
            StreamSourceHealth.recordFailure("cobalt", "*", e.message ?: "error")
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
        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext null
        }
        refreshRemoteConfigIfNeeded()

        // 0. Caché verificada de pares adaptativos (con revalidación al expirar el TTL).
        val cachedPair = adaptivePairCache.getOrRevalidate(videoId) { cached ->
            validateCandidate("Video adaptativo en caché", cached.videoUrl, cached.userAgent).ok &&
                validateCandidate("Audio adaptativo en caché", cached.audioUrl, cached.userAgent).ok
        }
        if (cachedPair != null) {
            AppLog.d(TAG, "Par adaptativo resuelto desde caché verificada para $videoId")
            return@withContext cachedPair
        }

        // 1. InnerTube con rotación acotada (ANDROID -> IOS -> TV -> WEB) y validación de URLs
        try {
            var chosenPair: AdaptiveMediaPair? = null
            val result = innerTubeClient.player(videoId) { json, spec ->
                val data = YouTubeInnerTubeClient.parsePlayer(json)
                val pair = selectValidAdaptivePair(data, userAgentForClient(spec.clientName))
                if (pair != null) {
                    chosenPair = pair
                    true
                } else false
            }
            val picked = chosenPair
            if (!result.skipped && !result.blocked && picked != null) {
                adaptivePairCache.put(videoId, picked)
                AppLog.d(TAG, "Par adaptativo MP4+M4A resuelto y verificado vía InnerTube ${result.clientName} (${picked.qualityLabel})")
                return@withContext picked
            } else {
                AppLog.w(TAG, "InnerTube adaptativo no disponible para $videoId (${result.skipReason ?: result.error}); probando NewPipe/Invidious")
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo par adaptativo InnerTube para $videoId: ${e.message}")
        }

        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext null
        }

        // Fallback: NewPipeExtractor v0.27.1 adaptive videoOnly + audio streams
        val newPipePairStartedAt = System.currentTimeMillis()
        try {
            initNewPipe()
            val extractor = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$videoId")
            extractor.fetchPage()
            val videoOnly = extractor.videoOnlyStreams.orEmpty()
                .filter {
                    !it.content.isNullOrBlank() &&
                        it.format?.name?.contains("MP4", ignoreCase = true) == true
                }
                .sortedByDescending { stream ->
                    val res = stream.getResolution().orEmpty()
                    when {
                        res.contains("720") -> 720
                        res.contains("480") -> 480
                        res.contains("360") -> 360
                        res.contains("1080") -> 500
                        else -> 0
                    }
                }
            val audioList = extractor.audioStreams.orEmpty()
                .filter {
                    !it.content.isNullOrBlank() &&
                        it.format?.name?.contains("M4A", ignoreCase = true) == true
                }
                .sortedByDescending { it.averageBitrate }
            val pair = selectValidExternalAdaptivePair(
                labelPrefix = "NewPipe",
                videoCandidates = videoOnly.map { (it.content.orEmpty()) to (it.getResolution() ?: "") },
                audioCandidates = audioList.map { it.content.orEmpty() },
                fallbackUa = ANDROID_USER_AGENT
            )
            if (pair != null) {
                adaptivePairCache.put(videoId, pair)
                StreamSourceHealth.recordSuccess(
                    source = "newpipe",
                    mirror = "newpipe",
                    latencyMs = System.currentTimeMillis() - newPipePairStartedAt
                )
                AppLog.d(TAG, "Par adaptativo MP4+M4A resuelto y verificado vía NewPipeExtractor $CURRENT_NEWPIPE_VERSION (${pair.qualityLabel})")
                return@withContext pair
            }
            StreamSourceHealth.recordFailure("newpipe", "newpipe", "sin par adaptativo válido")
        } catch (e: Exception) {
            StreamSourceHealth.recordFailure("newpipe", "newpipe", e.message ?: "error")
            AppLog.w(TAG, "Fallo par adaptativo NewPipe para $videoId: ${e.message}")
        }

        // Fallback: Invidious adaptiveFormats con local=true (URLs proxeadas reproducibles)
        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext null
        }
        val invidiousOrdered = StreamSourceHealth.orderedMirrors("invidious", invidiousMirrors).take(3)
        for (mirror in invidiousOrdered) {
            val startedAt = System.currentTimeMillis()
            var mirrorOk = false
            var failureReason = "sin par adaptativo válido"
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$mirror/api/v1/videos/$videoId?local=true").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 4000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", WEB_USER_AGENT)
                }
                if (conn.responseCode == 200) {
                    val root = JSONObject(conn.inputStream.bufferedReader().use { it.readVideoResponse() })
                    val adaptive = root.optJSONArray("adaptiveFormats") ?: continue
                    val videoCandidates = mutableListOf<Pair<String, String>>()
                    val audioCandidates = mutableListOf<Pair<String, Int>>()
                    for (i in 0 until adaptive.length()) {
                        val fmt = adaptive.optJSONObject(i) ?: continue
                        val mime = fmt.optString("type", "")
                        val u = fmt.optString("url", "")
                        if (u.isBlank()) continue
                        if (mime.contains("video/mp4", true) && mime.contains("avc1", true)) {
                            val label = fmt.optString("qualityLabel", "")
                            videoCandidates.add(u to label)
                        } else if (mime.contains("audio/mp4", true)) {
                            val br = fmt.optString("bitrate").toIntOrNull() ?: fmt.optInt("bitrate", 0)
                            audioCandidates.add(u to br)
                        }
                    }
                    val orderedVideos = videoCandidates.sortedByDescending { candidate ->
                        val label = candidate.second
                        when {
                            label.contains("720") -> 720
                            label.contains("480") -> 480
                            label.contains("360") -> 360
                            else -> 240
                        }
                    }
                    val orderedAudios = audioCandidates.sortedByDescending { it.second }.map { it.first }
                    val pair = selectValidExternalAdaptivePair(
                        labelPrefix = "Invidious $mirror",
                        videoCandidates = orderedVideos,
                        audioCandidates = orderedAudios,
                        fallbackUa = WEB_USER_AGENT
                    )
                    if (pair != null) {
                        mirrorOk = true
                        adaptivePairCache.put(videoId, pair)
                        StreamSourceHealth.recordSuccess(
                            source = "invidious",
                            mirror = mirror,
                            latencyMs = System.currentTimeMillis() - startedAt
                        )
                        AppLog.d(TAG, "Par adaptativo MP4+M4A resuelto y verificado vía Invidious $mirror (${pair.qualityLabel})")
                        return@withContext pair
                    }
                } else {
                    failureReason = "HTTP ${conn.responseCode}"
                }
            } catch (e: Exception) {
                failureReason = e.message ?: "error"
                AppLog.d(TAG, "Fallo par adaptativo Invidious $mirror: ${e.message}")
            } finally {
                conn?.disconnect()
                if (!mirrorOk) {
                    StreamSourceHealth.recordFailure("invidious", mirror, failureReason)
                }
            }
        }

        // Fallback: Piped mirrors (/streams/{id}) con videoOnly MP4 + audio M4A
        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext null
        }
        val pipedOrdered = StreamSourceHealth.orderedMirrors("piped", pipedMirrors).take(4)
        for (mirror in pipedOrdered) {
            val startedAt = System.currentTimeMillis()
            var mirrorOk = false
            var failureReason = "sin par adaptativo válido"
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(PipedResponseParser.streamsUrl(mirror, videoId)).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 4500
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", WEB_USER_AGENT)
                }
                if (conn.responseCode == 200) {
                    val raw = conn.inputStream.bufferedReader().use { it.readVideoResponse() }
                    val streams = PipedResponseParser.parseStreams(raw)
                    val pair = selectValidExternalAdaptivePair(
                        labelPrefix = "Piped $mirror",
                        videoCandidates = streams.adaptiveVideoUrls.map { it to "MP4" },
                        audioCandidates = streams.audioUrls,
                        fallbackUa = WEB_USER_AGENT
                    )
                    if (pair != null) {
                        mirrorOk = true
                        adaptivePairCache.put(videoId, pair)
                        StreamSourceHealth.recordSuccess(
                            source = "piped",
                            mirror = mirror,
                            latencyMs = System.currentTimeMillis() - startedAt
                        )
                        AppLog.d(TAG, "Par adaptativo MP4+M4A resuelto y verificado vía Piped $mirror (${pair.qualityLabel})")
                        return@withContext pair
                    }
                } else {
                    failureReason = "HTTP ${conn.responseCode}"
                }
            } catch (e: Exception) {
                failureReason = e.message ?: "error"
                AppLog.d(TAG, "Fallo par adaptativo Piped $mirror: ${e.message}")
            } finally {
                conn?.disconnect()
                if (!mirrorOk) {
                    StreamSourceHealth.recordFailure("piped", mirror, failureReason)
                }
            }
        }
        null
    }

    /**
     * Resolves video MP4 stream (muxed if available, otherwise adaptive video/mp4 for muted video covers).
     */
    suspend fun resolveVideoStream(videoId: String): String? =
        resolveVideoStreamWithAgent(videoId)?.first

    suspend fun resolveVideoStreamWithAgent(videoId: String, muxedOnly: Boolean = false): Pair<String, String>? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext null
        }
        refreshRemoteConfigIfNeeded()

        // 0. Caché verificada de video (claves separadas para muxedOnly).
        val cacheKey = if (muxedOnly) "muxed:$videoId" else videoId
        val cachedVideo = videoStreamCache.getOrRevalidate(cacheKey) { cached ->
            validateCandidate("Video en caché", cached.first, cached.second).ok
        }
        if (cachedVideo != null) {
            AppLog.d(TAG, "Video MP4 resuelto desde caché verificada para $videoId")
            return@withContext cachedVideo
        }

        // 1. InnerTube con rotación acotada (ANDROID -> IOS -> TV -> WEB) y validación de URL
        try {
            var chosen: Pair<String, String>? = null
            val result = innerTubeClient.player(videoId) { json, spec ->
                val data = YouTubeInnerTubeClient.parsePlayer(json)
                val fallbackUa = userAgentForClient(spec.clientName)
                val candidates = if (muxedOnly) {
                    data.muxedVideoFormats().map { it.url }
                } else {
                    data.videoCandidates()
                }
                val valid = firstValidUrl(
                    label = "Video InnerTube ${spec.clientName}",
                    candidates = candidates,
                    maxProbes = 2
                ) { url -> userAgentForStream(url, fallbackUa) }
                if (valid != null) {
                    chosen = Pair(valid, userAgentForStream(valid, fallbackUa))
                    true
                } else false
            }
            val picked = chosen
            if (!result.skipped && !result.blocked && picked != null) {
                videoStreamCache.put(cacheKey, picked)
                AppLog.d(TAG, "Video MP4 resuelto y verificado vía InnerTube ${result.clientName}")
                return@withContext picked
            } else {
                AppLog.w(TAG, "InnerTube video no disponible para $videoId (${result.skipReason ?: result.error}); probando NewPipe/Invidious/Cobalt")
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo InnerTube video para $videoId: ${e.message}")
        }

        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext null
        }

        // 3. NewPipeExtractor v0.27.1 muxed MP4
        val newPipeVideoStartedAt = System.currentTimeMillis()
        try {
            initNewPipe()
            val extractor = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$videoId")
            extractor.fetchPage()
            val videoStreams: List<VideoStream>? = extractor.videoStreams
            val ordered = videoStreams.orEmpty()
                .filter {
                    !it.content.isNullOrBlank() &&
                        it.format?.name?.contains("MP4", ignoreCase = true) == true
                }
                .sortedByDescending { stream ->
                    val res = stream.getResolution().orEmpty()
                    when {
                        res.contains("720") -> 720
                        res.contains("480") -> 480
                        res.contains("360") -> 360
                        else -> 0
                    }
                }
            val chosen = firstValidUrl(
                label = "Video NewPipe",
                candidates = ordered.map { it.content.orEmpty() },
                maxProbes = 2
            ) { url -> userAgentForStream(url, ANDROID_USER_AGENT) }
            if (!chosen.isNullOrBlank()) {
                val picked = Pair(chosen, userAgentForStream(chosen, ANDROID_USER_AGENT))
                videoStreamCache.put(cacheKey, picked)
                StreamSourceHealth.recordSuccess(
                    source = "newpipe",
                    mirror = "newpipe",
                    latencyMs = System.currentTimeMillis() - newPipeVideoStartedAt
                )
                AppLog.d(TAG, "Video MP4 resuelto y verificado vía NewPipeExtractor $CURRENT_NEWPIPE_VERSION")
                return@withContext picked
            }
            StreamSourceHealth.recordFailure("newpipe", "newpipe", "sin video MP4 válido")
        } catch (e: Exception) {
            StreamSourceHealth.recordFailure("newpipe", "newpipe", e.message ?: "error")
            AppLog.w(TAG, "Fallo NewPipe video para $videoId: ${e.message}")
        }

        // 4. Invidious mirrors con local=true (URLs proxeadas reproducibles)
        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext null
        }
        val invidiousVideoOrdered = StreamSourceHealth.orderedMirrors("invidious", invidiousMirrors).take(3)
        for (mirror in invidiousVideoOrdered) {
            val startedAt = System.currentTimeMillis()
            var mirrorOk = false
            var failureReason = "sin video MP4 válido"
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$mirror/api/v1/videos/$videoId?local=true").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 4000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", WEB_USER_AGENT)
                }
                if (conn.responseCode == 200) {
                    val root = JSONObject(conn.inputStream.bufferedReader().use { it.readVideoResponse() })
                    val muxed = root.optJSONArray("formatStreams")
                    val adaptive = root.optJSONArray("adaptiveFormats")
                    val candidates = mutableListOf<Pair<String, Int>>()
                    if (muxed != null) {
                        for (i in 0 until muxed.length()) {
                            val fmt = muxed.optJSONObject(i) ?: continue
                            val u = fmt.optString("url", "")
                            val mime = fmt.optString("type", "")
                            val container = fmt.optString("container", "")
                            if (u.isNotBlank() && (container.contains("mp4", true) || mime.contains("video/mp4", true))) {
                                val label = fmt.optString("qualityLabel", "")
                                val score = when {
                                    label.contains("720") -> 720
                                    label.contains("480") -> 480
                                    label.contains("360") -> 360
                                    else -> 240
                                }
                                candidates.add(u to score)
                            }
                        }
                    }
                    if (candidates.isEmpty() && !muxedOnly && adaptive != null) {
                        for (i in 0 until adaptive.length()) {
                            val fmt = adaptive.optJSONObject(i) ?: continue
                            val u = fmt.optString("url", "")
                            val mime = fmt.optString("type", "")
                            if (u.isNotBlank() && mime.contains("video/mp4", true)) {
                                val label = fmt.optString("qualityLabel", "")
                                val score = when {
                                    label.contains("720") -> 720
                                    label.contains("480") -> 480
                                    label.contains("360") -> 360
                                    else -> 240
                                }
                                candidates.add(u to score)
                            }
                        }
                    }
                    val ordered = candidates.sortedByDescending { it.second }.map { it.first }.distinct()
                    val chosen = firstValidUrl(
                        label = "Video Invidious $mirror",
                        candidates = ordered,
                        maxProbes = 2
                    ) { url -> userAgentForStream(url, WEB_USER_AGENT) }
                    if (!chosen.isNullOrBlank()) {
                        mirrorOk = true
                        val picked = Pair(chosen, userAgentForStream(chosen, WEB_USER_AGENT))
                        videoStreamCache.put(cacheKey, picked)
                        StreamSourceHealth.recordSuccess(
                            source = "invidious",
                            mirror = mirror,
                            latencyMs = System.currentTimeMillis() - startedAt
                        )
                        AppLog.d(TAG, "Video MP4 resuelto y verificado vía Invidious $mirror")
                        return@withContext picked
                    }
                } else {
                    failureReason = "HTTP ${conn.responseCode}"
                }
            } catch (e: Exception) {
                failureReason = e.message ?: "error"
                AppLog.d(TAG, "Fallo Invidious video $mirror: ${e.message}")
            } finally {
                conn?.disconnect()
                if (!mirrorOk) {
                    StreamSourceHealth.recordFailure("invidious", mirror, failureReason)
                }
            }
        }

        // 4.5. Piped mirrors (/streams/{id})
        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext null
        }
        val pipedVideoOrdered = StreamSourceHealth.orderedMirrors("piped", pipedMirrors).take(4)
        for (mirror in pipedVideoOrdered) {
            val startedAt = System.currentTimeMillis()
            var mirrorOk = false
            var failureReason = "sin video MP4 válido"
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(PipedResponseParser.streamsUrl(mirror, videoId)).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 4500
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", WEB_USER_AGENT)
                }
                if (conn.responseCode == 200) {
                    val raw = conn.inputStream.bufferedReader().use { it.readVideoResponse() }
                    val streams = PipedResponseParser.parseStreams(raw)
                    val candidates = if (muxedOnly) {
                        streams.muxedVideoUrls
                    } else {
                        (streams.muxedVideoUrls + streams.adaptiveVideoUrls).distinct()
                    }
                    val chosen = firstValidUrl(
                        label = "Video Piped $mirror",
                        candidates = candidates,
                        maxProbes = 2
                    ) { url -> userAgentForStream(url, WEB_USER_AGENT) }
                    if (!chosen.isNullOrBlank()) {
                        mirrorOk = true
                        val picked = Pair(chosen, userAgentForStream(chosen, WEB_USER_AGENT))
                        videoStreamCache.put(cacheKey, picked)
                        StreamSourceHealth.recordSuccess(
                            source = "piped",
                            mirror = mirror,
                            latencyMs = System.currentTimeMillis() - startedAt
                        )
                        AppLog.d(TAG, "Video MP4 resuelto y verificado vía Piped $mirror")
                        return@withContext picked
                    }
                } else {
                    failureReason = "HTTP ${conn.responseCode}"
                }
            } catch (e: Exception) {
                failureReason = e.message ?: "error"
                AppLog.d(TAG, "Fallo Piped video $mirror: ${e.message}")
            } finally {
                conn?.disconnect()
                if (!mirrorOk) {
                    StreamSourceHealth.recordFailure("piped", mirror, failureReason)
                }
            }
        }

        // 5. Cobalt fallback
        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext null
        }
        try {
            val cobaltUrl = queryCobaltApi(videoId, isVideo = true)
            if (!cobaltUrl.isNullOrBlank()) {
                val ua = userAgentForStream(cobaltUrl, WEB_USER_AGENT)
                if (validateCandidate("Video Cobalt", cobaltUrl, ua).ok) {
                    val picked = Pair(cobaltUrl, ua)
                    videoStreamCache.put(cacheKey, picked)
                    return@withContext picked
                }
            }
        } catch (_: Exception) {}

        null
    }

    /**
     * Resolves stream URL via Cobalt API gateway.
     */
    fun queryCobaltApi(videoId: String, isVideo: Boolean): String? {
        if (!SourceChainConfig.isEnabled("YouTube")) return null
        val baseTargets = cobaltMirrors.ifEmpty { listOf("https://api.cobalt.tools") }
        val targets = StreamSourceHealth.orderedMirrors("cobalt", baseTargets)
        val videoUrl = "https://www.youtube.com/watch?v=$videoId"

        for (host in targets) {
            val startedAt = System.currentTimeMillis()
            var hostOk = false
            var failureReason = "respuesta sin URL de Cobalt"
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

                val code = conn.responseCode
                if (code in 200..299) {
                    val raw = conn.inputStream.bufferedReader().use { it.readVideoResponse() }
                    val resultUrl = CobaltResponseParser.extractUrl(raw)
                    if (!resultUrl.isNullOrBlank()) {
                        hostOk = true
                        StreamSourceHealth.recordSuccess(
                            source = "cobalt",
                            mirror = host,
                            latencyMs = System.currentTimeMillis() - startedAt
                        )
                        return resultUrl
                    }
                } else {
                    failureReason = "HTTP $code"
                }
            } catch (e: Exception) {
                failureReason = e.message ?: "error"
                AppLog.d(TAG, "Cobalt mirror $host no disponible: ${e.message}")
            } finally {
                conn?.disconnect()
                if (!hostOk) {
                    StreamSourceHealth.recordFailure("cobalt", host, failureReason)
                }
            }
        }
        return null
    }

    private fun userAgentForClient(clientName: String): String = when (clientName) {
        "ANDROID" -> ANDROID_USER_AGENT
        "IOS" -> IOS_USER_AGENT
        "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> YouTubeInnerTubeClient.TV_USER_AGENT
        else -> WEB_USER_AGENT
    }

    private fun fetchInnerTubePlayerJson(
        videoId: String,
        clientName: String,
        clientVersion: String,
        userAgent: String,
        deviceModel: String? = null
    ): JSONObject? {
        if (!SourceChainConfig.isEnabled("YouTube") || isInCooldown("youtube_player")) return null
        val spec = when (clientName) {
            "ANDROID" -> InnerTubeClientSpec(
                clientName = "ANDROID",
                clientVersion = clientVersion,
                clientNumber = "3",
                userAgent = userAgent,
                androidSdkVersion = 30,
                osName = "Android",
                osVersion = "11",
                platform = "MOBILE"
            )
            "IOS" -> InnerTubeClientSpec(
                clientName = "IOS",
                clientVersion = clientVersion,
                clientNumber = "5",
                userAgent = userAgent,
                deviceMake = "Apple",
                deviceModel = deviceModel ?: "iPhone16,2",
                osName = "iOS",
                osVersion = "18.3.2.22D82",
                platform = "MOBILE"
            )
            "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> YouTubeInnerTubeClient.TV.copy(
                clientVersion = clientVersion,
                userAgent = userAgent
            )
            "WEB" -> YouTubeInnerTubeClient.WEB.copy(
                clientVersion = clientVersion,
                userAgent = userAgent
            )
            else -> InnerTubeClientSpec(clientName, clientVersion, "1", userAgent)
        }
        val result = try {
            innerTubeClient.player(videoId, clients = listOf(spec))
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo InnerTube player $clientName para $videoId: ${e.message}")
            return null
        }
        if (result.skipped || result.blocked) return null
        val root = result.json ?: return null
        val playability = root.optJSONObject("playabilityStatus")
        val status = playability?.optString("status") ?: ""
        if (status.isNotBlank() && status != "OK") {
            val reason = playability?.optString("reason") ?: ""
            AppLog.w(TAG, "InnerTube $clientName $clientVersion playabilityStatus=$status ($reason) para $videoId")
            return null
        }
        return root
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
        if (!SourceChainConfig.isEnabled("YouTube")) return@withContext emptyList()
        val list = mutableListOf<OnlineTrack>()

        // 1. Primary: InnerTube Browse API (gating + visitorData + rotación acotada)
        val browseResult = try {
            innerTubeClient.browse("VL$cleanId")
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo al extraer playlist $playlistId vía InnerTube: ${e.message}")
            InnerTubeCallResult(error = e.message)
        }
        if (!browseResult.skipped && !browseResult.blocked && browseResult.json != null) {
            val browseTracks = YouTubeInnerTubeClient.parseBrowseResults(browseResult.json)
            list.addAll(browseTracks.map { it.toOnlineTrack(albumFallback = "Álbum Completo") })
            if (list.isNotEmpty()) return@withContext list.distinctBy { it.id }
        } else {
            AppLog.d(TAG, "InnerTube browse omitido/bloqueado para playlist $playlistId (${browseResult.skipReason ?: browseResult.error}); probando NewPipe/Invidious")
        }

        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext emptyList()
        }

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
                            title = MediaTitleCleaner.cleanTitle(item.name, item.uploaderName),
                            artist = MediaTitleCleaner.cleanArtist(item.name, item.uploaderName),
                            album = plName,
                            durationSec = item.duration.toInt().coerceAtLeast(0),
                            audioUrl = "https://www.youtube.com/watch?v=$videoId",
                            coverUrl = normalizeCoverUrl(thumb, videoId),
                            format = "M4A",
                            bitrateKbps = 0,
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
        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext list.distinctBy { it.id }
        }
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
                                    title = MediaTitleCleaner.cleanTitle(v.optString("title"), v.optString("author")),
                                    artist = MediaTitleCleaner.cleanArtist(v.optString("title"), v.optString("author")),
                                    album = root.optString("title", "Álbum Completo"),
                                    durationSec = v.optInt("lengthSeconds", 180),
                                    audioUrl = "https://www.youtube.com/watch?v=$videoId",
                                    coverUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                                    format = "M4A",
                                    bitrateKbps = 0,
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
        if (!SourceChainConfig.isEnabled("YouTube")) return@withContext null

        // 1. InnerTube con rotación acotada ANDROID -> IOS -> TV -> WEB
        try {
            val result = innerTubeClient.player(cleanId)
            if (!result.skipped && !result.blocked) {
                val data = YouTubeInnerTubeClient.parsePlayer(result.json)
                if (data.title.isNotBlank() || data.videoId.isNotBlank()) {
                    return@withContext OnlineTrack(
                        id = "yt_$cleanId",
                        realSourceName = "youtube",
                        rawTrackId = cleanId,
                        title = MediaTitleCleaner.cleanTitle(data.title, data.author),
                        artist = MediaTitleCleaner.cleanArtist(data.title, data.author),
                        album = "YouTube Track",
                        durationSec = data.lengthSeconds.coerceAtLeast(0),
                        audioUrl = "https://www.youtube.com/watch?v=$cleanId",
                        coverUrl = normalizeCoverUrl(data.thumbnailUrl, cleanId),
                        format = "M4A",
                        bitrateKbps = 0,
                        license = "YouTube",
                        source = "YouTube",
                        isDownloadable = true
                    )
                }
            } else {
                AppLog.w(TAG, "InnerTube metadata no disponible para $cleanId (${result.skipReason ?: result.error}); probando NewPipe/oEmbed")
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo InnerTube metadata para $cleanId: ${e.message}")
        }

        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext null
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
                title = MediaTitleCleaner.cleanTitle(extractor.name, extractor.uploaderName),
                artist = MediaTitleCleaner.cleanArtist(extractor.name, extractor.uploaderName),
                album = "YouTube Track",
                durationSec = extractor.length.toInt().coerceAtLeast(0),
                audioUrl = "https://www.youtube.com/watch?v=$cleanId",
                coverUrl = normalizeCoverUrl(thumb, cleanId),
                format = "M4A",
                bitrateKbps = 0,
                license = "YouTube",
                source = "YouTube",
                isDownloadable = true
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo NewPipe metadata para $cleanId: ${e.message}")
        }

        // 3. oEmbed fallback
        if (!SourceChainConfig.isEnabled("YouTube")) {
            return@withContext null
        }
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
                    title = MediaTitleCleaner.cleanTitle(root.optString("title"), root.optString("author_name")),
                    artist = MediaTitleCleaner.cleanArtist(root.optString("title"), root.optString("author_name")),
                    album = "YouTube Track",
                    durationSec = 0,
                    audioUrl = "https://www.youtube.com/watch?v=$cleanId",
                    coverUrl = root.optString("thumbnail_url", "https://i.ytimg.com/vi/$cleanId/hqdefault.jpg"),
                    format = "M4A",
                    bitrateKbps = 0,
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
            format = "M4A",
            bitrateKbps = 0,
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
