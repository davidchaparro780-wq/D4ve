package com.auraplayer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.audio.AuraHaptic
import com.auraplayer.data.model.formatDurationMs
import com.auraplayer.ui.theme.CursedCondensedFamily
import com.auraplayer.ui.theme.CursedCutShapeSmall
import com.auraplayer.ui.theme.CursedNotebookColors
import com.auraplayer.ui.theme.notebookHardShadow
import com.auraplayer.ui.theme.rememberReducedMotion

/**
 * #4 Barra de progreso "Cursed Notebook":
 * - Línea fina color hueso (#E6DFD3) sin esquinas redondeadas, progreso rojo sangre (#B31217).
 * - Transición lineal de 120ms para seeking firme y seco.
 * - Al cambiar de pista (`trackKey`), realiza un "ink wipe" de 300ms (scaleX 1->0 origin left).
 * - Punto rojo indicador (thumb) con escala 1->1.4 (200ms) al interactuar.
 */
@Composable
fun DynamicWaveformSeekbar(
    progress: Float,
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = CursedNotebookColors.Crimson,
    secondaryColor: Color = CursedNotebookColors.Bone,
    durationMs: Long = 0L,
    waveform: FloatArray? = null,
    trackKey: Any? = null
) {
    val barCount = 42
    val reducedMotion = rememberReducedMotion()
    val view = LocalView.current
    var isDragging by remember { mutableStateOf(false) }
    var touchX by remember { mutableFloatStateOf(0f) }
    var lastHapticBarIndex by remember { mutableIntStateOf(-1) }
    var seekbarWidth by remember { mutableFloatStateOf(0f) }

    // #4 Tight 120ms linear progress animation
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = if (isDragging || reducedMotion) 0 else 120, easing = LinearEasing),
        label = "seekbar_linear_progress"
    )

    // #4 300ms ink-wipe reset on track change
    val wipeFactor = remember { Animatable(0f) }
    var wipeSnapshot by remember { mutableFloatStateOf(0f) }
    var previousKey by remember { mutableStateOf(trackKey) }
    LaunchedEffect(trackKey) {
        if (previousKey != trackKey && !reducedMotion) {
            wipeSnapshot = progress.coerceIn(0.05f, 1f)
            previousKey = trackKey
            wipeFactor.snapTo(1f)
            wipeFactor.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
        } else {
            previousKey = trackKey
        }
    }

    // #4 Red thumb dot scales 1 -> 1.4 over 200ms while dragging/active
    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging && !reducedMotion) 1.4f else 1f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "seek_thumb_scale"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .onGloballyPositioned { coordinates ->
                seekbarWidth = coordinates.size.width.toFloat()
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { offset ->
                        isDragging = true
                        touchX = offset.x
                        val w = if (size.width > 0) size.width.toFloat() else seekbarWidth.coerceAtLeast(1f)
                        val newProgress = (offset.x / w).coerceIn(0f, 1f)
                        val barIdx = (newProgress * barCount).toInt().coerceIn(0, barCount - 1)
                        if (barIdx != lastHapticBarIndex) {
                            lastHapticBarIndex = barIdx
                            if (barIdx == barCount / 4 || barIdx == barCount / 2 || barIdx == (barCount * 3) / 4) {
                                AuraHaptic.click(view)
                            } else {
                                AuraHaptic.tick(view)
                            }
                        }
                        onSeek(newProgress)
                        tryAwaitRelease()
                        isDragging = false
                    }
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        touchX = offset.x
                        val w = if (size.width > 0) size.width.toFloat() else seekbarWidth.coerceAtLeast(1f)
                        val newProgress = (offset.x / w).coerceIn(0f, 1f)
                        lastHapticBarIndex = (newProgress * barCount).toInt().coerceIn(0, barCount - 1)
                        AuraHaptic.tick(view)
                        onSeek(newProgress)
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        touchX = change.position.x
                        val w = if (size.width > 0) size.width.toFloat() else seekbarWidth.coerceAtLeast(1f)
                        val newProgress = (change.position.x / w).coerceIn(0f, 1f)
                        val barIdx = (newProgress * barCount).toInt().coerceIn(0, barCount - 1)
                        if (barIdx != lastHapticBarIndex) {
                            lastHapticBarIndex = barIdx
                            if (barIdx == barCount / 4 || barIdx == barCount / 2 || barIdx == (barCount * 3) / 4) {
                                AuraHaptic.click(view)
                            } else {
                                AuraHaptic.tick(view)
                            }
                        }
                        onSeek(newProgress)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val trackH = 2.dp.toPx()
            val trackTop = (h - trackH) / 2f
            val effectiveProgress = if (wipeFactor.value > 0.01f) {
                wipeSnapshot * wipeFactor.value
            } else {
                animatedProgress
            }
            val playX = (effectiveProgress * w).coerceIn(0f, w)

            // Marcas de compás muy tenues estilo regla de cuaderno
            for (i in 1 until 8) {
                val tx = w * (i / 8f)
                drawLine(
                    color = CursedNotebookColors.Bone.copy(alpha = 0.14f),
                    start = Offset(tx, trackTop - 3.dp.toPx()),
                    end = Offset(tx, trackTop + trackH + 3.dp.toPx()),
                    strokeWidth = 0.7.dp.toPx()
                )
            }

            // Línea base fina en hueso (#E6DFD3) sin esquinas redondeadas
            drawRect(
                color = CursedNotebookColors.Bone.copy(alpha = 0.36f),
                topLeft = Offset(0f, trackTop),
                size = Size(w, trackH)
            )

            // Progreso en rojo sangre (#B31217) corte recto 0dp
            if (playX > 0f) {
                drawRect(
                    color = CursedNotebookColors.Crimson,
                    topLeft = Offset(0f, trackTop),
                    size = Size(playX, trackH)
                )
            }

            // Faint red trail behind thumb while dragging
            if (isDragging && playX > 2f) {
                val trailW = (34.dp.toPx()).coerceAtMost(playX)
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            CursedNotebookColors.Crimson.copy(alpha = 0.45f)
                        ),
                        startX = playX - trailW,
                        endX = playX
                    ),
                    topLeft = Offset(playX - trailW, trackTop - 3.dp.toPx()),
                    size = Size(trailW, trackH + 6.dp.toPx())
                )
            }

            // #4 Small red dot thumb scaling 1 -> 1.4 on hover/drag (200ms)
            drawCircle(
                color = CursedNotebookColors.Crimson,
                radius = 3.5.dp.toPx() * thumbScale,
                center = Offset(playX, h / 2f)
            )
            drawCircle(
                color = CursedNotebookColors.Bone,
                radius = 1.dp.toPx() * thumbScale,
                center = Offset(playX, h / 2f)
            )
        }

        // Tooltip seco de tiempo al arrastrar
        if (isDragging && durationMs > 0L && seekbarWidth > 0f) {
            val scrubFraction = (touchX / seekbarWidth).coerceIn(0f, 1f)
            val scrubMs = (scrubFraction * durationMs).toLong()
            val density = LocalDensity.current
            val bubbleOffsetXDp = with(density) {
                (touchX - 28.dp.toPx()).coerceIn(0f, (seekbarWidth - 56.dp.toPx()).coerceAtLeast(0f)).toDp()
            }

            AnimatedVisibility(
                visible = isDragging,
                enter = fadeIn(tween(120, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(120, easing = FastOutSlowInEasing)),
                modifier = Modifier.offset(x = bubbleOffsetXDp, y = (-26).dp)
            ) {
                Box(
                    modifier = Modifier
                        .notebookHardShadow(offsetX = 3.dp, offsetY = 3.dp, cornerRadius = 0.dp)
                        .clip(CursedCutShapeSmall)
                        .background(CursedNotebookColors.Panel)
                        .border(1.dp, CursedNotebookColors.Crimson, CursedCutShapeSmall)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = formatDurationMs(scrubMs),
                        color = CursedNotebookColors.Bone,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = CursedCondensedFamily,
                        letterSpacing = 0.8.sp
                    )
                }
            }
        }
    }
}
