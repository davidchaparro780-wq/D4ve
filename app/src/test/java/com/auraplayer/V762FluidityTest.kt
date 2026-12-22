package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.CloudSyncEvents
import com.auraplayer.util.LibrarySearchLogic
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.2: servicio en reposo, nube agrupada y búsqueda con índice normalizado. */
class V762FluidityTest {

    private fun mainSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
    }

    private fun song(
        id: Long,
        title: String,
        artist: String = "Artista",
        album: String = "Álbum"
    ) = MediaModel(
        id = id,
        title = title,
        artist = artist,
        album = album,
        duration = 180_000L,
        uri = TestUri("content://song/$id")
    )

    @Test
    fun `busqueda normaliza una vez y conserva acentos mayusculas y letras`() {
        assertEquals("cancion de verano", LibrarySearchLogic.normalize("Canción de Verano"))
        assertEquals("", LibrarySearchLogic.normalize(""))
        assertEquals("nino", LibrarySearchLogic.normalize("NIÑO"))

        val songs = listOf(
            song(1, title = "Canción del Sol", artist = "Los Niños"),
            song(2, title = "Rock Pesado", artist = "Banda", album = "Álbum Essential"),
            song(3, title = "Solo Letra", artist = "Nadie")
        )
        val index = LibrarySearchLogic.buildIndex(songs)
        assertEquals(3, index.size)

        assertEquals(listOf(1L), LibrarySearchLogic.filter(songs, "cancion", index).map { it.id })
        assertEquals(listOf(1L), LibrarySearchLogic.filter(songs, "ninos", index).map { it.id })
        assertEquals(listOf(2L), LibrarySearchLogic.filter(songs, "essential", index).map { it.id })
        assertEquals(listOf(2L), LibrarySearchLogic.filter(songs, "ROCK", index).map { it.id })

        // La letra solo se consulta como respaldo cuando título/artista/álbum no coinciden.
        var lyricChecks = 0
        val byLyrics = LibrarySearchLogic.filter(songs, "fuego", index) { candidate ->
            lyricChecks++
            candidate.id == 3L
        }
        assertEquals(listOf(3L), byLyrics.map { it.id })
        assertTrue(lyricChecks >= 1)

        val emptyQuery = LibrarySearchLogic.filter(songs, "   ", index)
        assertEquals(songs, emptyQuery)
    }

    @Test
    fun `biblioteca reutiliza indice y folder shield separado de la consulta`() {
        val music = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        listOf(
            "val shieldFilteredSongs = remember(",
            "val songSearchIndex = remember(songs)",
            "LibrarySearchLogic.buildIndex(songs)",
            "LibrarySearchLogic.filter(",
            "songs = shieldFilteredSongs",
            "lyricsMatch = { lyricsManager.hasCachedLyricsMatching(it, searchQuery) }"
        ).forEach { token ->
            assertTrue("Falta '$token' en MusicScreen", music.contains(token))
        }
        assertFalse(music.contains(".toRegex()"))
        assertTrue(mainSource("com/auraplayer/util/LibrarySearchLogic.kt").contains("COMBINING_MARKS"))
    }

    @Test
    fun `cambios locales de nube se agrupan antes de sincronizar`() {
        assertEquals(1200L, CloudSyncEvents.LOCAL_CHANGE_DEBOUNCE_MS)
        val main = mainSource("com/auraplayer/MainActivity.kt")
        listOf(
            "val cloudLocalChanges = remember",
            "MutableSharedFlow<Unit>(",
            "BufferOverflow.DROP_OLDEST",
            "cloudLocalChanges.collectLatest",
            "CloudSyncEvents.LOCAL_CHANGE_DEBOUNCE_MS",
            "cloudLocalChanges.tryEmit(Unit)"
        ).forEach { token ->
            assertTrue("Falta '$token' en MainActivity", main.contains(token))
        }
        assertFalse(main.contains("isDebouncedWrite"))
        assertFalse(main.contains("if (isDebouncedWrite)"))
    }

    @Test
    fun `version 7_6_2 y novedades configuradas`() {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/build.gradle.kts")
        val gradle = (if (direct.exists()) direct else File(base, "build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 292"))
        assertTrue(gradle.contains("versionName = \"7.6.3\""))

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "\"Servicio en reposo\" to",
            "\"Búsqueda instantánea\" to",
            "\"Nube sin ráfagas\" to",
            "\"Reproducción sin tirones\" to"
        ).forEach { token ->
            assertTrue("Falta novedad $token", enhancements.contains(token))
        }
    }
}
