package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.SearchHistoryLogic
import com.auraplayer.util.DailyMixesLogic
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V752ImprovementsTest {

    private fun song(id: Long, title: String = "Tema $id", artist: String = "Artista") = MediaModel(
        id = id,
        title = title,
        artist = artist,
        album = "Álbum",
        duration = 180_000L,
        uri = TestUri("content://song/$id")
    )

    @Test
    fun `historial de busqueda elimina prefijos intermedios y duplicados`() {
        var history = listOf<String>()
        history = SearchHistoryLogic.merge(history, "can")
        history = SearchHistoryLogic.merge(history, "canc")
        history = SearchHistoryLogic.merge(history, "cancion")
        assertEquals(listOf("cancion"), history)

        history = SearchHistoryLogic.merge(history, "CANCIÓN")
        assertEquals(listOf("CANCIÓN"), history)

        val withOther = SearchHistoryLogic.merge(listOf("cancion", "rock", "maluma"), "maluma")
        assertEquals(listOf("maluma", "cancion", "rock"), withOther)

        val short = listOf("rock")
        assertEquals(short, SearchHistoryLogic.merge(short, "a"))
        assertEquals(short, SearchHistoryLogic.merge(short, "   "))
    }

    @Test
    fun `historial de busqueda respeta el limite maximo`() {
        var history = emptyList<String>()
        for (i in 1..10) {
            history = SearchHistoryLogic.merge(history, "consulta $i", maxItems = 4)
        }
        assertEquals(listOf("consulta 10", "consulta 9", "consulta 8", "consulta 7"), history)
    }

    @Test
    fun `mezclas diarias usan semilla estable dentro del mismo dia`() {
        val morning = 1_700_000_000_000L
        val dayStart = DailyMixesLogic.daySeed(morning)
        val night = dayStart + 10 * 3_600_000L
        assertEquals(dayStart, DailyMixesLogic.daySeed(night))
        assertFalse(dayStart == DailyMixesLogic.daySeed(morning + 86_400_000L))

        val songs = (1L..8L).map { song(it) }
        val a = DailyMixesLogic.generate(
            songs = songs,
            favoriteIds = setOf(1L, 2L),
            playCounts = mapOf(1L to 5),
            recentlyPlayedIds = listOf(2L),
            seed = DailyMixesLogic.daySeed(morning),
            maxPerMix = 4
        )
        val b = DailyMixesLogic.generate(
            songs = songs,
            favoriteIds = setOf(1L, 2L),
            playCounts = mapOf(1L to 5),
            recentlyPlayedIds = listOf(2L),
            seed = DailyMixesLogic.daySeed(night),
            maxPerMix = 4
        )
        assertEquals(a, b)
    }

    @Test
    fun `reproductor y biblioteca conservan cola por contexto y un indice fiable`() {
        val base = System.getProperty("user.dir") ?: "."
        fun mainSource(rel: String): String {
            val direct = File(base, "app/src/main/java/$rel")
            return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
        }

        val music = listOf("MusicScreen.kt", "PlaylistsTab.kt", "LibraryTabs.kt").joinToString("\n") { file ->
            mainSource("com/auraplayer/ui/screens/$file")
        }
        assertTrue(music.contains("onPlayQueue(albumSongs, false)"))
        assertTrue(music.contains("onPlayQueue(plSongs, false)"))
        assertTrue(music.contains("onPlayQueue(artistSongs, false)"))
        assertTrue(music.contains("onContinueContext(albumSongs, songIndex, 0L)"))
        assertTrue(music.contains("onContinueContext(plSongs, songIndex, 0L)"))
        assertTrue(music.contains("searchHistoryManager.addQuery(searchQuery.trim())"))
        assertTrue(music.contains("KeyboardOptions(imeAction = ImeAction.Search)"))
        assertFalse(music.contains("rowIndex = filteredSongs.indexOf(song)"))

        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        assertTrue(player.contains("val queueControllerIndex = MainActivity.activeController?.currentMediaItemIndex ?: -1"))
        assertTrue(player.contains("index == queueCurrentIndex || song.id == currentMedia.id"))
    }

    @Test
    fun `version 7_5_3 configurada en gradle`() {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/build.gradle.kts")
        val gradle = (if (direct.exists()) direct else File(base, "build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 292"))
        assertTrue(gradle.contains("versionName = \"7.6.3\""))
    }
}
