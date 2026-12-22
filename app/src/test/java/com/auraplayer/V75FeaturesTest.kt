package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.LyricLine
import com.auraplayer.util.AppLockLogic
import com.auraplayer.util.CloudBackupLogic
import com.auraplayer.util.DailyMixesLogic
import com.auraplayer.util.DownloadSmartRules
import com.auraplayer.util.LyricsOffsetLogic
import com.auraplayer.util.MusicRecognitionLogic
import com.auraplayer.util.PlaybackExtras
import com.auraplayer.util.PlaylistPortability
import com.auraplayer.util.PortablePlaylist
import com.auraplayer.util.PortablePlaylistTrack
import com.auraplayer.util.WidgetStyleLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V75FeaturesTest {

    private fun song(
        id: Long,
        title: String = "Tema $id",
        artist: String = "Artista $id",
        album: String = "Álbum",
        duration: Long = 180_000L
    ) = MediaModel(
        id = id,
        title = title,
        artist = artist,
        album = album,
        duration = duration,
        uri = TestUri("content://song/$id"),
        artworkUri = null
    )

    @Test
    fun `posicion por salida usa la guardada si coincide la pista`() {
        assertEquals("bluetooth_a2dp", PlaybackExtras.normalizeOutputKey(" Bluetooth A2DP "))
        assertEquals("default", PlaybackExtras.normalizeOutputKey("   "))
        assertEquals(5400L, PlaybackExtras.resolveStartPosition(1200L, 7L, 7L, 5400L))
        assertEquals(1200L, PlaybackExtras.resolveStartPosition(1200L, 7L, 8L, 5400L))
        assertEquals(1200L, PlaybackExtras.resolveStartPosition(1200L, 7L, 7L, null))
    }

    @Test
    fun `mezclas diarias generan cuatro mixes deterministas`() {
        val songs = (1L..12L).map { song(it, artist = "Artista ${it % 3}", album = "Álbum ${it % 2}") }
        val now = 1_800_000_000_000L
        val mixes = DailyMixesLogic.generate(
            songs = songs,
            favoriteIds = setOf(1L, 2L, 3L),
            playCounts = mapOf(1L to 10, 4L to 5),
            recentlyPlayedIds = listOf(1L, 2L),
            seed = now,
            maxPerMix = 5
        )
        assertEquals(4, mixes.size)
        assertTrue(mixes.all { it.songIds.isNotEmpty() && it.songIds.size <= 5 })
        assertTrue(mixes[0].songIds.contains(1L) || mixes[0].songIds.contains(2L) || mixes[0].songIds.contains(3L))
        val again = DailyMixesLogic.generate(
            songs = songs,
            favoriteIds = setOf(1L, 2L, 3L),
            playCounts = mapOf(1L to 10, 4L to 5),
            recentlyPlayedIds = listOf(1L, 2L),
            seed = now,
            maxPerMix = 5
        )
        assertEquals(mixes, again)
        val nextDay = DailyMixesLogic.generate(songs, emptySet(), emptyMap(), emptyList(), now + 86_400_000L, 5)
        assertFalse(mixes.first().id == nextDay.first().id)
        assertTrue(DailyMixesLogic.generate(emptyList(), emptySet(), emptyMap(), emptyList(), now).isEmpty())
    }

    @Test
    fun `xspf y m3u8 conservan pistas y escapan caracteres`() {
        val playlist = PortablePlaylist(
            name = "Rock & <Roll>",
            tracks = listOf(
                PortablePlaylistTrack(1L, "Uno & Dos", "A \"B\"", "Álbum <X>", 120_000L, "content://song/1"),
                PortablePlaylistTrack(2L, "Dos", "Artista", "", 0L, "/ruta/canción.mp3")
            )
        )
        val xml = PlaylistPortability.encodeXspf(playlist)
        assertTrue(xml.contains("&amp;"))
        val parsed = PlaylistPortability.parseXspf(xml)
        assertNotNull(parsed)
        assertEquals("Rock & <Roll>", parsed!!.name)
        assertEquals(2, parsed.tracks.size)
        assertEquals("Uno & Dos", parsed.tracks[0].title)
        assertEquals("A \"B\"", parsed.tracks[0].artist)
        assertEquals("Álbum <X>", parsed.tracks[0].album)
        assertEquals(120_000L, parsed.tracks[0].durationMs)
        assertEquals("/ruta/canción.mp3", parsed.tracks[1].location)
        assertNull(PlaylistPortability.parseXspf(""))

        val songs = listOf(song(1L, "Uno & Dos", "A \"B\""), song(2L, "Dos", "Artista"), song(3L, "Otro", "Nadie"))
        val matched = PlaylistPortability.matchToSongs(parsed, songs)
        assertEquals(listOf(1L, 2L), matched)

        val m3u = PlaylistPortability.buildM3u8(playlist.name, playlist.tracks)
        assertTrue(m3u.startsWith("#EXTM3U"))
        assertTrue(m3u.contains("#PLAYLIST:Rock & <Roll>"))
        assertTrue(m3u.contains("#DAVE-ID:1"))
        assertTrue(m3u.contains("content://song/1"))
        assertTrue(PlaylistPortability.shareText("Lista", playlist.tracks).contains("Uno & Dos"))
        val fromMedia = PlaylistPortability.fromMedia("Mi lista", listOf(1L, 99L), songs)
        assertEquals(1, fromMedia.tracks.size)
        assertEquals("content://song/1", fromMedia.tracks[0].location)
    }

    @Test
    fun `bloqueo de app valida pin y tiempos`() {
        assertTrue(AppLockLogic.isValidPin("1234"))
        assertTrue(AppLockLogic.isValidPin("12345678"))
        assertFalse(AppLockLogic.isValidPin("123"))
        assertFalse(AppLockLogic.isValidPin("12ab"))
        val hash = AppLockLogic.hashPin("1234")
        assertTrue(AppLockLogic.verifyPin("1234", hash))
        assertFalse(AppLockLogic.verifyPin("4321", hash))
        assertFalse(AppLockLogic.verifyPin("1234", ""))

        assertTrue(AppLockLogic.shouldLock(true, true, 0L, 1_000_000L, 0))
        assertFalse(AppLockLogic.shouldLock(false, true, 0L, 1_000_000L, 0))
        assertFalse(AppLockLogic.shouldLock(true, false, 0L, 1_000_000L, 0))
        assertFalse(AppLockLogic.shouldLock(true, true, 100_000L, 129_000L, 30))
        assertTrue(AppLockLogic.shouldLock(true, true, 100_000L, 130_000L, 30))
        assertTrue(AppLockLogic.shouldLock(true, true, 100_000L, 100_001L, 0))
        assertFalse(AppLockLogic.shouldLock(true, true, 0L, 1_000_000L, 0, bypassNext = true))

        assertTrue(AppLockLogic.isTabAllowed(0, restricted = true))
        assertTrue(AppLockLogic.isTabAllowed(2, restricted = true))
        assertFalse(AppLockLogic.isTabAllowed(1, restricted = true))
        assertFalse(AppLockLogic.isTabAllowed(3, restricted = true))
        assertTrue(AppLockLogic.isTabAllowed(1, restricted = false))
        assertFalse(AppLockLogic.isDestructiveActionAllowed(true))
    }

    @Test
    fun `offset de letras desplaza linea activa y se limita`() {
        val lines = listOf(
            LyricLine(1_000L, "uno"),
            LyricLine(3_000L, "dos"),
            LyricLine(5_000L, "tres")
        )
        assertEquals(500L, LyricsOffsetLogic.adjust(0L))
        assertEquals(-500L, LyricsOffsetLogic.adjust(0L, -500L))
        assertEquals(5_000L, LyricsOffsetLogic.adjust(4_800L, 500L))
        assertEquals(-5_000L, LyricsOffsetLogic.adjust(-4_800L, -500L))
        assertEquals(0L, LyricsOffsetLogic.effectivePosition(200L, 500L))
        assertEquals(1, LyricsOffsetLogic.activeLineIndex(lines, 3_400L, 0L))
        // Con offset +500 ms la línea cambia medio segundo más tarde.
        assertEquals(0, LyricsOffsetLogic.activeLineIndex(lines, 3_400L, 500L))
        assertEquals(2, LyricsOffsetLogic.activeLineIndex(lines, 5_600L, 500L))
        assertEquals("dos", LyricsOffsetLogic.activeLine(lines, 6_000L, 2_000L)?.text)
        assertEquals("-0.5 s", LyricsOffsetLogic.formatOffset(-500L))
        assertEquals("+1.0 s", LyricsOffsetLogic.formatOffset(1000L))
        assertEquals("0.0 s", LyricsOffsetLogic.formatOffset(0L))
    }

    @Test
    fun `reglas de descargas inteligentes`() {
        assertEquals(4, DownloadSmartRules.effectiveMaxConcurrent(99))
        assertEquals(1, DownloadSmartRules.effectiveMaxConcurrent(0))
        assertTrue(DownloadSmartRules.canStartNext(1, 2, true))
        assertFalse(DownloadSmartRules.canStartNext(2, 2, true))
        assertFalse(DownloadSmartRules.canStartNext(0, 2, false))
        assertTrue(DownloadSmartRules.isWifiOnlyBlocked(true, false))
        assertFalse(DownloadSmartRules.isWifiOnlyBlocked(true, true))
        assertFalse(DownloadSmartRules.isWifiOnlyBlocked(false, false))
        assertEquals(3_000L, DownloadSmartRules.retryDelayMs(1))
        assertEquals(6_000L, DownloadSmartRules.retryDelayMs(2))
        assertEquals(30_000L, DownloadSmartRules.retryDelayMs(10))
        assertTrue(DownloadSmartRules.shouldAutoRetry(true, 0, 2, true, false))
        assertFalse(DownloadSmartRules.shouldAutoRetry(true, 2, 2, true, false))
        assertFalse(DownloadSmartRules.shouldAutoRetry(true, 0, 2, true, true))
        assertFalse(DownloadSmartRules.shouldAutoRetry(false, 0, 2, true, false))
        assertTrue(DownloadSmartRules.isRestrictedErrorMessage("Esta pista es una muestra de 30 segundos"))
        assertTrue(DownloadSmartRules.isRestrictedErrorMessage("El creador no permitió descargar"))
        assertFalse(DownloadSmartRules.isRestrictedErrorMessage("Error de red"))
        assertTrue(DownloadSmartRules.shouldAutoDownloadFavorite(true, true, false, false))
        assertFalse(DownloadSmartRules.shouldAutoDownloadFavorite(true, true, false, true))
        assertFalse(DownloadSmartRules.shouldAutoDownloadFavorite(false, true, false, false))
    }

    @Test
    fun `estilos de widget rotan y tienen respaldo`() {
        val dark = WidgetStyleLogic.styleFor("dark")
        assertEquals("dark", dark.key)
        assertEquals("dark", WidgetStyleLogic.styleFor("desconocido").key)
        assertEquals("dark", WidgetStyleLogic.styleFor(null).key)
        val next = WidgetStyleLogic.next("dark")
        assertEquals("oled", next.key)
        val last = WidgetStyleLogic.styles.last()
        assertEquals(WidgetStyleLogic.styles.first().key, WidgetStyleLogic.next(last.key).key)
        assertEquals(WidgetStyleLogic.styles.size, WidgetStyleLogic.styles.map { it.key }.distinct().size)
    }

    @Test
    fun `reconocimiento musical parsea audd y construye wav`() {
        val success = """
            {"status":"success","result":{"artist":"Daft Punk","title":"One More Time","album":"Discovery",
            "release_date":"2001-03-05","song_link":"https://song.link/x",
            "apple_music":{"artwork":{"url":"https://cover/1.jpg"}}}}
        """.trimIndent()
        val parsed = MusicRecognitionLogic.parseAudDResponse(success)
        assertNotNull(parsed)
        assertEquals("Daft Punk", parsed!!.artist)
        assertEquals("One More Time", parsed.title)
        assertEquals("Discovery", parsed.album)
        assertEquals("https://cover/1.jpg", parsed.coverUrl)
        assertEquals("Daft Punk One More Time", parsed.searchQuery())

        val fromArray = MusicRecognitionLogic.parseAudDResponse(
            """{"status":"success","result":[{"artist":"A","title":"B","spotify":{"album":{"images":[{"url":"https://img"}]}}}]}"""
        )
        assertEquals("https://img", fromArray?.coverUrl)
        assertNull(MusicRecognitionLogic.parseAudDResponse("""{"status":"error","error":{"code":901,"message":"x"}}"""))
        assertNull(MusicRecognitionLogic.parseAudDResponse("no es json"))

        val pcm = ByteArray(3200) { 1 }
        val wav = MusicRecognitionLogic.buildWav(pcm, 16000, 1, 16)
        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
        assertEquals(16000, (wav[24].toInt() and 0xFF) or ((wav[25].toInt() and 0xFF) shl 8))
        assertEquals(pcm.size, (wav[40].toInt() and 0xFF) or ((wav[41].toInt() and 0xFF) shl 8) or
            ((wav[42].toInt() and 0xFF) shl 16) or ((wav[43].toInt() and 0xFF) shl 24))
    }

    @Test
    fun `rotacion de copias en nube conserva las ultimas`() {
        val names = listOf(
            "dave_cloud_backup_20260101_100000.json",
            "dave_cloud_backup_20260102_100000.json",
            "dave_cloud_backup_20260103_100000.json",
            "otro.txt"
        )
        assertEquals(
            listOf("dave_cloud_backup_20260101_100000.json"),
            CloudBackupLogic.namesToPrune(names, keep = 2)
        )
        assertTrue(CloudBackupLogic.namesToPrune(names, keep = 5).isEmpty())
        assertTrue(CloudBackupLogic.isBackupName("dave_cloud_backup_x.json"))
        assertFalse(CloudBackupLogic.isBackupName("otro.json"))
        assertEquals("dave_cloud_backup_20260101_100000.json", CloudBackupLogic.backupFileName("20260101_100000"))
    }
}
