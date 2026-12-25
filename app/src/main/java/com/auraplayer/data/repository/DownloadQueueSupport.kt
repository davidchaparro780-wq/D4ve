package com.auraplayer.data.repository

import android.content.Context
import android.os.storage.StorageManager
import com.auraplayer.data.model.OnlineTrack
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Mide la velocidad real de descarga en bytes/s con una ventana corta y emite
 * actualizaciones acotadas para no saturar Compose ni las notificaciones.
 */
class DownloadSpeedMeter(
    private val windowMs: Long = 700L
) {
    private var windowStartMs: Long = -1L
    private var windowStartBytes: Long = 0L
    private var lastSpeedBytesPerSec: Long = 0L

    val speedBytesPerSec: Long get() = lastSpeedBytesPerSec

    fun reset(initialBytes: Long = 0L, nowMs: Long = System.currentTimeMillis()) {
        windowStartMs = nowMs
        windowStartBytes = initialBytes
        lastSpeedBytesPerSec = 0L
    }

    fun onBytes(totalBytes: Long, nowMs: Long = System.currentTimeMillis()): Long {
        if (windowStartMs < 0L) {
            reset(totalBytes, nowMs)
            return 0L
        }
        val elapsed = nowMs - windowStartMs
        if (elapsed >= windowMs) {
            val delta = (totalBytes - windowStartBytes).coerceAtLeast(0L)
            lastSpeedBytesPerSec = (delta * 1000L) / elapsed.coerceAtLeast(1L)
            windowStartMs = nowMs
            windowStartBytes = totalBytes
        }
        return lastSpeedBytesPerSec
    }
}

data class DownloadFormatChoice(
    val id: String,
    val title: String,
    val subtitle: String,
    val badgeText: String,
    val sizeText: String,
    val isVideo: Boolean
)

/**
 * Etiquetas honestas de calidad: nunca anuncia 320 kbps si la fuente entrega
 * AAC 128–160 kbps (YouTube) ni ofrece transcodificaciones que el motor no hace.
 */
object DownloadFormatPlanner {
    const val CHOICE_AUDIO = "audio"
    const val CHOICE_VIDEO_HD = "video_hd"

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return ""
        val kb = bytesPerSec / 1024.0
        return when {
            kb >= 1024.0 -> String.format(Locale.US, "%.1f MB/s", kb / 1024.0)
            kb >= 100.0 -> String.format(Locale.US, "%.0f KB/s", kb)
            else -> String.format(Locale.US, "%.1f KB/s", kb)
        }
    }

    /** Tiempo restante estimado y legible; vacío si aún no hay velocidad o bytes suficientes. */
    fun formatEta(remainingBytes: Long, bytesPerSec: Long): String {
        if (remainingBytes <= 0L || bytesPerSec <= 0L) return ""
        val seconds = ((remainingBytes + bytesPerSec - 1L) / bytesPerSec).coerceAtLeast(1L)
        return when {
            seconds < 60L -> "${seconds}s"
            seconds < 3600L -> "${seconds / 60L}m ${seconds % 60L}s"
            else -> "${seconds / 3600L}h ${(seconds % 3600L) / 60L}m"
        }
    }

    fun isYouTubeTrack(track: OnlineTrack): Boolean {
        val source = track.source
        val real = track.realSourceName
        val url = track.audioUrl
        val id = track.id
        return id.startsWith("yt_") ||
            source.contains("YouTube", ignoreCase = true) ||
            real.contains("youtube", ignoreCase = true) ||
            url.contains("youtube.com", ignoreCase = true) ||
            url.contains("youtu.be", ignoreCase = true)
    }

    fun isLosslessFormat(track: OnlineTrack): Boolean {
        val fmt = track.audioFormat.ifBlank { track.format }.lowercase()
        return fmt.contains("flac") || fmt.contains("wav") || fmt.contains("alac") || fmt.contains("dsf")
    }

    /** Bitrate realista para estimar tamaño: YouTube ~160 kbps AAC; fuentes con bitrate declarado lo respetan. */
    fun audioBitrateKbps(track: OnlineTrack): Int {
        if (isYouTubeTrack(track)) return 160
        val declared = track.bitrateKbps
        if (declared in 32..1411) return declared
        if (isLosslessFormat(track)) return 700
        return 192
    }

    fun audioQualityBadge(track: OnlineTrack): String {
        if (isYouTubeTrack(track)) return "AAC ~128–160k"
        if (isLosslessFormat(track)) return "${track.audioFormat.ifBlank { track.format }.uppercase()} sin pérdida"
        val fmt = track.audioFormat.ifBlank { track.format }.ifBlank { "audio" }.uppercase()
        val declared = track.bitrateKbps
        return if (declared in 32..1411) "$fmt ${declared}k" else "$fmt original"
    }

    fun audioQualityLabel(track: OnlineTrack): String {
        if (isYouTubeTrack(track)) return "Audio YouTube AAC ~128–160 kbps"
        if (isLosslessFormat(track)) return "Audio ${track.audioFormat.ifBlank { track.format }.uppercase()} sin pérdida"
        val fmt = track.audioFormat.ifBlank { track.format }.ifBlank { "Audio" }.uppercase()
        return if (track.bitrateKbps in 32..1411) "Audio $fmt ${track.bitrateKbps} kbps" else "Audio $fmt original"
    }

    fun estimateSizeMb(durationSec: Int, bitrateKbps: Int): Double {
        val seconds = durationSec.coerceAtLeast(60)
        val mb = (seconds.toDouble() * bitrateKbps.toDouble()) / 8000.0
        return (mb.coerceAtLeast(0.5) * 10.0).roundToInt() / 10.0
    }

    fun choices(track: OnlineTrack): List<DownloadFormatChoice> {
        val durationSec = track.durationSec.coerceAtLeast(60)
        val audioKbps = audioBitrateKbps(track)
        val audioSize = String.format(Locale.US, "%.1f MB", estimateSizeMb(durationSec, audioKbps))

        val audioSubtitle = when {
            isYouTubeTrack(track) ->
                "AAC/M4A real de YouTube (~128–160 kbps), sin calidad simulada"
            isLosslessFormat(track) ->
                "Archivo original sin recodificar (${track.audioFormat.ifBlank { track.format }.uppercase()})"
            track.bitrateKbps in 32..1411 ->
                "Bitrate real de la fuente (${track.bitrateKbps} kbps), sin recodificar"
            else ->
                "Calidad original de la fuente (bitrate variable)"
        }

        val videoKbps = 1500 + audioKbps
        val videoSize = String.format(Locale.US, "%.1f MB", estimateSizeMb(durationSec, videoKbps).coerceAtLeast(4.0))

        return listOf(
            DownloadFormatChoice(
                id = CHOICE_AUDIO,
                title = "Solo Audio (calidad real)",
                subtitle = audioSubtitle,
                badgeText = audioQualityBadge(track),
                sizeText = audioSize,
                isVideo = false
            ),
            DownloadFormatChoice(
                id = CHOICE_VIDEO_HD,
                title = "Canción con Video (MP4)",
                subtitle = "H.264 hasta 720p + audio AAC real (~128–160 kbps en YouTube)",
                badgeText = "MP4 ≤720p",
                sizeText = videoSize,
                isVideo = true
            )
        )
    }
}

