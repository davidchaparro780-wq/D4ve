package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.auraplayer.util.AppLog
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.Locale

/**
 * Pista mínima extraída de una respuesta InnerTube (`/search`, `/next`, `/browse`).
 * Modelo puro sin dependencias de Android para poder probarlo en JVM.
 */
data class InnerTubeTrack(
    val videoId: String,
    val title: String = "Canción",
    val artist: String = "Artista",
    val album: String = "",
    val durationSec: Int = 0,
    val thumbnailUrl: String = "",
    /** Etiqueta legible de fuente ("YouTube" o "YouTube Music"). */
    val source: String = "YouTube",
    /** Identificador canónico ("youtube" o "youtubemusic"). */
    val realSourceName: String = "youtube"
)

/** Formato de streaming de InnerTube (`formats` / `adaptiveFormats`). */
data class InnerTubeStreamFormat(
    val url: String = "",
    val mimeType: String = "",
    val bitrate: Int = 0,
    val qualityLabel: String = "",
    val height: Int = 0,
    val contentLength: Long = 0L,
    val isAudio: Boolean = mimeType.contains("audio", ignoreCase = true),
    val isVideo: Boolean = mimeType.contains("video", ignoreCase = true)
)

/** Datos defensivos extraídos de `/youtubei/v1/player`. */
data class InnerTubePlayerData(
    val videoId: String = "",
    val title: String = "",
    val author: String = "",
    val lengthSeconds: Int = 0,
    val thumbnailUrl: String = "",
    val playabilityStatus: String = "",
    val playabilityReason: String = "",
    val formats: List<InnerTubeStreamFormat> = emptyList(),
    val adaptiveFormats: List<InnerTubeStreamFormat> = emptyList()
) {
    /** Mejor URL de audio: prioriza AAC/M4A de mayor bitrate y cae a cualquier audio. */
    fun bestAudioUrl(): String? {
        val audio = adaptiveFormats.filter { it.url.isNotBlank() && (it.isAudio || it.mimeType.contains("audio", true)) }
        if (audio.isNotEmpty()) {
            val aac = audio.filter {
                it.mimeType.contains("mp4", true) || it.mimeType.contains("m4a", true)
            }.maxByOrNull { it.bitrate }
            val chosen = aac ?: audio.maxByOrNull { it.bitrate }
            if (chosen != null && chosen.url.isNotBlank()) return chosen.url
        }
        return formats.firstOrNull { it.url.isNotBlank() }?.url
    }

    /** Mejor URL de video muxed (si existe) o adaptativo H.264 <=720p. */
    fun bestVideoUrl(): String? {
        val muxed = formats.filter { it.url.isNotBlank() && !it.isAudio }
        if (muxed.isNotEmpty()) {
            val best = muxed.maxByOrNull { fmt ->
                when {
                    fmt.qualityLabel.contains("720") -> 720
                    fmt.qualityLabel.contains("480") -> 480
                    fmt.qualityLabel.contains("360") -> 360
                    else -> fmt.height
                }
            }
            if (best != null) return best.url
        }
        return adaptiveVideoFormats().maxByOrNull { headerPreference(it.height) }?.url
    }

    private fun headerPreference(height: Int): Int = when {
        height in 360..720 -> 1000 + height
        height > 0 -> height
        else -> 0
    }

    /** Candidatos de audio ordenados: AAC/M4A de mayor bitrate y luego el resto/muxed. */
    fun audioCandidates(): List<String> {
        val adaptiveAudio = adaptiveFormats
            .filter { it.url.isNotBlank() && (it.isAudio || it.mimeType.contains("audio", true)) }
            .sortedWith(
                compareByDescending<InnerTubeStreamFormat> {
                    it.mimeType.contains("mp4", true) || it.mimeType.contains("m4a", true)
                }.thenByDescending { it.bitrate }
            )
        val muxed = formats.filter { it.url.isNotBlank() }.map { it.url }
        return (adaptiveAudio.map { it.url } + muxed).distinct()
    }

    /** Formatos adaptativos de video H.264/MP4 ordenados por preferencia (720p, 480p, 360p...). */
    fun adaptiveVideoFormats(): List<InnerTubeStreamFormat> =
        adaptiveFormats.filter {
            it.url.isNotBlank() &&
                it.mimeType.contains("video/mp4", true) &&
                it.mimeType.contains("avc1", true)
        }.sortedByDescending { headerPreference(it.height) }

    /** Formatos de audio adaptativo ordenados por preferencia (audio/mp4 primero y mayor bitrate). */
    fun adaptiveAudioFormats(): List<InnerTubeStreamFormat> =
        adaptiveFormats.filter {
            it.url.isNotBlank() && (it.isAudio || it.mimeType.contains("audio", true))
        }.sortedWith(
            compareByDescending<InnerTubeStreamFormat> {
                it.mimeType.contains("audio/mp4", true) || it.mimeType.contains("m4a", true)
            }.thenByDescending { it.bitrate }
        )

    /** Formatos de audio AAC/M4A aptos para muxing MP4. */
    fun adaptiveAudioMp4Formats(): List<InnerTubeStreamFormat> =
        adaptiveAudioFormats().filter {
            it.mimeType.contains("audio/mp4", true) || it.mimeType.contains("m4a", true)
        }

    /** Formatos de video muxed (video+audio) ordenados por calidad. */
    fun muxedVideoFormats(): List<InnerTubeStreamFormat> =
        formats.filter { it.url.isNotBlank() && !it.isAudio }
            .sortedByDescending { fmt ->
                val label = fmt.qualityLabel
                when {
                    label.contains("1080") -> 1080
                    label.contains("720") -> 720
                    label.contains("480") -> 480
                    label.contains("360") -> 360
                    else -> fmt.height
                }
            }

    /** Todos los candidatos de video (muxed primero, luego adaptativo H.264). */
    fun videoCandidates(): List<String> =
        (muxedVideoFormats().map { it.url } + adaptiveVideoFormats().map { it.url }).distinct()
}

