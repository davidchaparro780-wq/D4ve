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
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.auraplayer.util.AppLog

/**
 * Superficie de Video en Carátula silenciada y optimizada con TextureView.
 * - Deshabilita completamente la decodificación de audio para no interferir con PlaybackService ni AudioFocus.
 * - Adjunta el TextureView una sola vez en factory sin mutar estado de Compose.
 * - Protegida contra fallos de códec o red con fallback silencioso a la carátula estática.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoCoverSurface(
    videoUri: Uri,
    isPlaying: Boolean,
    userAgent: String? = null,
    modifier: Modifier = Modifier,
    onVideoError: () -> Unit = {}
) {
    val context = LocalContext.current
    var isFirstFrameReady by remember(videoUri) { mutableStateOf(false) }
    var videoAspectRatio by remember(videoUri) { mutableFloatStateOf(16f / 9f) }
    val textureViewHolder = remember(videoUri) { arrayOfNulls<TextureView>(1) }

    val videoAlpha by animateFloatAsState(
        targetValue = if (isFirstFrameReady) 1f else 0f,
        animationSpec = tween(durationMillis = 450),
        label = "video_cover_alpha"
    )

    val exoPlayer = remember(videoUri, userAgent) {
        try {
            val trackSelector = DefaultTrackSelector(context).apply {
                parameters = buildUponParameters()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .setMaxVideoSize(1280, 720)
                    .build()
            }
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(1500, 4500, 300, 600)
                .build()
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent(userAgent ?: "Mozilla/5.0 (Linux; Android 12; Quest 3) AppleWebKit/537.36")
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(8000)
                .setReadTimeoutMs(8000)
            val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)

            ExoPlayer.Builder(context)
                .setTrackSelector(trackSelector)
                .setLoadControl(loadControl)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                .build()
                .apply {
                    volume = 0f
                    repeatMode = Player.REPEAT_MODE_ALL
                    videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                    setMediaItem(MediaItem.fromUri(videoUri))
                    prepare()
                }
        } catch (t: Throwable) {
            AppLog.e("VideoCoverSurface", "Error creando ExoPlayer de portada", t)
            null
        }
    }

    LaunchedEffect(exoPlayer) {
        if (exoPlayer == null) {
            onVideoError()
        }
    }

    LaunchedEffect(exoPlayer, isPlaying) {
        try {
            exoPlayer?.playWhenReady = isPlaying
        } catch (_: Throwable) {}
    }

    DisposableEffect(exoPlayer) {
        val player = exoPlayer
        if (player == null) {
            onDispose {}
        } else {
            val listener = object : Player.Listener {
                override fun onRenderedFirstFrame() {
                    isFirstFrameReady = true
                }

                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.width > 0 && videoSize.height > 0) {
                        val ratio = videoSize.width.toFloat() / videoSize.height.toFloat()
                        if (ratio.isFinite() && ratio > 0.1f) {
                            videoAspectRatio = ratio
                        }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    AppLog.w("VideoCoverSurface", "Error reproduciendo video de portada: ${error.message}")
                    isFirstFrameReady = false
                    onVideoError()
                }
            }
            player.addListener(listener)
            onDispose {
                try {
                    player.removeListener(listener)
                    textureViewHolder[0]?.let { player.clearVideoTextureView(it) }
                    textureViewHolder[0] = null
                    player.release()
                } catch (_: Throwable) {}
            }
        }
    }

    if (exoPlayer == null) return

    // Calcular escala center-crop segura para llenar el cuadrado 1:1 sin deformar ni dejar barras negras
    val scaleX = (if (videoAspectRatio > 1f) videoAspectRatio else 1f).coerceIn(1f, 3f)
    val scaleY = (if (videoAspectRatio < 1f) (1f / videoAspectRatio) else 1f).coerceIn(1f, 3f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .alpha(videoAlpha)
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { tv ->
                    textureViewHolder[0] = tv
                    try {
                        exoPlayer.setVideoTextureView(tv)
                    } catch (t: Throwable) {
                        AppLog.w("VideoCoverSurface", "No se pudo adjuntar TextureView", t)
                    }
                }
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
