package com.auraplayer.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.auraplayer.data.model.MediaModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class LibraryUiState(
    val songs: List<MediaModel> = emptyList(),
    val searchQuery: String = "",
    val selectedFilterIndex: Int = 0,
    val selectedSortMode: Int = 0,
    val isLoading: Boolean = false
)

/**
 * ViewModel modular para el estado de la biblioteca musical local.
 * Desacopla filtrado, ordenación y búsqueda de la capa Compose de MusicScreen.
 */
class LibraryViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    fun setSongs(songs: List<MediaModel>) {
        _uiState.update { it.copy(songs = songs, isLoading = false) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setFilterAndSort(filterIndex: Int, sortMode: Int) {
        _uiState.update { it.copy(selectedFilterIndex = filterIndex, selectedSortMode = sortMode) }
    }
}
