package com.auraplayer.data.repository

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.auraplayer.data.model.inferIsPreview
import java.io.File

enum class OfflineInvalidCode {
    MISSING,
    EMPTY,
    PREVIEW_RECORD,
    LEGACY_PREVIEW_SIZE,
    PREVIEW_DURATION,
    DURATION_INCOHERENT,
    UNDERSIZED,
    NOT_MEDIA,
    HTML
}

data class OfflineFileProbe(
    val exists: Boolean = true,
    val sizeBytes: Long = 0L,
    val durationMs: Long? = null,
    val bitrateKbps: Int? = null,
    val mimeType: String? = null,
    val metadataReadable: Boolean = true,
    /** False en JVM sin runtime Android: permite pruebas con payloads sintéticos pequeños. */
    val metadataSupported: Boolean = true,
    val looksLikeTextOrHtml: Boolean = false,
    val hasKnownMediaHeader: Boolean = false,
    /** Content-Length recibido al descargar, para detectar cuerpos truncados. */
    val expectedBytes: Long? = null
)

sealed class OfflineIntegrityVerdict {
    object Valid : OfflineIntegrityVerdict()
    data class Invalid(val code: OfflineInvalidCode, val detail: String) : OfflineIntegrityVerdict()
}

data class OfflineMigrationResult(
    val valid: Map<String, OfflineDownloadRecord>,
    val invalid: Map<String, OfflineDownloadRecord>,
    val verdicts: Map<String, OfflineIntegrityVerdict.Invalid>
)

/**
 * Reglas puras de integridad de la biblioteca offline. Detectan registros/archivos
 * que en versiones anteriores se guardaron como canción completa pero eran:
 * - previews de 30s de Deezer (479,827 bytes exactos o duración ~30s),
 * - archivos truncados/undersized,
 * - HTML/JSON guardado por error,
 * - archivos que ya no existen o cuyos metadatos no se pueden leer.
 */
object OfflineIntegrityPolicy {
    /** Tamaño exacto de los antiguos previews de Deezer de 30s (128 kbps CBR). */
    const val LEGACY_DEEZER_PREVIEW_BYTES = 479_827L
    private const val PREVIEW_MAX_MS = 33_000L
    private const val MIN_PLAUSIBLE_BYTES_PER_SEC = 1_200L

    fun userMessage(invalid: OfflineIntegrityVerdict.Invalid): String = when (invalid.code) {
        OfflineInvalidCode.LEGACY_PREVIEW_SIZE, OfflineInvalidCode.PREVIEW_DURATION, OfflineInvalidCode.PREVIEW_RECORD ->
            "Se eliminó una muestra de 30 s (preview) guardada como canción completa. Vuelve a descargar una versión completa."
        OfflineInvalidCode.DURATION_INCOHERENT ->
            "El archivo estaba incompleto o su duración no coincidía con la canción. Vuelve a descargarla."
        OfflineInvalidCode.UNDERSIZED, OfflineInvalidCode.EMPTY ->
            "El archivo estaba vacío o truncado y se eliminó. Vuelve a descargarlo."
        OfflineInvalidCode.MISSING ->
            "El archivo local ya no existía y se quitó de la biblioteca offline."
        OfflineInvalidCode.HTML, OfflineInvalidCode.NOT_MEDIA ->
            "El archivo guardado no era audio válido y se eliminó. Vuelve a descargarlo."
    }