/** Cliente InnerTube estándar (WEB, ANDROID, IOS, TVHTML5_SIMPLY_EMBEDDED_PLAYER). */
data class InnerTubeClientSpec(
    val clientName: String,
    val clientVersion: String,
    val clientNumber: String,
    val userAgent: String,
    val androidSdkVersion: Int? = null,
    val deviceMake: String? = null,
    val deviceModel: String? = null,
    val osName: String? = null,
    val osVersion: String? = null,
    val platform: String? = null
) {
    fun toClientJson(visitorData: String?): JSONObject = JSONObject().apply {
        put("clientName", clientName)
        put("clientVersion", clientVersion)
        put("hl", "es")
        put("gl", "US")
        if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
        androidSdkVersion?.let { put("androidSdkVersion", it) }
        deviceMake?.let { put("deviceMake", it) }
        deviceModel?.let { put("deviceModel", it) }
        osName?.let { put("osName", it) }
        osVersion?.let { put("osVersion", it) }
        platform?.let { put("platform", it) }
    }
}

/** Petición HTTP desacoplada para poder simular InnerTube en tests JVM. */
data class InnerTubeHttpRequest(
    val url: String,
    val headers: Map<String, String>,
    val body: String,
    val connectTimeoutMs: Int = 6000,
    val readTimeoutMs: Int = 7000
)

/** Respuesta HTTP desacoplada de InnerTube. */
data class InnerTubeHttpResponse(
    val statusCode: Int = 0,
    val body: String = "",
    val retryAfterHeader: String? = null,
    val errorMessage: String? = null
)

fun interface InnerTubeHttpTransport {
    fun execute(request: InnerTubeHttpRequest): InnerTubeHttpResponse
}

/** Transporte real basado en HttpURLConnection con timeouts acotados y sin fugas. */
object HttpUrlConnectionInnerTubeTransport : InnerTubeHttpTransport {
    override fun execute(request: InnerTubeHttpRequest): InnerTubeHttpResponse {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(request.url).openConnection() as HttpURLConnection).apply {
                connectTimeout = request.connectTimeoutMs
                readTimeout = request.readTimeoutMs
                requestMethod = "POST"
                request.headers.forEach { (key, value) -> setRequestProperty(key, value) }
                doOutput = true
            }
            connection.outputStream.use { it.write(request.body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            InnerTubeHttpResponse(
                statusCode = code,
                body = text,
                retryAfterHeader = connection.getHeaderField("Retry-After")
            )
        } catch (e: Exception) {
            InnerTubeHttpResponse(
                statusCode = 0,
                errorMessage = e.javaClass.simpleName + ": " + (e.message ?: "")
            )
        } finally {
            try { connection?.disconnect() } catch (_: Throwable) {}
        }
    }
}

/** Resultado de una llamada InnerTube con trazabilidad de bloqueo/omisión. */
data class InnerTubeCallResult(
    val json: JSONObject? = null,
    val httpCode: Int = 0,
    val error: String? = null,
    val blocked: Boolean = false,
    val skipped: Boolean = false,
    val skipReason: String? = null,
    val clientName: String = "",
    val attempts: Int = 0
) {
    val isSuccess: Boolean get() = json != null
}

/**
 * Cliente InnerTube único para DaVE Player.
 *
 * - Endpoints: `player`, `search`, `next`, `browse`.
 * - Clientes públicos estándar: WEB, ANDROID, IOS y TVHTML5_SIMPLY_EMBEDDED_PLAYER.
 * - Persiste y refresca `visitorData` (SharedPreferences con fallback en memoria).
 * - Rota de cliente con reintentos acotados ante errores de configuración/formato,
 *   HTTP 403/429 y respuestas bloqueadas o no reproducibles de un cliente. Solo
 *   registra cooldown en [SourceChainConfig] cuando todos los clientes fallan por
 *   bloqueo/rate-limit real (bot-check, 429/403, errores de autenticación globales).
 * - Respeta `disabledSources` y cooldown de YouTube antes de iniciar la llamada.
 */
