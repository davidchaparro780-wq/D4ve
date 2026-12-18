package com.auraplayer.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.auraplayer.audio.AuraHaptic
import com.auraplayer.data.model.MediaModel
import com.auraplayer.ui.theme.CursedCondensedFamily
import com.auraplayer.ui.theme.CursedCutShape
import com.auraplayer.ui.theme.CursedNotebookColors
import com.auraplayer.ui.theme.CursedSerifFamily
import com.auraplayer.ui.theme.GrayscaleHighContrastFilter
import com.auraplayer.ui.theme.drawCrowWingWatermark
import com.auraplayer.ui.theme.notebookHardShadow
import kotlinx.coroutines.launch

/**
 * Carátula cuadrada estilo "Cursed Notebook":
 * blanco y negro de alto contraste (grayscale(1) contrast(1.2)), borde rojo sangre de 1dp,
 * esquinas casi rectas (2dp) y sombra dura desplazada (#000).
 */
@Composable
fun SquareAlbumArtSkin(
    song: MediaModel,
    isPlaying: Boolean,
    accentColor: Color,
    onTap: () -> Unit,
    onDoubleTap: (Offset) -> Unit,
    onLongPress: (() -> Unit)? = null,
    onSwipeNext: (() -> Unit)? = null,
    onSwipePrevious: (() -> Unit)? = null,
    videoCoverUri: android.net.Uri? = null,
    videoCoverUserAgent: String? = null,
    currentPositionMs: Long = 0L,
    playbackSpeed: Float = 1.0f,
    onVideoError: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val coroutineScope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }

    Box(
        modifier = modifier
            .semantics(mergeDescendants = true) {
                contentDescription = "Carátula Cuadrada Completa de ${song.title}. Toca para alternar skin. Desliza para cambiar de canción."
            }
            .aspectRatio(1f)
            .graphicsLayer {
                translationX = dragOffset.value
                rotationZ = (dragOffset.value / 42f).coerceIn(-4f, 4f)
            }
            .notebookHardShadow(offsetX = 6.dp, offsetY = 6.dp, cornerRadius = 2.dp)
            .clip(CursedCutShape)
            .background(CursedNotebookColors.Panel)
            .border(1.dp, CursedNotebookColors.Crimson, CursedCutShape)
            .pointerInput(onSwipeNext, onSwipePrevious) {
                if (onSwipeNext != null || onSwipePrevious != null) {
                    detectHorizontalDragGestures(
                        onDragStart = {},
                        onDragEnd = {
                            val current = dragOffset.value
                            coroutineScope.launch {
                                if (current < -75f && onSwipeNext != null) {
                                    AuraHaptic.click(view)
                                    onSwipeNext()
                                } else if (current > 75f && onSwipePrevious != null) {
                                    AuraHaptic.click(view)
                                    onSwipePrevious()
                                }
                                dragOffset.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
                            }
                        },
                        onDragCancel = {
                            coroutineScope.launch {
                                dragOffset.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            coroutineScope.launch {
                                dragOffset.snapTo((dragOffset.value + dragAmount * 0.72f).coerceIn(-120f, 120f))
                            }
                        }
                    )
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { offset -> onDoubleTap(offset) },
                    onLongPress = {
                        AuraHaptic.heavy(view)
                        onLongPress?.invoke()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Fondo editorial por defecto: tinta negra con líneas de cuaderno y marca de cuervo
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CursedNotebookColors.Panel),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 28.dp.toPx()
                var lineY = step
                while (lineY < size.height) {
                    drawLine(
                        color = CursedNotebookColors.Bone.copy(alpha = 0.06f),
                        start = Offset(0f, lineY),
                        end = Offset(size.width, lineY),
                        strokeWidth = 0.6.dp.toPx()
                    )
                    lineY += step
                }
                drawCrowWingWatermark(
                    color = CursedNotebookColors.Bone.copy(alpha = 0.055f),
                    strokeColor = CursedNotebookColors.Bone.copy(alpha = 0.09f)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CursedCutShape)
                        .background(CursedNotebookColors.Void)
                        .border(1.dp, CursedNotebookColors.Crimson, CursedCutShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                        tint = CursedNotebookColors.Bone
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = song.title.ifBlank { "DaVE Player" },
                    fontFamily = CursedSerifFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    color = CursedNotebookColors.Bone,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = song.artist.ifBlank { "Archivo Local" }.uppercase(),
                    fontFamily = CursedCondensedFamily,
                    fontSize = 11.5.sp,
                    letterSpacing = 1.2.sp,
                    color = CursedNotebookColors.Ash,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Carátula real con filtro grayscale(1) + contrast(1.2)
        if (song.artworkUri != null) {
            AsyncImage(
                model = song.artworkUri,
                contentDescription = "Carátula Cuadrada Completa",
                contentScale = ContentScale.Crop,
                colorFilter = GrayscaleHighContrastFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CursedCutShape)
            )
        }

        // Video en carátula (mantiene sincronización de audio existente)
        if (videoCoverUri != null) {
            VideoCoverSurface(
                videoUri = videoCoverUri,
                isPlaying = isPlaying,
                currentPositionMs = currentPositionMs,
                playbackSpeed = playbackSpeed,
                userAgent = videoCoverUserAgent,
                onVideoError = onVideoError,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CursedCutShape)
            )
        }

        // Marco fino de tinta interior
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(
                    1.dp,
                    if (isPlaying) CursedNotebookColors.Crimson else CursedNotebookColors.InkStroke,
                    CursedCutShape
                )
        )
    }
}