/** Lógica pura para reanudar descargas parciales con HTTP Range. */
object HttpRangeResumeLogic {
    fun rangeHeader(offsetBytes: Long): String =
        if (offsetBytes > 0L) "bytes=$offsetBytes-" else "bytes=0-"

    fun shouldAppend(offsetBytes: Long, responseCode: Int): Boolean =
        offsetBytes > 0L && responseCode == 206

    fun parseContentRangeTotal(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val match = Regex("bytes\\s+\\d+-\\d+/(\\d+)", RegexOption.IGNORE_CASE).find(header) ?: return null
        return match.groupValues.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }
    }

    fun totalBytes(
        offsetBytes: Long,
        responseCode: Int,
        contentLength: Long,
        contentRangeHeader: String?
    ): Long {
        parseContentRangeTotal(contentRangeHeader)?.let { return it }
        val base = if (shouldAppend(offsetBytes, responseCode)) offsetBytes else 0L
        return if (contentLength > 0L) base + contentLength else -1L
    }
}

/** Operaciones de cola para la UI y pruebas JVM (sin Android). */
object DownloadQueueLogic {
    private const val VIDEO_PREFIX = "vid_"

    fun errorEntries(
        states: Map<String, DownloadStatus>,
        registry: Map<String, OnlineTrack>
    ): List<Pair<String, OnlineTrack>> =
        states.entries
            .filter { it.value is DownloadStatus.Error }
            .mapNotNull { (key, _) -> registry[key]?.let { key to it } }

    fun clearErrorKeys(states: Map<String, DownloadStatus>): Set<String> =
        states.filterValues { it is DownloadStatus.Error }.keys.toSet()

    /** Descargas de audio o video en curso que se pueden pausar en bloque. */
    fun pausableKeys(states: Map<String, DownloadStatus>): List<String> =
        states.filterValues {
            it is DownloadStatus.Downloading || it is DownloadStatus.Tagging
        }.keys.toList()

    /** Descargas de audio o video en pausa reanudables en bloque. */
    fun resumableKeys(states: Map<String, DownloadStatus>): List<String> =
        states.filterValues { it is DownloadStatus.Paused }.keys.toList()

    fun videoKey(trackId: String): String = "vid_$trackId"

