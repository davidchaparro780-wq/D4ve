package com.auraplayer.ui.components

import android.net.Uri
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

/**
 * Superficie de Video en Carátula silenciada y optimizada con TextureView.
 * Permite reproducir videoclips en bucle dentro de la carátula cuadrada 1:1
 * con recorte center-crop, esquinas redondeadas nativas y transición suave sin parpadeo negro.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoCoverSurface(
    videoUri: Uri,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    onVideoError: () -> Unit = {}
) {
    val context = LocalContext.current
    var isFirstFrameReady by remember(videoUri) { mutableStateOf(false) }
    var videoAspectRatio by remember(videoUri) { mutableFloatStateOf(16f / 9f) }

    val videoAlpha by animateFloatAsState(
        targetValue = if (isFirstFrameReady) 1f else 0f,
        animationSpec = tween(durationMillis = 450),
        label = "video_cover_alpha"
    )

    val exoPlayer = remember(videoUri) {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ALL
            setMediaItem(MediaItem.fromUri(videoUri))
            prepare()
        }
    }

    LaunchedEffect(exoPlayer, isPlaying) {
        exoPlayer.playWhenReady = isPlaying
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isFirstFrameReady = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspectRatio = videoSize.width.toFloat() / videoSize.height.toFloat()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isFirstFrameReady = false
                onVideoError()
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Calcular escala center-crop para llenar el cuadrado 1:1 sin deformar ni dejar barras negras
    val scaleX = if (videoAspectRatio > 1f) videoAspectRatio else 1f
    val scaleY = if (videoAspectRatio < 1f) (1f / videoAspectRatio) else 1f

    Box(
        modifier = modifier
            .fillMaxSize()
            .alpha(videoAlpha)
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    exoPlayer.setVideoTextureView(this)
                }
            },
            update = { textureView ->
                exoPlayer.setVideoTextureView(textureView)
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    this.scaleX = scaleX
                    this.scaleY = scaleY
                }
        )
    }
}
