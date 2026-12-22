package com.auraplayer.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import com.auraplayer.ui.motion.rememberInfiniteTransition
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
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
import com.auraplayer.ui.theme.inkBleedPressGlow
import com.auraplayer.ui.theme.notebookHardShadow
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.LModeGrayscaleFilter
import kotlinx.coroutines.launch

/**
 * #6 Carátula cuadrada estilo "Cursed Notebook":
 * - Grayscale alto contraste (`grayscale(1) contrast(1.2)`), borde rojo sangre de 1dp, sombra dura `#000`.
 * - Al reproducir: scale 1->1.02 (400ms ease-out) y balanceo lento -0.4° <-> 0.4° (6s ease-in-out).
 *   Al pausar o con movimiento reducido: vuelve a 1.0 y se detiene el bucle.
 * - Al cambiar de pista: cross-fade + máscara radial expanding ink-bleed (250ms).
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
    /** Fracción 0..1 de revelado diagonal de la carátula (máscara L); 1 = completa. */
    revealFraction: Float = 1f,
    revealFractionState: State<Float>? = null,
    /** Modo L: monocromo alto contraste 1.3, acentos teal frío, sin rojo. */
    lMode: Boolean = false,
    modifier: Modifier = Modifier,
    positionState: State<Long>? = null
) {
    val view = LocalView.current
    val reducedMotion = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val coroutineScope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }
    val effectiveAccent = if (lMode) DeathNoteColors.ColdTeal else accentColor
    val effectiveImageFilter = if (lMode) LModeGrayscaleFilter else GrayscaleHighContrastFilter

    // #6 On play scale 1 -> 1.02 (400ms ease-out) and hold; return to 1 on pause
    val playingScale by animateFloatAsState(
        targetValue = if (isPlaying && !reducedMotion) 1.02f else 1f,
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "album_art_play_scale"
    )

    // #6 Subtle breathing tilt -0.4° <-> 0.4° over 6s ONLY while playing in foreground & not reduced motion.
    // El ángulo se lee dentro de graphicsLayer para no recomponer la carátula a 60 fps.
    val tiltState = if (isPlaying && inForeground && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "art_breathing_tilt")
        transition.animateFloat(
            initialValue = -0.4f,
            targetValue = 0.4f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "art_tilt_angle"
        )
    } else null

    // #6 Cross-fade + expanding radial ink-bleed reveal mask on track change (350ms)
    val revealProgress = remember { Animatable(1f) }
    val revealAlpha = remember { Animatable(1f) }
    LaunchedEffect(song.id) {
        if (reducedMotion) {
            revealProgress.snapTo(1f)
            revealAlpha.snapTo(0.2f)
            revealAlpha.animateTo(1f, tween(180, easing = LinearEasing))
        } else {
            revealProgress.snapTo(0.05f)
            revealAlpha.snapTo(0f)
            launch { revealProgress.animateTo(1f, tween(350, easing = FastOutSlowInEasing)) }
            revealAlpha.animateTo(1f, tween(350, easing = FastOutSlowInEasing))
        }
    }

    Box(
        modifier = modifier
            .semantics(mergeDescendants = true) {
                contentDescription = "Carátula Cuadrada Completa de ${song.title}. Toca para alternar skin. Desliza para cambiar de canción."
            }
            .aspectRatio(1f)
            .graphicsLayer {
                translationX = dragOffset.value
                rotationZ = (tiltState?.value ?: 0f) + (dragOffset.value / 42f).coerceIn(-4f, 4f)
                scaleX = playingScale
                scaleY = playingScale
                alpha = revealAlpha.value
            }
            .notebookHardShadow(offsetX = 6.dp, offsetY = 6.dp, cornerRadius = 2.dp)
            .clip(CursedCutShape)
            .background(CursedNotebookColors.Panel)
            .border(1.dp, effectiveAccent, CursedCutShape)
            .inkBleedPressGlow()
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
            }
            .drawWithContent {
                val p = revealProgress.value
                if (p < 0.99f) {
                    val r = (size.maxDimension * 0.75f) * p
                    val path = Path().apply {
                        addOval(Rect(center = Offset(size.width / 2f, size.height / 2f), radius = r))
                    }
                    clipPath(path) {
                        this@drawWithContent.drawContent()
                    }
                } else {
                    drawContent()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Fondo editorial con líneas de cuaderno y marca de agua de cuervo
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
                        .border(1.dp, effectiveAccent, CursedCutShape),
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

        // Máscara L: revelado diagonal (clip-path) controlado por trackArtRevealFraction
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    val fraction = (revealFractionState?.value ?: revealFraction).coerceIn(0f, 1f)
                    if (fraction >= 0.999f) {
                        drawContent()
                    } else if (fraction > 0.001f) {
                        val t = fraction * 2f
                        val w = size.width
                        val h = size.height
                        val path = Path().apply {
                            moveTo(0f, 0f)
                            if (t <= 1f) {
                                lineTo(w * t, 0f)
                                lineTo(0f, h * t)
                            } else {
                                lineTo(w, 0f)
                                lineTo(w, h * (t - 1f))
                                lineTo(w * (t - 1f), h)
                                lineTo(0f, h)
                            }
                            close()
                        }
                        clipPath(path) {
                            this@drawWithContent.drawContent()
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (song.artworkUri != null) {
                AsyncImage(
                    model = song.artworkUri,
                    contentDescription = "Carátula Cuadrada Completa",
                    contentScale = ContentScale.Crop,
                    colorFilter = effectiveImageFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CursedCutShape)
                )
            }

            if (videoCoverUri != null) {
                VideoCoverSurface(
                    videoUri = videoCoverUri,
                    isPlaying = isPlaying,
                    currentPositionMs = currentPositionMs,
                    positionState = positionState,
                    playbackSpeed = playbackSpeed,
                    userAgent = videoCoverUserAgent,
                    onVideoError = onVideoError,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CursedCutShape)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(
                    1.dp,
                    if (isPlaying) effectiveAccent else if (lMode) DeathNoteColors.ColdTeal.copy(alpha = 0.45f) else CursedNotebookColors.InkStroke,
                    CursedCutShape
                )
        )
    }
}