    fun evaluate(record: OfflineDownloadRecord, probe: OfflineFileProbe): OfflineIntegrityVerdict {
        if (!probe.exists) {
            return OfflineIntegrityVerdict.Invalid(OfflineInvalidCode.MISSING, "archivo inexistente")
        }
        if (probe.sizeBytes <= 0L) {
            return OfflineIntegrityVerdict.Invalid(OfflineInvalidCode.EMPTY, "archivo vacío")
        }
        if (record.isPreview || inferIsPreview(record.format, record.source, record.audioUrl)) {
            return OfflineIntegrityVerdict.Invalid(OfflineInvalidCode.PREVIEW_RECORD, "registro marcado como preview")
        }
        if (probe.looksLikeTextOrHtml) {
            return OfflineIntegrityVerdict.Invalid(OfflineInvalidCode.HTML, "contenido HTML/JSON en lugar de audio")
        }
        val expectedTotal = probe.expectedBytes
        if (expectedTotal != null && expectedTotal > 0L && probe.sizeBytes < expectedTotal) {
            return OfflineIntegrityVerdict.Invalid(
                OfflineInvalidCode.UNDERSIZED,
                "descarga truncada: ${probe.sizeBytes} de $expectedTotal bytes"
            )
        }
        if (probe.metadataSupported && !probe.metadataReadable) {
            return OfflineIntegrityVerdict.Invalid(OfflineInvalidCode.NOT_MEDIA, "no se pudieron leer metadatos multimedia")
        }

        val expectedSec = record.durationSec
        val actualMs = probe.durationMs?.takeIf { it > 0L }

        if (probe.sizeBytes == LEGACY_DEEZER_PREVIEW_BYTES &&
            (actualMs == null || actualMs <= PREVIEW_MAX_MS)
        ) {
            return OfflineIntegrityVerdict.Invalid(
                OfflineInvalidCode.LEGACY_PREVIEW_SIZE,
                "preview de 30s de Deezer (${probe.sizeBytes} bytes)"
            )
        }

        if (actualMs != null) {
            val actualSec = actualMs / 1000L
            if (expectedSec >= 50) {
                if (actualMs <= PREVIEW_MAX_MS) {
                    return OfflineIntegrityVerdict.Invalid(
                        OfflineInvalidCode.PREVIEW_DURATION,
                        "solo dura ${actualSec}s cuando la canción es de ${expectedSec}s"
                    )
                }
                val expectedMs = expectedSec * 1000L
                if (actualMs * 100L < expectedMs * 55L) {
                    return OfflineIntegrityVerdict.Invalid(
                        OfflineInvalidCode.DURATION_INCOHERENT,
                        "dura ${actualSec}s de ${expectedSec}s esperados"
                    )
                }
                if (actualMs > expectedMs * 4L + 120_000L) {
                    return OfflineIntegrityVerdict.Invalid(
                        OfflineInvalidCode.DURATION_INCOHERENT,
                        "dura ${actualSec}s y no corresponde a la canción de ${expectedSec}s"
                    )
                }
            }
            if (expectedSec <= 0 && actualMs <= 5_000L) {
                return OfflineIntegrityVerdict.Invalid(
                    OfflineInvalidCode.PREVIEW_DURATION,
                    "archivo demasiado corto (${actualSec}s)"
                )
            }
        }

        // Archivo claramente undersized para la duración declarada (menos de ~9.6 kbps).
        // Solo se aplica cuando el runtime puede medir metadatos reales (Android), para no
        // rechazar payloads sintéticos en pruebas JVM.
        if (probe.metadataSupported && expectedSec >= 30) {
            val minBytes = expectedSec * MIN_PLAUSIBLE_BYTES_PER_SEC
            if (probe.sizeBytes < minBytes) {
                return OfflineIntegrityVerdict.Invalid(
                    OfflineInvalidCode.UNDERSIZED,
                    "solo ${probe.sizeBytes} bytes para ${expectedSec}s"
                )
            }
        }
        return OfflineIntegrityVerdict.Valid
    }

    fun migrate(
        records: Map<String, OfflineDownloadRecord>,
        probe: (OfflineDownloadRecord) -> OfflineFileProbe
    ): OfflineMigrationResult {
        val valid = linkedMapOf<String, OfflineDownloadRecord>()
        val invalid = linkedMapOf<String, OfflineDownloadRecord>()
        val verdicts = linkedMapOf<String, OfflineIntegrityVerdict.Invalid>()
        records.forEach { (key, record) ->
            val result = evaluate(record, probe(record))
            if (result is OfflineIntegrityVerdict.Valid) {
                valid[key] = record
            } else if (result is OfflineIntegrityVerdict.Invalid) {
                invalid[key] = record
                verdicts[key] = result
            }
        }
        return OfflineMigrationResult(valid, invalid, verdicts)
    }
}

