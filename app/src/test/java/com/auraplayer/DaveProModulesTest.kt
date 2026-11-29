package com.auraplayer

import com.auraplayer.data.model.RepeatMode
import com.auraplayer.ui.theme.MysteriousAccents
import com.auraplayer.ui.theme.getAuraDarkPalette
import com.auraplayer.ui.theme.isMysteriousAccent
import com.auraplayer.ui.viewmodel.LibraryViewModel
import com.auraplayer.ui.viewmodel.PlayerViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DaveProModulesTest {

    @Test
    fun playerViewModel_updatesStateCleanly() {
        val vm = PlayerViewModel()

        vm.updateMedia(null, 210_000L)
        vm.updatePlaybackState(isPlaying = true, positionMs = 45_000L)
        vm.updateAudioFx(speed = 0.85f, pitch = 0.85f)
        vm.updateModes(isShuffle = true, repeatMode = RepeatMode.ALL)

        val state = vm.uiState.value
        assertEquals(210_000L, state.durationMs)
        assertTrue(state.isPlaying)
        assertEquals(45_000L, state.positionMs)
        assertEquals(0.85f, state.playbackSpeed, 0.001f)
        assertEquals(0.85f, state.playbackPitch, 0.001f)
        assertTrue(state.isShuffle)
        assertEquals(RepeatMode.ALL, state.repeatMode)
    }

    @Test
    fun libraryViewModel_updatesSongsAndFilters() {
        val vm = LibraryViewModel()
        vm.setSongs(emptyList())
        vm.setSearchQuery("Track")
        vm.setFilterAndSort(filterIndex = 2, sortMode = 3)

        val state = vm.uiState.value
        assertEquals(0, state.songs.size)
        assertEquals("Track", state.searchQuery)
        assertEquals(2, state.selectedFilterIndex)
        assertEquals(3, state.selectedSortMode)
    }

    @Test
    fun mysteriousThemes_allTenRegisteredAndDistinct() {
        assertEquals(10, MysteriousAccents.size)
        MysteriousAccents.forEach { key ->
            assertTrue("Expected $key to be mysterious", isMysteriousAccent(key))
            val palette = getAuraDarkPalette(key)
            assertTrue(palette.primary != palette.background)
        }
        assertFalse(isMysteriousAccent("AMOLED"))
        assertFalse(isMysteriousAccent("CYAN"))
    }
}