    fun isVideoKey(key: String): Boolean = key.startsWith(VIDEO_PREFIX)

    fun trackIdFromVideoKey(key: String): String = key.removePrefix(VIDEO_PREFIX)

    /** Clave de estado/registro para una descarga de video, sin duplicar el prefijo. */
    fun videoKeyForTrack(track: OnlineTrack): String =
        if (isVideoKey(track.id)) track.id else videoKey(track.id)

    /**
     * Convierte errores técnicos de descarga en mensajes concretos y accionables
     * para la cola y la pantalla de descargas.
     */
    fun friendlyError(raw: String?): String {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return "Error de descarga. Reintenta o elige otra fuente."
        val lower = text.lowercase(Locale.ROOT)
        return when {
            lower.contains("429") || lower.contains("too many requests") ->
                "El servidor limitó las peticiones (429). Espera unos minutos y reintenta."
            lower.contains("403") || lower.contains("forbidden") ->
                "La fuente rechazó la descarga (403). Prueba otra fuente o calidad."
            lower.contains("404") || lower.contains("not found") ->
                "El archivo ya no está disponible en la fuente (404)."
            lower.contains("timeout") || lower.contains("timed out") || lower.contains("tardó demasiado") ->
                "La descarga tardó demasiado. Revisa tu conexión y reintenta."
            lower.contains("unknownhost") || lower.contains("unable to resolve host") ||
                lower.contains("no address associated") || lower.contains("sin conexión") ->
                "Sin conexión a internet. Revisa tu red y reintenta."
            lower.contains("enospc") || lower.contains("no space left") || lower.contains("sin espacio") ->
                "No hay espacio suficiente en el almacenamiento. Libera espacio y reintenta."
            lower.contains("ssl") || lower.contains("certificate") || lower.contains("certificado") ->
                "No se pudo establecer una conexión segura. Revisa la fecha y hora del dispositivo."
            lower.contains("network") || lower.contains("connection") || lower.contains("conexión") ->
                "La conexión se interrumpió. Reintenta la descarga."
            text.length in 4..140 -> text
            else -> "No se pudo completar la descarga. Reintenta o elige otra fuente."
        }
    }
}

/**
 * Aviso previo de almacenamiento para descargas offline. Evita que el usuario
 * descubra que no hay espacio solo cuando la descarga falla con ENOSPC.
 */
object DownloadStorageGuard {
    const val MIN_FREE_BYTES: Long = 300L * 1024L * 1024L

    fun freeSpaceBytes(context: Context): Long {
        return try {
            val storageManager = context.getSystemService(StorageManager::class.java)
            if (storageManager == null) {
                -1L
            } else {
                storageManager.getAllocatableBytes(storageManager.getUuidForPath(context.filesDir))
                    .coerceAtLeast(0L)
            }
        } catch (_: Exception) {
            -1L
        }
    }

    fun isLowSpace(freeBytes: Long, thresholdBytes: Long = MIN_FREE_BYTES): Boolean =
        freeBytes in 0 until thresholdBytes

    fun formatFreeMb(freeBytes: Long): Int =
        (freeBytes.coerceAtLeast(0L) / (1024L * 1024L)).toInt()

    fun warningMessage(freeBytes: Long): String {
        if (freeBytes < 0L) {
            return "No se pudo comprobar el espacio libre. Revisa el almacenamiento antes de descargar."
        }
        return "Quedan ${formatFreeMb(freeBytes)} MB libres para descargas offline. " +
            "Libera espacio o elimina descargas para evitar fallos."
    }
}

/** Archivos parciales deterministas para reanudar videos tras pausa o cierre. */
object VideoDownloadResumeLogic {
    fun partialFileName(downloadId: String, stage: String = "main"): String {
        val safe = downloadId.trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_')
            .take(64)
            .ifBlank { "video" }
        val suffix = stage.trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_')
            .ifBlank { "main" }
        return "dave_video_${safe}_$suffix.part"
    }
}

/** Estadísticas del actualizador para mostrar velocidad y tiempo restante. */
data class UpdateDownloadStats(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long
) {
    val progress: Int
        get() = if (totalBytes > 0L) ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0

    fun etaText(): String = DownloadFormatPlanner.formatEta(
        remainingBytes = (totalBytes - downloadedBytes).coerceAtLeast(0L),
        bytesPerSec = speedBytesPerSec
    )

    fun speedText(): String = DownloadFormatPlanner.formatSpeed(speedBytesPerSec)
}

/** Reglas de red del actualizador in-app (independientes del resto de descargas). */
object UpdateDownloadPolicy {
    fun isWifiOnlyBlocked(wifiOnly: Boolean, onWifi: Boolean): Boolean = wifiOnly && !onWifi

    fun blockedMessage(): String =
        "La actualización está configurada solo por Wi-Fi. Conéctate a una red Wi-Fi o desactiva esa opción para descargar."
}

