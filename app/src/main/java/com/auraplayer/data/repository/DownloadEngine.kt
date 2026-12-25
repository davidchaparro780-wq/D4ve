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
import com.auraplayer.data.model.inferIsPreview
import com.auraplayer.data.model.isPreviewAudioUrl
import com.auraplayer.data.model.mimeTypeForAudioFormat
import com.auraplayer.data.model.normalizeRealSourceName
import com.auraplayer.util.DownloadSmartRules
import com.auraplayer.util.NetworkStateLogic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

private const val WIFI_WAIT_MESSAGE = "Esperando Wi-Fi…"

sealed class DownloadStatus {
    object Idle : DownloadStatus()
    data class Downloading(
        val progress: Int,
        val speedBytesPerSec: Long = 0L,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = 0L
    ) : DownloadStatus()
    data class Paused(val progress: Int, val message: String = "Descarga en pausa") : DownloadStatus()
    object Tagging : DownloadStatus()
    object Completed : DownloadStatus()
    data class Error(val message: String) : DownloadStatus()
}

/** Resumen de la limpieza/migración automática de descargas inválidas o previews antiguos. */
data class OfflineCleanupState(
    val migratedInvalidRecords: Int = 0,
    val removedOrphanPreviews: Int = 0,
    val messages: List<String> = emptyList()
) {
    val hasChanges: Boolean
        get() = migratedInvalidRecords > 0 || removedOrphanPreviews > 0

    fun summaryText(): String {
        val parts = buildList {
            if (migratedInvalidRecords > 0) {
                add("$migratedInvalidRecords descarga(s) inválida(s) de la biblioteca offline fueron retiradas")
            }
            if (removedOrphanPreviews > 0) {
                add("$removedOrphanPreviews archivo(s) preview de 30 s huérfano(s) fueron eliminados")
            }
        }
        return if (parts.isEmpty()) "" else parts.joinToString(". ") + ". Vuelve a descargar las pistas afectadas desde una fuente completa."
    }
}

private class DownloadControlException(val paused: Boolean, val progress: Int) :
    IllegalStateException(if (paused) "Descarga pausada" else "Descarga cancelada")

private class InvalidDownloadException(message: String) : IllegalStateException(message)

internal data class SavedDownload(
    val uri: Uri?,
    val filePath: String?,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    /** Tamaño total esperado según Content-Length/Content-Range (-1 si desconocido). */
    val expectedBytes: Long = sizeBytes
)

private data class FallbackUrlResult(
    val url: String?,
    val previewRejected: Boolean = false
)

