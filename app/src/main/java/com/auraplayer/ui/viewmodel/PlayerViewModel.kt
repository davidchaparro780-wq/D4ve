package com.auraplayer.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.model.RepeatMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PlayerUiState(
    val currentMedia: MediaModel? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isShuffle: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val isVideoCoverEnabled: Boolean = true
)

/**
 * ViewModel modular para el estado del reproductor DaVE Player.
 * Centraliza el estado de reproducción, velocidad, tono y modo de carátula
 * para desacoplar gradualmente la lógica de PlayerScreen y MainActivity.
 */
class PlayerViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    fun updateMedia(media: MediaModel?, durationMs: Long = media?.duration ?: 0L) {
        _uiState.update { it.copy(currentMedia = media, durationMs = durationMs) }
    }

    fun updatePlaybackState(isPlaying: Boolean, positionMs: Long) {
        _uiState.update { it.copy(isPlaying = isPlaying, positionMs = positionMs) }
    }

    fun updateAudioFx(speed: Float, pitch: Float) {
        _uiState.update { it.copy(playbackSpeed = speed, playbackPitch = pitch) }
    }

    fun updateModes(isShuffle: Boolean, repeatMode: RepeatMode) {
        _uiState.update { it.copy(isShuffle = isShuffle, repeatMode = repeatMode) }
    }
}