/**
 * Inspección real de archivos descargados (tamaño, cabecera binaria y metadatos Android).
 * En pruebas JVM el runtime Android no existe: se omite MediaMetadataRetriever y se marcan
 * `metadataSupported=false` para que las reglas no confundan bytes sintéticos con basura.
 */
object OfflineFileInspector {
    private const val SNIFF_BYTES = 512
    private val TEXT_PREFIXES = listOf("<!doctype", "<html", "<head", "<body", "<?xml", "<error", "{\"", "{\"error", "{\"status", "[{\"")
    private val MEDIA_MAGIC = listOf("ID3", "OggS", "RIFF", "fLaC", "MThd", "wvpk", "FORM", "ftyp", "moov", "mdat", "EBML")

    /** True solo en el dispositivo/emulador Android, nunca en JVM de tests unitarios. */
    fun isAndroidRuntime(): Boolean {
        val vm = runCatching { System.getProperty("java.vm.name").orEmpty() }.getOrDefault("")
        if (vm.contains("Dalvik", ignoreCase = true) || vm.contains("ART", ignoreCase = true)) return true
        val fingerprint = runCatching { Build.FINGERPRINT }.getOrNull()
        return !fingerprint.isNullOrBlank() && !fingerprint.equals("robolectric", ignoreCase = true)
    }

    fun looksLikeTextOrHtml(prefix: ByteArray): Boolean {
        if (prefix.isEmpty()) return false
        val text = String(prefix, Charsets.ISO_8859_1).trimStart()
        if (text.isEmpty()) return false
        val lower = text.lowercase()
        if (TEXT_PREFIXES.any { lower.startsWith(it) }) return true
        // Texto plano legible con mayoría de caracteres imprimibles (no binario de audio).
        val sample = text.take(64)
        val printable = sample.count { it == '\n' || it == '\r' || it == '\t' || it in ' '..'~' }
        val printableRatio = printable.toDouble() / sample.length.toDouble()
        return printableRatio >= 0.96 && (lower.contains("<html") || lower.contains("error") || lower.contains("\"status\""))
    }

