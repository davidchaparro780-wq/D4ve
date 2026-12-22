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
    val pos = positionState.value
    val effectiveDuration = if (durationMs > 0L) durationMs else (currentMedia?.duration ?: 0L)
    val progress = if (effectiveDuration > 0L) pos.toFloat() / effectiveDuration.toFloat() else 0f
    com.auraplayer.ui.components.MiniPlayer(
        currentMedia = currentMedia,
        isPlaying = isPlaying,
        progress = progress,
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
