package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.util.LibraryFacetFilters
import com.auraplayer.util.LibraryFilterState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.19: estado puro de filtros de biblioteca, limpieza y persistencia por pestaña. */
class V7619LibraryFilterStateTest {

    private fun song(id: Long, title: String, artist: String, album: String) = MediaModel(
        id = id,
        title = title,
        artist = artist,
        album = album,
        duration = 180_000L,
        uri = TestUri("content://song/$id")
    )

    private val songs = listOf(
        song(1, "Luna", "Aura Test", "Noche HUD"),
        song(2, "Sol", "Aura Test", "Día HUD"),
        song(3, "Mar", "Luna", "Noche HUD"),
        song(4, "Eco", "Aura Test", "Noche HUD")
    )

    @Test
    fun `aplicar artista album limpiar y conservar seleccion al cambiar de pestana`() {
        val initial = LibraryFilterState()
        assertFalse(initial.selection.isActive)
        assertEquals(0, initial.activeFilterCount)
        assertEquals(songs, initial.filterSongs(songs))

        val withQuick = initial.selectQuickFilter(4)
        assertEquals(4, withQuick.selectedFilterIndex)
        assertEquals(1, withQuick.activeFilterCount)
        assertEquals(0, withQuick.activeTab)

        val withArtist = withQuick.toggleArtist("Aura Test")
        assertTrue(withArtist.selection.isActive)
        assertEquals("Aura Test", withArtist.artist)
        assertEquals(2, withArtist.activeFilterCount)

        val withAlbum = withArtist.toggleAlbum("Noche HUD")
        assertEquals(3, withAlbum.activeFilterCount)
        val filtered = withAlbum.filterSongs(songs)
        assertEquals(listOf(1L, 4L), filtered.map { it.id })

        // Cambiar de pestaña no borra la selección de filtros; solo la marca como no visible.
        val onAlbums = withAlbum.onTabSelected(1)
        assertEquals(1, onAlbums.activeTab)
        assertEquals("Aura Test", onAlbums.artist)
        assertEquals("Noche HUD", onAlbums.album)
        assertEquals(4, onAlbums.selectedFilterIndex)
        assertEquals(3, onAlbums.activeFilterCount)
        assertEquals(listOf(1L, 4L), onAlbums.filterSongs(songs).map { it.id })

        val backToSongs = onAlbums.onTabSelected(0)
        assertEquals(0, backToSongs.activeTab)
        assertEquals(listOf(1L, 4L), backToSongs.filterSongs(songs).map { it.id })

        // Pulsar de nuevo el mismo chip lo deselecciona sin tocar los demás filtros.
        val withoutAlbum = backToSongs.toggleAlbum("noche hud")
        assertNull(withoutAlbum.album)
        assertEquals("Aura Test", withoutAlbum.artist)
        assertEquals(4, withoutAlbum.selectedFilterIndex)
        assertEquals(listOf(1L, 2L, 4L), withoutAlbum.filterSongs(songs).map { it.id })
        val withoutArtist = withoutAlbum.toggleArtist("AURA TEST")
        assertNull(withoutArtist.artist)
        assertEquals(1, withoutArtist.activeFilterCount)
        assertEquals(songs, withoutArtist.filterSongs(songs))

        // Limpiar reinicia filtros rápidos, artista y álbum.
        val cleared = withAlbum.clearFilters()
        assertFalse(cleared.selection.isActive)
        assertEquals(0, cleared.selectedFilterIndex)
        assertNull(cleared.artist)
        assertNull(cleared.album)
        assertEquals(0, cleared.activeFilterCount)
        assertEquals(songs, cleared.filterSongs(songs))

        // El filtro rápido se delega en la función pura recibida.
        val onlyFirstTwo = withAlbum.filterSongs(songs) { list, index ->
            if (index == 4) list.take(2) else list
        }
        assertEquals(listOf(1L), onlyFirstTwo.map { it.id })
    }

    @Test
    fun `opciones de facetas siguen siendo reales y sin placeholders numericos`() {
        val artists = LibraryFacetFilters.artistOptions(songs)
        assertEquals(listOf("Aura Test", "Luna"), artists.map { it.label })
        assertEquals(listOf(3, 1), artists.map { it.count })
        val albums = LibraryFacetFilters.albumOptions(songs)
        assertEquals(listOf("Noche HUD", "Día HUD"), albums.map { it.label })
        assertEquals(listOf(3, 1), albums.map { it.count })
        assertTrue(artists.none { it.label.startsWith("Artista ") })
    }
}
