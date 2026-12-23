package com.auraplayer.data.repository

import com.auraplayer.util.MediaTitleCleaner
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.model.inferAudioFormat
import com.auraplayer.data.model.inferIsPreview
import com.auraplayer.data.model.mimeTypeForAudioFormat
import com.auraplayer.data.model.normalizeRealSourceName
import org.json.JSONArray
import org.json.JSONObject

/**
 * Registro local de una pista descargada para escucha offline.
 *
 * Conserva TODOS los metadatos originales de la pista online (fuente real,
 * bitrate, formato, preview, downloadable y URL de streaming) para que Shinigami
 * Eyes, la regla de 40s y los metadatos de Media3 sigan funcionando aunque el
 * audio se reproduzca desde el archivo local.
 */
data class OfflineDownloadRecord(
    val trackId: String,
    val rawTrackId: String = "",
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSec: Int = 0,
    val source: String = "",
    val realSourceName: String = "",
    val coverUrl: String = "",
    val audioUrl: String = "",
    val streamUrl: String = "",
    val format: String = "mp3",
    val bitrateKbps: Int = 0,
    val isPreview: Boolean = false,
    val isDownloadable: Boolean = true,
    val localUri: String,
    val localPath: String = "",
    val fileName: String = "",
    val mimeType: String = "audio/mpeg",
    val sizeBytes: Long = 0L,
    val downloadedAt: Long = 0L
) {
    /** Reconstruye la pista online preservando metadatos, pero con URI local. */
    fun toOnlineTrack(): OnlineTrack {
        val resolvedFormat = format.ifBlank { inferAudioFormat(format, audioUrl) }
        return OnlineTrack(
            id = trackId,
            title = MediaTitleCleaner.cleanTitle(title, artist),
            artist = MediaTitleCleaner.cleanArtist(title, artist),
            album = album,
            durationSec = durationSec,
            audioUrl = audioUrl.ifBlank { localUri },
            coverUrl = coverUrl,
            format = resolvedFormat.uppercase(),
            bitrateKbps = bitrateKbps,
            source = source.ifBlank { "Local" },
            isDownloadable = isDownloadable,
            realSourceName = realSourceName.ifBlank { normalizeRealSourceName(source, audioUrl) },
            rawTrackId = rawTrackId.ifBlank { trackId },
            streamUrl = streamUrl.ifBlank { audioUrl.ifBlank { localUri } },
            isPreview = isPreview || inferIsPreview(resolvedFormat, source, audioUrl),
            audioFormat = resolvedFormat
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("trackId", trackId)
        put("rawTrackId", rawTrackId)
        put("title", title)
        put("artist", artist)
        put("album", album)
        put("durationSec", durationSec)
        put("source", source)
        put("realSourceName", realSourceName)
        put("coverUrl", coverUrl)
        put("audioUrl", audioUrl)
        put("streamUrl", streamUrl)
        put("format", format)
        put("bitrateKbps", bitrateKbps)
        put("isPreview", isPreview)
        put("isDownloadable", isDownloadable)
        put("localUri", localUri)
        put("localPath", localPath)
        put("fileName", fileName)
        put("mimeType", mimeType)
        put("sizeBytes", sizeBytes)
        put("downloadedAt", downloadedAt)
    }

    companion object {
        fun fromJson(obj: JSONObject): OfflineDownloadRecord? {
            val trackId = obj.optString("trackId", "")
            val localUri = obj.optString("localUri", "")
            if (trackId.isBlank() || localUri.isBlank()) return null
            val rawFormat = obj.optString("format", "mp3")
            val audioUrl = obj.optString("audioUrl", "")
            return OfflineDownloadRecord(
                trackId = trackId,
                rawTrackId = obj.optString("rawTrackId", trackId),
                title = obj.optString("title", "Canción"),
                artist = obj.optString("artist", "Artista"),
                album = obj.optString("album", ""),
                durationSec = obj.optInt("durationSec", 0),
                source = obj.optString("source", ""),
                realSourceName = obj.optString("realSourceName", ""),
                coverUrl = obj.optString("coverUrl", ""),
                audioUrl = audioUrl,
                streamUrl = obj.optString("streamUrl", audioUrl),
                format = rawFormat.ifBlank { inferAudioFormat(rawFormat, audioUrl) },
                bitrateKbps = obj.optInt("bitrateKbps", 0),
                isPreview = obj.optBoolean("isPreview", false),
                isDownloadable = obj.optBoolean("isDownloadable", true),
                localUri = localUri,
                localPath = obj.optString("localPath", ""),
                fileName = obj.optString("fileName", ""),
                mimeType = obj.optString("mimeType", mimeTypeForAudioFormat(rawFormat)),
                sizeBytes = obj.optLong("sizeBytes", 0L),
                downloadedAt = obj.optLong("downloadedAt", 0L)
            )
        }
    }
}

/** Nombres seguros para archivos offline (sin rutas ni caracteres reservados). */
object OfflineMediaNaming {
    private const val MAX_BASE_LENGTH = 120
    private val ILLEGAL = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F\\u007F]")

    fun sanitizePart(raw: String, fallback: String): String {
        val cleaned = raw.replace(ILLEGAL, "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
            .take(MAX_BASE_LENGTH)
            .trim()
        return cleaned.ifBlank { fallback }
    }

    fun extensionFor(format: String, url: String = ""): String {
        val ext = inferAudioFormat(format, url).lowercase()
        return if (ext in setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "alac", "dsf")) ext else "mp3"
    }

    /**
     * Nombre "Artista - Título.ext". Para nombres normales conserva exactamente
     * el formato histórico (compatibilidad con archivos ya descargados).
     */
    fun safeFileName(artist: String, title: String, extension: String): String {
        val cleanExt = extension.lowercase().trimStart('.').ifBlank { "mp3" }
        val safeArtist = sanitizePart(artist, "DaVE Artist")
        val safeTitle = sanitizePart(title, "DaVE Song")
        val availableTitle = (MAX_BASE_LENGTH - safeArtist.length - 3).coerceAtLeast(24)
        val finalTitle = safeTitle.take(availableTitle).trim().ifBlank { "DaVE Song" }
        return "$safeArtist - $finalTitle.$cleanExt"
    }

    fun sidecarFileName(trackId: String): String =
        sanitizePart(trackId, "track").replace(' ', '_') + ".meta.json"
}

