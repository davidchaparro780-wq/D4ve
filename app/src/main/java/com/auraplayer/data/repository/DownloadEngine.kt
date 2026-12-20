package com.auraplayer.data.repository

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

sealed class DownloadStatus {
    object Idle : DownloadStatus()
    data class Downloading(val progress: Int) : DownloadStatus()
    object Tagging : DownloadStatus()
    object Completed : DownloadStatus()
    data class Error(val message: String) : DownloadStatus()
}

class DownloadEngine(
    private val context: Context,
    private val coverArtManager: CoverArtManager,
    private val lyricsManager: LyricsManager,
    val youtubeRepo: YouTubeMusicRepository = YouTubeMusicRepository(),
    val altRepo: AlternativeMusicRepository = AlternativeMusicRepository(),
    private val ccMixterRepo: CcMixterRepository = CcMixterRepository(),
    private val deezerRepo: DeezerFallbackRepository = DeezerFallbackRepository()
) {
    // Costuras internas de testabilidad (sin efecto en producción).
    internal var streamResolverOverride: (suspend (String) -> String?)? = null
    internal var fallbackUrlResolverOverride: (suspend (String, String) -> String?)? = null
    internal var openFallbackResolverOverride: (suspend (String, String) -> OnlineTrack?)? = null
    internal var jamendoFallbackResolverOverride: (suspend (String, String) -> OnlineTrack?)? = null
    internal var ccMixterFallbackResolverOverride: (suspend (String, String) -> OnlineTrack?)? = null
    internal var deezerPreviewResolverOverride: ((String, String) -> String?)? = null
    internal var lyricsFetcher: suspend (MediaModel) -> Unit = { lyricsManager.getLyrics(it) }
    internal var downloadDirectoryOverride: File? = null

    private suspend fun resolveYouTubeStream(videoId: String): String? =
        streamResolverOverride?.invoke(videoId) ?: youtubeRepo.resolveAudioStream(videoId)

    private suspend fun resolveFallbackAudioUrl(artist: String, title: String): String? =
        fallbackUrlResolverOverride?.invoke(artist, title) ?: searchFallbackAudioUrl(artist, title)

    companion object {
        private const val TAG = "DownloadEngine"
        private const val CHANNEL_COMPLETED_ID = "dave_downloads_channel"
        private const val CHANNEL_PROGRESS_ID = "dave_active_downloads_channel"
    }

    var onUpdateNeeded: (() -> Unit)? = null
    var onDownloadCompleted: ((OnlineTrack) -> Unit)? = null

    init {
        youtubeRepo.onYouTubeApiChangedDetected = {
            onUpdateNeeded?.invoke()
        }
    }

    private val _downloadStates = MutableStateFlow<Map<String, DownloadStatus>>(emptyMap())
    val downloadStates: StateFlow<Map<String, DownloadStatus>> = _downloadStates.asStateFlow()

    private val _trackRegistry = MutableStateFlow<Map<String, OnlineTrack>>(emptyMap())
    val trackRegistry: StateFlow<Map<String, OnlineTrack>> = _trackRegistry.asStateFlow()

    private val registryPrefs = context.getSharedPreferences("dave_download_registry", Context.MODE_PRIVATE)

    init {
        loadPersistedRegistry()
    }

    private fun loadPersistedRegistry() {
        try {
            val raw = registryPrefs.getString("entries", null) ?: return
            val arr = JSONArray(raw)
            val tracks = mutableMapOf<String, OnlineTrack>()
            val states = mutableMapOf<String, DownloadStatus>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val key = obj.optString("key", "")
                if (key.isBlank()) continue
                tracks[key] = OnlineTrack(
                    id = obj.optString("id", key),
                    title = obj.optString("title", "Canción"),
                    artist = obj.optString("artist", "Artista"),
                    album = obj.optString("album", ""),
                    durationSec = obj.optInt("durationSec", 0),
                    audioUrl = obj.optString("audioUrl", ""),
                    coverUrl = obj.optString("coverUrl", ""),
                    format = obj.optString("format", "MP3"),
                    bitrateKbps = obj.optInt("bitrateKbps", 320),
                    source = obj.optString("source", "DaVE"),
                    isDownloadable = obj.optBoolean("isDownloadable", true)
                )
                when (obj.optString("status", "")) {
                    "completed" -> states[key] = DownloadStatus.Completed
                    "error" -> states[key] = DownloadStatus.Error(obj.optString("errorMsg", "Error desconocido"))
                }
            }
            if (tracks.isNotEmpty()) {
                _trackRegistry.value = tracks
                _downloadStates.value = _downloadStates.value + states
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo restaurar el historial de descargas", e)
        }
    }

    private fun persistRegistry() {
        try {
            val arr = JSONArray()
            _trackRegistry.value.forEach { (key, track) ->
                if (arr.length() >= 100) return@forEach
                val status = _downloadStates.value[key]
                val statusLabel = when (status) {
                    is DownloadStatus.Completed -> "completed"
                    is DownloadStatus.Error -> "error"
                    else -> return@forEach
                }
                arr.put(
                    JSONObject().apply {
                        put("key", key)
                        put("id", track.id)
                        put("title", track.title)
                        put("artist", track.artist)
                        put("album", track.album)
                        put("durationSec", track.durationSec)
                        put("audioUrl", track.audioUrl)
                        put("coverUrl", track.coverUrl)
                        put("format", track.format)
                        put("bitrateKbps", track.bitrateKbps)
                        put("source", track.source)
                        put("status", statusLabel)
                        if (status is DownloadStatus.Error) put("errorMsg", status.message)
                    }
                )
            }
            registryPrefs.edit().putString("entries", arr.toString()).apply()
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo guardar el historial de descargas", e)
        }
    }

    fun getStatus(trackId: String): DownloadStatus {
        return _downloadStates.value[trackId] ?: DownloadStatus.Idle
    }

    fun removeEntry(key: String) {
        val currentStates = _downloadStates.value.toMutableMap()
        currentStates.remove(key)
        _downloadStates.value = currentStates

        val currentRegistry = _trackRegistry.value.toMutableMap()
        currentRegistry.remove(key)
        _trackRegistry.value = currentRegistry

        persistRegistry()
    }

    fun clearCompleted() {
        val currentStates = _downloadStates.value.toMutableMap()
        val currentRegistry = _trackRegistry.value.toMutableMap()

        val keysToRemove = currentStates.filter { it.value is DownloadStatus.Completed }.keys
        keysToRemove.forEach { key ->
            currentStates.remove(key)
            currentRegistry.remove(key)
        }

        _downloadStates.value = currentStates
        _trackRegistry.value = currentRegistry
        persistRegistry()
    }

    /**
     * Downloads an entire playlist or album batch sequentially in background with live progress.
     */
    suspend fun downloadBatch(
        tracks: List<OnlineTrack>,
        onProgress: (completed: Int, total: Int, currentTitle: String) -> Unit = { _, _, _ -> },
        onAllCompleted: () -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        val downloadable = tracks.filter { it.isDownloadable }
        var done = 0
        val total = downloadable.size

        for (track in tracks) {
            _trackRegistry.value = _trackRegistry.value + (track.id to track)
        }

        val peerJobs = withContext(Dispatchers.Main) {
            SoulseekHub.attach(context, this@DownloadEngine)
            downloadable.filter { it.audioUrl.startsWith("slsk://") }
                .associate { it.id to SoulseekHub.enqueue(it) }
        }
        for (track in downloadable) {
            onProgress(done, total, track.title)
            val peerJob = peerJobs[track.id]
            if (peerJob != null) {
                peerJob.await()
                onProgress(++done, total, track.title)
                continue
            }
            try {
                downloadTrack(
                    track = track,
                    onComplete = {
                        done++
                        onProgress(done, total, track.title)
                    },
                    onError = {
                        done++
                        onProgress(done, total, track.title)
                    }
                )
            } catch (_: Exception) {
                done++
                onProgress(done, total, track.title)
            }
        }
        withContext(Dispatchers.Main) {
            onAllCompleted()
        }
    }

    suspend fun downloadTrack(
        track: OnlineTrack,
        onComplete: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        if (track.audioUrl.startsWith("slsk://")) {
            withContext(Dispatchers.Main) {
                SoulseekHub.attach(context, this@DownloadEngine)
                val error = SoulseekHub.enqueue(track).await()
                if (error == null) onComplete?.invoke() else onError?.invoke(error)
            }
            return@withContext
        }
        _trackRegistry.value = _trackRegistry.value + (track.id to track)
        updateState(track.id, DownloadStatus.Downloading(0))

        try {
            val safeArtist = sanitize(track.artist).ifBlank { "DaVE Artist" }
            val safeTitle = sanitize(track.title).ifBlank { "DaVE Song" }

            // Respect creator download permission on Audius tracks
            if ((track.source == "Audius" || track.id.startsWith("au_")) && !track.isDownloadable) {
                throw IllegalStateException("El creador en Audius no habilitó descargas para esta pista. Puedes reproducirla en streaming.")
            }

            // 1. Resolve direct stream URL — skip if already resolved to a direct stream
            var resolvedAudioUrl = track.audioUrl
            if (track.id.startsWith("au_")) {
                resolvedAudioUrl = AlternativeMusicRepository.getAudiusStreamUrl(track.id)
            }

            // If the track is from Deezer or has a 30s preview CDN, upgrade via open downloadable sources or YouTube when available
            val isDeezerPreview = track.source != "Soulseek" && (resolvedAudioUrl.contains("dzcdn.net", ignoreCase = true) ||
                resolvedAudioUrl.contains("cdns-preview-", ignoreCase = true) ||
                resolvedAudioUrl.contains("cdnt-preview", ignoreCase = true) ||
                track.source == "Deezer")

            if (isDeezerPreview) {
                try {
                    val openMatch = altRepo.searchAndResolveFullTrack(track.artist, track.title, requireDownloadable = true)
                    if (openMatch != null && openMatch.audioUrl.isNotBlank()) {
                        resolvedAudioUrl = openMatch.audioUrl
                        AppLog.d(TAG, "Preview de Deezer actualizado a pista abierta ${openMatch.source} para ${track.title}")
                    } else if (!youtubeRepo.isInCooldown("youtube_search") && !youtubeRepo.isInCooldown("youtube_player")) {
                        val ytMatches = youtubeRepo.searchYouTube("${track.artist} ${track.title}")
                        val bestYt = ytMatches.firstOrNull()
                        if (bestYt != null) {
                            val videoId = bestYt.id.removePrefix("yt_")
                            val fullStream = resolveYouTubeStream(videoId)
                            if (!fullStream.isNullOrBlank()) {
                                resolvedAudioUrl = fullStream
                                AppLog.d(TAG, "Preview de Deezer actualizado a stream HQ de YouTube para ${track.title}")
                            }
                        }
                    }
                } catch (e: Exception) {
                    AppLog.w(TAG, "No se pudo actualizar el preview de Deezer: ${e.message}", e)
                }
            }

            val isAlreadyDirectStream = resolvedAudioUrl.contains("googlevideo.com", ignoreCase = true) ||
                resolvedAudioUrl.contains("api.audius.co", ignoreCase = true) ||
                resolvedAudioUrl.contains("jamendo.com", ignoreCase = true) ||
                resolvedAudioUrl.contains("tikwm.com", ignoreCase = true) ||
                resolvedAudioUrl.contains("archive.org", ignoreCase = true) ||
                CcMixterRepository.isCcMixterUrl(resolvedAudioUrl) ||
                track.id.startsWith("cc_")

            val needsYouTubeResolution = !isAlreadyDirectStream && (
                resolvedAudioUrl.contains("youtube.com/watch", ignoreCase = true) ||
                resolvedAudioUrl.contains("youtu.be/", ignoreCase = true) ||
                resolvedAudioUrl.contains("music.youtube.com", ignoreCase = true))

            if (needsYouTubeResolution) {
                AppLog.d(TAG, "URL de YouTube detectada, resolviendo stream para: ${track.title}")
                val videoId = when {
                    track.id.startsWith("yt_") -> track.id.removePrefix("yt_")
                    resolvedAudioUrl.contains("v=") -> resolvedAudioUrl.substringAfter("v=").substringBefore("&")
                    resolvedAudioUrl.contains("youtu.be/") -> resolvedAudioUrl.substringAfter("youtu.be/").substringBefore("?")
                    else -> ""
                }

                var directUrl: String? = null
                if (videoId.isNotBlank()) {
                    directUrl = resolveYouTubeStream(videoId)
                }
                if (directUrl.isNullOrBlank()) {
                    directUrl = resolveFallbackAudioUrl(track.artist, track.title)
                }
                if (directUrl.isNullOrBlank()) {
                    val msg = if (youtubeRepo.lastBlockReason != null) {
                        YouTubeMusicRepository.formatUserFriendlyBlockMessage(youtubeRepo.lastBlockReason)
                    } else {
                        "No se pudo obtener el audio. Verifica tu conexión o intenta con Audius, Jamendo o Archive."
                    }
                    throw IllegalStateException(msg)
                }
                resolvedAudioUrl = directUrl
            } else if (isAlreadyDirectStream) {
                AppLog.d(TAG, "La URL ya es un stream directo, se omite re-resolución: ${resolvedAudioUrl.take(80)}...")
            }

            // 2. Download with retry (max 3 attempts for network / 403 anti-block recovery)
            var lastException: Exception? = null
            for (attempt in 1..3) {
                try {
                    if (resolvedAudioUrl.startsWith("slsk://") || resolvedAudioUrl.startsWith("slskd://")) {
                        performSoulseekDownload(resolvedAudioUrl, track, safeArtist, safeTitle)
                    } else {
                        performDownload(resolvedAudioUrl, track, safeArtist, safeTitle)
                    }

                    if (resolvedAudioUrl.startsWith("slsk://") || resolvedAudioUrl.startsWith("slskd://")) {
                        SourceChainConfig.recordSourceUsed("Soulseek")
                    } else {
                        SourceChainConfig.recordSourceUsed(SourceChainConfig.detectSourceForUrl(resolvedAudioUrl, track.source))
                    }
                    updateState(track.id, DownloadStatus.Completed)
                    cancelProgressNotification(track.id)
                    showDownloadCompletedNotification(track.title, track.artist)
                    onDownloadCompleted?.invoke(track)
                    withContext(Dispatchers.Main) {
                        onComplete?.invoke()
                    }
                    return@withContext // SUCCESS - exit
                } catch (e: Exception) {
                    if (track.source == "Soulseek") throw e
                    lastException = e
                    AppLog.w(TAG, "Intento de descarga $attempt falló: ${e.message}", e)

                    // On failure (403 / 429 / 410 / connection errors), avoid hammering blocked YouTube endpoints; fall back to open sources
                    if (attempt < 3 && (track.source == "YouTube" || track.id.startsWith("yt_") || resolvedAudioUrl.contains("googlevideo.com"))) {
                        val isBlockedOrRateLimited = YouTubeMusicRepository.isBotBlockOrRateLimit(e.message)
                        if (isBlockedOrRateLimited) {
                            youtubeRepo.recordCooldown("youtube_player", YouTubeMusicRepository.RATE_LIMIT_COOLDOWN_MS, e.message ?: "HTTP 403/429")
                            val altUrl = resolveFallbackAudioUrl(track.artist, track.title)
                            if (!altUrl.isNullOrBlank() && altUrl != resolvedAudioUrl) {
                                resolvedAudioUrl = altUrl
                                AppLog.d(TAG, "YouTube limitado/bloqueado; usando fuente alternativa abierta para reintento ${attempt + 1}")
                                continue
                            }
                            break
                        }
                        val videoId = if (track.id.startsWith("yt_")) {
                            track.id.removePrefix("yt_")
                        } else if (resolvedAudioUrl.contains("v=")) {
                            resolvedAudioUrl.substringAfter("v=").substringBefore("&")
                        } else {
                            ""
                        }
                        if (videoId.isNotBlank() && !youtubeRepo.isInCooldown("youtube_player")) {
                            val freshUrl = resolveYouTubeStream(videoId)
                            if (!freshUrl.isNullOrBlank() && freshUrl != resolvedAudioUrl) {
                                resolvedAudioUrl = freshUrl
                                AppLog.d(TAG, "Stream de audio re-resuelto exitosamente para intento ${attempt + 1}")
                                continue
                            }
                        }
                        val altUrl = resolveFallbackAudioUrl(track.artist, track.title)
                        if (!altUrl.isNullOrBlank() && altUrl != resolvedAudioUrl) {
                            resolvedAudioUrl = altUrl
                            AppLog.d(TAG, "Usando alternativa abierta/ccMixter/Deezer para el reintento ${attempt + 1}")
                            continue
                        }
                    }
                }
            }

            // All attempts failed
            throw lastException ?: IllegalStateException("Error de descarga desconocido")

        } catch (e: Exception) {
            AppLog.e(TAG, "No se pudo descargar la canción ${track.title}", e)
            val userMsg = when {
                YouTubeMusicRepository.isBotBlockOrRateLimit(e.message) ->
                    YouTubeMusicRepository.formatUserFriendlyBlockMessage(e.message)
                e.message?.contains("410") == true -> "El enlace de audio expiró. Intenta de nuevo."
                e.message?.contains("timeout", ignoreCase = true) == true -> "Tiempo agotado. Verifica tu conexión."
                e.message?.contains("audio", ignoreCase = true) == true -> e.localizedMessage ?: "Error de audio"
                else -> e.localizedMessage ?: "Error de descarga"
            }
            cancelProgressNotification(track.id)
            updateState(track.id, DownloadStatus.Error(userMsg))
            withContext(Dispatchers.Main) {
                onError?.invoke(userMsg)
            }
        }
    }

    internal fun soulseekProgress(track: OnlineTrack, percent: Int) {
        updateState(track.id, DownloadStatus.Downloading(percent))
    }

    internal fun soulseekPaused(track: OnlineTrack) {
        updateState(track.id, DownloadStatus.Error("Reanudar desde Soulseek → Cola"))
    }

    internal suspend fun publishPeerFile(track: OnlineTrack, file: File) {
        performSoulseekDownload(track.audioUrl, track, sanitize(track.artist), sanitize(track.title), file)
        _trackRegistry.value = _trackRegistry.value + (track.id to track)
        updateState(track.id, DownloadStatus.Completed)
        runCatching { showDownloadCompletedNotification(track.title, track.artist) }
        runCatching { onDownloadCompleted?.invoke(track) }
    }

    private suspend fun performSoulseekDownload(
        audioUrl: String,
        track: OnlineTrack,
        safeArtist: String,
        safeTitle: String,
        ready: File? = null
    ) {
        val ext = track.format.lowercase().let {
            if (it in setOf("flac", "mp3", "m4a", "ogg", "opus", "wav", "aac", "alac")) it else "mp3"
        }
        val mimeType = when (ext) {
            "flac" -> "audio/flac"
            "m4a", "alac" -> "audio/mp4"
            "aac" -> "audio/aac"
            "ogg", "opus" -> "audio/ogg"
            "wav" -> "audio/wav"
            else -> "audio/mpeg"
        }
        val safeFileName = "${safeArtist} - ${safeTitle}.$ext"
        val soulseekRepo = SoulseekRepository.getInstance(context)
        var lastPercent = -1
        val onProgress: (Long, Long) -> Unit = progress@{ dl, total ->
            val pct = if (total > 0L) (dl * 100.0 / total).toInt().coerceIn(0, 100) else 0
            if (pct == lastPercent) return@progress
            lastPercent = pct
            updateState(track.id, DownloadStatus.Downloading(pct))
            showProgressNotification(track.id, track.title, track.artist, pct, isIndeterminate = total <= 0L)
        }

        suspend fun writeAudio(out: OutputStream): Boolean {
            if (ready == null) return soulseekRepo.downloadTrackToStream(audioUrl, out, onProgress)
            return ready.inputStream().use { it.copyTo(out) } == ready.length()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, safeFileName)
                put(MediaStore.Audio.Media.TITLE, track.title)
                put(MediaStore.Audio.Media.ARTIST, track.artist)
                put(MediaStore.Audio.Media.ALBUM, track.album)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/DaVEPlayer")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("No se pudo crear archivo en MediaStore")
            try {
                val ok = context.contentResolver.openOutputStream(uri)?.use { out ->
                    writeAudio(out)
                } ?: false
                if (!ok) {
                    try { context.contentResolver.delete(uri, null, null) } catch (_: Exception) {}
                    throw IllegalStateException("El peer de Soulseek no respondió o rechazó la descarga")
                }
                val updateValues = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                check(context.contentResolver.update(uri, updateValues, null, null) == 1)
            } catch (e: Exception) {
                try { context.contentResolver.delete(uri, null, null) } catch (_: Exception) {}
                throw e
            }
        } else {
            val publicMusicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "DaVEPlayer")
            val targetDir = if (publicMusicDir.exists() || publicMusicDir.mkdirs()) publicMusicDir
            else File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "DaVEPlayer").apply { mkdirs() }
            val targetFile = VaultFiles.reserve(targetDir, safeFileName)
            try {
                check(FileOutputStream(targetFile).use { out ->
                    writeAudio(out)
                }) { "No se completó la descarga de Soulseek" }
            } catch (e: Exception) {
                targetFile.delete()
                throw e
            }
            MediaScannerConnection.scanFile(context, arrayOf(targetFile.absolutePath), arrayOf(mimeType), null)
        }
    }

    private suspend fun performDownload(
        audioUrl: String,
        track: OnlineTrack,
        safeArtist: String,
        safeTitle: String
    ) {
        // Establish HTTP connection with multi-redirect support (CDNs, Storage)
        var currentUrl = audioUrl
        var connection: HttpURLConnection
        var redirectCount = 0
        var useRangeHeader = true

        while (true) {
            val url = URL(currentUrl)
            val isGoogleVideo = currentUrl.contains("googlevideo.com", ignoreCase = true)
            val ua = when {
                isGoogleVideo && currentUrl.contains("c=ANDROID_VR", ignoreCase = true) ->
                    "Mozilla/5.0 (Linux; Android 12; Quest 3) AppleWebKit/537.36"
                isGoogleVideo && currentUrl.contains("c=VISIONOS", ignoreCase = true) ->
                    "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3 Safari/605.1.15"
                isGoogleVideo && currentUrl.contains("c=ANDROID", ignoreCase = true) ->
                    YouTubeMusicRepository.ANDROID_USER_AGENT
                isGoogleVideo && currentUrl.contains("c=IOS", ignoreCase = true) ->
                    YouTubeMusicRepository.IOS_USER_AGENT
                isGoogleVideo && currentUrl.contains("c=TVHTML5", ignoreCase = true) ->
                    "Mozilla/5.0 (SMART-TV; Linux; Tizen 5.0) AppleWebKit/538.1 (KHTML, like Gecko) Version/5.0 TV Safari/538.1"
                isGoogleVideo ->
                    YouTubeMusicRepository.ANDROID_USER_AGENT
                else ->
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
            }

            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 25000
                readTimeout = 30000
                requestMethod = "GET"
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", ua)
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                setRequestProperty("Accept-Encoding", "identity;q=1, *;q=0")
                setRequestProperty("Connection", "keep-alive")
                CcMixterRepository.requestHeadersFor(currentUrl).forEach { (header, value) ->
                    setRequestProperty(header, value)
                }
                if (useRangeHeader) {
                    // Range header helps resume and tells server we want the full body
                    setRequestProperty("Range", "bytes=0-")
                }
            }
            val code = connection.responseCode
            if ((code in 301..303 || code == 307 || code == 308) && redirectCount < 8) {
                val newLocation = connection.getHeaderField("Location")
                if (!newLocation.isNullOrBlank()) {
                    currentUrl = newLocation
                    redirectCount++
                    connection.disconnect()
                    continue
                }
            }
            if ((code == 403 || code == 416) && useRangeHeader) {
                useRangeHeader = false
                connection.disconnect()
                continue
            }
            break
        }

        val responseCode = connection.responseCode
        if (responseCode !in 200..299) {
            connection.disconnect()
            throw IllegalStateException("Servidor respondió con código $responseCode")
        }

        val rawContentType = connection.contentType?.lowercase() ?: ""
        if (rawContentType.contains("text/html")) {
            connection.disconnect()
            throw IllegalStateException("La URL no contiene un archivo de audio válido")
        }

        val isMp4 = rawContentType.contains("mp4") ||
                    rawContentType.contains("m4a") ||
                    rawContentType.contains("aac") ||
                    currentUrl.contains("mime=audio%2fmp4", ignoreCase = true) ||
                    currentUrl.contains("mime=audio/mp4", ignoreCase = true) ||
                    currentUrl.contains("mime=video%2fmp4", ignoreCase = true) ||
                    currentUrl.contains("mime=video/mp4", ignoreCase = true) ||
                    currentUrl.contains(".m4a", ignoreCase = true) ||
                    currentUrl.contains(".mp4", ignoreCase = true)

        val isWebm = rawContentType.contains("webm") ||
                     rawContentType.contains("opus") ||
                     rawContentType.contains("ogg") ||
                     currentUrl.contains("mime=audio%2fwebm", ignoreCase = true) ||
                     currentUrl.contains("mime=audio/webm", ignoreCase = true) ||
                     currentUrl.contains(".opus", ignoreCase = true) ||
                     currentUrl.contains(".webm", ignoreCase = true)

        val extension = when {
            isMp4 -> ".m4a"
            isWebm -> ".opus"
            else -> ".mp3"
        }

        val mimeType = when {
            isMp4 -> "audio/mp4"
            isWebm -> "audio/ogg"
            else -> "audio/mpeg"
        }

        val safeFileName = "$safeArtist - $safeTitle$extension"
        // Use content-length header; fallback to -1 if unknown (chunked transfer)
        val contentLength = connection.getHeaderField("Content-Length")?.toLongOrNull()?.toInt() ?: connection.contentLength
        val inputStream = connection.inputStream

        var savedFileUri: Uri? = null
        var savedFilePath: String? = null

        // Write file using MediaStore on Android 10+ (Scoped Storage safe)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                // First, delete any existing file with the same name to prevent conflicts
                val selection = "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} = ?"
                val selectionArgs = arrayOf(safeFileName, "Music/DaVEPlayer/")
                try {
                    context.contentResolver.delete(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, selection, selectionArgs)
                } catch (e: Exception) { AppLog.d(TAG, "No se pudo borrar el archivo existente en MediaStore antes de insertar", e) }

                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, safeFileName)
                    put(MediaStore.Audio.Media.TITLE, track.title)
                    put(MediaStore.Audio.Media.ARTIST, track.artist)
                    put(MediaStore.Audio.Media.ALBUM, track.album)
                    put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/DaVEPlayer")
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                var pendingUri: Uri? = null
                try {
                    val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                    pendingUri = uri
                    if (uri != null) {
                        context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                            streamWithProgress(inputStream, outputStream, contentLength, track.id, track.title, track.artist)
                        }
                        val updateValues = ContentValues().apply {
                            put(MediaStore.Audio.Media.IS_PENDING, 0)
                        }
                        context.contentResolver.update(uri, updateValues, null, null)
                        savedFileUri = uri
                        try {
                            val audioFullPath = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "DaVEPlayer/$safeFileName").absolutePath
                            MediaScannerConnection.scanFile(context, arrayOf(audioFullPath), arrayOf(mimeType), null)
                        } catch (_: Exception) {}
                    }
                } catch (e: Exception) {
                    AppLog.e(TAG, "Escritura en MediaStore falló: ${e.message}", e)
                    pendingUri?.let {
                        try { context.contentResolver.delete(it, null, null) } catch (_: Exception) {}
                    }
                    throw e
                }
            } catch (e: Exception) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    throw e
                }
                savedFileUri = null
            }
        }

        // Fallback for Android 9 or below
        if (savedFileUri == null) {
            val targetDir = downloadDirectoryOverride?.apply { if (!exists()) mkdirs() } ?: run {
                val publicMusicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "DaVEPlayer")
                if (publicMusicDir.exists() || publicMusicDir.mkdirs()) {
                    publicMusicDir
                } else {
                    File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "DaVEPlayer").apply { mkdirs() }
                }
            }
            val targetFile = File(targetDir, safeFileName)
            savedFilePath = targetFile.absolutePath
            savedFileUri = Uri.fromFile(targetFile)

            try {
                FileOutputStream(targetFile).use { outputStream ->
                    streamWithProgress(inputStream, outputStream, contentLength, track.id, track.title, track.artist)
                }
            } catch (e: Exception) {
                try { targetFile.delete() } catch (_: Exception) {}
                throw e
            }

            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetFile.absolutePath),
                arrayOf(mimeType),
                null
            )
        }

        try {
            inputStream.close()
        } catch (e: Exception) { AppLog.d(TAG, "No se pudo cerrar el flujo de entrada de la descarga", e) }
        try {
            connection.disconnect()
        } catch (e: Exception) { AppLog.d(TAG, "No se pudo cerrar la conexión HTTP de la descarga", e) }

        updateState(track.id, DownloadStatus.Tagging)
        showProgressNotification(track.id, track.title, "Etiquetando metadatos...", 100, isIndeterminate = true)

        // Save Cover Art locally for instant offline display
        if (track.coverUrl.isNotBlank()) {
            val mediaStoreId = savedFileUri?.lastPathSegment?.toLongOrNull()
            downloadCoverArt(track.artist, track.title, track.coverUrl, mediaStoreId, safeFileName)
        }

        // Pre-cache synced lyrics if available
        val mediaUri = savedFileUri
        if (mediaUri != null) {
            val dummyMedia = MediaModel(
                id = System.currentTimeMillis(),
                title = track.title,
                artist = track.artist,
                album = track.album,
                duration = track.durationSec * 1000L,
                uri = mediaUri,
                artworkUri = if (track.coverUrl.isNotBlank()) Uri.parse(track.coverUrl) else null,
                path = savedFilePath ?: "",
                size = 0L
            )
            try {
                lyricsFetcher(dummyMedia)
            } catch (e: Exception) { AppLog.d(TAG, "No se pudo pre-cachear la letra de la canción", e) }
        }
    }

    private suspend fun searchFallbackAudioUrl(artist: String, title: String): String? {
        val jamendoClient = JamendoSearchClient(logTag = TAG)
        val resolver = DownloadFallbackResolver(
            openTrackProvider = { a, t ->
                val override = openFallbackResolverOverride
                if (override != null) {
                    override(a, t)
                } else {
                    altRepo.searchAndResolveFullTrack(a, t, requireDownloadable = true)
                }
            },
            jamendoProvider = { a, t ->
                val override = jamendoFallbackResolverOverride
                if (override != null) {
                    override(a, t)
                } else {
                    jamendoClient.search("$a $t", isTrending = false)
                        .firstOrNull { it.isDownloadable && it.audioUrl.isNotBlank() }
                }
            },
            ccMixterProvider = { a, t ->
                val override = ccMixterFallbackResolverOverride
                if (override != null) {
                    override(a, t)
                } else {
                    ccMixterRepo.searchTracks("$a $t", limit = 3)
                        .firstOrNull { it.isDownloadable && it.audioUrl.isNotBlank() }
                }
            },
            deezerPreviewProvider = { a, t ->
                val override = deezerPreviewResolverOverride
                if (override != null) {
                    override(a, t)
                } else {
                    deezerRepo.fetchFreshPreview(a, t)
                }
            },
            tag = TAG
        )
        return resolver.resolve(artist, title)?.url
    }

    private fun streamWithProgress(
        inputStream: java.io.InputStream,
        outputStream: OutputStream,
        contentLength: Int,
        trackId: String,
        title: String = "",
        subtitle: String = ""
    ) {
        val bufferedIn = if (inputStream is java.io.BufferedInputStream) inputStream else java.io.BufferedInputStream(inputStream, 65536)
        val bufferedOut = if (outputStream is java.io.BufferedOutputStream) outputStream else java.io.BufferedOutputStream(outputStream, 65536)
        val buffer = ByteArray(65536) // 64KB high-speed download buffer
        var bytesRead: Int
        var totalBytesRead = 0L
        var lastReportedProgress = -1
        var lastNotifProgress = -1

        if (title.isNotBlank()) {
            showProgressNotification(trackId, title, subtitle, 0, isIndeterminate = contentLength <= 0)
        }

        while (bufferedIn.read(buffer).also { bytesRead = it } != -1) {
            bufferedOut.write(buffer, 0, bytesRead)
            totalBytesRead += bytesRead
            if (contentLength > 0) {
                val progress = ((totalBytesRead * 100) / contentLength).toInt().coerceIn(0, 99)
                if (progress != lastReportedProgress) {
                    lastReportedProgress = progress
                    updateState(trackId, DownloadStatus.Downloading(progress))
                    if (progress - lastNotifProgress >= 4 || progress >= 99) {
                        lastNotifProgress = progress
                        if (title.isNotBlank()) {
                            showProgressNotification(trackId, title, subtitle, progress, false)
                        }
                    }
                }
            }
        }
        bufferedOut.flush()
    }

    private fun downloadCoverArt(artist: String, title: String, coverUrl: String, mediaStoreId: Long? = null, safeFileName: String? = null) {
        try {
            val coversDir = File(context.filesDir, "covers").apply { if (!exists()) mkdirs() }
            val cleanKey = sanitize("${artist}_${title}")
            val namedFile = File(coversDir, "$cleanKey.jpg")

            val conn = URL(coverUrl).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            if (conn.responseCode == 200) {
                val bytes = conn.inputStream.use { it.readBytes() }
                if (bytes.isNotEmpty()) {
                    FileOutputStream(namedFile).use { it.write(bytes) }
                    
                    val titleFile = File(coversDir, "${sanitize(title)}.jpg")
                    FileOutputStream(titleFile).use { it.write(bytes) }

                    if (mediaStoreId != null && mediaStoreId > 0) {
                        val idFile = File(coversDir, "$mediaStoreId.jpg")
                        FileOutputStream(idFile).use { it.write(bytes) }
                    }

                    if (!safeFileName.isNullOrBlank()) {
                        val safeNameNoExt = safeFileName.substringBeforeLast(".")
                        val safeFile = File(coversDir, "${sanitize(safeNameNoExt)}.jpg")
                        FileOutputStream(safeFile).use { it.write(bytes) }

                        val directFile = File(coversDir, "$safeNameNoExt.jpg")
                        FileOutputStream(directFile).use { it.write(bytes) }
                    }

                    // Register persistently in CoverArtManager
                    CoverArtManager(context).registerCover(
                        title = title,
                        artist = artist,
                        fileName = safeFileName ?: "",
                        coverBytes = bytes
                    )
                }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo descargar la carátula durante la descarga", e)
        }
    }

    /**
     * Downloads a full video MP4 (video + audio muxed) to Movies/DaVEPlayer gallery with progress.
     * Supports modern YouTube adaptive MP4+M4A streams via lossless Android MediaMuxer.
     */
    suspend fun downloadVideo(
        track: OnlineTrack,
        onComplete: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        _trackRegistry.value = _trackRegistry.value + ("vid_${track.id}" to track)
        val downloadId = "vid_${track.id}"
        updateState(downloadId, DownloadStatus.Downloading(0))

        try {
            var videoId = when {
                track.id.startsWith("yt_") -> track.id.removePrefix("yt_")
                track.audioUrl.contains("v=") -> track.audioUrl.substringAfter("v=").substringBefore("&").substringBefore("#")
                track.audioUrl.contains("youtu.be/") -> track.audioUrl.substringAfter("youtu.be/").substringBefore("?").substringBefore("#")
                track.audioUrl.contains("/shorts/") -> track.audioUrl.substringAfter("/shorts/").substringBefore("?").substringBefore("#")
                else -> ""
            }

            if (videoId.isBlank() && !track.audioUrl.contains(".mp4", ignoreCase = true)) {
                val query = "${track.artist} ${track.title}".trim()
                if (query.isNotBlank()) {
                    val fallbackBest = youtubeRepo.searchYouTube(query).firstOrNull()
                    videoId = fallbackBest?.id?.removePrefix("yt_").orEmpty()
                }
            }

            val safeTitle = sanitize(track.title).ifBlank { "DaVE_Video_${System.currentTimeMillis()}" }
            val fileName = "$safeTitle.mp4"

            // 1. Primary for YouTube: Adaptive video/mp4 (avc1) + audio/mp4 (m4a) muxed losslessly via MediaMuxer
            if (videoId.isNotBlank()) {
                val adaptivePair = youtubeRepo.resolveAdaptiveVideoAudioPair(videoId)
                if (adaptivePair != null) {
                    try {
                        AppLog.d(TAG, "Descargando y muxando MP4+M4A adaptativo (${adaptivePair.qualityLabel}) para ${track.title}")
                        downloadAndMuxAdaptiveVideo(adaptivePair, downloadId, fileName, track.title)
                        updateState(downloadId, DownloadStatus.Completed)
                        cancelProgressNotification(downloadId)
                        showDownloadCompletedNotification(track.title, "Video MP4")
                        onDownloadCompleted?.invoke(track)
                        withContext(Dispatchers.Main) { onComplete?.invoke() }
                        return@withContext
                    } catch (muxErr: Exception) {
                        AppLog.w(TAG, "Fallo en muxing adaptativo MP4+M4A, intentando stream directo muxed: ${muxErr.message}")
                    }
                }
            }

            // 2. Fallback: direct muxed MP4 stream (NewPipe / Invidious / Cobalt / direct .mp4 URL)
            var videoStreamUrl: String? = if (videoId.isNotBlank()) {
                youtubeRepo.resolveVideoStream(videoId)
            } else null

            if (videoStreamUrl.isNullOrBlank() && track.audioUrl.contains(".mp4", ignoreCase = true)) {
                videoStreamUrl = track.audioUrl
            }

            if (videoStreamUrl.isNullOrBlank()) {
                throw IllegalStateException("No se pudo obtener el stream de video MP4 de YouTube.")
            }

            var lastVideoException: Exception? = null
            for (attempt in 1..3) {
                try {
                    val currentVideoUrl = videoStreamUrl ?: throw IllegalStateException("No se pudo obtener el stream de video MP4 de YouTube.")
                    performVideoDownload(currentVideoUrl, downloadId, fileName, track.title)

                    updateState(downloadId, DownloadStatus.Completed)
                    cancelProgressNotification(downloadId)
                    showDownloadCompletedNotification(track.title, "Video MP4")
                    onDownloadCompleted?.invoke(track)
                    withContext(Dispatchers.Main) {
                        onComplete?.invoke()
                    }
                    return@withContext
                } catch (e: Exception) {
                    lastVideoException = e
                    AppLog.w(TAG, "Intento de descarga de video $attempt falló: ${e.message}", e)

                    if (attempt < 3 && videoId.isNotBlank()) {
                        val freshVideoUrl = if (attempt == 2) {
                            youtubeRepo.queryCobaltApi(videoId, isVideo = true) ?: youtubeRepo.resolveVideoStream(videoId)
                        } else {
                            youtubeRepo.resolveVideoStream(videoId)
                        }
                        if (!freshVideoUrl.isNullOrBlank() && freshVideoUrl != videoStreamUrl) {
                            videoStreamUrl = freshVideoUrl
                            continue
                        }
                    }
                }
            }
            throw lastVideoException ?: IllegalStateException("Error al descargar el video")
        } catch (e: Exception) {
            AppLog.e(TAG, "No se pudo descargar el video ${track.title}", e)
            val userMsg = e.localizedMessage ?: "Error al descargar el video"
            cancelProgressNotification(downloadId)
            updateState(downloadId, DownloadStatus.Error(userMsg))
            withContext(Dispatchers.Main) {
                onError?.invoke(userMsg)
            }
        }
    }

    private suspend fun downloadAndMuxAdaptiveVideo(
        pair: AdaptiveMediaPair,
        downloadId: String,
        fileName: String,
        videoTitle: String
    ) = withContext(Dispatchers.IO) {
        val stamp = System.currentTimeMillis()
        val tempVideo = File(context.cacheDir, "dave_v_$stamp.mp4")
        val tempAudio = File(context.cacheDir, "dave_a_$stamp.m4a")
        val tempMuxed = File(context.cacheDir, "dave_mux_$stamp.mp4")
        try {
            downloadRawToFile(pair.videoUrl, tempVideo, pair.userAgent, downloadId, videoTitle, "Video", 0, 55)
            downloadRawToFile(pair.audioUrl, tempAudio, pair.userAgent, downloadId, videoTitle, "Audio", 55, 85)
            updateState(downloadId, DownloadStatus.Downloading(88))
            showProgressNotification(downloadId, videoTitle, "Uniendo audio y video...", 88, isIndeterminate = true)

            muxMp4AndM4a(tempVideo, tempAudio, tempMuxed)
            check(tempMuxed.exists() && tempMuxed.length() > 1024L) { "El archivo MP4 combinado quedó vacío" }

            updateState(downloadId, DownloadStatus.Downloading(96))
            saveCompletedVideoFile(tempMuxed, fileName, videoTitle)
        } finally {
            runCatching { tempVideo.delete() }
            runCatching { tempAudio.delete() }
            runCatching { tempMuxed.delete() }
        }
    }

    private fun downloadRawToFile(
        rawUrl: String,
        dest: File,
        userAgent: String,
        downloadId: String,
        title: String,
        stageLabel: String,
        startPct: Int,
        endPct: Int
    ) {
        var currentUrl = rawUrl
        var redirects = 0
        var useRange = true
        var conn: HttpURLConnection
        while (true) {
            conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 25000
                readTimeout = 30000
                requestMethod = "GET"
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Accept-Encoding", "identity;q=1, *;q=0")
                if (useRange) setRequestProperty("Range", "bytes=0-")
            }
            val code = conn.responseCode
            if (code in 301..308 && code != 304 && redirects < 8) {
                val loc = conn.getHeaderField("Location")
                if (!loc.isNullOrBlank()) {
                    currentUrl = loc
                    redirects++
                    conn.disconnect()
                    continue
                }
            }
            if ((code == 403 || code == 416) && useRange) {
                useRange = false
                conn.disconnect()
                continue
            }
            break
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            conn.disconnect()
            throw IllegalStateException("Error HTTP $code descargando $stageLabel")
        }
        val totalBytes = conn.getHeaderField("Content-Length")?.toLongOrNull() ?: conn.contentLengthLong
        try {
            conn.inputStream.buffered(65536).use { input ->
                FileOutputStream(dest).buffered(65536).use { output ->
                    val buf = ByteArray(65536)
                    var read: Int
                    var downloaded = 0L
                    var lastPct = -1
                    while (input.read(buf).also { read = it } != -1) {
                        output.write(buf, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val ratio = (downloaded.toDouble() / totalBytes.toDouble()).coerceIn(0.0, 1.0)
                            val pct = startPct + (ratio * (endPct - startPct)).toInt()
                            if (pct != lastPct) {
                                lastPct = pct
                                updateState(downloadId, DownloadStatus.Downloading(pct))
                                if (pct % 5 == 0) showProgressNotification(downloadId, title, stageLabel, pct, false)
                            }
                        }
                    }
                    output.flush()
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun muxMp4AndM4a(videoFile: File, audioFile: File, outputFile: File) {
        val videoExtractor = android.media.MediaExtractor()
        val audioExtractor = android.media.MediaExtractor()
        var muxer: android.media.MediaMuxer? = null
        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            var videoTrackIndex = -1
            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                if (fmt.getString(android.media.MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    videoTrackIndex = i
                    break
                }
            }
            var audioTrackIndex = -1
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                if (fmt.getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    audioTrackIndex = i
                    break
                }
            }
            check(videoTrackIndex >= 0 && audioTrackIndex >= 0) { "No se encontraron pistas de video/audio compatibles" }

            videoExtractor.selectTrack(videoTrackIndex)
            audioExtractor.selectTrack(audioTrackIndex)

            muxer = android.media.MediaMuxer(outputFile.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxVideoTrack = muxer.addTrack(videoExtractor.getTrackFormat(videoTrackIndex))
            val muxAudioTrack = muxer.addTrack(audioExtractor.getTrackFormat(audioTrackIndex))
            muxer.start()

            val buffer = java.nio.ByteBuffer.allocate(1024 * 1024)
            val info = android.media.MediaCodec.BufferInfo()

            while (true) {
                info.size = videoExtractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                info.offset = 0
                info.presentationTimeUs = videoExtractor.sampleTime
                info.flags = if ((videoExtractor.sampleFlags and android.media.MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                muxer.writeSampleData(muxVideoTrack, buffer, info)
                videoExtractor.advance()
            }

            while (true) {
                info.size = audioExtractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                info.offset = 0
                info.presentationTimeUs = audioExtractor.sampleTime
                info.flags = if ((audioExtractor.sampleFlags and android.media.MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                muxer.writeSampleData(muxAudioTrack, buffer, info)
                audioExtractor.advance()
            }
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private fun saveCompletedVideoFile(sourceFile: File, fileName: String, videoTitle: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val selection = "${MediaStore.Video.Media.DISPLAY_NAME} = ? AND ${MediaStore.Video.Media.RELATIVE_PATH} = ?"
            val selectionArgs = arrayOf(fileName, "Movies/DaVEPlayer/")
            runCatching { context.contentResolver.delete(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, selection, selectionArgs) }
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.TITLE, videoTitle)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/DaVEPlayer")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().buffered(65536).use { it.copyTo(out) }
                    }
                    context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
                    val fullPath = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "DaVEPlayer/$fileName").absolutePath
                    MediaScannerConnection.scanFile(context, arrayOf(fullPath), arrayOf("video/mp4"), null)
                    return
                } catch (e: Exception) {
                    runCatching { context.contentResolver.delete(uri, null, null) }
                    AppLog.w(TAG, "Escritura de video combinado en MediaStore falló, usando almacenamiento directo: ${e.message}")
                }
            }
        }
        val publicMoviesDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "DaVEPlayer")
        val targetDir = if (publicMoviesDir.exists() || publicMoviesDir.mkdirs()) publicMoviesDir
        else File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "DaVEPlayer").apply { mkdirs() }
        val targetFile = File(targetDir, fileName)
        sourceFile.copyTo(targetFile, overwrite = true)
        MediaScannerConnection.scanFile(context, arrayOf(targetFile.absolutePath), arrayOf("video/mp4"), null)
    }

    private suspend fun performVideoDownload(
        videoUrl: String,
        downloadId: String,
        fileName: String,
        videoTitle: String
    ) = withContext(Dispatchers.IO) {
        var currentUrl = videoUrl
        var connection: HttpURLConnection
        var redirectCount = 0
        var useRangeHeader = true

        while (true) {
            val url = URL(currentUrl)
            val isGoogleVideo = currentUrl.contains("googlevideo.com", ignoreCase = true)
            val ua = when {
                isGoogleVideo && currentUrl.contains("c=ANDROID_VR", ignoreCase = true) ->
                    "Mozilla/5.0 (Linux; Android 12; Quest 3) AppleWebKit/537.36"
                isGoogleVideo && currentUrl.contains("c=VISIONOS", ignoreCase = true) ->
                    "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3 Safari/605.1.15"
                isGoogleVideo && currentUrl.contains("c=ANDROID", ignoreCase = true) ->
                    YouTubeMusicRepository.ANDROID_USER_AGENT
                isGoogleVideo && currentUrl.contains("c=IOS", ignoreCase = true) ->
                    YouTubeMusicRepository.IOS_USER_AGENT
                isGoogleVideo && currentUrl.contains("c=TVHTML5", ignoreCase = true) ->
                    "Mozilla/5.0 (SMART-TV; Linux; Tizen 5.0) AppleWebKit/538.1 (KHTML, like Gecko) Version/5.0 TV Safari/538.1"
                isGoogleVideo ->
                    YouTubeMusicRepository.ANDROID_USER_AGENT
                else ->
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
            }

            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 25000
                readTimeout = 30000
                requestMethod = "GET"
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", ua)
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                setRequestProperty("Accept-Encoding", "identity;q=1, *;q=0")
                setRequestProperty("Connection", "keep-alive")
                CcMixterRepository.requestHeadersFor(currentUrl).forEach { (header, value) ->
                    setRequestProperty(header, value)
                }
                if (useRangeHeader) {
                    setRequestProperty("Range", "bytes=0-")
                }
            }
            val code = connection.responseCode
            if ((code in 301..303 || code == 307 || code == 308) && redirectCount < 8) {
                val newLocation = connection.getHeaderField("Location")
                if (!newLocation.isNullOrBlank()) {
                    currentUrl = newLocation
                    redirectCount++
                    connection.disconnect()
                    continue
                }
            }
            if ((code == 403 || code == 416) && useRangeHeader) {
                useRangeHeader = false
                connection.disconnect()
                continue
            }
            break
        }

        val responseCode = connection.responseCode
        if (responseCode !in 200..299) {
            connection.disconnect()
            throw IllegalStateException("Servidor de video respondió con código $responseCode")
        }

        val contentLength = connection.getHeaderField("Content-Length")?.toLongOrNull()?.toInt() ?: connection.contentLength
        val inputStream = connection.inputStream

        var savedUri: Uri? = null
        var savedPath: String? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val selection = "${MediaStore.Video.Media.DISPLAY_NAME} = ? AND ${MediaStore.Video.Media.RELATIVE_PATH} = ?"
                val selectionArgs = arrayOf(fileName, "Movies/DaVEPlayer/")
                try {
                    context.contentResolver.delete(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, selection, selectionArgs)
                } catch (e: Exception) { AppLog.d(TAG, "No se pudo borrar el video existente en MediaStore antes de insertar", e) }

                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.TITLE, videoTitle)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/DaVEPlayer")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    val outputStream = context.contentResolver.openOutputStream(uri)
                    if (outputStream != null) {
                        streamWithProgress(inputStream, outputStream, contentLength, downloadId, videoTitle, "Video MP4")
                        outputStream.close()
                        savedUri = uri
                    }
                    val updateValues = ContentValues().apply {
                        put(MediaStore.Video.Media.IS_PENDING, 0)
                    }
                    context.contentResolver.update(uri, updateValues, null, null)
                }
            } catch (e: Exception) {
                AppLog.e(TAG, "Error de escritura de video en MediaStore, se usan archivos: ${e.message}", e)
                savedUri = null
            }
        }

        if (savedUri == null) {
            val publicMoviesDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "DaVEPlayer")
            val targetDir = if (publicMoviesDir.exists() || publicMoviesDir.mkdirs()) {
                publicMoviesDir
            } else {
                File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "DaVEPlayer").apply { mkdirs() }
            }
            val targetFile = File(targetDir, fileName)
            savedPath = targetFile.absolutePath
            savedUri = Uri.fromFile(targetFile)

            FileOutputStream(targetFile).use { outputStream ->
                streamWithProgress(inputStream, outputStream, contentLength, downloadId, videoTitle, "Video MP4")
            }

            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetFile.absolutePath),
                arrayOf("video/mp4"),
                null
            )
        } else {
            try {
                val fullVideoPath = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "DaVEPlayer/$fileName").absolutePath
                MediaScannerConnection.scanFile(context, arrayOf(fullVideoPath), arrayOf("video/mp4"), null)
            } catch (e: Exception) { AppLog.d(TAG, "No se pudo reescanear el video guardado en MediaStore", e) }
        }
    }

    private fun updateState(trackId: String, status: DownloadStatus) {
        val current = _downloadStates.value.toMutableMap()
        current[trackId] = status
        _downloadStates.value = current
        persistRegistry()
    }

    private fun sanitize(text: String): String {
        return text.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

            // Channel for completed downloads
            val completedChannel = NotificationChannel(
                CHANNEL_COMPLETED_ID,
                "Descargas completadas",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notificaciones de canciones y videos descargados con éxito"
                setShowBadge(true)
            }
            notificationManager.createNotificationChannel(completedChannel)

            // Channel for active progress (low importance = completely silent, won't interrupt audio)
            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS_ID,
                "Descargas en curso",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progreso en tiempo real de descargas activas"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(progressChannel)
        }
    }

    private fun getNotificationId(downloadId: String): Int {
        return (downloadId.hashCode() and 0x7FFFFFFF) % 100000 + 1000
    }

    private fun showProgressNotification(
        downloadId: String,
        title: String,
        subtitle: String,
        progress: Int,
        isIndeterminate: Boolean = false
    ) {
        try {
            ensureNotificationChannels()
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val notifId = getNotificationId(downloadId)

            val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            val pendingIntent = if (launchIntent != null) {
                PendingIntent.getActivity(
                    context,
                    notifId,
                    launchIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            } else null

            val notif = NotificationCompat.Builder(context, CHANNEL_PROGRESS_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(if (isIndeterminate) subtitle else "$subtitle • $progress%")
                .setProgress(100, progress, isIndeterminate)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()

            notificationManager.notify(notifId, notif)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo actualizar notificación de progreso: ${e.message}")
        }
    }

    private fun cancelProgressNotification(downloadId: String) {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            notificationManager.cancel(getNotificationId(downloadId))
        } catch (_: Exception) {}
    }

    private fun showDownloadCompletedNotification(title: String, artist: String) {
        try {
            ensureNotificationChannels()
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

            val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            val pendingIntent = if (launchIntent != null) {
                PendingIntent.getActivity(
                    context,
                    (System.currentTimeMillis() % 100000).toInt(),
                    launchIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            } else null

            val notif = NotificationCompat.Builder(context, CHANNEL_COMPLETED_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Descarga completada")
                .setContentText("$title • $artist")
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()

            notificationManager.notify((System.currentTimeMillis() % 100000).toInt(), notif)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo emitir notificación de descarga: ${e.message}")
        }
    }
}