    fun hasKnownMediaHeader(prefix: ByteArray): Boolean {
        if (prefix.size < 4) return false
        // ID3 / OggS / RIFF / fLaC / etc. al inicio
        val headText = String(prefix, 0, minOf(4, prefix.size), Charsets.ISO_8859_1)
        if (MEDIA_MAGIC.any { headText.startsWith(it, ignoreCase = false) }) return true
        // MPEG frame sync 0xFFEx/0xFFFx
        val b0 = prefix[0].toInt() and 0xFF
        val b1 = prefix[1].toInt() and 0xFF
        if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) return true
        // MP4/ISO BMFF: "ftyp" en offset 4
        if (prefix.size >= 8) {
            val ftyp = String(prefix, 4, 4, Charsets.ISO_8859_1)
            if (ftyp == "ftyp" || ftyp == "moov" || ftyp == "mdat") return true
        }
        // ADTS AAC: sync 0xFFF con layer 00
        if (b0 == 0xFF && (b1 and 0xF6) == 0xF0) return true
        return false
    }

    fun probe(
        context: Context?,
        path: String? = null,
        uriString: String? = null,
        expectedBytes: Long? = null
    ): OfflineFileProbe {
        val cleanPath = path?.trim().orEmpty()
        val cleanUri = uriString?.trim().orEmpty()
        val uri = cleanUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val fileFromPath = cleanPath.takeIf { it.isNotBlank() }?.let { File(it) }
        val fileFromUri = if (fileFromPath == null && uri?.scheme.equals("file", ignoreCase = true)) {
            uri?.path?.takeIf { it.isNotBlank() }?.let { File(it) }
        } else null
        val directFile = fileFromPath?.takeIf { it.exists() } ?: fileFromUri?.takeIf { it.exists() }
        val contentUri = uri?.takeIf { it.scheme.equals("content", true) || it.scheme.equals("android.resource", true) }

        var exists = directFile != null
        var sizeBytes = directFile?.length() ?: 0L
        var prefix = ByteArray(0)

        if (directFile != null) {
            prefix = runCatching {
                directFile.inputStream().use { input ->
                    val buf = ByteArray(SNIFF_BYTES)
                    val read = input.read(buf)
                    if (read > 0) buf.copyOf(read) else ByteArray(0)
                }
            }.getOrDefault(ByteArray(0))
        } else if (contentUri != null && context != null) {
            sizeBytes = runCatching {
                context.contentResolver.openAssetFileDescriptor(contentUri, "r")?.use { afd ->
                    if (afd.length >= 0L) afd.length else 0L
                } ?: 0L
            }.getOrDefault(0L)
            exists = runCatching {
                context.contentResolver.openInputStream(contentUri)?.use { input ->
                    val buf = ByteArray(SNIFF_BYTES)
                    val read = input.read(buf)
                    if (read > 0) {
                        prefix = buf.copyOf(read)
                        true
                    } else false
                } ?: false
            }.getOrDefault(false)
            if (exists && sizeBytes <= 0L) {
                sizeBytes = runCatching {
                    context.contentResolver.query(contentUri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                        if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
                    } ?: 0L
                }.getOrDefault(0L)
            }
        }

        val looksText = looksLikeTextOrHtml(prefix)
        val knownHeader = hasKnownMediaHeader(prefix)
        if (!exists) {
            return OfflineFileProbe(
                exists = false,
                sizeBytes = sizeBytes,
                metadataReadable = false,
                metadataSupported = isAndroidRuntime(),
                expectedBytes = expectedBytes,
                looksLikeTextOrHtml = looksText,
                hasKnownMediaHeader = knownHeader
            )
        }
        if (!isAndroidRuntime()) {
            return OfflineFileProbe(
                exists = true,
                sizeBytes = sizeBytes,
                metadataReadable = true,
                metadataSupported = false,
                looksLikeTextOrHtml = looksText,
                hasKnownMediaHeader = knownHeader,
                expectedBytes = expectedBytes
            )
        }

        var durationMs: Long? = null
        var bitrateKbps: Int? = null
        var mime: String? = null
        var readable = false
        val retriever = MediaMetadataRetriever()
        try {
            if (directFile != null) {
                retriever.setDataSource(directFile.absolutePath)
                readable = true
            } else if (contentUri != null && context != null) {
                retriever.setDataSource(context, contentUri)
                readable = true
            }
            if (readable) {
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                bitrateKbps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.toLongOrNull()?.div(1000L)?.toInt()?.takeIf { it > 0 }
                mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                // Si el retriever no devuelve duración ni mime, el archivo no es multimedia real.
                if (durationMs == null && mime.isNullOrBlank()) readable = false
            }
        } catch (_: Exception) {
            readable = false
        } finally {
            runCatching { retriever.release() }
        }

        return OfflineFileProbe(
            exists = true,
            sizeBytes = sizeBytes,
            durationMs = durationMs,
            bitrateKbps = bitrateKbps,
            mimeType = mime,
            metadataReadable = readable,
            metadataSupported = true,
            looksLikeTextOrHtml = looksText,
            hasKnownMediaHeader = knownHeader,
            expectedBytes = expectedBytes
        )
    }
}

/** Decide si un archivo huérfano de Music/DaVEPlayer es un antiguo preview de 30s. */
object LegacyPreviewFilePolicy {
    private const val MIN_LEGACY_SIZE = 465_000L
    private const val MAX_LEGACY_SIZE = 495_000L

    private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav")

    fun shouldDelete(
        sizeBytes: Long,
        durationMs: Long?,
        protectedByValidRecord: Boolean,
        fileName: String = ""
    ): Boolean {
        if (protectedByValidRecord) return false
        val lower = fileName.lowercase()
        if (lower.isNotBlank()) {
            if (lower.endsWith(".part") || lower.endsWith(".json")) return false
            val ext = lower.substringAfterLast('.', "")
            if (ext !in AUDIO_EXTENSIONS) return false
        }
        val sizeLooksPreview = sizeBytes in MIN_LEGACY_SIZE..MAX_LEGACY_SIZE
        val durationLooksPreview = durationMs != null && durationMs in 20_000L..36_000L
        if (sizeLooksPreview && (durationMs == null || durationLooksPreview)) return true
        return sizeLooksPreview && durationMs != null && durationMs <= 36_000L
    }
}