class DownloadEngine(
    private val context: Context,
    private val coverArtManager: CoverArtManager,
    private val lyricsManager: LyricsManager,
    val youtubeRepo: YouTubeMusicRepository = YouTubeMusicRepository(),
    val altRepo: AlternativeMusicRepository = AlternativeMusicRepository(),
    private val ccMixterRepo: CcMixterRepository = CcMixterRepository()
) {
    // Costuras internas de testabilidad (sin efecto en producción).
    internal var streamResolverOverride: (suspend (String) -> String?)? = null
    internal var fallbackUrlResolverOverride: (suspend (String, String) -> String?)? = null
    internal var openFallbackResolverOverride: (suspend (String, String) -> OnlineTrack?)? = null
    internal var jamendoFallbackResolverOverride: (suspend (String, String) -> OnlineTrack?)? = null
    internal var ccMixterFallbackResolverOverride: (suspend (String, String) -> OnlineTrack?)? = null
    internal var lyricsFetcher: suspend (MediaModel) -> Unit = { lyricsManager.getLyrics(it) }
    internal var downloadDirectoryOverride: File? = null
    internal var videoDownloadDirectoryOverride: File? = null

    private suspend fun resolveYouTubeStream(videoId: String): String? {
        val override = streamResolverOverride
        return if (override != null) override(videoId) else youtubeRepo.resolveAudioStream(videoId)
    }

    private suspend fun resolveFallbackAudioUrlResult(artist: String, title: String): FallbackUrlResult {
        val override = fallbackUrlResolverOverride
        val candidate = if (override != null) override(artist, title) else searchFallbackAudioUrl(artist, title)
        if (!candidate.isNullOrBlank() && isPreviewAudioUrl(candidate)) {
            AppLog.w(TAG, "Alternativa descartada: es un preview corto de 30s, no una canción completa")
            return FallbackUrlResult(url = null, previewRejected = true)
        }
        return FallbackUrlResult(url = candidate?.takeIf { it.isNotBlank() })
    }

    private fun extractYouTubeVideoId(track: OnlineTrack, currentUrl: String = ""): String {
        if (track.id.startsWith("yt_")) return track.id.removePrefix("yt_")
        val raw = track.rawTrackId.trim()
        if ((track.source.contains("YouTube", ignoreCase = true) ||
                track.realSourceName.contains("youtube", ignoreCase = true)) &&
            raw.isNotBlank() && !raw.startsWith("online_") && raw != track.id
        ) {
            return raw.removePrefix("yt_").takeIf { it.isNotBlank() } ?: ""
        }
        val candidates = listOf(track.audioUrl, track.streamUrl, currentUrl)
        for (candidate in candidates) {
            val url = candidate.trim()
            if (url.isBlank()) continue
            when {
                url.contains("v=") -> return url.substringAfter("v=").substringBefore("&").substringBefore("#")
                url.contains("youtu.be/") -> return url.substringAfter("youtu.be/").substringBefore("?").substringBefore("#")
                url.contains("/shorts/") -> return url.substringAfter("/shorts/").substringBefore("?").substringBefore("#")
                url.contains("/embed/") -> return url.substringAfter("/embed/").substringBefore("?").substringBefore("#")
            }
        }
        return ""
    }

    companion object {
        private const val TAG = "DownloadEngine"
        private const val CHANNEL_COMPLETED_ID = "dave_downloads_channel"
        private const val CHANNEL_PROGRESS_ID = "dave_active_downloads_channel"
        private const val MAX_SIDECAR_BYTES = 128 * 1024L
        private const val MAX_COVER_BYTES = 8 * 1024 * 1024L
        private const val PREVIEW_ONLY_MESSAGE =
            "Solo se encontró una muestra de 30 segundos (preview) y no se puede descargar como canción completa. Elige una pista completa o cambia de fuente."

        // applicationContext: instancia única durante toda la vida del proceso.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var sharedInstance: DownloadEngine? = null

        /** Instancia única por proceso para compartir cola/estado entre UI y WorkManager. */
        fun getInstance(context: Context): DownloadEngine {
            val app = context.applicationContext ?: context
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: DownloadEngine(
                    context = app,
                    coverArtManager = CoverArtManager(app),
                    lyricsManager = LyricsManager(app)
                ).also { sharedInstance = it }
            }
        }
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

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val controlFlags = ConcurrentHashMap<String, String>()
    private val currentProgress = ConcurrentHashMap<String, Int>()
    private val activeConnections = ConcurrentHashMap<String, HttpURLConnection>()
    private val activeStreams = ConcurrentHashMap<String, java.io.InputStream>()
    private val jobLock = Any()
    // Límite de descargas simultáneas + reintento automático (v7.5.0)
    private val slotLock = Any()
    private var activeDownloadSlots = 0
    private val downloadSlotWaiters = ArrayDeque<CompletableDeferred<Unit>>()
    private val retryAttempts = ConcurrentHashMap<String, Int>()

    private suspend fun acquireDownloadSlot() {
        val maxConcurrent = DownloadSmartRules.effectiveMaxConcurrent(
            SettingsManager.getInstance(context).maxConcurrentDownloads
        )
        val waiter: CompletableDeferred<Unit>? = synchronized(slotLock) {
            if (activeDownloadSlots < maxConcurrent) {
                activeDownloadSlots++
                null
            } else {
                CompletableDeferred<Unit>().also { downloadSlotWaiters.addLast(it) }
            }
        }
        if (waiter != null) {
            try {
                waiter.await()
            } catch (e: CancellationException) {
                val wasWaiting = synchronized(slotLock) { downloadSlotWaiters.remove(waiter) }
                if (!wasWaiting) {
                    // El turno ya nos había sido transferido antes de cancelarnos.
                    releaseDownloadSlot()
                }
                throw e
            }
        }
    }

    private fun releaseDownloadSlot() {
        val next: CompletableDeferred<Unit>? = synchronized(slotLock) {
            while (downloadSlotWaiters.isNotEmpty()) {
                val candidate = downloadSlotWaiters.removeFirst()
                if (!candidate.isCompleted && !candidate.isCancelled) return@synchronized candidate
            }
            if (activeDownloadSlots > 0) activeDownloadSlots--
            null
        }
        next?.complete(Unit)
    }

    private val _downloadQueue = MutableStateFlow<List<String>>(emptyList())
    val downloadQueue: StateFlow<List<String>> = _downloadQueue.asStateFlow()

    private val _offlineRecords = MutableStateFlow<Map<String, OfflineDownloadRecord>>(emptyMap())
    val offlineRecords: StateFlow<Map<String, OfflineDownloadRecord>> = _offlineRecords.asStateFlow()

    private val _offlineCleanupNotice = MutableStateFlow<OfflineCleanupState?>(null)
    val offlineCleanupNotice: StateFlow<OfflineCleanupState?> = _offlineCleanupNotice.asStateFlow()

    fun dismissOfflineCleanupNotice() {
        _offlineCleanupNotice.value = null
    }

    private val pendingQueueTracks = ConcurrentHashMap<String, OnlineTrack>()
    private val pendingQueueLock = Any()

    private val offlineDir: File
        get() = File(context.filesDir, "offline_library").apply { if (!exists()) mkdirs() }
    private val offlineIndexFile: File
        get() = File(offlineDir, "index.json")
    private val offlineIndexBackupFile: File
        get() = File(offlineDir, "index.json.bak")
    private val offlineSidecarDir: File
        get() = File(offlineDir, "sidecars").apply { if (!exists()) mkdirs() }
    private val offlineIndexLock = Any()
    @Volatile
    private var offlineIndexTrusted = true
    @Volatile
    private var offlineIndexLoadCompleted = false
    // Mutaciones recibidas antes de terminar la carga inicial: evitan que el índice
    // recuperado de disco resucite pistas que el usuario ya borró o que se limpie
    // de más cuando aún no se había leído el índice real.
    private val pendingOfflineDeletes = HashSet<String>()
    private var pendingOfflineClearAll = false
    private var offlineClearWasPending = false

    init {
        // Las lecturas de disco y el escaneo de integridad nunca se ejecutan en el hilo
        // principal durante la construcción (getInstance se invoca desde Compose).
        engineScope.launch {
            loadPersistedRegistry()
            loadPendingQueue()
            try {
                loadPersistedOfflineIndex()
            } finally {
                if (!offlineIndexLoadCompleted) {
                    synchronized(offlineIndexLock) {
                        offlineIndexLoadCompleted = true
                        if (offlineIndexTrusted && _offlineRecords.value.isNotEmpty()) {
                            persistOfflineIndexLocked()
                        }
                    }
                }
            }
            cleanupOrphanPartials()
        }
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
                    "paused" -> states[key] = DownloadStatus.Paused(obj.optInt("progress", 0))
                    "error" -> states[key] = DownloadStatus.Error(obj.optString("errorMsg", "Error desconocido"))
                }
            }
            if (tracks.isNotEmpty()) {
                // Lo que ya está en memoria (p. ej. una descarga iniciada durante la carga)
                // tiene prioridad sobre el historial persistido.
                _trackRegistry.value = tracks + _trackRegistry.value
                _downloadStates.value = states + _downloadStates.value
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
                    is DownloadStatus.Paused -> "paused"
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
                        if (status is DownloadStatus.Paused) put("progress", status.progress)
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

    // --- Biblioteca Offline real: índice, sidecars, consulta local-first y borrado ---

    private fun loadPersistedOfflineIndex() {
        val primaryRaw = runCatching {
            if (offlineIndexFile.exists()) offlineIndexFile.readText() else null
        }.getOrNull()
        val prefsRaw = registryPrefs.getString("offline_index_v1", null)
        var trusted = true
        var loaded: List<OfflineDownloadRecord> = emptyList()
        var needRepair = false

        if (primaryRaw != null) {
            val result = OfflineIndexCodec.decodeDetailed(primaryRaw)
            if (!result.corrupted) {
                loaded = result.records
                needRepair = result.skippedEntries > 0
            } else {
                trusted = false
                AppLog.w(TAG, "Índice offline corrupto (${result.error}); intentando recuperar")
                runCatching {
                    val backupCorrupt = File(offlineDir, "index.corrupt.${System.currentTimeMillis()}.json")
                    offlineIndexFile.copyTo(backupCorrupt, overwrite = false)
                }
                val backupResult = if (offlineIndexBackupFile.exists()) {
                    OfflineIndexCodec.decodeDetailed(
                        runCatching { offlineIndexBackupFile.readText() }.getOrNull()
                    )
                } else null
                if (backupResult != null && !backupResult.corrupted && backupResult.records.isNotEmpty()) {
                    loaded = backupResult.records
                    trusted = true
                    needRepair = true
                } else {
                    val prefsResult = OfflineIndexCodec.decodeDetailed(prefsRaw)
                    if (prefsResult.records.isNotEmpty()) {
                        loaded = prefsResult.records
                        trusted = true
                        needRepair = true
                    } else {
                        val recovered = recoverRecordsFromSidecars()
                        if (recovered.isNotEmpty()) {
                            loaded = recovered
                            trusted = true
                            needRepair = true
                        }
                    }
                }
            }
        } else {
            val prefsResult = OfflineIndexCodec.decodeDetailed(prefsRaw)
            loaded = prefsResult.records
            trusted = !prefsResult.corrupted
            if (loaded.isNotEmpty()) needRepair = true
        }

        offlineIndexTrusted = trusted
        if (!trusted && loaded.isEmpty()) {
            // No se pudo recuperar nada: conservar el archivo corrupto y los sidecars,
            // y no ejecutar limpieza ni sobrescribir el índice con una lista vacía.
            synchronized(offlineIndexLock) {
                applyPendingOfflineMutationsLocked(loaded)
                offlineIndexLoadCompleted = true
            }
            AppLog.w(TAG, "No se pudo recuperar el índice offline; se conserva una copia y no se limpia la biblioteca")
            return
        }
        val hasPersistedData = primaryRaw != null || loaded.isNotEmpty() || !prefsRaw.isNullOrBlank()
        if (!hasPersistedData) {
            synchronized(offlineIndexLock) {
                applyPendingOfflineMutationsLocked(emptyList())
                offlineIndexLoadCompleted = true
                // Una descarga completada durante la carga inicial debe persistirse ahora.
                if (offlineIndexTrusted && _offlineRecords.value.isNotEmpty()) {
                    persistOfflineIndexLocked()
                }
            }
            return
        }

        synchronized(offlineIndexLock) {
            val effectiveLoaded = applyPendingOfflineMutationsLocked(loaded)
            offlineIndexLoadCompleted = true
            cleanupInvalidOfflineDownloadsLocked(
                records = effectiveLoaded,
                persistOnChange = true,
                publishNotice = true,
                preserveUnknownSidecars = !trusted
            )
            if ((needRepair || offlineClearWasPending || _offlineRecords.value.isNotEmpty()) && trusted) {
                persistOfflineIndexLocked()
            }
        }
    }

    /**
     * Aplica borrados/limpieza recibidos durante la carga inicial y los limpia.
     * Debe invocarse con [offlineIndexLock] tomado.
     */
    private fun applyPendingOfflineMutationsLocked(loaded: List<OfflineDownloadRecord>): List<OfflineDownloadRecord> {
        if (!pendingOfflineClearAll && pendingOfflineDeletes.isEmpty()) {
            offlineClearWasPending = false
            return loaded
        }
        if (pendingOfflineClearAll) {
            offlineClearWasPending = true
            loaded.forEach { deleteOfflineArtifacts(it) }
            pendingOfflineClearAll = false
            pendingOfflineDeletes.clear()
            return emptyList()
        }
        val pending = pendingOfflineDeletes.toSet()
        val (removed, kept) = loaded.partition { it.trackId in pending || it.rawTrackId in pending }
        removed.forEach { deleteOfflineArtifacts(it) }
        pendingOfflineDeletes.clear()
        offlineClearWasPending = false
        return kept
    }

    private fun recoverRecordsFromSidecars(): List<OfflineDownloadRecord> {
        val dir = offlineSidecarDir
        val files = runCatching { dir.listFiles() }.getOrNull() ?: return emptyList()
        return files.filter { it.isFile && it.name.endsWith(".json") }.mapNotNull { file ->
            runCatching {
                if (file.length() > MAX_SIDECAR_BYTES) return@runCatching null
                OfflineDownloadRecord.fromJson(JSONObject(file.readText()))
            }.getOrNull()
        }
    }

    private fun probeOfflineRecord(record: OfflineDownloadRecord): OfflineFileProbe {
        val expected = record.sizeBytes.takeIf { it > 0L }
        return OfflineFileInspector.probe(
            context = context,
            path = record.localPath.takeIf { it.isNotBlank() },
            uriString = record.localUri.takeIf { it.isNotBlank() },
            expectedBytes = expected
        )
    }

    private fun candidateLegacyDirectories(): List<File> = buildList {
        downloadDirectoryOverride?.let { add(it) }
        runCatching {
            val pub = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "DaVEPlayer")
            if (pub.exists()) add(pub)
        }
        runCatching {
            val ext = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)?.let { File(it, "DaVEPlayer") }
            if (ext != null && ext.exists()) add(ext)
        }
        runCatching {
            val internal = File(context.filesDir, "downloads/DaVEPlayer")
            if (internal.exists()) add(internal)
        }
    }.distinctBy { entry -> runCatching { entry.canonicalPath }.getOrElse { entry.absolutePath } }

    private fun scanOrphanLegacyPreviews(protectedRecords: Collection<OfflineDownloadRecord>): Int {
        val protectedPaths = protectedRecords.mapNotNull { rec ->
            val raw = rec.localPath.ifBlank { runCatching { Uri.parse(rec.localUri).path }.getOrNull().orEmpty() }
            raw.takeIf { it.isNotBlank() }?.let { rawPath ->
                runCatching { File(rawPath).canonicalPath }.getOrElse { File(rawPath).absolutePath }
            }
        }.toSet()
        val protectedNames = protectedRecords.map { it.fileName }.filter { it.isNotBlank() }.toSet()
        var removed = 0
        candidateLegacyDirectories().forEach { dir ->
            val files = runCatching { dir.listFiles() }.getOrNull() ?: return@forEach
            files.forEach { file ->
                if (!file.isFile) return@forEach
                val name = file.name
                if (name.endsWith(".part", true) || name.endsWith(".json", true)) return@forEach
                val canonical = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
                val protected = canonical in protectedPaths || name in protectedNames
                val size = runCatching { file.length() }.getOrDefault(0L)
                if (size !in 465_000L..495_000L) return@forEach
                val probe = runCatching {
                    OfflineFileInspector.probe(context = context, path = file.absolutePath)
                }.getOrNull()
                if (LegacyPreviewFilePolicy.shouldDelete(size, probe?.durationMs, protected, name)) {
                    if (runCatching { file.delete() }.getOrDefault(false)) removed++
                }
            }
        }
        return removed
    }

    /**
     * Revisa la biblioteca offline y los archivos de Music/DaVEPlayer:
     * retira registros/archivos truncados, HTML o previews de 30s guardados por error
     * y marca las pistas afectadas como Error para que el usuario pueda reintentar.
     */
    fun cleanupInvalidOfflineDownloads(): OfflineCleanupState = synchronized(offlineIndexLock) {
        if (!offlineIndexLoadCompleted) {
            // Evita limpiar/borrar sidecars antes de haber leído el índice real.
            return@synchronized OfflineCleanupState()
        }
        val state = cleanupInvalidOfflineDownloadsLocked(
            records = _offlineRecords.value.values.toList(),
            persistOnChange = true,
            publishNotice = true,
            preserveUnknownSidecars = !offlineIndexTrusted
        )
        cleanupOrphanPartials()
        state
    }

    /** Nombres de parciales de video que pertenecen a descargas activas, pausadas o pendientes. */
    private fun protectedVideoPartNames(): Set<String> {
        val protectedKeys = buildSet {
            synchronized(jobLock) { addAll(activeJobs.keys) }
            synchronized(pendingQueueLock) { addAll(pendingQueueTracks.keys) }
            _downloadStates.value.forEach { (key, status) ->
                if (status is DownloadStatus.Downloading || status is DownloadStatus.Paused || status is DownloadStatus.Tagging) {
                    add(key)
                }
            }
        }.filter { DownloadQueueLogic.isVideoKey(it) }.toSet()
        return OrphanPartCleanupLogic.protectedVideoParts(protectedKeys)
    }

    private fun movieDownloadDirectories(): List<File> = buildList {
        runCatching {
            val pub = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "DaVEPlayer")
            if (pub.exists()) add(pub)
        }
        runCatching {
            val ext = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)?.let { File(it, "DaVEPlayer") }
            if (ext != null && ext.exists()) add(ext)
        }
    }.distinctBy { entry -> runCatching { entry.canonicalPath }.getOrElse { entry.absolutePath } }

    /**
     * Borra `.part` huérfanos: parciales de video en caché sin descarga asociada y
     * copias parciales antiguas en Movies/DaVEPlayer. Devuelve cuántos eliminó.
     */
    fun cleanupOrphanPartials(nowMs: Long = System.currentTimeMillis()): Int {
        return try {
            val protectedNames = protectedVideoPartNames()
            val cacheFiles = runCatching { context.cacheDir.listFiles()?.toList().orEmpty() }.getOrDefault(emptyList())
            var removed = 0
            OrphanPartCleanupLogic.selectOrphans(
                files = cacheFiles,
                protectedVideoPartNames = protectedNames,
                nowMs = nowMs,
                includeVideoCachePartials = true
            ).forEach { file ->
                if (runCatching { file.delete() }.getOrDefault(false)) removed++
            }
            movieDownloadDirectories().forEach { dir ->
                val files = runCatching { dir.listFiles()?.toList().orEmpty() }.getOrDefault(emptyList())
                OrphanPartCleanupLogic.selectOrphans(
                    files = files,
                    protectedVideoPartNames = emptySet(),
                    nowMs = nowMs,
                    includeVideoCachePartials = false
                ).forEach { file ->
                    if (runCatching { file.delete() }.getOrDefault(false)) removed++
                }
            }
            removed
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudieron limpiar archivos .part huérfanos", e)
            0
        }
    }

    private fun cleanupInvalidOfflineDownloadsLocked(
        records: Collection<OfflineDownloadRecord>,
        persistOnChange: Boolean,
        publishNotice: Boolean,
        preserveUnknownSidecars: Boolean = false
    ): OfflineCleanupState {
        // Fusiona los registros cargados de disco con los que ya están en memoria para
        // que una descarga recién completada durante la carga inicial nunca se pierda.
        val byId = LinkedHashMap<String, OfflineDownloadRecord>()
        records.forEach { byId[it.trackId] = it }
        _offlineRecords.value.forEach { (key, record) -> byId[key] = record }
        val migration = OfflineIntegrityPolicy.migrate(byId) { probeOfflineRecord(it) }
        val messages = mutableListOf<String>()
        val newStates = _downloadStates.value.toMutableMap()
        val newTracks = _trackRegistry.value.toMutableMap()

        migration.valid.forEach { (trackId, record) ->
            newTracks[trackId] = record.toOnlineTrack()
            newStates[trackId] = DownloadStatus.Completed
        }

        migration.invalid.forEach { (trackId, record) ->
            val verdict = migration.verdicts[trackId]
            val msg = verdict?.let { OfflineIntegrityPolicy.userMessage(it) } ?: "Archivo offline inválido"
            deleteOfflineArtifacts(record)
            messages += msg
            val track = newTracks[trackId] ?: _trackRegistry.value[trackId] ?: record.toOnlineTrack()
            newTracks[trackId] = track
            newStates[trackId] = DownloadStatus.Error(msg)
            if (record.rawTrackId.isNotBlank() && record.rawTrackId != trackId) {
                _offlineRecords.value[record.rawTrackId]?.takeIf { it.trackId != trackId }?.let { other ->
                    deleteOfflineArtifacts(other)
                    newStates.remove(record.rawTrackId)
                    newTracks.remove(record.rawTrackId)
                }
            }
        }

        // Limpia sidecars huérfanos (sin registro válido), salvo cuando el índice no era
        // confiable y los sidecars son la única copia recuperable de los metadatos.
        if (!preserveUnknownSidecars) {
            val validIds = migration.valid.keys
            val validNames = validIds.mapTo(HashSet()) { OfflineMediaNaming.sidecarFileName(it) }
            runCatching {
                offlineSidecarDir.listFiles()?.forEach { sidecar ->
                    if (!sidecar.isFile || !sidecar.name.endsWith(".json")) return@forEach
                    if (sidecar.name !in validNames) runCatching { sidecar.delete() }
                }
            }
        }

        val removedOrphans = scanOrphanLegacyPreviews(migration.valid.values)

        _offlineRecords.value = migration.valid
        if (migration.valid.isNotEmpty() || migration.invalid.isNotEmpty() || persistOnChange) {
            _downloadStates.value = newStates
            _trackRegistry.value = newTracks
            if (migration.valid.isNotEmpty() || migration.invalid.isNotEmpty()) persistRegistry()
        }
        if (persistOnChange) persistOfflineIndexLocked()

        val state = OfflineCleanupState(
            migratedInvalidRecords = migration.invalid.size,
            removedOrphanPreviews = removedOrphans,
            messages = messages.distinct()
        )
        if (publishNotice && state.hasChanges) {
            _offlineCleanupNotice.value = state
        }
        return state
    }

    private fun persistOfflineIndex() = synchronized(offlineIndexLock) {
        persistOfflineIndexLocked()
    }

    private fun persistOfflineIndexLocked() {
        if (!offlineIndexLoadCompleted) {
            // La carga inicial aún no termina: no se debe pisar el índice en disco.
            return
        }
        if (!offlineIndexTrusted) {
            AppLog.w(TAG, "No se sobrescribe el índice offline mientras no sea confiable")
            return
        }
        try {
            val payload = OfflineIndexCodec.encode(_offlineRecords.value.values)
            offlineDir.mkdirs()
            writeTextAtomically(offlineIndexFile, payload)
            registryPrefs.edit().putString("offline_index_v1", payload).apply()
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo guardar el índice offline", e)
        }
    }

    private fun writeTextAtomically(target: File, payload: String) {
        val parent = target.parentFile ?: context.filesDir
        if (!parent.exists()) parent.mkdirs()
        val tmp = File(parent, "${target.name}.tmp")
        val backup = File(parent, "${target.name}.bak")
        FileOutputStream(tmp).use { out ->
            out.write(payload.toByteArray(Charsets.UTF_8))
            out.flush()
            runCatching { out.fd.sync() }
        }
        if (target.exists()) {
            runCatching { target.copyTo(backup, overwrite = true) }
        }
        if (!tmp.renameTo(target)) {
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun persistSidecar(record: OfflineDownloadRecord) {
        try {
            val sidecar = File(offlineSidecarDir, OfflineMediaNaming.sidecarFileName(record.trackId))
            writeTextAtomically(sidecar, record.toJson().toString())
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo guardar sidecar de metadatos offline", e)
        }
    }

    private fun isLocalUriAvailable(localUri: String, localPath: String = ""): Boolean {
        if (localUri.isBlank()) return false
        return try {
            val uri = Uri.parse(localUri)
            when (uri.scheme?.lowercase()) {
                "file" -> {
                    val path = uri.path ?: localPath
                    path.isNotBlank() && File(path).exists() && File(path).length() > 0L
                }
                "content", "android.resource" -> true
                else -> localPath.isNotBlank() && File(localPath).exists()
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun fileSizeOf(uri: Uri?, path: String?): Long {
        val direct = path?.let { runCatching { File(it).length() }.getOrNull() } ?: 0L
        if (direct > 0L) return direct
        if (uri == null) return 0L
        val fromResolver = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                if (afd.length >= 0L) afd.length else 0L
            } ?: 0L
        }.getOrDefault(0L)
        if (fromResolver > 0L) return fromResolver
        val fromQuery = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
            } ?: 0L
        }.getOrDefault(0L)
        return fromQuery.coerceAtLeast(0L)
    }

    private fun buildOfflineRecord(
        track: OnlineTrack,
        saved: SavedDownload,
        extraFileName: String? = null
    ): OfflineDownloadRecord {
        val resolvedFormat = track.audioFormat.ifBlank {
            com.auraplayer.data.model.inferAudioFormat(track.format, track.audioUrl)
        }.lowercase()
        val resolvedSource = normalizeRealSourceName(track.source, track.audioUrl)
        val fileName = extraFileName ?: saved.fileName
        val sizeBytes = if (saved.sizeBytes > 0L) saved.sizeBytes else fileSizeOf(saved.uri, saved.filePath)
        return OfflineDownloadRecord(
            trackId = track.id,
            rawTrackId = track.rawTrackId.ifBlank { track.id },
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationSec = track.durationSec,
            source = track.source,
            realSourceName = resolvedSource,
            coverUrl = track.coverUrl,
            audioUrl = track.audioUrl,
            streamUrl = track.streamUrl.ifBlank { track.audioUrl },
            format = resolvedFormat,
            bitrateKbps = track.bitrateKbps,
            isPreview = track.isPreview || inferIsPreview(track.format, track.source, track.audioUrl),
            isDownloadable = track.effectiveDownloadable,
            localUri = saved.uri?.toString() ?: saved.filePath?.let { "file://$it" }.orEmpty(),
            localPath = saved.filePath.orEmpty(),
            fileName = fileName,
            mimeType = saved.mimeType.ifBlank { mimeTypeForAudioFormat(resolvedFormat) },
            sizeBytes = sizeBytes,
            downloadedAt = System.currentTimeMillis()
        )
    }

    private fun deleteSavedArtifacts(saved: SavedDownload) {
        saved.uri?.let { uri ->
            if (uri.scheme.equals("content", ignoreCase = true)) {
                runCatching { context.contentResolver.delete(uri, null, null) }
            }
        }
        val path = saved.filePath ?: runCatching { saved.uri?.path }.getOrNull()
        if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
    }

    /**
     * Verifica el archivo recién descargado antes de registrarlo como Completed:
     * rechaza cuerpos truncados (Content-Length), HTML/JSON, previews de 30 s y
     * archivos que el sistema multimedia no puede leer, eliminándolos de inmediato.
     */
    private fun validateSavedOrThrow(track: OnlineTrack, saved: SavedDownload): OfflineFileProbe {
        val record = buildOfflineRecord(track, saved)
        val expected = saved.expectedBytes.takeIf { it > 0L } ?: record.sizeBytes.takeIf { it > 0L }
        val probe = OfflineFileInspector.probe(
            context = context,
            path = saved.filePath,
            uriString = saved.uri?.toString(),
            expectedBytes = expected
        )
        val verdict = OfflineIntegrityPolicy.evaluate(record, probe)
        if (verdict is OfflineIntegrityVerdict.Invalid) {
            deleteSavedArtifacts(saved)
            throw InvalidDownloadException(OfflineIntegrityPolicy.userMessage(verdict))
        }
        return probe
    }

    private fun registerOfflineRecord(track: OnlineTrack, saved: SavedDownload, extraFileName: String? = null) {
        val record = buildOfflineRecord(track, saved, extraFileName)
        synchronized(offlineIndexLock) {
            _offlineRecords.value = OfflineIndexLogic.merge(_offlineRecords.value, record)
            persistOfflineIndexLocked()
            persistSidecar(record)
        }
    }

    /** URI local preferente si la pista ya está descargada; null => usar streaming. */
    fun resolveLocalUri(track: OnlineTrack): String? {
        val uri = OfflineIndexLogic.findLocalUri(_offlineRecords.value, track.id, track.rawTrackId) ?: return null
        val record = _offlineRecords.value[track.id]
            ?: _offlineRecords.value.values.firstOrNull {
                it.localUri == uri || (track.rawTrackId.isNotBlank() && it.rawTrackId == track.rawTrackId)
            }
        return if (record == null || isLocalUriAvailable(record.localUri, record.localPath)) uri else null
    }

    fun resolveLocalUri(trackId: String, rawTrackId: String = ""): String? {
        val uri = OfflineIndexLogic.findLocalUri(_offlineRecords.value, trackId, rawTrackId) ?: return null
        val record = _offlineRecords.value.values.firstOrNull { it.localUri == uri }
        return if (record == null || isLocalUriAvailable(record.localUri, record.localPath)) uri else null
    }

    fun getOfflineRecord(trackId: String, rawTrackId: String = ""): OfflineDownloadRecord? {
        _offlineRecords.value[trackId]?.let { return it }
        if (rawTrackId.isNotBlank()) {
            _offlineRecords.value[rawTrackId]?.let { return it }
            _offlineRecords.value.values.firstOrNull { it.rawTrackId == rawTrackId }?.let { return it }
        }
        return null
    }

    fun offlineStorageUsageBytes(): Long = OfflineIndexLogic.totalBytes(_offlineRecords.value.values)

    private fun deleteOfflineArtifacts(record: OfflineDownloadRecord): Boolean {
        var deleted = false
        try {
            val uri = Uri.parse(record.localUri)
            if (uri.scheme == "content") {
                context.contentResolver.delete(uri, null, null)
                deleted = true
            } else {
                val path = record.localPath.ifBlank { uri.path.orEmpty() }
                if (path.isNotBlank()) {
                    val file = File(path)
                    if (file.exists()) deleted = file.delete() || deleted
                }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo borrar el archivo offline ${record.title}", e)
            val path = record.localPath.ifBlank { runCatching { Uri.parse(record.localUri).path }.getOrNull().orEmpty() }
            if (path.isNotBlank()) {
                runCatching { deleted = File(path).delete() || deleted }
            }
        }
        runCatching {
            val sidecar = File(offlineSidecarDir, OfflineMediaNaming.sidecarFileName(record.trackId))
            if (sidecar.exists()) sidecar.delete()
        }
        return deleted
    }

    /** Elimina una descarga completada y su archivo local real, cancelando un job activo si existe. */
    fun deleteOfflineDownload(key: String): Boolean {
        requestJobCancellation(key)
        val removed = synchronized(offlineIndexLock) {
            val record = _offlineRecords.value[key]
            val deleted = record?.let { deleteOfflineArtifacts(it) } ?: false
            if (record != null) {
                _offlineRecords.value = _offlineRecords.value - key
            }
            if (!offlineIndexLoadCompleted) {
                pendingOfflineDeletes += key
                if (record != null) {
                    pendingOfflineDeletes += record.trackId
                    if (record.rawTrackId.isNotBlank()) pendingOfflineDeletes += record.rawTrackId
                }
            }
            if (record != null) {
                persistOfflineIndexLocked()
            }
            deleted
        }
        removeEntry(key)
        return removed
    }

    /** Elimina todas las descargas completadas (archivos, sidecars, índice y registro). */
    fun deleteAllDownloads(): Int {
        val activeKeys = synchronized(jobLock) { activeJobs.keys.toList() }
        activeKeys.forEach { requestJobCancellation(it) }
        synchronized(pendingQueueLock) {
            pendingQueueTracks.clear()
            persistPendingQueue()
        }
        val count = synchronized(offlineIndexLock) {
            val records = _offlineRecords.value.values.toList()
            records.forEach { deleteOfflineArtifacts(it) }
            _offlineRecords.value = emptyMap()
            offlineIndexTrusted = true
            if (!offlineIndexLoadCompleted) {
                pendingOfflineClearAll = true
            }
            persistOfflineIndexLocked()
            records.size
        }
        val currentStates = _downloadStates.value.toMutableMap()
        val currentRegistry = _trackRegistry.value.toMutableMap()
        val completedKeys = currentStates.filter { it.value is DownloadStatus.Completed }.keys
        completedKeys.forEach { key ->
            currentStates.remove(key)
            currentRegistry.remove(key)
        }
        _downloadStates.value = currentStates
        _trackRegistry.value = currentRegistry
        persistRegistry()
        return count
    }

    // --- Cola de descargas con pausa / reanudar / cancelar / reintentar ---

    private fun disabledSourceMessage(track: OnlineTrack): String? {
        if (SourceChainConfig.isTrackSourceEnabled(track.source, track.audioUrl.ifBlank { track.streamUrl })) {
            return null
        }
        val label = track.source.ifBlank { "seleccionada" }
        return "La fuente $label está desactivada desde el Panel del Creador."
    }

    private fun loadPendingQueue() {
        try {
            val decoded = DownloadQueueCodec.decode(registryPrefs.getString("queue_tracks_v1", null))
            val keys = DownloadQueueCodec.decodeKeys(registryPrefs.getString("queue_keys_v1", null))
            decoded.forEachIndexed { index, track ->
                val key = keys.getOrNull(index)?.takeIf { it.isNotBlank() } ?: track.id
                pendingQueueTracks[key] = track
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo restaurar la cola durable de descargas", e)
        }
    }

    private fun persistPendingQueue() {
        try {
            val entries = pendingQueueTracks.entries.map { it.key to it.value }
            registryPrefs.edit()
                .putString("queue_tracks_v1", DownloadQueueCodec.encode(entries.map { it.second }))
                .putString("queue_keys_v1", DownloadQueueCodec.encodeKeys(entries.map { it.first }))
                .apply()
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo persistir la cola durable de descargas", e)
        }
    }

    private fun addPendingQueueTrack(track: OnlineTrack, key: String = track.id) {
        synchronized(pendingQueueLock) {
            pendingQueueTracks[key] = track
            persistPendingQueue()
        }
    }

    private fun removePendingQueueTrack(trackId: String) {
        synchronized(pendingQueueLock) {
            if (pendingQueueTracks.remove(trackId) != null) {
                persistPendingQueue()
            }
        }
    }

    /**
     * Procesa la cola pendiente persistida (usada por DownloadQueueWorker tras
     * una interrupción del proceso). Reanuda cada pista con el .part existente.
     */
    suspend fun processPendingQueue(): Int {
        val settings = SettingsManager.getInstance(context)
        // Descargas solo Wi-Fi: el worker tiene constraint UNMETERED, pero si el usuario
        // cambió de red o desactivó la opción, respetamos la regla igualmente.
        if (DownloadSmartRules.isWifiOnlyBlocked(settings.downloadWifiOnly, NetworkStateLogic.isOnWifi(context))) {
            return 0
        }
        if (!NetworkStateLogic.isOnline(context)) return 0
        val pending = synchronized(pendingQueueLock) { pendingQueueTracks.entries.map { it.key to it.value } }
        var processed = 0
        for ((queueKey, track) in pending) {
            val isVideo = DownloadQueueLogic.isVideoKey(queueKey) || DownloadQueueLogic.isVideoKey(track.id)
            val effectiveKey = if (isVideo) {
                if (DownloadQueueLogic.isVideoKey(queueKey)) queueKey else DownloadQueueLogic.videoKeyForTrack(track)
            } else {
                track.id
            }
            if (activeJobs.containsKey(effectiveKey)) continue
            if (!track.effectiveDownloadable) {
                removePendingQueueTrack(queueKey)
                continue
            }
            val staleState = _downloadStates.value[effectiveKey]
            if (staleState is DownloadStatus.Downloading || staleState is DownloadStatus.Tagging) {
                // Estado huérfano de un proceso anterior: lo tratamos como pausa reanudable.
                _downloadStates.value = _downloadStates.value + (effectiveKey to DownloadStatus.Paused(0, "Reanudando…"))
            }
            try {
                if (isVideo) {
                    controlFlags.remove(effectiveKey)
                    engineScope.launch { downloadVideo(track = track) }
                    processed++
                } else if (enqueueDownload(track)) {
                    processed++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(TAG, "Fallo procesando cola durable para $queueKey: ${e.message}")
            }
        }
        return processed
    }

    internal fun hasPendingQueueTracks(): Boolean =
        synchronized(pendingQueueLock) { pendingQueueTracks.isNotEmpty() }

    /** Reintenta todas las descargas en estado Error usando la cola/WorkManager. */
    fun retryAllFailed(): Int {
        val errorEntries = DownloadQueueLogic.errorEntries(_downloadStates.value, _trackRegistry.value)
        if (errorEntries.isEmpty()) return 0
        var retried = 0
        errorEntries.forEach { (key, track) ->
            if (DownloadQueueLogic.isVideoKey(key)) {
                controlFlags.remove(key)
                updateState(key, DownloadStatus.Downloading(0, 0L, 0L, 0L))
                engineScope.launch {
                    downloadVideo(track = track)
                }
                retried++
            } else {
                if (enqueueDownload(track)) retried++
            }
        }
        return retried
    }

    /** Pausa todas las descargas de audio y video activas conservando su archivo parcial. */
    fun pauseAllActive(): Int {
        var paused = 0
        DownloadQueueLogic.pausableKeys(_downloadStates.value).forEach { key ->
            pauseDownload(key)
            paused++
        }
        return paused
    }

    /** Reanuda todas las descargas de audio y video en pausa (respeta Wi-Fi y conectividad). */
    fun resumeAllPaused(): Int {
        if (!NetworkStateLogic.isOnline(context)) return 0
        val resumable = DownloadQueueLogic.resumableKeys(_downloadStates.value)
        var resumed = 0
        resumable.forEach { key ->
            val track = _trackRegistry.value[key] ?: return@forEach
            if (resumeDownload(track)) resumed++
        }
        return resumed
    }

    /** Quita de la lista y del registro todas las entradas en estado Error. */
    fun clearErrors(): Int {
        val keys = DownloadQueueLogic.clearErrorKeys(_downloadStates.value)
        if (keys.isEmpty()) return 0
        val newStates = _downloadStates.value.toMutableMap()
        val newRegistry = _trackRegistry.value.toMutableMap()
        keys.forEach { key ->
            newStates.remove(key)
            newRegistry.remove(key)
        }
        _downloadStates.value = newStates
        _trackRegistry.value = newRegistry
        persistRegistry()
        return keys.size
    }

    fun enqueueDownload(track: OnlineTrack): Boolean {
        if (!track.effectiveDownloadable) {
            val restrictedMsg = if (track.isPreview) {
                "Esta pista es una muestra de 30 segundos (preview) y no se puede descargar. Elige una pista completa o cambia de fuente."
            } else {
                "El creador no permitió descargar esta pista. Puedes escucharla en streaming."
            }
            updateState(track.id, DownloadStatus.Error(restrictedMsg))
            return false
        }
        disabledSourceMessage(track)?.let { message ->
            updateState(track.id, DownloadStatus.Error(message))
            return false
        }
        val settings = SettingsManager.getInstance(context)
        if (DownloadSmartRules.isWifiOnlyBlocked(settings.downloadWifiOnly, NetworkStateLogic.isOnWifi(context))) {
            if (activeJobs.containsKey(track.id)) return false
            val queuedProgress = (_downloadStates.value[track.id] as? DownloadStatus.Paused)?.progress
                ?: (_downloadStates.value[track.id] as? DownloadStatus.Downloading)?.progress
                ?: 0
            _trackRegistry.value = _trackRegistry.value + (track.id to track)
            updateState(track.id, DownloadStatus.Paused(queuedProgress, WIFI_WAIT_MESSAGE))
            addPendingQueueTrack(track)
            runCatching { com.auraplayer.worker.DownloadQueueWorker.enqueue(context) }
            return true
        }
        synchronized(jobLock) {
            // Bloquea reencolar mientras el job anterior (aunque esté cancelándose) siga vivo:
            // evita que su finally pise el estado del nuevo intento.
            if (activeJobs.containsKey(track.id)) return false
            val existing = _downloadStates.value[track.id]
            if (existing is DownloadStatus.Downloading || existing is DownloadStatus.Tagging) return false
            if (track.id !in _downloadQueue.value) {
                _downloadQueue.value = _downloadQueue.value + track.id
            }
            controlFlags.remove(track.id)
            currentProgress.remove(track.id)
            _trackRegistry.value = _trackRegistry.value + (track.id to track)
            addPendingQueueTrack(track)
            runCatching { com.auraplayer.worker.DownloadQueueWorker.enqueue(context) }
            val job = engineScope.launch(start = CoroutineStart.LAZY) {
                var slotHeld = false
                try {
                    acquireDownloadSlot()
                    slotHeld = true
                    downloadTrack(track = track)
                } finally {
                    if (slotHeld) releaseDownloadSlot()
                    val self = currentCoroutineContext()[Job]
                    var streamToClose: java.io.InputStream? = null
                    var connectionToClose: HttpURLConnection? = null
                    var clearPending = false
                    synchronized(jobLock) {
                        if (activeJobs[track.id] === self) {
                            activeJobs.remove(track.id)
                            _downloadQueue.value = _downloadQueue.value.filterNot { it == track.id }
                            controlFlags.remove(track.id)
                            currentProgress.remove(track.id)
                            streamToClose = activeStreams.remove(track.id)
                            connectionToClose = activeConnections.remove(track.id)
                            clearPending = true
                        }
                    }
                    if (clearPending) removePendingQueueTrack(track.id)
                    streamToClose?.let { runCatching { it.close() } }
                    connectionToClose?.let { runCatching { it.disconnect() } }
                    if (clearPending) {
                        val finalStatus = _downloadStates.value[track.id]
                        if (finalStatus is DownloadStatus.Completed) {
                            retryAttempts.remove(track.id)
                        } else if (finalStatus is DownloadStatus.Error) {
                            val attempt = retryAttempts[track.id] ?: 0
                            val smart = SettingsManager.getInstance(context)
                            val restricted = DownloadSmartRules.isRestrictedErrorMessage(finalStatus.message)
                            val hasNetwork = NetworkStateLogic.isOnline(context)
                            if (DownloadSmartRules.shouldAutoRetry(
                                    autoRetryEnabled = smart.downloadAutoRetry,
                                    attempt = attempt,
                                    maxAttempts = 2,
                                    hasNetwork = hasNetwork,
                                    isRestrictedError = restricted
                                )
                            ) {
                                retryAttempts[track.id] = attempt + 1
                                val delayMs = DownloadSmartRules.retryDelayMs(attempt + 1)
                                engineScope.launch {
                                    delay(delayMs)
                                    val current = _downloadStates.value[track.id]
                                    if (current is DownloadStatus.Error && !activeJobs.containsKey(track.id) &&
                                        NetworkStateLogic.isOnline(context)
                                    ) {
                                        enqueueDownload(track)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            activeJobs[track.id] = job
            job.start()
            return true
        }
    }



    fun pauseDownload(trackId: String) {
        val status = _downloadStates.value[trackId]
        if (status is DownloadStatus.Downloading || status is DownloadStatus.Tagging) {
            controlFlags[trackId] = "pause"
        } else if (status is DownloadStatus.Paused) {
            // ya pausada
        }
    }

    /** Reintenta una descarga con error (audio por cola durable o video por job controlado). */
    fun retryDownload(track: OnlineTrack): Boolean = resumeDownload(track)

    fun resumeDownload(track: OnlineTrack): Boolean {
        val videoKey = DownloadQueueLogic.videoKeyForTrack(track)
        val isVideoDownload = _downloadStates.value.containsKey(videoKey) ||
            _trackRegistry.value.containsKey(videoKey) ||
            DownloadQueueLogic.isVideoKey(track.id)
        if (isVideoDownload) {
            if (activeJobs.containsKey(videoKey)) return false
            controlFlags.remove(videoKey)
            engineScope.launch { downloadVideo(track = track) }
            return true
        }
        if (activeJobs.containsKey(track.id)) return false
        controlFlags.remove(track.id)
        return enqueueDownload(track)
    }

    private fun requestJobCancellation(trackId: String): Job? {
        val job = synchronized(jobLock) {
            controlFlags[trackId] = "cancel"
            activeJobs[trackId]
        }
        // Despierta lecturas bloqueantes cerrando el stream y la conexión en curso.
        activeStreams.remove(trackId)?.let { runCatching { it.close() } }
        activeConnections.remove(trackId)?.let { runCatching { it.disconnect() } }
        job?.cancel()
        _downloadQueue.value = _downloadQueue.value.filterNot { it == trackId }
        cancelProgressNotification(trackId)
        currentProgress.remove(trackId)
        // El flag "cancel" y la limpieza de recursos se mantienen hasta que el job termina;
        // el finally de enqueueDownload los retira. Si no había job, se limpia aquí.
        if (job == null) {
            controlFlags.remove(trackId)
        }
        return job
    }

    fun cancelDownload(trackId: String) {
        requestJobCancellation(trackId)
        // Si existía una descarga completada previa, se conserva; si no, se descarta la entrada.
        if (_offlineRecords.value.containsKey(trackId)) {
            updateState(trackId, DownloadStatus.Completed)
        } else {
            removeEntry(trackId)
        }
    }

    private fun throwIfControlled(trackId: String) {
        when (controlFlags[trackId]) {
            "pause" -> throw DownloadControlException(paused = true, progress = currentProgress[trackId] ?: 0)
            "cancel" -> throw DownloadControlException(paused = false, progress = currentProgress[trackId] ?: 0)
        }
    }

    private fun closeTransfer(trackId: String) {
        activeStreams.remove(trackId)?.let { runCatching { it.close() } }
        activeConnections.remove(trackId)?.let { runCatching { it.disconnect() } }
    }

    fun removeEntry(key: String) {
        val currentStates = _downloadStates.value.toMutableMap()
        currentStates.remove(key)
        _downloadStates.value = currentStates

        val currentRegistry = _trackRegistry.value.toMutableMap()
        currentRegistry.remove(key)
        _trackRegistry.value = currentRegistry

        removePendingQueueTrack(key)
        if (DownloadQueueLogic.isVideoKey(key)) {
            removePendingQueueTrack(DownloadQueueLogic.trackIdFromVideoKey(key))
        }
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
        val downloadable = tracks.filter { it.effectiveDownloadable }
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
            } catch (e: CancellationException) {
                throw e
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
        // Respeta SIEMPRE la restricción de descarga de la fuente/creador y bloquea previews.
        if (!track.effectiveDownloadable) {
            val restrictedMsg = if (track.isPreview) {
                "Esta pista es una muestra de 30 segundos (preview) y no se puede descargar. Elige una pista completa o cambia de fuente."
            } else if (track.source == "Audius" || track.id.startsWith("au_")) {
                "El creador en Audius no habilitó descargas para esta pista. Puedes reproducirla en streaming."
            } else {
                "El creador no permitió descargar esta pista. Puedes escucharla en streaming."
            }
            _trackRegistry.value = _trackRegistry.value + (track.id to track)
            updateState(track.id, DownloadStatus.Error(restrictedMsg))
            withContext(Dispatchers.Main) { onError?.invoke(restrictedMsg) }
            return@withContext
        }
        disabledSourceMessage(track)?.let { disabledMsg ->
            _trackRegistry.value = _trackRegistry.value + (track.id to track)
            updateState(track.id, DownloadStatus.Error(disabledMsg))
            withContext(Dispatchers.Main) { onError?.invoke(disabledMsg) }
            return@withContext
        }
        if (track.audioUrl.startsWith("slsk://")) {
            withContext(Dispatchers.Main) {
                SoulseekHub.attach(context, this@DownloadEngine)
                val error = SoulseekHub.enqueue(track).await()
                if (error == null) onComplete?.invoke() else onError?.invoke(error)
            }
            return@withContext
        }
        _trackRegistry.value = _trackRegistry.value + (track.id to track)
        currentProgress[track.id] = 0
        controlFlags.remove(track.id)
        updateState(track.id, DownloadStatus.Downloading(0))

        try {
            throwIfControlled(track.id)
            val safeArtist = sanitize(track.artist).ifBlank { "DaVE Artist" }
            val safeTitle = sanitize(track.title).ifBlank { "DaVE Song" }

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
                    if (openMatch != null && openMatch.audioUrl.isNotBlank() &&
                        TrackMatchPolicy.matches(openMatch.title, openMatch.artist, track.title, track.artist)
                    ) {
                        resolvedAudioUrl = openMatch.audioUrl
                        AppLog.d(TAG, "Preview de Deezer actualizado a pista abierta ${openMatch.source} para ${track.title}")
                    } else if (!youtubeRepo.isInCooldown("youtube_search") && !youtubeRepo.isInCooldown("youtube_player")) {
                        val ytMatches = youtubeRepo.searchYouTube("${track.artist} ${track.title}")
                        val bestYt = ytMatches.firstOrNull {
                            TrackMatchPolicy.matches(it.title, it.artist, track.title, track.artist)
                        }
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
                val videoId = extractYouTubeVideoId(track, resolvedAudioUrl)

                var directUrl: String? = null
                var fallbackPreviewRejected = false
                if (videoId.isNotBlank()) {
                    directUrl = resolveYouTubeStream(videoId)
                }
                if (directUrl.isNullOrBlank()) {
                    val fallback = resolveFallbackAudioUrlResult(track.artist, track.title)
                    directUrl = fallback.url
                    fallbackPreviewRejected = fallback.previewRejected
                }
                if (directUrl.isNullOrBlank()) {
                    val msg = when {
                        fallbackPreviewRejected -> PREVIEW_ONLY_MESSAGE
                        youtubeRepo.lastBlockReason != null ->
                            YouTubeMusicRepository.formatUserFriendlyBlockMessage(youtubeRepo.lastBlockReason)
                        else ->
                            "No se pudo obtener el audio. Verifica tu conexión o intenta con Audius, Jamendo o Archive."
                    }
                    throw IllegalStateException(msg)
                }
                resolvedAudioUrl = directUrl
            } else if (isAlreadyDirectStream) {
                AppLog.d(TAG, "La URL ya es un stream directo, se omite re-resolución: ${resolvedAudioUrl.take(80)}...")
            }

            // Ningún preview corto (Deezer 30s, etc.) puede guardarse como canción completa.
            if (isPreviewAudioUrl(resolvedAudioUrl)) {
                throw IllegalStateException(PREVIEW_ONLY_MESSAGE)
            }

            // 2. Download with retry (max 3 attempts for network / 403 anti-block recovery)
            var lastException: Exception? = null
            for (attempt in 1..3) {
                try {
                    throwIfControlled(track.id)
                    val saved = if (resolvedAudioUrl.startsWith("slsk://") || resolvedAudioUrl.startsWith("slskd://")) {
                        performSoulseekDownload(resolvedAudioUrl, track, safeArtist, safeTitle)
                    } else {
                        performDownload(resolvedAudioUrl, track, safeArtist, safeTitle)
                    }
                    val commitJob = currentCoroutineContext()[Job]
                    val committed = synchronized(jobLock) {
                        val cancelled = controlFlags[track.id] == "cancel" || commitJob?.isActive == false
                        if (!cancelled) {
                            if (resolvedAudioUrl.startsWith("slsk://") || resolvedAudioUrl.startsWith("slskd://")) {
                                SourceChainConfig.recordSourceUsed("Soulseek")
                            } else {
                                SourceChainConfig.recordSourceUsed(SourceChainConfig.detectSourceForUrl(resolvedAudioUrl, track.source))
                            }
                            registerOfflineRecord(track, saved)
                            currentProgress.remove(track.id)
                            controlFlags.remove(track.id)
                            updateState(track.id, DownloadStatus.Completed)
                        }
                        !cancelled
                    }
                    if (!committed) {
                        throw DownloadControlException(paused = false, progress = currentProgress[track.id] ?: 0)
                    }
                    cancelProgressNotification(track.id)
                    showDownloadCompletedNotification(track.title, track.artist)
                    onDownloadCompleted?.invoke(track)
                    withContext(Dispatchers.Main) {
                        onComplete?.invoke()
                    }
                    return@withContext // SUCCESS - exit
                } catch (e: DownloadControlException) {
                    throw e
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (track.source == "Soulseek") throw e
                    lastException = e
                    AppLog.w(TAG, "Intento de descarga $attempt falló: ${e.message}", e)

                    // Un 403/429 de descarga es un fallo de URL/formato (no bloqueo global):
                    // no intoxicar el cooldown de YouTube. Reintentar con URL fresca validada
                    // o con una fuente abierta completa; los previews nunca se usan aquí.
                    val isYouTubeBacked = track.source == "YouTube" ||
                        track.id.startsWith("yt_") ||
                        track.realSourceName.contains("youtube", ignoreCase = true) ||
                        track.audioUrl.contains("youtube.com", ignoreCase = true) ||
                        track.audioUrl.contains("youtu.be/", ignoreCase = true) ||
                        resolvedAudioUrl.contains("googlevideo.com", ignoreCase = true) ||
                        resolvedAudioUrl.contains("youtube.com", ignoreCase = true)
                    if (isYouTubeBacked) {
                        val failedCode = Regex("código\\s+(\\d{3})")
                            .find(e.message.orEmpty())
                            ?.groupValues?.getOrNull(1)?.toIntOrNull()
                        if (failedCode in setOf(403, 410, 416)) {
                            val failedVideoId = extractYouTubeVideoId(track, resolvedAudioUrl)
                            if (failedVideoId.isNotBlank()) {
                                youtubeRepo.invalidateVerifiedStreamCaches(failedVideoId)
                            }
                        }
                    }
                    if (attempt < 3 && isYouTubeBacked) {
                        val videoId = extractYouTubeVideoId(track, resolvedAudioUrl)
                        if (videoId.isNotBlank()) {
                            val freshUrl = resolveYouTubeStream(videoId)
                            if (!freshUrl.isNullOrBlank() && freshUrl != resolvedAudioUrl) {
                                resolvedAudioUrl = freshUrl
                                AppLog.d(TAG, "Stream de audio re-resuelto y verificado para intento ${attempt + 1}")
                                continue
                            }
                        }
                        val fallback = resolveFallbackAudioUrlResult(track.artist, track.title)
                        val altUrl = fallback.url
                        if (!altUrl.isNullOrBlank() && altUrl != resolvedAudioUrl) {
                            resolvedAudioUrl = altUrl
                            AppLog.d(TAG, "Usando alternativa abierta/ccMixter verificada para el reintento ${attempt + 1}")
                            continue
                        }
                        if (fallback.previewRejected) {
                            throw IllegalStateException(PREVIEW_ONLY_MESSAGE)
                        }
                    }
                }
            }

            // All attempts failed
            throw lastException ?: IllegalStateException("Error de descarga desconocido")

        } catch (e: DownloadControlException) {
            cancelProgressNotification(track.id)
            if (e.paused) {
                updateState(track.id, DownloadStatus.Paused(e.progress.coerceIn(0, 99)))
            } else {
                // Cancelada explícitamente: limpia el estado salvo que exista una copia completada.
                if (_offlineRecords.value.containsKey(track.id)) {
                    updateState(track.id, DownloadStatus.Completed)
                } else {
                    removeEntry(track.id)
                }
            }
            controlFlags.remove(track.id)
        } catch (e: CancellationException) {
            cancelProgressNotification(track.id)
            // Cancelación cooperativa: nunca se registra Completed si no había copia previa.
            if (_offlineRecords.value.containsKey(track.id)) {
                updateState(track.id, DownloadStatus.Completed)
            } else {
                removeEntry(track.id)
            }
            throw e
        } catch (e: Exception) {
            AppLog.e(TAG, "No se pudo descargar la canción ${track.title}", e)
            val userMsg = when {
                YouTubeMusicRepository.isBotBlockOrRateLimit(e.message) ->
                    YouTubeMusicRepository.formatUserFriendlyBlockMessage(e.message)
                e.message?.contains("410") == true -> "El enlace de audio expiró. Intenta de nuevo."
                e.message?.contains("timeout", ignoreCase = true) == true -> "Tiempo agotado. Verifica tu conexión."
                e.message?.contains("audio", ignoreCase = true) == true -> e.localizedMessage ?: "Error de audio"
                else -> e.localizedMessage?.takeIf {
                    it.contains("preview", ignoreCase = true) ||
                        it.contains("muestra", ignoreCase = true) ||
                        it.contains("30 seg", ignoreCase = true)
                } ?: com.auraplayer.util.FriendlyErrors.forThrowable(e, "No se pudo descargar la pista. Inténtalo de nuevo.")
            }
            cancelProgressNotification(track.id)
            controlFlags.remove(track.id)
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
        val saved = performSoulseekDownload(track.audioUrl, track, sanitize(track.artist), sanitize(track.title), file)
        registerOfflineRecord(track, saved)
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
    ): SavedDownload {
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
        val safeFileName = OfflineMediaNaming.safeFileName(safeArtist, safeTitle, ext)
        val soulseekRepo = SoulseekRepository.getInstance(context)
        var lastPercent = -1
        val onProgress: (Long, Long) -> Unit = progress@{ dl, total ->
            if (controlFlags[track.id] == "cancel" || controlFlags[track.id] == "pause") {
                throwIfControlled(track.id)
            }
            val pct = if (total > 0L) (dl * 100.0 / total).toInt().coerceIn(0, 100) else 0
            if (pct == lastPercent) return@progress
            lastPercent = pct
            currentProgress[track.id] = pct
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
                currentCoroutineContext().ensureActive()
                throwIfControlled(track.id)
                val updateValues = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                val updated = context.contentResolver.update(uri, updateValues, null, null) == 1
                if (!updated) {
                    try { context.contentResolver.delete(uri, null, null) } catch (_: Exception) {}
                    throw IllegalStateException("No se pudo finalizar el archivo de audio")
                }
                val saved = SavedDownload(
                    uri = uri,
                    filePath = null,
                    fileName = safeFileName,
                    mimeType = mimeType,
                    sizeBytes = fileSizeOf(uri, null),
                    expectedBytes = ready?.length()?.takeIf { it > 0L } ?: -1L
                )
                validateSavedOrThrow(track, saved)
                return saved
            } catch (e: Exception) {
                try { context.contentResolver.delete(uri, null, null) } catch (_: Exception) {}
                throw e
            }
        } else {
            val targetDir = downloadDirectoryOverride?.apply { if (!exists()) mkdirs() } ?: run {
                val publicMusicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "DaVEPlayer")
                if (publicMusicDir.exists() || publicMusicDir.mkdirs()) publicMusicDir
                else File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "DaVEPlayer").apply { mkdirs() }
            }
            val targetFile = File(targetDir, safeFileName)
            val partFile = File(targetDir, "$safeFileName.part")
            try {
                check(FileOutputStream(partFile).use { out ->
                    writeAudio(out)
                }) { "No se completó la descarga de Soulseek" }
                currentCoroutineContext().ensureActive()
                throwIfControlled(track.id)
                // Validar el .part completo antes de reemplazar la copia anterior.
                val partSaved = SavedDownload(
                    uri = Uri.fromFile(partFile),
                    filePath = partFile.absolutePath,
                    fileName = safeFileName,
                    mimeType = mimeType,
                    sizeBytes = partFile.length(),
                    expectedBytes = ready?.length()?.takeIf { it > 0L } ?: partFile.length()
                )
                validateSavedOrThrow(track, partSaved)
                // Reemplazo atómico: rename() sobre Linux/Android sustituye el destino
                // solo cuando la nueva copia está completa; la copia anterior queda intacta si falla.
                check(partFile.renameTo(targetFile)) { "No se pudo guardar el archivo de audio" }
            } catch (e: Exception) {
                partFile.delete()
                throw e
            }
            MediaScannerConnection.scanFile(context, arrayOf(targetFile.absolutePath), arrayOf(mimeType), null)
            return SavedDownload(
                uri = Uri.fromFile(targetFile),
                filePath = targetFile.absolutePath,
                fileName = safeFileName,
                mimeType = mimeType,
                sizeBytes = targetFile.length(),
                expectedBytes = ready?.length()?.takeIf { it > 0L } ?: targetFile.length()
            )
        }
    }

    private suspend fun performDownload(
        audioUrl: String,
        track: OnlineTrack,
        safeArtist: String,
        safeTitle: String
    ): SavedDownload {
        // Establish HTTP connection with multi-redirect support (CDNs, Storage)
        var currentUrl = audioUrl
        var connection: HttpURLConnection
        var redirectCount = 0
        var useRangeHeader = true

        val usePartResume = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
        val resumeDir: File? = if (usePartResume) {
            downloadDirectoryOverride?.apply { if (!exists()) mkdirs() } ?: run {
                val publicMusicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "DaVEPlayer")
                if (publicMusicDir.exists() || publicMusicDir.mkdirs()) {
                    publicMusicDir
                } else {
                    File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "DaVEPlayer").apply { mkdirs() }
                }
            }
        } else null
        val provisionalExt = when {
            currentUrl.contains("mime=audio%2fmp4", ignoreCase = true) ||
                currentUrl.contains("mime=audio/mp4", ignoreCase = true) ||
                currentUrl.contains("mime=video%2fmp4", ignoreCase = true) ||
                currentUrl.contains("mime=video/mp4", ignoreCase = true) ||
                currentUrl.contains(".m4a", ignoreCase = true) ||
                currentUrl.contains(".mp4", ignoreCase = true) -> ".m4a"
            currentUrl.contains("mime=audio%2fwebm", ignoreCase = true) ||
                currentUrl.contains("mime=audio/webm", ignoreCase = true) ||
                currentUrl.contains("webm", ignoreCase = true) ||
                currentUrl.contains("opus", ignoreCase = true) -> ".opus"
            else -> ".mp3"
        }
        val provisionalName = OfflineMediaNaming.safeFileName(safeArtist, safeTitle, provisionalExt.trimStart('.'))
        val provisionalPart = resumeDir?.let { File(it, "$provisionalName.part") }
        var requestedOffset = provisionalPart?.takeIf { it.exists() }?.length()?.coerceAtLeast(0L) ?: 0L
        var effectiveRangeStart = 0L
        val speedMeter = DownloadSpeedMeter()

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
                    YouTubeInnerTubeClient.TV_USER_AGENT
                isGoogleVideo && currentUrl.contains("c=WEB", ignoreCase = true) ->
                    YouTubeMusicRepository.WEB_USER_AGENT
                isGoogleVideo ->
                    YouTubeMusicRepository.ANDROID_USER_AGENT
                else ->
                    YouTubeMusicRepository.WEB_USER_AGENT
            }

            val requestOffset = if (useRangeHeader && usePartResume) requestedOffset else 0L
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
                    // Range reanuda un .part existente y también obtiene el tamaño total.
                    setRequestProperty("Range", HttpRangeResumeLogic.rangeHeader(requestOffset))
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
                // El servidor rechazó Range: reintentar sin cabecera desde el inicio.
                useRangeHeader = false
                requestedOffset = 0L
                connection.disconnect()
                continue
            }
            effectiveRangeStart = if (useRangeHeader) requestOffset else 0L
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

        val safeFileName = OfflineMediaNaming.safeFileName(safeArtist, safeTitle, extension.trimStart('.'))
        val contentLengthHeader = connection.getHeaderField("Content-Length")?.toLongOrNull()
            ?: connection.contentLengthLong.toLong().takeIf { it > 0L }
            ?: -1L
        val resumeOffset = if (usePartResume && effectiveRangeStart > 0L && responseCode == 206) {
            effectiveRangeStart
        } else 0L
        val totalExpectedBytes = HttpRangeResumeLogic.totalBytes(
            offsetBytes = resumeOffset,
            responseCode = responseCode,
            contentLength = contentLengthHeader,
            contentRangeHeader = connection.getHeaderField("Content-Range")
        )
        activeConnections[track.id] = connection
        val inputStream = try {
            connection.inputStream
        } catch (e: Exception) {
            activeConnections.remove(track.id)?.let { runCatching { it.disconnect() } }
            throw e
        }
        activeStreams[track.id] = inputStream

        var savedFileUri: Uri? = null
        var savedFilePath: String? = null
        var pendingMediaUri: Uri? = null
        var pendingPartFile: File? = null
        var targetAudioFile: File? = null

        try {
            // Android 10+: se escribe en una entrada PENDING nueva sin tocar la copia
            // anterior; el reemplazo ocurre solo cuando la descarga está completa.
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
                pendingMediaUri = uri
                val outputStream = context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("No se pudo abrir el archivo en MediaStore")
                outputStream.use { out ->
                    streamWithProgress(
                        inputStream = inputStream,
                        outputStream = out,
                        contentLength = totalExpectedBytes,
                        trackId = track.id,
                        title = track.title,
                        subtitle = track.artist,
                        initialBytes = 0L,
                        speedMeter = speedMeter
                    )
                }
                savedFileUri = uri
            } else {
                // Android 9 o inferior (y JVM): se escribe en un .part y se renombra al final.
                val targetDir = resumeDir ?: File(context.filesDir, "downloads/DaVEPlayer").apply { mkdirs() }
                val targetFile = File(targetDir, safeFileName)
                val partFile = File(targetDir, "$safeFileName.part")
                targetAudioFile = targetFile
                pendingPartFile = partFile
                val canAppend = resumeOffset > 0L && partFile.exists() && partFile.length() == resumeOffset
                if (resumeOffset > 0L && !canAppend) {
                    // El .part no coincide con el offset pedido: reiniciar limpio en el siguiente intento.
                    runCatching { partFile.delete() }
                    runCatching { provisionalPart?.delete() }
                    throw IOException("No se pudo reanudar el archivo parcial; se reiniciará la descarga")
                }
                val initialBytes = if (canAppend) resumeOffset else 0L
                FileOutputStream(partFile, canAppend).use { outputStream ->
                    streamWithProgress(
                        inputStream = inputStream,
                        outputStream = outputStream,
                        contentLength = totalExpectedBytes,
                        trackId = track.id,
                        title = track.title,
                        subtitle = track.artist,
                        initialBytes = initialBytes,
                        speedMeter = speedMeter
                    )
                }
                savedFilePath = targetFile.absolutePath
                savedFileUri = Uri.fromFile(targetFile)
            }

            // La red ya no se necesita: liberar antes de descargar carátula/letra.
            closeTransfer(track.id)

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

            // Último punto de control: si se canceló durante el etiquetado, se descarta
            // el archivo nuevo y la copia buena anterior permanece intacta.
            currentCoroutineContext().ensureActive()
            throwIfControlled(track.id)
            if (controlFlags[track.id] == "cancel") {
                throw DownloadControlException(paused = false, progress = currentProgress[track.id] ?: 0)
            }

            val publishedUri = pendingMediaUri
            if (publishedUri != null) {
                val resolver = context.contentResolver
                val idSegment = publishedUri.lastPathSegment.orEmpty()

                // 1) Publicar la copia nueva (IS_PENDING=0).
                val publishValues = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                val published = resolver.update(publishedUri, publishValues, null, null) == 1
                if (!published) throw IllegalStateException("No se pudo finalizar el archivo de audio")

                // 2) Validar la copia nueva ANTES de borrar la anterior. Si es inválida,
                // validateSavedOrThrow elimina solo la nueva y la copia buena permanece.
                val pendingSaved = SavedDownload(
                    uri = publishedUri,
                    filePath = null,
                    fileName = safeFileName,
                    mimeType = mimeType,
                    sizeBytes = fileSizeOf(publishedUri, null),
                    expectedBytes = totalExpectedBytes.takeIf { it > 0L } ?: -1L
                )
                validateSavedOrThrow(track, pendingSaved)

                // 3) Recién ahora borrar copias anteriores con el mismo nombre, sin tocar la nueva.
                val selection = buildString {
                    append("${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} = ?")
                    if (idSegment.isNotBlank()) append(" AND ${MediaStore.Audio.Media._ID} != ?")
                }
                val selectionArgs = if (idSegment.isNotBlank()) arrayOf(safeFileName, "Music/DaVEPlayer/", idSegment)
                else arrayOf(safeFileName, "Music/DaVEPlayer/")
                try {
                    resolver.delete(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, selection, selectionArgs)
                } catch (e: Exception) {
                    AppLog.d(TAG, "No se pudo borrar la copia anterior en MediaStore", e)
                }

                // 4) Si MediaStore deduplicó el nombre al insertar, restaurar el nombre canónico.
                val renameValues = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, safeFileName)
                }
                try {
                    resolver.update(publishedUri, renameValues, null, null)
                } catch (e: Exception) {
                    AppLog.d(TAG, "No se pudo restaurar el nombre final en MediaStore", e)
                }
                pendingMediaUri = null
                try {
                    val audioFullPath = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "DaVEPlayer/$safeFileName").absolutePath
                    MediaScannerConnection.scanFile(context, arrayOf(audioFullPath), arrayOf(mimeType), null)
                } catch (_: Exception) {}
            } else if (targetAudioFile != null && pendingPartFile != null) {
                val part = pendingPartFile
                val target = targetAudioFile!!
                // Validar el .part completo antes de reemplazar la copia anterior.
                val partSaved = SavedDownload(
                    uri = Uri.fromFile(part),
                    filePath = part.absolutePath,
                    fileName = safeFileName,
                    mimeType = mimeType,
                    sizeBytes = part.length(),
                    expectedBytes = totalExpectedBytes.takeIf { it > 0L } ?: -1L
                )
                validateSavedOrThrow(track, partSaved)
                // En Android/Linux rename() reemplaza atómicamente el archivo existente.
                if (!part.renameTo(target)) {
                    throw IllegalStateException("No se pudo guardar el archivo de audio")
                }
                pendingPartFile = null
                MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf(mimeType), null)
            }

            val finalUri = savedFileUri
            if (finalUri == null && savedFilePath == null) {
                throw IllegalStateException("No se pudo guardar el archivo de audio")
            }
            val saved = SavedDownload(
                uri = finalUri,
                filePath = savedFilePath,
                fileName = safeFileName,
                mimeType = mimeType,
                sizeBytes = fileSizeOf(finalUri, savedFilePath),
                expectedBytes = totalExpectedBytes.takeIf { it > 0L } ?: -1L
            )
            return saved
        } catch (e: Exception) {
            closeTransfer(track.id)
            pendingMediaUri?.let { uri ->
                try { context.contentResolver.delete(uri, null, null) } catch (_: Exception) {}
            }
            pendingPartFile?.let { part ->
                val cancelled = (e is DownloadControlException && !e.paused) ||
                    e is InvalidDownloadException ||
                    e is CancellationException ||
                    controlFlags[track.id] == "cancel"
                val pausedMeanwhile = controlFlags[track.id] == "pause" ||
                    (e is DownloadControlException && e.paused)
                // Cancelar elimina el .part; pausar/fallo de red lo conserva para reanudar con Range.
                val keepForResume = !cancelled && (pausedMeanwhile || e !is DownloadControlException)
                if (!keepForResume) {
                    try { part.delete() } catch (_: Exception) {}
                }
            }
            throw e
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
                        .firstOrNull {
                            it.effectiveDownloadable && it.audioUrl.isNotBlank() &&
                                TrackMatchPolicy.matches(it.title, it.artist, t, a)
                        }
                }
            },
            ccMixterProvider = { a, t ->
                val override = ccMixterFallbackResolverOverride
                if (override != null) {
                    override(a, t)
                } else {
                    ccMixterRepo.searchTracks("$a $t", limit = 5)
                        .firstOrNull {
                            it.effectiveDownloadable && it.audioUrl.isNotBlank() &&
                                TrackMatchPolicy.matches(it.title, it.artist, t, a)
                        }
                }
            },
            tag = TAG
        )
        return resolver.resolve(artist, title)?.url
    }

    private suspend fun streamWithProgress(
        inputStream: java.io.InputStream,
        outputStream: OutputStream,
        contentLength: Long,
        trackId: String,
        title: String = "",
        subtitle: String = "",
        initialBytes: Long = 0L,
        speedMeter: DownloadSpeedMeter = DownloadSpeedMeter()
    ) {
        val bufferedIn = if (inputStream is java.io.BufferedInputStream) inputStream else java.io.BufferedInputStream(inputStream, 65536)
        val bufferedOut = if (outputStream is java.io.BufferedOutputStream) outputStream else java.io.BufferedOutputStream(outputStream, 65536)
        val buffer = ByteArray(65536) // 64KB high-speed download buffer
        var bytesRead: Int
        var totalBytesRead = initialBytes.coerceAtLeast(0L)
        var lastReportedProgress = if (contentLength > 0L) {
            ((totalBytesRead * 100) / contentLength).toInt().coerceIn(0, 99)
        } else -1
        var lastNotifProgress = -1
        var lastSpeed = 0L
        var lastSpeedUpdateMs = 0L
        speedMeter.reset(totalBytesRead, System.currentTimeMillis())

        if (title.isNotBlank()) {
            showProgressNotification(
                trackId,
                title,
                subtitle,
                lastReportedProgress.coerceAtLeast(0),
                isIndeterminate = contentLength <= 0L
            )
        }

        while (true) {
            if (trackId.isNotBlank()) {
                when (controlFlags[trackId]) {
                    "pause" -> throw DownloadControlException(paused = true, progress = currentProgress[trackId] ?: lastReportedProgress.coerceAtLeast(0))
                    "cancel" -> throw DownloadControlException(paused = false, progress = currentProgress[trackId] ?: lastReportedProgress.coerceAtLeast(0))
                }
            }
            currentCoroutineContext().ensureActive()
            val read = try {
                bufferedIn.read(buffer)
            } catch (e: IOException) {
                // cancelDownload cierra el stream para desbloquear read(): traducir a la señal correcta.
                if (!currentCoroutineContext().isActive) throw CancellationException("Descarga cancelada", e)
                throwIfControlled(trackId)
                throw e
            }
            if (read == -1) break
            // No escribir ni un byte más si la cancelación/pausa llegó durante el read().
            currentCoroutineContext().ensureActive()
            throwIfControlled(trackId)
            bytesRead = read
            bufferedOut.write(buffer, 0, bytesRead)
            totalBytesRead += bytesRead
            val nowMs = System.currentTimeMillis()
            val speed = speedMeter.onBytes(totalBytesRead, nowMs)
            if (contentLength > 0L) {
                val progress = ((totalBytesRead * 100) / contentLength).toInt().coerceIn(0, 99)
                val speedChanged = speed != lastSpeed && nowMs - lastSpeedUpdateMs >= 500L
                if (progress > lastReportedProgress || speedChanged) {
                    val progressChanged = progress != lastReportedProgress
                    lastReportedProgress = progress
                    lastSpeed = speed
                    lastSpeedUpdateMs = nowMs
                    currentProgress[trackId] = progress
                    updateState(
                        trackId,
                        DownloadStatus.Downloading(
                            progress = progress,
                            speedBytesPerSec = speed,
                            downloadedBytes = totalBytesRead,
                            totalBytes = contentLength
                        )
                    )
                    if (progressChanged && (progress - lastNotifProgress >= 4 || progress >= 99)) {
                        lastNotifProgress = progress
                        if (title.isNotBlank()) {
                            showProgressNotification(trackId, title, subtitle, progress, false)
                        }
                    }
                }
            } else {
                val sinceUpdate = nowMs - lastSpeedUpdateMs
                if (sinceUpdate >= 500L || (speed > 0L && lastSpeed == 0L)) {
                    lastSpeed = speed
                    lastSpeedUpdateMs = nowMs
                    updateState(
                        trackId,
                        DownloadStatus.Downloading(
                            progress = lastReportedProgress.coerceAtLeast(0),
                            speedBytesPerSec = speed,
                            downloadedBytes = totalBytesRead,
                            totalBytes = contentLength
                        )
                    )
                }
            }
        }
        bufferedOut.flush()
    }

    private fun isSupportedCoverHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val jpeg = (bytes[0].toInt() and 0xFF) == 0xFF && (bytes[1].toInt() and 0xFF) == 0xD8
        val png = (bytes[0].toInt() and 0xFF) == 0x89 && bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'N'.code.toByte() && bytes[3] == 'G'.code.toByte()
        val webp = bytes.size >= 12 &&
            String(bytes, 0, 4, Charsets.ISO_8859_1) == "RIFF" &&
            String(bytes, 8, 4, Charsets.ISO_8859_1) == "WEBP"
        val gif = String(bytes, 0, 4, Charsets.ISO_8859_1) == "GIF8"
        val bmp = (bytes[0].toInt() and 0xFF) == 0x42 && (bytes[1].toInt() and 0xFF) == 0x4D
        return jpeg || png || webp || gif || bmp
    }

    private fun downloadCoverArt(artist: String, title: String, coverUrl: String, mediaStoreId: Long? = null, safeFileName: String? = null) {
        try {
            val conn = URL(coverUrl).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.instanceFollowRedirects = true
            try {
                if (conn.responseCode != 200) return
                val contentType = conn.contentType?.lowercase().orEmpty()
                if (contentType.isNotBlank() &&
                    (contentType.startsWith("text/") || contentType.contains("json") || contentType.contains("html"))
                ) return
                val declaredLength = conn.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
                if (declaredLength > MAX_COVER_BYTES) {
                    AppLog.w(TAG, "Carátula omitida: excede el límite de tamaño")
                    return
                }
                val bytes = conn.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_COVER_BYTES) return
                        out.write(buffer, 0, read)
                    }
                    out.toByteArray()
                }
                if (bytes.isEmpty() || !isSupportedCoverHeader(bytes)) return

                // CoverArtManager guarda un archivo canónico y resuelve los alias por prefs;
                // no se duplican copias por título, id o nombre de archivo.
                CoverArtManager(context).registerCover(
                    title = title,
                    artist = artist,
                    fileName = safeFileName ?: "",
                    coverBytes = bytes
                )
            } finally {
                runCatching { conn.disconnect() }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo descargar la carátula durante la descarga", e)
        }
    }

    private fun writeBytesAtomically(target: File, bytes: ByteArray) {
        val parent = target.parentFile ?: return
        if (!parent.exists()) parent.mkdirs()
        val tmp = File(parent, "${target.name}.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(bytes)
            out.flush()
            runCatching { out.fd.sync() }
        }
        if (!tmp.renameTo(target)) {
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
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
        val downloadId = DownloadQueueLogic.videoKeyForTrack(track)
        // Un solo job activo por video: pulsar dos veces no duplica la descarga ni el muxado.
        val job = synchronized(jobLock) {
            if (activeJobs.containsKey(downloadId)) return@withContext
            controlFlags.remove(downloadId)
            currentProgress[downloadId] = 0
            _trackRegistry.value = _trackRegistry.value + (downloadId to track)
            // Cola durable: si el proceso muere durante la descarga del video, el worker
            // relanzará downloadVideo con la clave vid_* al reiniciar.
            addPendingQueueTrack(track, downloadId)
            val launched = engineScope.launch(start = CoroutineStart.LAZY) {
                try {
                    runVideoDownload(track, downloadId, onComplete, onError)
                } finally {
                    // En pausa la pista sigue pendiente: si el proceso muere, el worker
                    // la relanza con la clave vid_* y retoma el .part con Range.
                    val paused = _downloadStates.value[downloadId] is DownloadStatus.Paused
                    if (!paused) removePendingQueueTrack(downloadId)
                    val self = currentCoroutineContext()[Job]
                    synchronized(jobLock) {
                        if (activeJobs[downloadId] === self) {
                            activeJobs.remove(downloadId)
                            if (controlFlags[downloadId] != "pause") controlFlags.remove(downloadId)
                            currentProgress.remove(downloadId)
                        }
                    }
                    closeTransfer(downloadId)
                }
            }
            activeJobs[downloadId] = launched
            launched
        }
        job.start()
        job.join()
    }

    private suspend fun runVideoDownload(
        track: OnlineTrack,
        downloadId: String,
        onComplete: (() -> Unit)?,
        onError: ((String) -> Unit)?
    ) = withContext(Dispatchers.IO) {
        _trackRegistry.value = _trackRegistry.value + (downloadId to track)
        updateState(downloadId, DownloadStatus.Downloading(0))

        try {
            val isYouTubeTrack = track.id.startsWith("yt_") ||
                track.source.contains("YouTube", ignoreCase = true) ||
                track.realSourceName.contains("youtube", ignoreCase = true) ||
                track.audioUrl.contains("youtube.com", ignoreCase = true) ||
                track.audioUrl.contains("youtu.be/", ignoreCase = true)
            val ytUrl = when {
                track.audioUrl.contains("youtube.com", ignoreCase = true) ||
                    track.audioUrl.contains("youtu.be/", ignoreCase = true) -> track.audioUrl
                track.streamUrl.contains("youtube.com", ignoreCase = true) ||
                    track.streamUrl.contains("youtu.be/", ignoreCase = true) -> track.streamUrl
                else -> ""
            }
            var videoId = when {
                track.id.startsWith("yt_") -> track.id.removePrefix("yt_")
                isYouTubeTrack && track.rawTrackId.isNotBlank() && !track.rawTrackId.startsWith("online_") ->
                    track.rawTrackId.removePrefix("yt_")
                ytUrl.contains("v=") -> ytUrl.substringAfter("v=").substringBefore("&").substringBefore("#")
                ytUrl.contains("youtu.be/") -> ytUrl.substringAfter("youtu.be/").substringBefore("?").substringBefore("#")
                ytUrl.contains("/shorts/") -> ytUrl.substringAfter("/shorts/").substringBefore("?").substringBefore("#")
                ytUrl.contains("/embed/") -> ytUrl.substringAfter("/embed/").substringBefore("?").substringBefore("#")
                else -> ""
            }

            if (videoId.isBlank() && !track.audioUrl.contains(".mp4", ignoreCase = true)) {
                val query = "${track.artist} ${track.title}".trim()
                if (query.isNotBlank()) {
                    val fallbackBest = youtubeRepo.searchYouTube(query)
                        .firstOrNull { TrackMatchPolicy.matches(it.title, it.artist, track.title, track.artist) }
                    videoId = fallbackBest?.id?.removePrefix("yt_").orEmpty()
                }
            }

            val safeTitle = OfflineMediaNaming.sanitizePart(
                track.title,
                "DaVE_Video_${System.currentTimeMillis()}"
            )
            val fileName = "$safeTitle.mp4"

            // 1. Primary for YouTube: Adaptive video/mp4 (avc1) + audio/mp4 (m4a) muxed losslessly via MediaMuxer.
            // Reintenta con un par fresco si falla un formato/URL caducado (sin activar cooldown global).
            if (videoId.isNotBlank()) {
                var adaptivePair = youtubeRepo.resolveAdaptiveVideoAudioPair(videoId)
                for (adaptiveAttempt in 1..2) {
                    val pair = adaptivePair ?: break
                    try {
                        AppLog.d(TAG, "Descargando y muxando MP4+M4A adaptativo (${pair.qualityLabel}) para ${track.title}")
                        downloadAndMuxAdaptiveVideo(pair, downloadId, fileName, track.title)
                        updateState(downloadId, DownloadStatus.Completed)
                        cancelProgressNotification(downloadId)
                        showDownloadCompletedNotification(track.title, "Video MP4")
                        onDownloadCompleted?.invoke(track)
                        withContext(Dispatchers.Main) { onComplete?.invoke() }
                        return@withContext
                    } catch (control: DownloadControlException) {
                        throw control
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (muxErr: Exception) {
                        AppLog.w(TAG, "Fallo en muxing adaptativo MP4+M4A (intento $adaptiveAttempt), intentando stream directo muxed: ${muxErr.message}")
                        adaptivePair = if (adaptiveAttempt < 2) {
                            youtubeRepo.resolveAdaptiveVideoAudioPair(videoId)
                        } else {
                            null
                        }
                    }
                }
            }

            // 2. Fallback: direct muxed MP4 stream (NewPipe / Invidious / Cobalt / direct .mp4 URL)
            val resolvedStreamPair: Pair<String, String>? = if (videoId.isNotBlank()) {
                youtubeRepo.resolveVideoStreamWithAgent(videoId, muxedOnly = true)
            } else null
            var videoStreamUrl: String? = resolvedStreamPair?.first
            var videoStreamAgent: String? = resolvedStreamPair?.second

            if (videoStreamUrl.isNullOrBlank() && track.audioUrl.contains(".mp4", ignoreCase = true)) {
                videoStreamUrl = track.audioUrl
                videoStreamAgent = null
            }

            if (videoStreamUrl.isNullOrBlank()) {
                throw IllegalStateException("No se pudo obtener el stream de video MP4 de YouTube.")
            }

            var lastVideoException: Exception? = null
            for (attempt in 1..3) {
                try {
                    val currentVideoUrl = videoStreamUrl ?: throw IllegalStateException("No se pudo obtener el stream de video MP4 de YouTube.")
                    performVideoDownload(currentVideoUrl, downloadId, fileName, track.title, videoStreamAgent)

                    updateState(downloadId, DownloadStatus.Completed)
                    cancelProgressNotification(downloadId)
                    showDownloadCompletedNotification(track.title, "Video MP4")
                    onDownloadCompleted?.invoke(track)
                    withContext(Dispatchers.Main) {
                        onComplete?.invoke()
                    }
                    return@withContext
                } catch (control: DownloadControlException) {
                    throw control
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    lastVideoException = e
                    AppLog.w(TAG, "Intento de descarga de video $attempt falló: ${e.message}", e)

                    val failedStatus = Regex("código\\s+(\\d{3})")
                        .find(e.message.orEmpty())
                        ?.groupValues?.getOrNull(1)?.toIntOrNull()
                    if (videoId.isNotBlank() && failedStatus in setOf(403, 410, 416)) {
                        youtubeRepo.invalidateVerifiedStreamCaches(videoId)
                    }
                    if (attempt < 3 && videoId.isNotBlank()) {
                        val freshPair = if (attempt == 2) {
                            val cobalt = youtubeRepo.queryCobaltApi(videoId, isVideo = true)
                            if (!cobalt.isNullOrBlank()) {
                                Pair(cobalt, YouTubeMusicRepository.WEB_USER_AGENT)
                            } else {
                                youtubeRepo.resolveVideoStreamWithAgent(videoId, muxedOnly = true)
                            }
                        } else {
                            youtubeRepo.resolveVideoStreamWithAgent(videoId, muxedOnly = true)
                        }
                        val freshVideoUrl = freshPair?.first
                        if (!freshVideoUrl.isNullOrBlank() && freshVideoUrl != videoStreamUrl) {
                            videoStreamUrl = freshVideoUrl
                            videoStreamAgent = freshPair.second
                            continue
                        }
                    }
                }
            }
            throw lastVideoException ?: IllegalStateException("Error al descargar el video")
        } catch (control: DownloadControlException) {
            cancelProgressNotification(downloadId)
            if (control.paused) {
                updateState(
                    downloadId,
                    DownloadStatus.Paused(control.progress.coerceIn(0, 99), "Descarga de video en pausa")
                )
            } else {
                removeEntry(downloadId)
            }
            controlFlags.remove(downloadId)
        } catch (cancelled: CancellationException) {
            cancelProgressNotification(downloadId)
            if (controlFlags[downloadId] == "cancel" || _downloadStates.value[downloadId] is DownloadStatus.Downloading) {
                removeEntry(downloadId)
            }
            throw cancelled
        } catch (e: Exception) {
            AppLog.e(TAG, "No se pudo descargar el video ${track.title}", e)
            val userMsg = com.auraplayer.util.FriendlyErrors.forThrowable(e, "No se pudo descargar el video. Inténtalo de nuevo.")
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
        val tempVideo = File(context.cacheDir, VideoDownloadResumeLogic.partialFileName(downloadId, "v"))
        val tempAudio = File(context.cacheDir, VideoDownloadResumeLogic.partialFileName(downloadId, "a"))
        val tempMuxed = File(context.cacheDir, VideoDownloadResumeLogic.partialFileName(downloadId, "mux"))
        var completed = false
        try {
            downloadRawToFile(pair.videoUrl, tempVideo, pair.userAgent, downloadId, videoTitle, "Video", 0, 55)
            downloadRawToFile(pair.audioUrl, tempAudio, pair.userAgent, downloadId, videoTitle, "Audio", 55, 85)
            updateState(downloadId, DownloadStatus.Downloading(88))
            showProgressNotification(downloadId, videoTitle, "Uniendo audio y video...", 88, isIndeterminate = true)

            muxMp4AndM4a(tempVideo, tempAudio, tempMuxed)
            check(tempMuxed.exists() && tempMuxed.length() > 1024L) { "El archivo MP4 combinado quedó vacío" }

            updateState(downloadId, DownloadStatus.Downloading(96))
            saveCompletedVideoFile(tempMuxed, fileName, videoTitle)
            completed = true
        } catch (control: DownloadControlException) {
            if (!control.paused) {
                runCatching { tempVideo.delete() }
                runCatching { tempAudio.delete() }
            }
            throw control
        } catch (cancelled: CancellationException) {
            runCatching { tempVideo.delete() }
            runCatching { tempAudio.delete() }
            throw cancelled
        } catch (e: Exception) {
            runCatching { tempVideo.delete() }
            runCatching { tempAudio.delete() }
            throw e
        } finally {
            runCatching { tempMuxed.delete() }
            if (completed) {
                runCatching { tempVideo.delete() }
                runCatching { tempAudio.delete() }
            }
        }
    }

    private suspend fun downloadRawToFile(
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
        var existingOffset = if (dest.exists()) dest.length().coerceAtLeast(0L) else 0L
        while (true) {
            conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 25000
                readTimeout = 30000
                requestMethod = "GET"
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Accept-Encoding", "identity;q=1, *;q=0")
                if (useRange) {
                    setRequestProperty(
                        "Range",
                        if (existingOffset > 0L) HttpRangeResumeLogic.rangeHeader(existingOffset) else "bytes=0-"
                    )
                }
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
            if (code == 416 && existingOffset > 0L) {
                conn.disconnect()
                runCatching { dest.delete() }
                existingOffset = 0L
                continue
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
        val contentLength = conn.getHeaderField("Content-Length")?.toLongOrNull() ?: conn.contentLengthLong
        val append = HttpRangeResumeLogic.shouldAppend(existingOffset, code)
        val startOffset = if (append) existingOffset else 0L
        val totalBytes = HttpRangeResumeLogic.totalBytes(
            offsetBytes = existingOffset,
            responseCode = code,
            contentLength = contentLength,
            contentRangeHeader = conn.getHeaderField("Content-Range")
        ).let { if (it > 0L) it else contentLength }
        val input = conn.inputStream
        activeConnections[downloadId] = conn
        activeStreams[downloadId] = input
        try {
            FileOutputStream(dest, append).buffered(65536).use { output ->
                val buf = ByteArray(65536)
                var downloaded = startOffset
                var lastPct = -1
                while (true) {
                    throwIfControlled(downloadId)
                    currentCoroutineContext().ensureActive()
                    val read = try {
                        input.read(buf)
                    } catch (e: IOException) {
                        if (!currentCoroutineContext().isActive) throw CancellationException("Descarga cancelada", e)
                        throwIfControlled(downloadId)
                        throw e
                    }
                    if (read == -1) break
                    throwIfControlled(downloadId)
                    output.write(buf, 0, read)
                    downloaded += read
                    if (totalBytes > 0L) {
                        val ratio = (downloaded.toDouble() / totalBytes.toDouble()).coerceIn(0.0, 1.0)
                        val pct = startPct + (ratio * (endPct - startPct)).toInt().coerceIn(startPct, endPct)
                        if (pct != lastPct) {
                            lastPct = pct
                            currentProgress[downloadId] = pct
                            updateState(downloadId, DownloadStatus.Downloading(pct))
                            if (pct % 5 == 0) showProgressNotification(downloadId, title, stageLabel, pct, false)
                        }
                    }
                }
                output.flush()
            }
        } finally {
            activeStreams.remove(downloadId)?.let { runCatching { it.close() } }
            activeConnections.remove(downloadId)?.let { runCatching { it.disconnect() } }
            runCatching { input.close() }
            runCatching { conn.disconnect() }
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
        val expectedSize = sourceFile.length()
        if (expectedSize <= 0L) throw IllegalStateException("El video combinado está vacío")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && videoDownloadDirectoryOverride == null) {
            val resolver = context.contentResolver
            var pendingUri: Uri? = null
            try {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.TITLE, videoTitle)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/DaVEPlayer")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("No se pudo crear el video en MediaStore")
                pendingUri = uri
                val out = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException("No se pudo abrir el video en MediaStore")
                out.use { destination ->
                    sourceFile.inputStream().buffered(65536).use { input -> input.copyTo(destination) }
                }
                val copiedSize = fileSizeOf(uri, null)
                if (copiedSize <= 0L || copiedSize != expectedSize) {
                    throw IllegalStateException("Copia de video incompleta ($copiedSize de $expectedSize bytes)")
                }
                val updated = resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) },
                    null,
                    null
                ) == 1
                if (!updated) throw IllegalStateException("No se pudo finalizar el video en MediaStore")
                pendingUri = null
                val idSegment = uri.lastPathSegment.orEmpty()
                val selection = buildString {
                    append("${MediaStore.Video.Media.DISPLAY_NAME} = ? AND ${MediaStore.Video.Media.RELATIVE_PATH} = ?")
                    if (idSegment.isNotBlank()) append(" AND ${MediaStore.Video.Media._ID} != ?")
                }
                val selectionArgs = if (idSegment.isNotBlank()) arrayOf(fileName, "Movies/DaVEPlayer/", idSegment)
                else arrayOf(fileName, "Movies/DaVEPlayer/")
                runCatching { resolver.delete(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, selection, selectionArgs) }
                val fullPath = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "DaVEPlayer/$fileName").absolutePath
                MediaScannerConnection.scanFile(context, arrayOf(fullPath), arrayOf("video/mp4"), null)
                return
            } catch (e: Exception) {
                pendingUri?.let { runCatching { resolver.delete(it, null, null) } }
                AppLog.w(TAG, "Escritura de video combinado en MediaStore falló, usando almacenamiento directo: ${e.message}")
            }
        }
        val overrideDir = videoDownloadDirectoryOverride
        val targetDir = if (overrideDir != null) {
            overrideDir.apply { mkdirs() }
        } else {
            val publicMoviesDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "DaVEPlayer")
            if (publicMoviesDir.exists() || publicMoviesDir.mkdirs()) publicMoviesDir
            else File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "DaVEPlayer").apply { mkdirs() }
        }
        val targetFile = File(targetDir, fileName)
        val partFile = File(targetDir, "$fileName.part")
        try {
            sourceFile.inputStream().buffered(65536).use { input ->
                FileOutputStream(partFile).use { out -> input.copyTo(out) }
            }
            if (partFile.length() <= 0L || partFile.length() != expectedSize) {
                throw IllegalStateException("No se completó la copia del video combinado")
            }
            if (!partFile.renameTo(targetFile)) throw IllegalStateException("No se pudo guardar el video")
        } catch (e: Exception) {
            runCatching { partFile.delete() }
            throw e
        }
        MediaScannerConnection.scanFile(context, arrayOf(targetFile.absolutePath), arrayOf("video/mp4"), null)
    }

    private suspend fun performVideoDownload(
        videoUrl: String,
        downloadId: String,
        fileName: String,
        videoTitle: String,
        userAgentOverride: String? = null
    ) = withContext(Dispatchers.IO) {
        // El MP4 se descarga primero a un .part determinista en caché: así se reanuda con Range
        // tras pausa/corte de red y solo se publica en MediaStore cuando está completo.
        val partFile = File(context.cacheDir, VideoDownloadResumeLogic.partialFileName(downloadId, "mp4"))
        var currentUrl = videoUrl
        var connection: HttpURLConnection
        var redirectCount = 0
        var useRangeHeader = true
        var rangeReset = 0

        while (true) {
            val existingOffset = if (partFile.exists()) partFile.length().coerceAtLeast(0L) else 0L
            val url = URL(currentUrl)
            val isGoogleVideo = currentUrl.contains("googlevideo.com", ignoreCase = true)
            val inferredUa = when {
                isGoogleVideo && currentUrl.contains("c=ANDROID_VR", ignoreCase = true) ->
                    "Mozilla/5.0 (Linux; Android 12; Quest 3) AppleWebKit/537.36"
                isGoogleVideo && currentUrl.contains("c=VISIONOS", ignoreCase = true) ->
                    "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3 Safari/605.1.15"
                isGoogleVideo && currentUrl.contains("c=ANDROID", ignoreCase = true) ->
                    YouTubeMusicRepository.ANDROID_USER_AGENT
                isGoogleVideo && currentUrl.contains("c=IOS", ignoreCase = true) ->
                    YouTubeMusicRepository.IOS_USER_AGENT
                isGoogleVideo && currentUrl.contains("c=TVHTML5", ignoreCase = true) ->
                    YouTubeInnerTubeClient.TV_USER_AGENT
                isGoogleVideo && currentUrl.contains("c=WEB", ignoreCase = true) ->
                    YouTubeMusicRepository.WEB_USER_AGENT
                isGoogleVideo ->
                    YouTubeMusicRepository.ANDROID_USER_AGENT
                else ->
                    YouTubeMusicRepository.WEB_USER_AGENT
            }
            val ua = userAgentOverride?.takeIf { it.isNotBlank() } ?: inferredUa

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
                    setRequestProperty(
                        "Range",
                        if (existingOffset > 0L) HttpRangeResumeLogic.rangeHeader(existingOffset) else "bytes=0-"
                    )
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
            if (code == 416 && existingOffset > 0L && rangeReset < 1) {
                connection.disconnect()
                runCatching { partFile.delete() }
                rangeReset++
                continue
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

        val existingOffset = if (partFile.exists()) partFile.length().coerceAtLeast(0L) else 0L
        val append = HttpRangeResumeLogic.shouldAppend(existingOffset, responseCode)
        val startOffset = if (append) existingOffset else 0L
        val contentLength = connection.getHeaderField("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
            ?: connection.contentLengthLong.takeIf { it > 0L }
            ?: -1L
        val totalBytes = HttpRangeResumeLogic.totalBytes(
            offsetBytes = existingOffset,
            responseCode = responseCode,
            contentLength = contentLength,
            contentRangeHeader = connection.getHeaderField("Content-Range")
        ).let { if (it > 0L) it else contentLength }
        val inputStream = connection.inputStream
        activeConnections[downloadId] = connection
        activeStreams[downloadId] = inputStream

        try {
            FileOutputStream(partFile, append).use { output ->
                streamWithProgress(
                    inputStream = inputStream,
                    outputStream = output,
                    contentLength = totalBytes,
                    trackId = downloadId,
                    title = videoTitle,
                    subtitle = "Video MP4",
                    initialBytes = startOffset
                )
            }
            val size = partFile.length()
            if (size <= 0L) throw IllegalStateException("El video descargado está vacío")
            if (totalBytes > 0L && size < totalBytes) {
                throw IllegalStateException("Video truncado ($size de $totalBytes bytes)")
            }
            saveCompletedVideoFile(partFile, fileName, videoTitle)
            runCatching { partFile.delete() }
            try {
                val fullVideoPath = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    "DaVEPlayer/$fileName"
                ).absolutePath
                MediaScannerConnection.scanFile(context, arrayOf(fullVideoPath), arrayOf("video/mp4"), null)
            } catch (e: Exception) {
                AppLog.d(TAG, "No se pudo reescanear el video guardado", e)
            }
        } catch (e: Exception) {
            val cancelled = (e is DownloadControlException && !e.paused) ||
                e is CancellationException ||
                controlFlags[downloadId] == "cancel"
            // Pausa o fallo de red: conservar el .part para reanudar con Range.
            if (cancelled) runCatching { partFile.delete() }
            throw e
        } finally {
            activeStreams.remove(downloadId)?.let { runCatching { it.close() } }
            activeConnections.remove(downloadId)?.let { runCatching { it.disconnect() } }
            runCatching { inputStream.close() }
            runCatching { connection.disconnect() }
        }
    }

    private fun updateState(trackId: String, status: DownloadStatus) {
        val current = _downloadStates.value.toMutableMap()
        current[trackId] = status
        _downloadStates.value = current
        persistRegistry()
    }

    private fun sanitize(text: String): String =
        OfflineMediaNaming.sanitizePart(text, "")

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
