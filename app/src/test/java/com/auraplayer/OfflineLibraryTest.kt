package com.auraplayer

import com.auraplayer.data.repository.OfflineDownloadRecord
import com.auraplayer.data.repository.OfflineIndexCodec
import com.auraplayer.data.repository.OfflineIndexLogic
import com.auraplayer.data.repository.OfflineMediaNaming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineLibraryTest {

    private fun sampleRecord(
        id: String = "audius_123",
        rawId: String = "raw_123",
        localUri: String = "file:///data/offline/Artista%20-%20Tema.mp3",
        size: Long = 4_194_304L
    ) = OfflineDownloadRecord(
        trackId = id,
        rawTrackId = rawId,
        title = "Tema de Prueba",
        artist = "Artista",
        album = "Álbum",
        durationSec = 215,
        source = "Audius",
        realSourceName = "Audius",
        coverUrl = "https://img.test/cover.jpg",
        audioUrl = "https://stream.test/track.mp3",
        streamUrl = "https://stream.test/track.mp3",
        format = "mp3",
        bitrateKbps = 320,
        isPreview = false,
        isDownloadable = true,
        localUri = localUri,
        localPath = "/data/offline/Artista - Tema.mp3",
        fileName = "Artista - Tema.mp3",
        mimeType = "audio/mpeg",
        sizeBytes = size,
        downloadedAt = 1_700_000_000_000L
    )

    @Test
    fun `safe file names strip path traversal and forbidden characters`() {
        val name = OfflineMediaNaming.safeFileName(
            artist = "../AC/DC: *?",
            title = "Back\\In/Black\u0000",
            extension = "MP3"
        )
        assertFalse(name.contains(".."))
        assertFalse(name.contains("/"))
        assertFalse(name.contains("\\"))
        assertFalse(name.contains(":"))
        assertFalse(name.contains("\u0000"))
        assertTrue(name.endsWith(".mp3"))
        assertEquals("DaVE Artist - DaVE Song.mp3", OfflineMediaNaming.safeFileName("  ", "", ".mp3"))
        assertEquals("Artista - Título.mp3", OfflineMediaNaming.safeFileName("Artista", "Título", "mp3"))
    }

    @Test
    fun `sidecar names are safe and extension falls back to mp3`() {
        val sidecar = OfflineMediaNaming.sidecarFileName("track/with:bad id")
        assertFalse(sidecar.contains("/"))
        assertTrue(sidecar.endsWith(".meta.json"))
        assertEquals("mp3", OfflineMediaNaming.extensionFor("unknown", "https://example.com/x"))
        assertEquals("flac", OfflineMediaNaming.extensionFor("FLAC", ""))
    }

    @Test
    fun `index codec and record json round trip preserve all metadata`() {
        val record = sampleRecord()
        val encoded = OfflineIndexCodec.encode(listOf(record))
        val decoded = OfflineIndexCodec.decode(encoded)
        assertEquals(1, decoded.size)
        val restored = decoded.single()
        assertEquals(record, restored)
        assertEquals(320, restored.bitrateKbps)
        assertEquals("raw_123", restored.rawTrackId)
        assertEquals("Audius", restored.realSourceName)
        assertEquals(record.localUri, restored.localUri)
        assertTrue(OfflineIndexCodec.decode("not-json").isEmpty())
        assertTrue(OfflineIndexCodec.decode(null).isEmpty())
    }

    @Test
    fun `toOnlineTrack keeps source metadata preview and downloadable flags`() {
        val record = sampleRecord().copy(isPreview = true, isDownloadable = false, rawTrackId = "raw_x")
        val track = record.toOnlineTrack()
        assertEquals("Tema de Prueba", track.title)
        assertEquals("Artista", track.artist)
        assertEquals("Álbum", track.album)
        assertEquals(215, track.durationSec)
        assertEquals(320, track.bitrateKbps)
        assertEquals("Audius", track.realSourceName)
        assertEquals("raw_x", track.rawTrackId)
        assertTrue(track.isPreview)
        assertFalse(track.isDownloadable)
        assertEquals(record.audioUrl, track.audioUrl)
        assertEquals(record.streamUrl, track.streamUrl)
    }

    @Test
    fun `local uri lookup prefers stored offline record and falls back to stream when missing`() {
        val record = sampleRecord()
        val index = mapOf(record.trackId to record)
        assertEquals(record.localUri, OfflineIndexLogic.findLocalUri(index, "audius_123"))
        assertEquals(record.localUri, OfflineIndexLogic.findLocalUri(index, "no_match", "raw_123"))
        assertNull(OfflineIndexLogic.findLocalUri(index, "unknown", "other_raw"))
        assertNull(OfflineIndexLogic.findLocalUri(emptyMap(), "audius_123"))
    }

    @Test
    fun `storage usage sums valid bytes and merge replaces same track`() {
        val first = sampleRecord(id = "a", rawId = "ra", size = 1000L)
        val second = sampleRecord(id = "b", rawId = "rb", size = 2500L)
        val replacement = first.copy(sizeBytes = 4096L)
        val merged = OfflineIndexLogic.merge(OfflineIndexLogic.merge(emptyMap(), first), second)
        assertEquals(3500L, OfflineIndexLogic.totalBytes(merged.values))
        assertEquals(2, merged.size)
        val updated = OfflineIndexLogic.merge(merged, replacement)
        assertEquals(4096L, updated["a"]?.sizeBytes)
        assertEquals(2, updated.size)
        assertEquals(0L, OfflineIndexLogic.totalBytes(emptyList()))
    }

    @Test
    fun `record with missing local uri is rejected by codec`() {
        val bad = org.json.JSONObject().apply {
            put("trackId", "x")
            put("localUri", "")
        }
        assertNull(OfflineDownloadRecord.fromJson(bad))
        assertNotNull(OfflineIndexLogic.findLocalUri(mapOf("a" to sampleRecord()), "a"))
    }
}
