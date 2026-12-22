package com.auraplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State

@Composable
internal fun MiniPlayerScaffoldHost(
    currentMedia: com.auraplayer.data.model.MediaModel?,
    isPlaying: Boolean,
    positionState: State<Long>,
    durationMs: Long,
    isMysterious: Boolean,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onQueueClick: () -> Unit = {},
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    com.auraplayer.ui.components.MiniPlayer(
        currentMedia = currentMedia,
        isPlaying = isPlaying,
        progress = 0f,
        positionState = positionState,
        durationMs = durationMs,
        isMysterious = isMysterious,
        onPlayPauseClick = onPlayPauseClick,
        onNextClick = onNextClick,
        onPreviousClick = onPreviousClick,
        onQueueClick = onQueueClick,
        isFavorite = isFavorite,
        onToggleFavorite = onToggleFavorite,
        onClick = onClick
    )
}
