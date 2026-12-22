package com.auraplayer.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.auraplayer.data.model.MediaIdentity
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.LyricsDocument
import com.auraplayer.data.repository.LyricsTranslatorService
import com.auraplayer.data.repository.SongLyrics
import com.auraplayer.data.repository.SyncedLyricsManager
import com.auraplayer.data.repository.toSongLyrics
import com.auraplayer.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Estado único de letras compartido por la vista principal del reproductor y
 * la "Página del Cuaderno". Mantiene el documento cargado, la búsqueda manual,
 * la traducción y la cancelación de trabajos al cambiar de pista.
 */
data class LyricsUiState(
    val trackKey: String = "",
    val document: LyricsDocument = LyricsDocument.EMPTY,
    val songLyrics: SongLyrics? = null,
    val isLoading: Boolean = false,
    val error: Boolean = false,
    val manualSearching: Boolean = false,
    val manualError: Boolean = false,
    val translationEnabled: Boolean = false,
    val translations: Map<String, String> = emptyMap(),
    val isTranslating: Boolean = false
)

class LyricsViewModel(
    private val lyricsManager: SyncedLyricsManager,
    private val translator: suspend (List<String>) -> Map<String, String> = { lines ->
        LyricsTranslatorService.batchTranslate(lines)
    }
) : ViewModel() {

    private val _uiState = MutableStateFlow(LyricsUiState())
    val uiState: StateFlow<LyricsUiState> = _uiState.asStateFlow()

    private var currentSong: MediaModel? = null
    private var currentKey: String = ""
    private var loadJob: Job? = null
    private var manualJob: Job? = null
    private var translateJob: Job? = null

    /**
     * Carga la letra de [song]. Si la misma pista ya está cargada (o cargando)
     * no vuelve a consultar red/caché; [forceRefresh] se usa en "Reintentar".
     */
    fun loadSong(song: MediaModel?, forceRefresh: Boolean = false) {
        if (song == null) {
            clear()
            return
        }
        val key = MediaIdentity.trackKey(song)
        if (!forceRefresh && key == currentKey && _uiState.value.trackKey == key) {
            return
        }
        val keepTranslation = _uiState.value.translationEnabled
        currentSong = song
        currentKey = key
        cancelJobs()
        _uiState.value = LyricsUiState(
            trackKey = key,
            isLoading = true,
            translationEnabled = keepTranslation
        )
        loadJob = viewModelScope.launch {
            try {
                val doc = lyricsManager.fetchLyricsDocument(song, forceRefresh)
                if (currentKey != key) return@launch
                _uiState.update {
                    it.copy(
                        document = doc,
                        songLyrics = doc.toSongLyrics(),
                        isLoading = false,
                        error = doc.isEmpty,
                        manualSearching = false,
                        manualError = false
                    )
                }
                if (_uiState.value.translationEnabled) startTranslation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(TAG, "No se pudieron cargar las letras de la pista", e)
                if (currentKey == key) {
                    _uiState.update {
                        it.copy(
                            document = LyricsDocument.EMPTY,
                            songLyrics = null,
                            isLoading = false,
                            error = true,
                            manualSearching = false
                        )
                    }
                }
            }
        }
    }

    fun clear() {
        cancelJobs()
        currentSong = null
        currentKey = ""
        _uiState.value = LyricsUiState()
    }

    /** Reintenta la búsqueda automática omitiendo la caché (nunca el sidecar offline). */
    fun reload() {
        val song = currentSong ?: return
        loadSong(song, forceRefresh = true)
    }

    /**
     * Búsqueda manual desde la Página del Cuaderno. Si encuentra letra, la
     * asocia a la pista actual para que la vista principal también la use.
     */
    fun searchManually(artist: String, title: String) {
        if (_uiState.value.manualSearching) return
        val cleanArtist = artist.trim()
        val cleanTitle = title.trim()
        if (cleanArtist.isEmpty() || cleanTitle.isEmpty()) return
        val key = currentKey
        val song = currentSong
        loadJob?.cancel()
        loadJob = null
        manualJob?.cancel()
        translateJob?.cancel()
        translateJob = null
        _uiState.update {
            it.copy(
                isLoading = false,
                manualSearching = true,
                manualError = false,
                isTranslating = false,
                translations = emptyMap()
            )
        }
        manualJob = viewModelScope.launch {
            try {
                val result = lyricsManager.searchLyricsDocument(cleanArtist, cleanTitle)
                if (currentKey != key) return@launch
                if (!result.isEmpty) {
                    if (song != null) lyricsManager.cacheManualDocument(song, result)
                    _uiState.update {
                        it.copy(
                            document = result,
                            songLyrics = result.toSongLyrics(),
                            error = false,
                            manualError = false,
                            manualSearching = false
                        )
                    }
                    if (_uiState.value.translationEnabled) startTranslation()
                } else {
                    _uiState.update { it.copy(manualSearching = false, manualError = true) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(TAG, "Fallo en búsqueda manual de letras", e)
                if (currentKey == key) {
                    _uiState.update { it.copy(manualSearching = false, manualError = true) }
                }
            }
        }
    }

    fun setTranslationEnabled(enabled: Boolean) {
        _uiState.update { it.copy(translationEnabled = enabled) }
        translateJob?.cancel()
        translateJob = null
        if (!enabled) {
            _uiState.update { it.copy(translations = emptyMap(), isTranslating = false) }
            return
        }
        startTranslation()
    }

    private fun startTranslation() {
        val doc = _uiState.value.document
        if (!doc.isSynced || doc.lines.isEmpty()) {
            _uiState.update { it.copy(isTranslating = false, translations = emptyMap()) }
            return
        }
        val key = currentKey
        val uniqueLines = doc.lines.map { it.text }.distinct()
        translateJob?.cancel()
        _uiState.update { it.copy(isTranslating = true, translations = emptyMap()) }
        translateJob = viewModelScope.launch {
            try {
                val translated = translator(uniqueLines)
                if (currentKey == key && _uiState.value.translationEnabled) {
                    _uiState.update { it.copy(translations = translated, isTranslating = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(TAG, "No se pudieron traducir las letras", e)
                if (currentKey == key) {
                    _uiState.update { it.copy(translations = emptyMap(), isTranslating = false) }
                }
            }
        }
    }

    private fun cancelJobs() {
        loadJob?.cancel()
        manualJob?.cancel()
        translateJob?.cancel()
        loadJob = null
        manualJob = null
        translateJob = null
    }

    override fun onCleared() {
        cancelJobs()
        super.onCleared()
    }

    class Factory(private val lyricsManager: SyncedLyricsManager) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(LyricsViewModel::class.java)) {
                @Suppress("UNCHECKED_CAST")
                return LyricsViewModel(lyricsManager) as T
            }
            throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
        }
    }

    companion object {
        private const val TAG = "LyricsViewModel"

        fun factory(lyricsManager: SyncedLyricsManager): ViewModelProvider.Factory =
            Factory(lyricsManager)
    }
}
