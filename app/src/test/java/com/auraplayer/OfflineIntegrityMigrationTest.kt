package com.auraplayer

import com.auraplayer.data.repository.LegacyPreviewFilePolicy
import com.auraplayer.data.repository.OfflineDownloadRecord
import com.auraplayer.data.repository.OfflineFileInspector
import com.auraplayer.data.repository.OfflineFileProbe
import com.auraplayer.data.repository.OfflineIntegrityPolicy
import com.auraplayer.data.repository.OfflineIntegrityVerdict
import com.auraplayer.data.repository.OfflineInvalidCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class OfflineIntegrityMigrationTest {

    private fun record(
        trackId: String = "yt_1",
        durationSec: Int = 180,
        isPreview: Boolean = false,
        format: String = "M4A",
        source: String = "YouTube",
        audioUrl: String = "https://example.com/audio.m4a"
    ) = OfflineDownloadRecord(
        trackId = trackId,
        title = "Canción",
        artist = "Artista",
        durationSec = durationSec,
        source = source,
        audioUrl = audioUrl,
        format = format,
        isPreview = isPreview,
        localUri = "file:///tmp/$trackId.m4a",
        sizeBytes = 1_000_000L
    )

    private fun probe(
        exists: Boolean = true,
        sizeBytes: Long = 1_000_000L,
        durationMs: Long? = null,
        metadataSupported: Boolean = true,
        metadataReadable: Boolean = true,
        looksText: Boolean = false,
        expectedBytes: Long? = null
    ) = OfflineFileProbe(
        exists = exists,
        sizeBytes = sizeBytes,
        durationMs = durationMs,
        metadataReadable = metadataReadable,
        metadataSupported = metadataSupported,
        looksLikeTextOrHtml = looksText,
        expectedBytes = expectedBytes
    )

    private fun invalidCode(verdict: OfflineIntegrityVerdict): OfflineInvalidCode {
        assertTrue("Se esperaba veredicto inválido pero fue $verdict", verdict is OfflineIntegrityVerdict.Invalid)
        return (verdict as OfflineIntegrityVerdict.Invalid).code
    }

    @Test
    fun `archivo sano con duracion coherente es valido`() {
        val verdict = OfflineIntegrityPolicy.evaluate(
            record(durationSec = 180),
            probe(durationMs = 180_000L, metadataSupported = true)
        )
        assertEquals(OfflineIntegrityVerdict.Valid, verdict)
    }

    @Test
    fun `rechaza registros marcados como preview aunque el archivo exista`() {
        val verdict = OfflineIntegrityPolicy.evaluate(
            record(isPreview = true),
            probe()
        )
        assertEquals(OfflineInvalidCode.PREVIEW_RECORD, invalidCode(verdict))
    }

    @Test
    fun `rechaza archivo ausente vacio html o texto`() {
        assertEquals(OfflineInvalidCode.MISSING, invalidCode(OfflineIntegrityPolicy.evaluate(record(), probe(exists = false))))
        assertEquals(OfflineInvalidCode.EMPTY, invalidCode(OfflineIntegrityPolicy.evaluate(record(), probe(sizeBytes = 0L))))
        assertEquals(OfflineInvalidCode.HTML, invalidCode(OfflineIntegrityPolicy.evaluate(record(), probe(looksText = true))))
    }

    @Test
    fun `rechaza descarga truncada respecto a Content-Length`() {
        val verdict = OfflineIntegrityPolicy.evaluate(
            record(durationSec = 180),
            probe(sizeBytes = 1_000L, expectedBytes = 5_000L)
        )
        assertEquals(OfflineInvalidCode.UNDERSIZED, invalidCode(verdict))
        assertTrue((verdict as OfflineIntegrityVerdict.Invalid).detail.contains("1000"))
        assertTrue(verdict.detail.contains("5000"))
    }

    @Test
    fun `rechaza preview legado de Deezer de 479827 bytes`() {
        val exact = OfflineIntegrityPolicy.evaluate(
            record(durationSec = 210, format = "MP3", source = "YouTube", audioUrl = "https://example.com/full.mp3"),
            probe(sizeBytes = OfflineIntegrityPolicy.LEGACY_DEEZER_PREVIEW_BYTES, metadataSupported = false)
        )
        assertEquals(OfflineInvalidCode.LEGACY_PREVIEW_SIZE, invalidCode(exact))

        // Si el archivo mide ese tamaño pero la canción dura 30s reales, igual es un preview.
        val shortDuration = OfflineIntegrityPolicy.evaluate(
            record(durationSec = 30, format = "MP3", source = "YouTube"),
            probe(sizeBytes = OfflineIntegrityPolicy.LEGACY_DEEZER_PREVIEW_BYTES, durationMs = 30_000L)
        )
        assertEquals(OfflineInvalidCode.LEGACY_PREVIEW_SIZE, invalidCode(shortDuration))

        // Un registro de Deezer marcado como preview se rechaza antes por la regla de preview.
        val deezerPreview = OfflineIntegrityPolicy.evaluate(
            record(durationSec = 210, format = "MP3", source = "Deezer"),
            probe(sizeBytes = OfflineIntegrityPolicy.LEGACY_DEEZER_PREVIEW_BYTES, metadataSupported = false)
        )
        assertEquals(OfflineInvalidCode.PREVIEW_RECORD, invalidCode(deezerPreview))
    }

    @Test
    fun `rechaza metadatos ilegibles preview de 30s y duracion incoherente`() {
        assertEquals(
            OfflineInvalidCode.NOT_MEDIA,
            invalidCode(OfflineIntegrityPolicy.evaluate(record(), probe(metadataReadable = false)))
        )
        assertEquals(
            OfflineInvalidCode.PREVIEW_DURATION,
            invalidCode(OfflineIntegrityPolicy.evaluate(record(durationSec = 180), probe(durationMs = 30_000L)))
        )
        assertEquals(
            OfflineInvalidCode.DURATION_INCOHERENT,
            invalidCode(OfflineIntegrityPolicy.evaluate(record(durationSec = 180), probe(durationMs = 60_000L)))
        )
        assertEquals(
            OfflineInvalidCode.DURATION_INCOHERENT,
            invalidCode(OfflineIntegrityPolicy.evaluate(record(durationSec = 180), probe(durationMs = 1_000_000L)))
        )
    }

    @Test
    fun `en JVM los payloads sinteticos pequenos se aceptan si el metadata no es soportado`() {
        val verdict = OfflineIntegrityPolicy.evaluate(
            record(durationSec = 240, format = "MP3", source = "Enlace Web"),
            probe(sizeBytes = 8_192L, metadataSupported = false, durationMs = null)
        )
        assertEquals(OfflineIntegrityVerdict.Valid, verdict)
    }

    @Test
    fun `migracion separa validos de invalidos con su veredicto`() {
        val records = linkedMapOf(
            "ok" to record(trackId = "ok", durationSec = 180),
            "preview" to record(trackId = "preview", isPreview = true),
            "html" to record(trackId = "html"),
            "missing" to record(trackId = "missing"),
            "truncated" to record(trackId = "truncated")
        )
        val result = OfflineIntegrityPolicy.migrate(records) { rec ->
            when (rec.trackId) {
                "ok" -> probe(durationMs = 180_000L)
                "preview" -> probe()
                "html" -> probe(looksText = true)
                "missing" -> probe(exists = false)
                else -> probe(sizeBytes = 500L, expectedBytes = 9_000L)
            }
        }
        assertEquals(setOf("ok"), result.valid.keys)
        assertEquals(setOf("preview", "html", "missing", "truncated"), result.invalid.keys)
        assertEquals(OfflineInvalidCode.PREVIEW_RECORD, (result.verdicts["preview"] as OfflineIntegrityVerdict.Invalid).code)
        assertEquals(OfflineInvalidCode.HTML, (result.verdicts["html"] as OfflineIntegrityVerdict.Invalid).code)
        assertEquals(OfflineInvalidCode.MISSING, (result.verdicts["missing"] as OfflineIntegrityVerdict.Invalid).code)
        assertEquals(OfflineInvalidCode.UNDERSIZED, (result.verdicts["truncated"] as OfflineIntegrityVerdict.Invalid).code)
    }

    @Test
    fun `mensajes de usuario son claros en espanol`() {
        val invalid = OfflineIntegrityVerdict.Invalid(OfflineInvalidCode.LEGACY_PREVIEW_SIZE, "preview")
        val msg = OfflineIntegrityPolicy.userMessage(invalid)
        assertTrue(msg.contains("muestra de 30"))
        assertTrue(msg.contains("Vuelve a descargar"))
    }

    @Test
    fun `inspeccion JVM detecta HTML JSON y cabeceras de audio reales sin MediaMetadataRetriever`() {
        val dir = Files.createTempDirectory("dave-integrity-test").toFile()
        try {
            val html = File(dir, "bad.m4a").apply { writeText("<!DOCTYPE html><html><body>Error</body></html>") }
            val json = File(dir, "err.mp3").apply { writeText("{\"status\":\"error\",\"message\":\"expired\"}") }
            val mp3 = File(dir, "song.mp3").apply {
                writeBytes(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x64.toByte()) + ByteArray(4096) { 0x11 })
            }
            val id3 = File(dir, "tagged.m4a").apply {
                writeBytes("ID3".toByteArray() + ByteArray(2048) { 0x22 })
            }

            val htmlProbe = OfflineFileInspector.probe(null, path = html.absolutePath)
            assertTrue(htmlProbe.exists)
            assertTrue(htmlProbe.looksLikeTextOrHtml)
            assertFalse(htmlProbe.metadataSupported)
            assertEquals(html.length(), htmlProbe.sizeBytes)

            val jsonProbe = OfflineFileInspector.probe(null, path = json.absolutePath)
            assertTrue(jsonProbe.looksLikeTextOrHtml)
            assertFalse(jsonProbe.hasKnownMediaHeader)

            val mp3Probe = OfflineFileInspector.probe(null, path = mp3.absolutePath, expectedBytes = 4096L)
            assertTrue(mp3Probe.hasKnownMediaHeader)
            assertFalse(mp3Probe.looksLikeTextOrHtml)
            assertEquals(4096L, mp3Probe.expectedBytes)
            assertFalse(mp3Probe.metadataSupported)

            val id3Probe = OfflineFileInspector.probe(null, path = id3.absolutePath)
            assertTrue(id3Probe.hasKnownMediaHeader)
            assertFalse(id3Probe.looksLikeTextOrHtml)

            assertTrue(OfflineFileInspector.looksLikeTextOrHtml("  <html><body>x".toByteArray()))
            assertTrue(OfflineFileInspector.looksLikeTextOrHtml("<?xml version=\"1.0\"?>".toByteArray()))
            assertFalse(OfflineFileInspector.looksLikeTextOrHtml(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x10, 0x20)))
            assertTrue(OfflineFileInspector.hasKnownMediaHeader("OggS".toByteArray() + ByteArray(16)))
            assertTrue(OfflineFileInspector.hasKnownMediaHeader(byteArrayOf(0, 0, 0, 20) + "ftypisom".toByteArray()))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `politica de previews huerfanos protege archivos validos y solo borra previews de audio`() {
        assertEquals(479_827L, OfflineIntegrityPolicy.LEGACY_DEEZER_PREVIEW_BYTES)
        assertTrue(LegacyPreviewFilePolicy.shouldDelete(479_827L, durationMs = null, protectedByValidRecord = false, fileName = "Artista - Canción.mp3"))
        assertTrue(LegacyPreviewFilePolicy.shouldDelete(480_000L, durationMs = 30_000L, protectedByValidRecord = false, fileName = "song.m4a"))
        assertTrue(LegacyPreviewFilePolicy.shouldDelete(470_000L, durationMs = 33_000L, protectedByValidRecord = false, fileName = "song.flac"))

        assertFalse("Un registro válido nunca se borra como huérfano", LegacyPreviewFilePolicy.shouldDelete(479_827L, 30_000L, true, "song.mp3"))
        assertFalse("No borrar .part en curso", LegacyPreviewFilePolicy.shouldDelete(479_827L, null, false, "song.mp3.part"))
        assertFalse(LegacyPreviewFilePolicy.shouldDelete(479_827L, null, false, "song.mp3.json"))
        assertFalse(LegacyPreviewFilePolicy.shouldDelete(479_827L, null, false, "cover.jpg"))
        assertFalse("Tamaño fuera de rango no es preview legado", LegacyPreviewFilePolicy.shouldDelete(8_000_000L, 180_000L, false, "song.mp3"))
        assertFalse("Duración completa no es preview", LegacyPreviewFilePolicy.shouldDelete(479_827L, 180_000L, false, "song.mp3"))
    }
}