/**
 * Limpieza pura de archivos `.part` huérfanos: parciales de video en caché que no
 * pertenecen a ninguna descarga activa/pausada/pendiente y copias `.part` antiguas
 * en Movies/DaVEPlayer que quedaron de un cierre interrumpido.
 */
object OrphanPartCleanupLogic {
    const val MIN_MOVIE_PART_AGE_MS: Long = 24L * 60L * 60L * 1000L
    private val VIDEO_STAGES = listOf("mp4", "v", "a", "mux", "main")

    fun protectedVideoParts(downloadIds: Set<String>): Set<String> =
        downloadIds.filter { it.isNotBlank() }.flatMap { id ->
            VIDEO_STAGES.map { stage -> VideoDownloadResumeLogic.partialFileName(id, stage) }
        }.toSet()

    fun isManagedVideoPart(name: String): Boolean =
        name.startsWith("dave_video_") && name.endsWith(".part")

    fun selectOrphans(
        files: List<File>,
        protectedVideoPartNames: Set<String>,
        nowMs: Long,
        minMoviePartAgeMs: Long = MIN_MOVIE_PART_AGE_MS,
        includeVideoCachePartials: Boolean = true
    ): List<File> = files.filter { file ->
        if (!file.isFile) return@filter false
        val name = file.name
        when {
            !includeVideoCachePartials && isManagedVideoPart(name) -> false
            isManagedVideoPart(name) -> name !in protectedVideoPartNames
            name.endsWith(".part", ignoreCase = true) -> {
                val modified = runCatching { file.lastModified() }.getOrDefault(0L)
                modified <= 0L || (nowMs > modified && nowMs - modified >= minMoviePartAgeMs)
            }
            else -> false
        }
    }
}

/** Serialización JSON de la cola durable (lista de OnlineTrack pendientes en WorkManager). */
object DownloadQueueCodec {
    fun encode(tracks: Collection<OnlineTrack>): String {
        val arr = JSONArray()
        tracks.forEach { track ->
            runCatching { arr.put(JSONObject(OnlineTrackCodec.encode(track))) }
        }
        return arr.toString()
    }

    /** Claves paralelas a [encode] para preservar claves de video (`vid_*`) en la cola. */
    fun encodeKeys(keys: Collection<String>): String {
        val arr = JSONArray()
        keys.forEach { key -> runCatching { arr.put(key) } }
        return arr.toString()
    }

    fun decodeKeys(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val key = arr.optString(i, "")
                    if (key.isNotBlank()) add(key)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun decode(raw: String?): List<OnlineTrack> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    OnlineTrackCodec.decode(obj.toString())?.let { add(it) }
                }
            }.distinctBy { it.id }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

/** Serialización de OnlineTrack para la cola durable de WorkManager y SharedPreferences. */
object OnlineTrackCodec {
    fun encode(track: OnlineTrack): String = JSONObject().apply {
        put("id", track.id)
        put("title", track.title)
        put("artist", track.artist)
        put("album", track.album)
        put("durationSec", track.durationSec)
        put("audioUrl", track.audioUrl)
        put("coverUrl", track.coverUrl)
        put("format", track.format)
        put("bitrateKbps", track.bitrateKbps)
        put("license", track.license)
        put("source", track.source)
        put("isDownloadable", track.isDownloadable)
        put("realSourceName", track.realSourceName)
        put("rawTrackId", track.rawTrackId)
        put("streamUrl", track.streamUrl)
        put("isPreview", track.isPreview)
        put("audioFormat", track.audioFormat)
    }.toString()

    fun decode(raw: String?): OnlineTrack? {
        if (raw.isNullOrBlank()) return null
        return try {
            val obj = JSONObject(raw)
            val id = obj.optString("id", "")
            if (id.isBlank()) return null
            OnlineTrack(
                id = id,
                title = obj.optString("title", "Canción"),
                artist = obj.optString("artist", "Artista"),
                album = obj.optString("album", ""),
                durationSec = obj.optInt("durationSec", 0),
                audioUrl = obj.optString("audioUrl", ""),
                coverUrl = obj.optString("coverUrl", ""),
                format = obj.optString("format", "MP3"),
                bitrateKbps = obj.optInt("bitrateKbps", 0),
                license = obj.optString("license", "Open / CC"),
                source = obj.optString("source", "Jamendo"),
                isDownloadable = obj.optBoolean("isDownloadable", true),
                realSourceName = obj.optString("realSourceName", ""),
                rawTrackId = obj.optString("rawTrackId", id),
                streamUrl = obj.optString("streamUrl", ""),
                isPreview = obj.optBoolean("isPreview", false),
                audioFormat = obj.optString("audioFormat", "")
            )
        } catch (_: Exception) {
            null
        }
    }
}