data class OfflineIndexDecodeResult(
    val records: List<OfflineDownloadRecord>,
    val corrupted: Boolean = false,
    val skippedEntries: Int = 0,
    val error: String? = null
)

object OfflineIndexCodec {
    fun encode(records: Collection<OfflineDownloadRecord>): String {
        val arr = JSONArray()
        records.sortedByDescending { it.downloadedAt }.forEach { arr.put(it.toJson()) }
        return arr.toString()
    }

    /**
     * Decodifica el índice distinguiendo un índice vacío legítimo de uno corrupto.
     * Un JSON inválido o un array con entradas pero sin ningún registro válido se
     * marca como `corrupted = true` para que el llamador no lo sobrescriba con vacío.
     */
    fun decodeDetailed(raw: String?): OfflineIndexDecodeResult {
        if (raw.isNullOrBlank()) return OfflineIndexDecodeResult(emptyList())
        return try {
            val arr = JSONArray(raw)
            val records = ArrayList<OfflineDownloadRecord>(arr.length())
            var skipped = 0
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i)
                val record = obj?.let { OfflineDownloadRecord.fromJson(it) }
                if (record != null) records.add(record) else skipped++
            }
            val corrupted = arr.length() > 0 && records.isEmpty()
            OfflineIndexDecodeResult(
                records = records,
                corrupted = corrupted,
                skippedEntries = skipped,
                error = if (corrupted) "índice sin registros válidos ($skipped entradas)" else null
            )
        } catch (e: Exception) {
            OfflineIndexDecodeResult(
                records = emptyList(),
                corrupted = true,
                error = e.javaClass.simpleName
            )
        }
    }

    fun decode(raw: String?): List<OfflineDownloadRecord> = decodeDetailed(raw).records
}

object OfflineIndexLogic {
    /** Busca la URI local por id de pista online o id crudo. */
    fun findLocalUri(
        records: Map<String, OfflineDownloadRecord>,
        trackId: String,
        rawTrackId: String = ""
    ): String? {
        if (trackId.isNotBlank()) {
            records[trackId]?.let { if (it.localUri.isNotBlank()) return it.localUri }
        }
        if (rawTrackId.isNotBlank()) {
            records[rawTrackId]?.let { if (it.localUri.isNotBlank()) return it.localUri }
            records.values.firstOrNull {
                it.rawTrackId == rawTrackId && it.localUri.isNotBlank()
            }?.let { return it.localUri }
        }
        records.values.firstOrNull {
            (trackId.isNotBlank() && it.trackId == trackId) && it.localUri.isNotBlank()
        }?.let { return it.localUri }
        return null
    }

    fun totalBytes(records: Collection<OfflineDownloadRecord>): Long =
        records.sumOf { it.sizeBytes.coerceAtLeast(0L) }

    fun merge(existing: Map<String, OfflineDownloadRecord>, incoming: OfflineDownloadRecord): Map<String, OfflineDownloadRecord> =
        existing + (incoming.trackId to incoming)
}
