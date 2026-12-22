package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.util.GlobalSearchLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalSearchLogicTest {

    private fun song(
        id: Long,
        title: String,
        artist: String = "Artista $id",
        album: String = "Álbum $id",
        duration: Long = 180_000L
    ) = MediaModel(
        id = id,
        title = title,
        artist = artist,
        album = album,
        duration = duration,
        uri = TestUri("content://song/$id"),
        artworkUri = if (id == 1L) TestUri("content://art/1") else null
    )

    @Test
    fun `normalize ignores case accents and extra spaces`() {
        assertEquals("cancion del corazon", GlobalSearchLogic.normalize("  Canción   del   CORAZÓN "))
        assertEquals("nina", GlobalSearchLogic.normalize("Niña"))
    }

    @Test
    fun `filterSongs matches all tokens across title artist and album`() {
        val songs = listOf(
            song(1, "Canción del Corazón", "Maluma", "Papi Juancho"),
            song(2, "Otra canción", "Bad Bunny", "Un Verano Sin Ti"),
            song(3, "Corazón roto", "Maluma", "11:11")
        )
        val results = GlobalSearchLogic.filterSongs(songs, "cancion maluma")
        assertEquals(listOf(1L), results.map { it.id })

        val noAccent = GlobalSearchLogic.filterSongs(songs, "corazon")
        assertEquals(setOf(1L, 3L), noAccent.map { it.id }.toSet())
    }

    @Test
    fun `filterSongs prioritizes title prefix matches and respects limit`() {
        val songs = listOf(
            song(1, "Zeta Corazón", "X"),
            song(2, "Corazón valiente", "Y"),
            song(3, "Corazón de acero", "Z")
        )
        val results = GlobalSearchLogic.filterSongs(songs, "corazon", limit = 2)
        assertEquals(2, results.size)
        assertEquals("Corazón de acero", results[0].title)
        assertTrue(results.none { it.title == "Zeta Corazón" })
    }

    @Test
    fun `filterArtists groups songs and picks first artwork`() {
        val songs = listOf(
            song(1, "A", "Maluma"),
            song(2, "B", "Maluma"),
            song(3, "C", "Bad Bunny")
        )
        val artists = GlobalSearchLogic.filterArtists(songs, "maluma")
        assertEquals(1, artists.size)
        assertEquals("Maluma", artists[0].name)
        assertEquals(2, artists[0].songCount)
        assertEquals("content://art/1", artists[0].artworkUri?.toString())
    }

    @Test
    fun `filterAlbums groups by album and artist and ignores blank albums`() {
        val songs = listOf(
            song(1, "A", "Maluma", "Papi Juancho"),
            song(2, "B", "Maluma", "Papi Juancho"),
            song(3, "C", "Otro", ""),
            song(4, "D", "Bad Bunny", "Un Verano Sin Ti")
        )
        val albums = GlobalSearchLogic.filterAlbums(songs, "papi")
        assertEquals(1, albums.size)
        assertEquals("Papi Juancho", albums[0].name)
        assertEquals(2, albums[0].songCount)
        assertTrue(GlobalSearchLogic.filterAlbums(songs, "otro").isEmpty())
    }

    @Test
    fun `favorite and recent helpers preserve order and skip missing ids`() {
        val songs = listOf(song(1, "A"), song(2, "B"), song(3, "C"))
        assertEquals(listOf(1L, 3L), GlobalSearchLogic.favoriteSongs(songs, setOf(3L, 1L, 99L)).map { it.id }.sorted())
        assertEquals(
            listOf(2L, 1L),
            GlobalSearchLogic.recentSongs(songs, listOf(2L, 99L, 2L, 1L)).map { it.id }
        )
        assertTrue(GlobalSearchLogic.filterSongs(songs, "   ").isEmpty())
        assertTrue(GlobalSearchLogic.filterArtists(songs, "").isEmpty())
        assertTrue(GlobalSearchLogic.filterAlbums(songs, "").isEmpty())
    }
}