class YouTubeInnerTubeClient(
    private val transport: InnerTubeHttpTransport = HttpUrlConnectionInnerTubeTransport,
    private val prefs: SharedPreferences? = sharedPrefs,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val maxAttempts: Int = 4
) {
    companion object {
        private const val TAG = "InnerTubeClient"
        const val PREFS_NAME = "dave_youtube_innertube"
        const val KEY_VISITOR_DATA = "visitor_data"
        const val BASE_URL = "https://www.youtube.com/youtubei/v1/"
        const val MUSIC_BASE_URL = "https://music.youtube.com/youtubei/v1/"

        const val WEB_CLIENT_VERSION = "2.20261201.00.00"
        const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        const val ANDROID_CLIENT_VERSION = "20.10.38"
        const val ANDROID_USER_AGENT =
            "com.google.android.youtube/20.10.38 (Linux; U; Android 11) gzip"
        const val IOS_CLIENT_VERSION = "20.10.4"
        const val IOS_USER_AGENT =
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        const val TV_CLIENT_VERSION = "2.0"
        const val TV_USER_AGENT =
            "Mozilla/5.0 (SMART-TV; Linux; Tizen 6.0) AppleWebKit/537.36 (KHTML, like Gecko) Version/6.0 TV Safari/537.36"

        val WEB = InnerTubeClientSpec(
            clientName = "WEB",
            clientVersion = WEB_CLIENT_VERSION,
            clientNumber = "1",
            userAgent = WEB_USER_AGENT
        )
        val ANDROID = InnerTubeClientSpec(
            clientName = "ANDROID",
            clientVersion = ANDROID_CLIENT_VERSION,
            clientNumber = "3",
            userAgent = ANDROID_USER_AGENT,
            androidSdkVersion = 30,
            osName = "Android",
            osVersion = "11",
            platform = "MOBILE"
        )
        val IOS = InnerTubeClientSpec(
            clientName = "IOS",
            clientVersion = IOS_CLIENT_VERSION,
            clientNumber = "5",
            userAgent = IOS_USER_AGENT,
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
            osName = "iOS",
            osVersion = "18.3.2.22D82",
            platform = "MOBILE"
        )
        val TV = InnerTubeClientSpec(
            clientName = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
            clientVersion = TV_CLIENT_VERSION,
            clientNumber = "85",
            userAgent = TV_USER_AGENT
        )

        /** Orden de clientes por endpoint (rotación acotada). */
        val SEARCH_CLIENTS = listOf(WEB, ANDROID, IOS, TV)
        val NEXT_CLIENTS = listOf(WEB, ANDROID, IOS, TV)
        val BROWSE_CLIENTS = listOf(WEB, ANDROID, IOS, TV)
        val PLAYER_CLIENTS = listOf(ANDROID, IOS, TV, WEB)
        val ALL_CLIENTS = listOf(WEB, ANDROID, IOS, TV)

        @Volatile
        private var sharedPrefs: SharedPreferences? = null

        /** Adjunta SharedPreferences de la app para persistir visitorData entre procesos. */
        fun attach(context: Context) {
            if (sharedPrefs != null) return
            runCatching {
                sharedPrefs = context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            }
        }

        internal fun attachPrefsForTest(prefs: SharedPreferences?) {
            sharedPrefs = prefs
        }

        // -----------------------------------------------------------------
        // Parseo defensivo (puro, testeable en JVM)
        // -----------------------------------------------------------------

        private val DURATION_REGEX = Regex("""^\d{1,2}:\d{2}(?::\d{2})?$""")
        private val DURATION_INLINE_REGEX = Regex("""\b(\d{1,2}:\d{2}(?::\d{2})?)\b""")

        fun parseDurationSeconds(raw: String?): Int {
            val text = raw?.trim().orEmpty()
            if (text.isBlank()) return 0
            val match = if (DURATION_REGEX.matches(text)) text else {
                DURATION_INLINE_REGEX.find(text)?.value ?: return 0
            }
            val parts = match.split(":").mapNotNull { it.toIntOrNull() }
            return when (parts.size) {
                2 -> parts[0] * 60 + parts[1]
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                else -> 0
            }
        }

        private fun simpleOrRunsText(node: JSONObject?): String {
            if (node == null) return ""
            node.optString("simpleText", "").trim().takeIf { it.isNotBlank() }?.let { return it }
            val runs = node.optJSONArray("runs")
            if (runs != null) {
                val builder = StringBuilder()
                for (i in 0 until runs.length()) {
                    val part = runs.optJSONObject(i)?.optString("text", "").orEmpty()
                    builder.append(part)
                }
                val joined = builder.toString().trim()
                if (joined.isNotBlank()) return joined
            }
            return node.optString("content", "").trim()
        }

        private fun pickThumbnailUrl(thumbnailContainer: JSONObject?, videoId: String): String {
            val thumbnails = thumbnailContainer?.optJSONArray("thumbnails")
                ?: thumbnailContainer?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            var bestUrl = ""
            var bestWidth = -1
            if (thumbnails != null) {
                for (i in 0 until thumbnails.length()) {
                    val t = thumbnails.optJSONObject(i) ?: continue
                    val url = t.optString("url", "").trim()
                    if (url.isBlank()) continue
                    val width = t.optInt("width", 0)
                    if (width >= bestWidth) {
                        bestWidth = width
                        bestUrl = url
                    }
                }
            }
            return normalizeThumbnailUrl(bestUrl, videoId)
        }

        fun normalizeThumbnailUrl(raw: String, videoId: String): String = when {
            raw.startsWith("//") -> "https:$raw"
            raw.startsWith("http://") || raw.startsWith("https://") -> raw
            videoId.isNotBlank() -> "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            else -> ""
        }

        private fun extractVideoId(obj: JSONObject): String {
            obj.optString("videoId", "").trim().takeIf { it.isNotBlank() }?.let { return it }
            obj.optJSONObject("playlistItemData")?.optString("videoId", "").orEmpty().trim()
                .takeIf { it.isNotBlank() }?.let { return it }
            val nav = obj.optJSONObject("navigationEndpoint")
            nav?.optJSONObject("watchEndpoint")?.optString("videoId", "").orEmpty().trim()
                .takeIf { it.isNotBlank() }?.let { return it }
            nav?.optJSONObject("watchPlaylistEndpoint")?.optString("playlistId", "").orEmpty()
            // Fallback: buscar watchEndpoint en cualquier subobjeto de navegación.
            findFirstStringByKey(obj, "videoId", depth = 4)?.let { return it }
            return ""
        }

        private fun findFirstStringByKey(node: Any?, key: String, depth: Int): String? {
            if (node == null || depth <= 0) return null
            when (node) {
                is JSONObject -> {
                    val direct = node.optString(key, "").trim()
                    if (direct.isNotBlank()) return direct
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val found = findFirstStringByKey(node.opt(keys.next()), key, depth - 1)
                        if (!found.isNullOrBlank()) return found
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        val found = findFirstStringByKey(node.opt(i), key, depth - 1)
                        if (!found.isNullOrBlank()) return found
                    }
                }
            }
            return null
        }

        private fun parseVideoRenderer(video: JSONObject, source: String, realSourceName: String): InnerTubeTrack? {
            val videoId = extractVideoId(video)
            if (videoId.isBlank()) return null
            val title = simpleOrRunsText(video.optJSONObject("title")).ifBlank { "Canción" }
            val artist = sequenceOf(
                simpleOrRunsText(video.optJSONObject("ownerText")),
                simpleOrRunsText(video.optJSONObject("longBylineText")),
                simpleOrRunsText(video.optJSONObject("shortBylineText")),
                simpleOrRunsText(video.optJSONObject("author"))
            ).firstOrNull { it.isNotBlank() } ?: "Artista"
            val durationText = simpleOrRunsText(video.optJSONObject("lengthText"))
                .ifBlank { video.optString("lengthSeconds", "") }
            val durationSec = if (durationText.contains(":")) {
                parseDurationSeconds(durationText)
            } else {
                durationText.toIntOrNull()?.coerceAtLeast(0) ?: 0
            }
            val thumbnail = pickThumbnailUrl(video.optJSONObject("thumbnail"), videoId)
            val album = when (realSourceName) {
                "youtubemusic" -> "YouTube Music"
                else -> "YouTube"
            }
            return InnerTubeTrack(
                videoId = videoId,
                title = title,
                artist = artist,
                album = album,
                durationSec = durationSec,
                thumbnailUrl = thumbnail,
                source = source,
                realSourceName = realSourceName
            )
        }

        private fun parsePlaylistVideoRenderer(video: JSONObject, source: String, realSourceName: String): InnerTubeTrack? =
            parseVideoRenderer(video, source, realSourceName)

        private fun parseMusicResponsiveListItem(item: JSONObject): InnerTubeTrack? {
            val videoId = extractVideoId(item)
            if (videoId.isBlank()) return null
            val flexColumns = item.optJSONArray("flexColumns")
            fun columnText(index: Int): String {
                val column = flexColumns?.optJSONObject(index) ?: return ""
                val renderer = column.optJSONObject("musicResponsiveListItemFlexColumnRenderer") ?: return ""
                return simpleOrRunsText(renderer.optJSONObject("text"))
            }
            val title = columnText(0).ifBlank { "Canción" }
            val subtitle = columnText(1)
            val subtitleParts = subtitle.split("•", "·")
                .map { it.trim() }
                .filter { it.isNotBlank() }
            var artist = "Artista"
            var album = "YouTube Music"
            var durationSec = 0
            if (subtitleParts.isNotEmpty()) {
                val nonDuration = subtitleParts.filterNot { DURATION_REGEX.matches(it) }
                if (nonDuration.isNotEmpty()) artist = nonDuration.first()
                if (nonDuration.size >= 2) album = nonDuration[1]
                subtitleParts.firstOrNull { DURATION_REGEX.matches(it) }?.let {
                    durationSec = parseDurationSeconds(it)
                }
            }
            if (durationSec == 0) {
                // fixedColumns[0] suele contener la duración en musicResponsiveListItemRenderer.
                val fixed = item.optJSONArray("fixedColumns")
                val fixedText = simpleOrRunsText(
                    fixed?.optJSONObject(0)
                        ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                        ?.optJSONObject("text")
                )
                if (fixedText.isNotBlank()) durationSec = parseDurationSeconds(fixedText)
            }
            val thumbnailObj = item.optJSONObject("thumbnailRenderer")
                ?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
                ?: item.optJSONObject("thumbnail")
            val thumbnail = pickThumbnailUrl(thumbnailObj, videoId)
            return InnerTubeTrack(
                videoId = videoId,
                title = title,
                artist = artist,
                album = album,
                durationSec = durationSec,
                thumbnailUrl = thumbnail,
                source = "YouTube Music",
                realSourceName = "youtubemusic"
            )
        }

        private fun firstTextContent(node: JSONObject?): String {
            if (node == null) return ""
            node.optString("content", "").trim().takeIf { it.isNotBlank() }?.let { return it }
            node.optString("simpleText", "").trim().takeIf { it.isNotBlank() }?.let { return it }
            val runs = node.optJSONArray("runs") ?: return ""
            val builder = StringBuilder()
            for (i in 0 until runs.length()) {
                builder.append(runs.optJSONObject(i)?.optString("text", "").orEmpty())
            }
            return builder.toString().trim()
        }

        private fun parseLockupThumbnail(lockup: JSONObject, videoId: String): String {
            val contentImage = lockup.optJSONObject("contentImage")
            val image = contentImage?.optJSONObject("thumbnailViewModel")?.optJSONObject("image")
                ?: contentImage?.optJSONObject("collectionThumbnailViewModel")
                    ?.optJSONObject("primaryThumbnail")
                    ?.optJSONObject("thumbnailViewModel")
                    ?.optJSONObject("image")
            val sources = image?.optJSONArray("sources")
            var bestUrl = ""
            var bestWidth = -1
            if (sources != null) {
                for (i in 0 until sources.length()) {
                    val source = sources.optJSONObject(i) ?: continue
                    val url = source.optString("url", "").trim()
                    if (url.isBlank()) continue
                    val width = source.optInt("width", 0)
                    if (width >= bestWidth) {
                        bestWidth = width
                        bestUrl = url
                    }
                }
            }
            return normalizeThumbnailUrl(bestUrl, videoId)
        }

        private fun parseLockupDuration(lockup: JSONObject): Int {
            val overlays = lockup.optJSONObject("contentImage")
                ?.optJSONObject("thumbnailViewModel")
                ?.optJSONArray("overlays")
            if (overlays != null) {
                for (i in 0 until overlays.length()) {
                    val overlay = overlays.optJSONObject(i) ?: continue
                    val bottom = overlay.optJSONObject("thumbnailBottomOverlayViewModel") ?: continue
                    val badges = bottom.optJSONArray("badges") ?: continue
                    for (j in 0 until badges.length()) {
                        val text = badges.optJSONObject(j)
                            ?.optJSONObject("thumbnailBadgeViewModel")
                            ?.optString("text", "")
                            ?.trim()
                            .orEmpty()
                        if (text.isNotBlank() && (DURATION_REGEX.matches(text) || DURATION_INLINE_REGEX.containsMatchIn(text))) {
                            val seconds = parseDurationSeconds(text)
                            if (seconds > 0) return seconds
                        }
                    }
                }
            }
            return 0
        }

        /**
         * Nuevo renderer de resultados de YouTube (búsqueda WEB/Shorts/Mixes).
         * Solo se aceptan entradas de video individuales; los mixes/listas se omiten
         * porque no representan una pista reproducible con videoId propio.
         */
        private fun parseLockupViewModel(
            lockup: JSONObject,
            source: String,
            realSourceName: String
        ): InnerTubeTrack? {
            val contentType = lockup.optString("contentType", "")
            val videoId = lockup.optString("contentId", "").trim()
            if (videoId.isBlank()) return null
            if (contentType.isNotBlank() && !contentType.equals("LOCKUP_CONTENT_TYPE_VIDEO", ignoreCase = true)) {
                return null
            }
            val metadata = lockup.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")
            val title = firstTextContent(metadata?.optJSONObject("title")).ifBlank { "Canción" }
            var artist = "Artista"
            val rows = metadata?.optJSONObject("metadata")
                ?.optJSONObject("contentMetadataViewModel")
                ?.optJSONArray("metadataRows")
            if (rows != null) {
                for (i in 0 until rows.length()) {
                    if (artist != "Artista") break
                    val parts = rows.optJSONObject(i)?.optJSONArray("metadataParts") ?: continue
                    for (j in 0 until parts.length()) {
                        val text = firstTextContent(
                            parts.optJSONObject(j)?.optJSONObject("text")
                        )
                        if (text.isBlank()) continue
                        if (DURATION_REGEX.matches(text)) continue
                        if (isViewOrDateText(text)) continue
                        artist = text
                        break
                    }
                }
            }
            val durationSec = parseLockupDuration(lockup)
            val thumbnail = parseLockupThumbnail(lockup, videoId)
            return InnerTubeTrack(
                videoId = videoId,
                title = title,
                artist = artist,
                album = if (realSourceName == "youtubemusic") "YouTube Music" else "YouTube",
                durationSec = durationSec,
                thumbnailUrl = thumbnail,
                source = source,
                realSourceName = realSourceName
            )
        }

        private fun isViewOrDateText(text: String): Boolean {
            val lower = text.lowercase()
            return lower.contains("visualizacion") || lower.contains("view") ||
                lower.contains("vistas") || lower.contains("hace ") ||
                lower.contains(" ago") || lower.contains("suscriptor") ||
                lower.contains("subscriber")
        }

        private fun parsePlaylistPanelVideoRenderer(
            video: JSONObject,
            source: String,
            realSourceName: String
        ): InnerTubeTrack? {
            val videoId = extractVideoId(video)
            if (videoId.isBlank()) return null
            val title = simpleOrRunsText(video.optJSONObject("title")).ifBlank { "Canción" }
            val artist = sequenceOf(
                simpleOrRunsText(video.optJSONObject("longBylineText")),
                simpleOrRunsText(video.optJSONObject("shortBylineText")),
                simpleOrRunsText(video.optJSONObject("ownerText"))
            ).firstOrNull { it.isNotBlank() } ?: "Artista"
            val durationSec = parseDurationSeconds(simpleOrRunsText(video.optJSONObject("lengthText")))
            val thumbnail = pickThumbnailUrl(video.optJSONObject("thumbnail"), videoId)
            return InnerTubeTrack(
                videoId = videoId,
                title = title,
                artist = artist,
                album = if (realSourceName == "youtubemusic") "YouTube Music" else "YouTube",
                durationSec = durationSec,
                thumbnailUrl = thumbnail,
                source = source,
                realSourceName = realSourceName
            )
        }

        private fun collectTracks(
            node: Any?,
            out: MutableList<InnerTubeTrack>,
            seen: MutableSet<String>,
            source: String,
            realSourceName: String
        ) {
            when (node) {
                is JSONObject -> {
                    val candidate: InnerTubeTrack? = when {
                        node.has("videoRenderer") ->
                            node.optJSONObject("videoRenderer")?.let { parseVideoRenderer(it, source, realSourceName) }
                        node.has("compactVideoRenderer") ->
                            node.optJSONObject("compactVideoRenderer")?.let { parseVideoRenderer(it, source, realSourceName) }
                        node.has("playlistVideoRenderer") ->
                            node.optJSONObject("playlistVideoRenderer")?.let { parsePlaylistVideoRenderer(it, source, realSourceName) }
                        node.has("playlistPanelVideoRenderer") ->
                            node.optJSONObject("playlistPanelVideoRenderer")?.let {
                                parsePlaylistPanelVideoRenderer(it, source, realSourceName)
                            }
                        node.has("musicResponsiveListItemRenderer") ->
                            node.optJSONObject("musicResponsiveListItemRenderer")?.let { parseMusicResponsiveListItem(it) }
                        node.has("lockupViewModel") ->
                            node.optJSONObject("lockupViewModel")?.let { parseLockupViewModel(it, source, realSourceName) }
                        else -> null
                    }
                    if (candidate != null) {
                        if (seen.add(candidate.videoId)) out.add(candidate)
                        return
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        collectTracks(node.opt(keys.next()), out, seen, source, realSourceName)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        collectTracks(node.opt(i), out, seen, source, realSourceName)
                    }
                }
            }
        }

        private fun containsMusicRenderer(node: Any?, depth: Int = 8): Boolean {
            if (node == null || depth <= 0) return false
            return when (node) {
                is JSONObject -> {
                    if (node.has("musicResponsiveListItemRenderer") ||
                        node.has("musicShelfRenderer") ||
                        node.has("musicCardShelfRenderer") ||
                        node.has("musicThumbnailRenderer")
                    ) return true
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        if (containsMusicRenderer(node.opt(keys.next()), depth - 1)) return true
                    }
                    false
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        if (containsMusicRenderer(node.opt(i), depth - 1)) return true
                    }
                    false
                }
                else -> false
            }
        }

        /** Extrae pistas de `/search` (videoRenderer y musicResponsiveListItemRenderer). */
        fun parseSearchResults(json: JSONObject?): List<InnerTubeTrack> {
            if (json == null) return emptyList()
            val music = containsMusicRenderer(json)
            val source = if (music) "YouTube Music" else "YouTube"
            val realSource = if (music) "youtubemusic" else "youtube"
            val out = mutableListOf<InnerTubeTrack>()
            collectTracks(json, out, mutableSetOf(), source, realSource)
            return out
        }

        /** Extrae relacionados de `/next` (watchNext/secondaryResults/playlistPanel). */
        fun parseNextResults(json: JSONObject?): List<InnerTubeTrack> {
            if (json == null) return emptyList()
            val music = containsMusicRenderer(json)
            val source = if (music) "YouTube Music" else "YouTube"
            val realSource = if (music) "youtubemusic" else "youtube"
            val out = mutableListOf<InnerTubeTrack>()
            collectTracks(json, out, mutableSetOf(), source, realSource)
            return out
        }

        /** Extrae pistas de `/browse` (playlists, álbumes, mixes de YouTube Music). */
        fun parseBrowseResults(json: JSONObject?): List<InnerTubeTrack> {
            if (json == null) return emptyList()
            val music = containsMusicRenderer(json)
            val source = if (music) "YouTube Music" else "YouTube"
            val realSource = if (music) "youtubemusic" else "youtube"
            val out = mutableListOf<InnerTubeTrack>()
            collectTracks(json, out, mutableSetOf(), source, realSource)
            return out
        }

        private fun parseFormatArray(array: JSONArray?): List<InnerTubeStreamFormat> {
            if (array == null) return emptyList()
            val list = mutableListOf<InnerTubeStreamFormat>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                var url = obj.optString("url", "").trim()
                if (url.isBlank()) {
                    val cipher = obj.optString("signatureCipher", "").ifBlank { obj.optString("cipher", "") }
                    if (cipher.isNotBlank()) {
                        url = runCatching {
                            val encoded = cipher.split("&").firstOrNull { it.startsWith("url=") }?.removePrefix("url=")
                            if (encoded.isNullOrBlank()) "" else URLDecoder.decode(encoded, "UTF-8")
                        }.getOrDefault("")
                    }
                }
                val mime = obj.optString("mimeType", "")
                list.add(
                    InnerTubeStreamFormat(
                        url = url,
                        mimeType = mime,
                        bitrate = obj.optInt("bitrate", 0),
                        qualityLabel = obj.optString("qualityLabel", ""),
                        height = obj.optInt("height", 0),
                        contentLength = obj.optString("contentLength", "0").toLongOrNull() ?: 0L
                    )
                )
            }
            return list
        }

        /** Extrae metadatos y formatos de `/player` de forma defensiva. */
        fun parsePlayer(json: JSONObject?): InnerTubePlayerData {
            if (json == null) return InnerTubePlayerData()
            val details = json.optJSONObject("videoDetails")
            val status = json.optJSONObject("playabilityStatus")
            val streaming = json.optJSONObject("streamingData")
            val thumbs = details?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            var thumbUrl = ""
            if (thumbs != null && thumbs.length() > 0) {
                thumbUrl = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url", "").orEmpty()
            }
            return InnerTubePlayerData(
                videoId = details?.optString("videoId", "").orEmpty(),
                title = details?.optString("title", "").orEmpty(),
                author = details?.optString("author", "").orEmpty(),
                lengthSeconds = details?.optString("lengthSeconds", "0")?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                thumbnailUrl = thumbUrl,
                playabilityStatus = status?.optString("status", "").orEmpty(),
                playabilityReason = status?.optString("reason", "").orEmpty(),
                formats = parseFormatArray(streaming?.optJSONArray("formats")),
                adaptiveFormats = parseFormatArray(streaming?.optJSONArray("adaptiveFormats"))
            )
        }

        /** Obtiene `responseContext.visitorData` o `visitorData` raíz si existe. */
        fun parseVisitorData(json: JSONObject?): String? {
            if (json == null) return null
            val fromContext = json.optJSONObject("responseContext")?.optString("visitorData", "").orEmpty().trim()
            if (fromContext.isNotBlank()) return fromContext
            val root = json.optString("visitorData", "").trim()
            return root.takeIf { it.isNotBlank() }
        }
    }

    @Volatile
    private var memoryVisitorData: String? = null

    /** visitorData actual persistido en SharedPreferences o en memoria. */
    var visitorData: String?
        get() = runCatching {
            prefs?.getString(KEY_VISITOR_DATA, null)?.takeIf { it.isNotBlank() } ?: memoryVisitorData
        }.getOrNull() ?: memoryVisitorData
        set(value) {
            val clean = value?.trim()?.takeIf { it.isNotBlank() }
            memoryVisitorData = clean
            runCatching {
                prefs?.edit()?.apply {
                    if (clean == null) remove(KEY_VISITOR_DATA) else putString(KEY_VISITOR_DATA, clean)
                }?.apply()
            }
        }

    fun clearVisitorData() {
        visitorData = null
    }

    /** Fuerza el refresco del visitorData guardado (se rellena con la próxima respuesta). */
    fun refreshVisitorData() {
        clearVisitorData()
    }

    // ---------------------------------------------------------------------
    // Llamadas de alto nivel
    // ---------------------------------------------------------------------

    fun search(query: String, musicHost: Boolean = false): InnerTubeCallResult {
        if (query.isBlank()) return InnerTubeCallResult(error = "query vacía")
        return executeWithRotation(
            endpoint = "search",
            cooldownKey = SourceChainConfig.YOUTUBE_SEARCH_KEY,
            clients = SEARCH_CLIENTS,
            musicHost = musicHost
        ) { spec, visitor ->
            JSONObject().apply {
                put("context", buildContext(spec, visitor))
                put("query", query.trim())
            }
        }
    }

    fun next(videoId: String, playlistId: String? = null, musicHost: Boolean = false): InnerTubeCallResult {
        if (videoId.isBlank()) return InnerTubeCallResult(error = "videoId vacío")
        return executeWithRotation(
            endpoint = "next",
            cooldownKey = SourceChainConfig.YOUTUBE_SEARCH_KEY,
            clients = NEXT_CLIENTS,
            musicHost = musicHost
        ) { spec, visitor ->
            JSONObject().apply {
                put("context", buildContext(spec, visitor))
                put("videoId", videoId.trim())
                if (!playlistId.isNullOrBlank()) put("playlistId", playlistId.trim())
            }
        }
    }

    fun browse(
        browseId: String,
        params: String? = null,
        musicHost: Boolean = false
    ): InnerTubeCallResult {
        if (browseId.isBlank()) return InnerTubeCallResult(error = "browseId vacío")
        return executeWithRotation(
            endpoint = "browse",
            cooldownKey = SourceChainConfig.YOUTUBE_SEARCH_KEY,
            clients = BROWSE_CLIENTS,
            musicHost = musicHost
        ) { spec, visitor ->
            JSONObject().apply {
                put("context", buildContext(spec, visitor))
                put("browseId", browseId.trim())
                if (!params.isNullOrBlank()) put("params", params.trim())
            }
        }
    }

    fun player(
        videoId: String,
        clients: List<InnerTubeClientSpec> = PLAYER_CLIENTS,
        resultFilter: ((JSONObject, InnerTubeClientSpec) -> Boolean)? = null
    ): InnerTubeCallResult {
        if (videoId.isBlank()) return InnerTubeCallResult(error = "videoId vacío")
        return executeWithRotation(
            endpoint = "player",
            cooldownKey = SourceChainConfig.YOUTUBE_PLAYER_KEY,
            clients = clients,
            musicHost = false,
            resultFilter = resultFilter
        ) { spec, visitor ->
            JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", spec.toClientJson(visitor))
                    put("user", JSONObject().apply { put("lockedSafetyMode", false) })
                })
                put("videoId", videoId.trim())
                put("racyCheckOk", true)
                put("contentCheckOk", true)
            }
        }
    }

    // ---------------------------------------------------------------------
    // Núcleo: gating, transporte, rotación, cooldown y visitorData
    // ---------------------------------------------------------------------

    private fun buildContext(spec: InnerTubeClientSpec, visitor: String?): JSONObject =
        JSONObject().apply { put("client", spec.toClientJson(visitor)) }

    private fun buildHeaders(spec: InnerTubeClientSpec, visitor: String?, musicHost: Boolean): Map<String, String> =
        linkedMapOf<String, String>().apply {
            put("Content-Type", "application/json")
            put("User-Agent", spec.userAgent)
            put("X-YouTube-Client-Name", spec.clientNumber)
            put("X-YouTube-Client-Version", spec.clientVersion)
            put("Origin", if (musicHost) "https://music.youtube.com" else "https://www.youtube.com")
            put("Accept", "*/*")
            if (!visitor.isNullOrBlank()) put("X-Goog-Visitor-Id", visitor)
        }

    private fun executeWithRotation(
        endpoint: String,
        cooldownKey: String,
        clients: List<InnerTubeClientSpec>,
        musicHost: Boolean,
        resultFilter: ((JSONObject, InnerTubeClientSpec) -> Boolean)? = null,
        payloadBuilder: (InnerTubeClientSpec, String?) -> JSONObject
    ): InnerTubeCallResult {
        if (!SourceChainConfig.isEnabled("YouTube")) {
            return InnerTubeCallResult(
                skipped = true,
                skipReason = "disabled",
                error = "YouTube desactivado por la cadena de fuentes"
            )
        }
        val startNow = nowProvider()
        if (SourceChainConfig.isInCooldown(cooldownKey, startNow)) {
            return InnerTubeCallResult(
                skipped = true,
                skipReason = "cooldown",
                error = "YouTube en cooldown"
            )
        }

        val attempts = clients.take(maxAttempts.coerceAtLeast(1))
        if (attempts.isEmpty()) {
            return InnerTubeCallResult(error = "Sin clientes disponibles")
        }
        var attemptCount = 0
        var lastError: String? = null
        var lastHttp = 0
        var lastClient = ""
        var lastParsed: JSONObject? = null
        var lastNonOkJson: JSONObject? = null
        var lastBlockReason: String? = null
        var lastBlockHttp = 0
        var lastRetryAfter: String? = null
        var lastRequestNow = startNow
        // Un cliente que responde OK pero devuelve una URL/stream no reproducible es un
        // fallo por URL/formato, no un bloqueo global: no debe intoxicar el cooldown.
        var sawNonBlockFailure = false

        for (spec in attempts) {
            if (!SourceChainConfig.isEnabled("YouTube")) {
                return InnerTubeCallResult(
                    skipped = true,
                    skipReason = "disabled",
                    error = "YouTube desactivado por la cadena de fuentes",
                    attempts = attemptCount
                )
            }
            attemptCount++
            lastClient = spec.clientName
            val visitor = visitorData
            val payload = payloadBuilder(spec, visitor)
            val request = InnerTubeHttpRequest(
                url = (if (musicHost) MUSIC_BASE_URL else BASE_URL) + endpoint,
                headers = buildHeaders(spec, visitor, musicHost),
                body = payload.toString()
            )
            val response = runCatching { transport.execute(request) }
                .getOrElse { e ->
                    InnerTubeHttpResponse(statusCode = 0, errorMessage = e.javaClass.simpleName)
                }
            val requestNow = nowProvider()
            lastHttp = response.statusCode

            // Error de transporte/red: no es específico de un cliente; se aborta sin cooldown.
            if (response.statusCode == 0) {
                lastError = response.errorMessage ?: "Error de red"
                return InnerTubeCallResult(
                    httpCode = 0,
                    error = lastError,
                    clientName = spec.clientName,
                    attempts = attemptCount
                )
            }

            // 403/429 o error de configuración de un cliente: rotar a los restantes.
            // Solo se registra cooldown si TODOS los clientes fallan por bloqueo.
            if (response.statusCode == 429 || response.statusCode == 403) {
                lastBlockReason = "HTTP ${response.statusCode}"
                lastBlockHttp = response.statusCode
                lastRetryAfter = response.retryAfterHeader
                lastRequestNow = requestNow
                lastError = lastBlockReason
                continue
            }
            if (response.statusCode in CONFIG_FORMAT_HTTP_CODES) {
                lastError = "HTTP ${response.statusCode}"
                sawNonBlockFailure = true
                continue
            }
            if (response.statusCode !in 200..299) {
                lastError = "HTTP ${response.statusCode}"
                sawNonBlockFailure = true
                continue
            }

            val parsed = runCatching { JSONObject(response.body) }.getOrNull()
            if (parsed == null) {
                lastError = "JSON inválido"
                sawNonBlockFailure = true
                continue
            }
            lastParsed = parsed

            // Refrescar/persistir visitorData de la respuesta.
            parseVisitorData(parsed)?.let { fresh ->
                if (fresh != visitor) visitorData = fresh
            }

            // Bloqueo embebido real (bot-check/rate-limit): rotar; cooldown solo si todos fallan.
            val blockReason = detectEmbeddedBlock(parsed, endpoint)
            if (blockReason != null) {
                lastBlockReason = blockReason
                lastBlockHttp = response.statusCode
                lastRetryAfter = response.retryAfterHeader
                lastRequestNow = requestNow
                lastError = blockReason
                continue
            }

            // Error INVALID_ARGUMENT/etc. devuelto en HTTP 200: no es éxito, rotar.
            val errorObj = parsed.optJSONObject("error")
            if (errorObj != null) {
                val status = errorObj.optString("status", "")
                val message = errorObj.optString("message", "")
                lastError = "$status $message".trim().ifBlank { "ERROR" }
                sawNonBlockFailure = true
                continue
            }

            // Player con playability distinto de OK (UNPLAYABLE/LOGIN_REQUIRED/...):
            // puede variar por cliente, así que se intenta el siguiente.
            if (endpoint == "player") {
                val playability = parsed.optJSONObject("playabilityStatus")
                val status = playability?.optString("status", "").orEmpty()
                if (status.isNotBlank() && status != "OK") {
                    val reason = playability?.optString("reason", "").orEmpty()
                    lastNonOkJson = parsed
                    lastError = "$status: $reason".trim()
                    sawNonBlockFailure = true
                    continue
                }
            }

            // Validación de stream (URL realmente descargable). Si falla, se rota al
            // siguiente cliente SIN registrar cooldown global: puede ser una URL
            // caducada/bloqueada de ese cliente o formato, no un bloqueo de YouTube.
            if (resultFilter != null) {
                val accepted = runCatching { resultFilter.invoke(parsed, spec) }.getOrDefault(false)
                if (!accepted) {
                    lastError = "Stream no reproducible (${spec.clientName})"
                    sawNonBlockFailure = true
                    continue
                }
            }

            return InnerTubeCallResult(
                json = parsed,
                httpCode = response.statusCode,
                clientName = spec.clientName,
                attempts = attemptCount
            )
        }

        // Todos los clientes fallaron. Solo se registra cooldown global si TODOS
        // fallaron por bloqueo/rate-limit real (sin fallos por URL/formato/config).
        if (lastBlockReason != null && !sawNonBlockFailure) {
            val duration = YouTubeBlockPolicy.parseRetryAfterMs(lastRetryAfter, lastRequestNow)
            recordCooldown(cooldownKey, duration, lastBlockReason, lastRequestNow)
            return InnerTubeCallResult(
                json = lastNonOkJson ?: lastParsed,
                httpCode = lastBlockHttp,
                error = lastBlockReason,
                blocked = true,
                clientName = lastClient,
                attempts = attemptCount
            )
        }

        return InnerTubeCallResult(
            json = lastNonOkJson,
            httpCode = lastHttp,
            error = lastError ?: "Sin clientes disponibles",
            clientName = lastClient,
            attempts = attemptCount
        )
    }

    private fun detectEmbeddedBlock(json: JSONObject, endpoint: String): String? {
        if (endpoint == "player") {
            val playability = json.optJSONObject("playabilityStatus")
            val status = playability?.optString("status", "").orEmpty()
            val reason = playability?.optString("reason", "").orEmpty()
            val combined = "$status $reason".trim()
            // LOGIN_REQUIRED aislado suele ser restricción de ese video (edad/región):
            // se rota al siguiente cliente sin intoxicar el cooldown global del player.
            if (isGlobalBlockSignal(combined)) return combined.ifBlank { "BLOCKED" }
            return null
        }
        val error = json.optJSONObject("error")
        if (error != null) {
            val status = error.optString("status", "")
            val message = error.optString("message", "")
            val combined = "$status $message".trim()
            if (isGlobalBlockSignal(combined) ||
                status == "UNAUTHENTICATED" ||
                (status == "PERMISSION_DENIED" && combined.contains("bot", ignoreCase = true))
            ) {
                return combined.ifBlank { "ERROR" }
            }
        }
        return null
    }

    private fun isGlobalBlockSignal(message: String): Boolean {
        val m = message.lowercase()
        if (m.isBlank()) return false
        val rateLimit = m.contains("429") || m.contains("403") ||
            m.contains("too many requests") || m.contains("rate limit") ||
            m.contains("unusual traffic") || m.contains("captcha")
        val botCheck = m.contains("not a bot") || m.contains("no eres un bot") ||
            m.contains("confirm you're not a bot") || m.contains("confirma que no eres un bot")
        return rateLimit || botCheck
    }

    private fun recordCooldown(key: String, durationMs: Long, reason: String, nowMs: Long) {
        runCatching {
            SourceChainConfig.setCooldown(key, durationMs, reason, nowMs)
            AppLog.w(TAG, "Cooldown InnerTube $key (${durationMs / 1000}s): $reason")
        }
    }
}

private val CONFIG_FORMAT_HTTP_CODES = setOf(400, 404, 405, 415, 422)
