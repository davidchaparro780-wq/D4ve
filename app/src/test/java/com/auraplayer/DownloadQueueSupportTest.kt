package com.auraplayer

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.repository.DownloadFormatPlanner
import com.auraplayer.data.repository.DownloadQueueCodec
import com.auraplayer.data.repository.DownloadQueueLogic
import com.auraplayer.data.repository.DownloadSpeedMeter
import com.auraplayer.data.repository.DownloadStatus
import com.auraplayer.data.repository.HttpRangeResumeLogic
import com.auraplayer.data.repository.OnlineTrackCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadQueueSupportTest {

    private fun track(
        id: String = "yt_abc123",
        title: String = "Luna",
        artist: String = "Feid",
        source: String = "YouTube",
        realSourceName: String = "youtube",
        rawTrackId: String = "abc123",
        audioUrl: String = "https://www.youtube.com/watch?v=abc123",
        streamUrl: String = "https://www.youtube.com/watch?v=abc123",
        format: String = "M4A",
        bitrateKbps: Int = 0,
        durationSec: Int = 200,
        isDownloadable: Boolean = true,
        isPreview: Boolean = false,
        audioFormat: String = "m4a"
    ) = OnlineTrack(
        id = id,
        title = title,
        artist = artist,
        album = "YouTube Music",
        durationSec = durationSec,
        audioUrl = audioUrl,
        coverUrl = "https://i.ytimg.com/vi/abc123/hqdefault.jpg",
        format = format,
        bitrateKbps = bitrateKbps,
        license = "YouTube",
        source = source,
        isDownloadable = isDownloadable,
        realSourceName = realSourceName,
        rawTrackId = rawTrackId,
        streamUrl = streamUrl,
        isPreview = isPreview,
        audioFormat = audioFormat
    )

    @Test
    fun `medidor de velocidad calcula bytes por segundo en ventana`() {
        val meter = DownloadSpeedMeter(windowMs = 700L)
        meter.reset(initialBytes = 0L, nowMs = 1_000L)
        assertEquals(0L, meter.onBytes(totalBytes = 500L, nowMs = 1_200L))
        assertEquals(0L, meter.speedBytesPerSec)
        assertEquals(2048L, meter.onBytes(totalBytes = 2_048L, nowMs = 2_000L))
        assertEquals(2048L, meter.onBytes(totalBytes = 3_000L, nowMs = 2_400L))
        assertEquals(2048L, meter.onBytes(totalBytes = 4_096L, nowMs = 3_000L))

        val resumed = DownloadSpeedMeter(windowMs = 500L)
        resumed.reset(initialBytes = 10_000L, nowMs = 0L)
        assertEquals(4_096L, resumed.onBytes(totalBytes = 14_096L, nowMs = 1_000L))
    }

    @Test
    fun `etiquetas honestas de YouTube no anuncian 320k ni HQ simulado`() {
        val yt = track()
        assertTrue(DownloadFormatPlanner.isYouTubeTrack(yt))
        assertFalse(DownloadFormatPlanner.isLosslessFormat(yt))
        assertEquals("AAC ~128–160k", DownloadFormatPlanner.audioQualityBadge(yt))
        assertTrue(DownloadFormatPlanner.audioQualityLabel(yt).contains("AAC ~128–160"))
        assertEquals(160, DownloadFormatPlanner.audioBitrateKbps(yt))

        val choices = DownloadFormatPlanner.choices(yt)
        assertEquals(2, choices.size)
        assertEquals(DownloadFormatPlanner.CHOICE_AUDIO, choices[0].id)
        assertEquals(DownloadFormatPlanner.CHOICE_VIDEO_HD, choices[1].id)
        assertFalse(choices[0].isVideo)
        assertTrue(choices[1].isVideo)
        assertTrue(choices.any { it.badgeText.contains("128–160") })
        assertFalse("Nunca debe ofrecerse 320k simulado en YouTube", choices.any {
            (it.title + it.subtitle + it.badgeText).contains("320", ignoreCase = true)
        })
        assertTrue(choices[0].sizeText.endsWith("MB"))
        assertTrue(choices[1].subtitle.contains("H.264"))

        // También por URL o id, sin depender de source.
        assertTrue(DownloadFormatPlanner.isYouTubeTrack(track(source = "Web", realSourceName = "web", id = "yt_1")))
        assertTrue(DownloadFormatPlanner.isYouTubeTrack(track(source = "Web", realSourceName = "web", id = "x", audioUrl = "https://youtu.be/xyz")))
    }

    @Test
    fun `etiquetas respetan bitrate declarado y formatos sin perdida`() {
        val declared = track(id = "jam_1", source = "Jamendo", realSourceName = "jamendo", audioUrl = "https://prod.jamendo.com/track.mp3", format = "MP3", bitrateKbps = 192, audioFormat = "mp3")
        assertEquals("MP3 192k", DownloadFormatPlanner.audioQualityBadge(declared))
        assertEquals("Audio MP3 192 kbps", DownloadFormatPlanner.audioQualityLabel(declared))
        assertEquals(192, DownloadFormatPlanner.audioBitrateKbps(declared))
        assertTrue(DownloadFormatPlanner.choices(declared)[0].subtitle.contains("192 kbps"))

        val unknownBitrate = declared.copy(bitrateKbps = 0)
        assertEquals("MP3 original", DownloadFormatPlanner.audioQualityBadge(unknownBitrate))
        assertEquals("Audio MP3 original", DownloadFormatPlanner.audioQualityLabel(unknownBitrate))
        assertEquals(192, DownloadFormatPlanner.audioBitrateKbps(unknownBitrate))

        val flac = declared.copy(format = "FLAC", audioFormat = "flac", bitrateKbps = 0, audioUrl = "https://cdn.example.com/a.flac")
        assertTrue(DownloadFormatPlanner.isLosslessFormat(flac))
        assertEquals("FLAC sin pérdida", DownloadFormatPlanner.audioQualityBadge(flac))
        assertEquals(700, DownloadFormatPlanner.audioBitrateKbps(flac))
        assertTrue(DownloadFormatPlanner.choices(flac)[0].subtitle.contains("sin recodificar"))
    }

    @Test
    fun `formato de velocidad y estimacion de tamano son legibles`() {
        assertEquals("", DownloadFormatPlanner.formatSpeed(0L))
        assertEquals("", DownloadFormatPlanner.formatSpeed(-10L))
        // 200 * 1024 bytes/s = 200.0 KB/s (usa formato con %.0f para >=100 KB/s)
        assertTrue(DownloadFormatPlanner.formatSpeed(200L * 1024L).contains("KB/s"))
        assertEquals("2.0 MB/s", DownloadFormatPlanner.formatSpeed(2L * 1024L * 1024L))
        assertTrue(DownloadFormatPlanner.formatSpeed(512L).contains("KB/s"))
        assertEquals(1.0, DownloadFormatPlanner.estimateSizeMb(0, 128), 0.0001)
        assertEquals(3.2, DownloadFormatPlanner.estimateSizeMb(200, 128), 0.0001)
    }

    @Test
    fun `logica de reanudacion HTTP Range calcula offsets y totales`() {
        assertEquals("bytes=0-", HttpRangeResumeLogic.rangeHeader(0L))
        assertEquals("bytes=1024-", HttpRangeResumeLogic.rangeHeader(1024L))
        assertTrue(HttpRangeResumeLogic.shouldAppend(1024L, 206))
        assertFalse(HttpRangeResumeLogic.shouldAppend(0L, 206))
        assertFalse(HttpRangeResumeLogic.shouldAppend(1024L, 200))
        assertEquals(4096L, HttpRangeResumeLogic.parseContentRangeTotal("bytes 1024-4095/4096"))
        assertEquals(4096L, HttpRangeResumeLogic.parseContentRangeTotal("bytes 0-4095/4096"))
        assertNull(HttpRangeResumeLogic.parseContentRangeTotal("bytes 0-4095/*"))
        assertNull(HttpRangeResumeLogic.parseContentRangeTotal(null))

        assertEquals(4096L, HttpRangeResumeLogic.totalBytes(1024L, 206, 3072L, "bytes 1024-4095/4096"))
        assertEquals(4096L, HttpRangeResumeLogic.totalBytes(1024L, 206, 3072L, null))
        assertEquals(4096L, HttpRangeResumeLogic.totalBytes(1024L, 200, 4096L, null))
        assertEquals(4096L, HttpRangeResumeLogic.totalBytes(0L, 200, 4096L, null))
        assertEquals(-1L, HttpRangeResumeLogic.totalBytes(0L, 200, -1L, null))
    }

    @Test
    fun `cola identifica errores reintentables y claves de video`() {
        val audio = track(id = "yt_audio")
        val video = track(id = "yt_video")
        val errorAudio = DownloadStatus.Error("fallo audio")
        val errorVideo = DownloadStatus.Error("fallo video")
        val states = mapOf(
            "yt_audio" to errorAudio,
            "vid_yt_video" to errorVideo,
            "yt_ok" to DownloadStatus.Completed,
            "yt_down" to DownloadStatus.Downloading(25),
            "huerfano" to DownloadStatus.Error("sin registro")
        )
        val registry = mapOf(
            "yt_audio" to audio,
            "vid_yt_video" to video,
            "yt_ok" to track(id = "yt_ok"),
            "yt_down" to track(id = "yt_down")
        )

        val entries = DownloadQueueLogic.errorEntries(states, registry)
        assertEquals(listOf("yt_audio", "vid_yt_video"), entries.map { it.first })
        assertEquals(setOf("yt_audio", "vid_yt_video", "huerfano"), DownloadQueueLogic.clearErrorKeys(states))

        assertEquals("vid_yt_video", DownloadQueueLogic.videoKey("yt_video"))
        assertTrue(DownloadQueueLogic.isVideoKey("vid_yt_video"))
        assertFalse(DownloadQueueLogic.isVideoKey("yt_video"))
        assertEquals("yt_video", DownloadQueueLogic.trackIdFromVideoKey("vid_yt_video"))
    }

    @Test
    fun `estado Downloading conserva compatibilidad y nuevos campos opcionales`() {
        val basic = DownloadStatus.Downloading(42)
        assertEquals(42, basic.progress)
        assertEquals(0L, basic.speedBytesPerSec)
        assertEquals(0L, basic.downloadedBytes)
        assertEquals(0L, basic.totalBytes)

        val rich = DownloadStatus.Downloading(
            progress = 75,
            speedBytesPerSec = 2048L,
            downloadedBytes = 300_000L,
            totalBytes = 400_000L
        )
        assertEquals(75, rich.progress)
        assertEquals(2048L, rich.speedBytesPerSec)
        assertEquals(300_000L, rich.downloadedBytes)
        assertEquals(400_000L, rich.totalBytes)
        assertEquals(basic, DownloadStatus.Downloading(42))
    }

    @Test
    fun `codec de OnlineTrack y cola durable conserva todos los campos`() {
        val original = track(isDownloadable = false, isPreview = true, bitrateKbps = 192, format = "MP3", audioFormat = "mp3")
        val decoded = OnlineTrackCodec.decode(OnlineTrackCodec.encode(original))
        assertEquals(original, decoded)
        assertNull(OnlineTrackCodec.decode("no-json"))
        assertNull(OnlineTrackCodec.decode("{\"title\":\"sin id\"}"))

        val other = track(id = "jam_2", source = "Jamendo", realSourceName = "jamendo", rawTrackId = "2")
        val encodedQueue = DownloadQueueCodec.encode(listOf(original, other, original.copy(title = "Duplicado")))
        val restored = DownloadQueueCodec.decode(encodedQueue)
        assertEquals(2, restored.size)
        assertEquals(listOf("yt_abc123", "jam_2"), restored.map { it.id })
        assertEquals("Luna", restored.first().title)
        assertTrue(DownloadQueueCodec.decode(null).isEmpty())
        assertTrue(DownloadQueueCodec.decode("basura").isEmpty())
        assertTrue(DownloadQueueCodec.decode("[]").isEmpty())
    }
}
