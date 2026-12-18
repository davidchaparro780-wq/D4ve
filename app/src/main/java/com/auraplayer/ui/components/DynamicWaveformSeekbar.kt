package com.auraplayer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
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

/**
 * Barra de progreso "Cursed Notebook":
 * línea fina color hueso (#E6DFD3) sin esquinas redondeadas,
 * avance en rojo sangre (#B31217) y aguja vertical seca de tinta.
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
    waveform: FloatArray? = null
) {
    val barCount = 42
    val view = LocalView.current
    var isDragging by remember { mutableStateOf(false) }
    var touchX by remember { mutableFloatStateOf(0f) }
    var lastHapticBarIndex by remember { mutableIntStateOf(-1) }
    var seekbarWidth by remember { mutableFloatStateOf(0f) }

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

            val trackH = if (isDragging) 3.dp.toPx() else 2.dp.toPx()
            val trackTop = (h - trackH) / 2f
            val clamped = progress.coerceIn(0f, 1f)
            val playX = (clamped * w).coerceIn(0f, w)

            // 1. Marcas de compás muy tenues estilo regla de cuaderno
            for (i in 1 until 8) {
                val tx = w * (i / 8f)
                drawLine(
                    color = CursedNotebookColors.Bone.copy(alpha = 0.14f),
                    start = Offset(tx, trackTop - 3.dp.toPx()),
                    end = Offset(tx, trackTop + trackH + 3.dp.toPx()),
                    strokeWidth = 0.7.dp.toPx()
                )
            }

            // 2. Línea base fina en hueso (#E6DFD3) sin esquinas redondeadas
            drawRect(
                color = CursedNotebookColors.Bone.copy(alpha = 0.36f),
                topLeft = Offset(0f, trackTop),
                size = Size(w, trackH)
            )

            // 3. Progreso en rojo sangre (#B31217) con corte recto (0dp)
            if (playX > 0f) {
                drawRect(
                    color = CursedNotebookColors.Crimson,
                    topLeft = Offset(0f, trackTop),
                    size = Size(playX, trackH)
                )
            }

            // 4. Cursor vertical fino de tinta (sin glow blando)
            val cursorW = if (isDragging) 3.dp.toPx() else 2.dp.toPx()
            val cursorH = if (isDragging) 16.dp.toPx() else 12.dp.toPx()
            val cursorLeft = (playX - cursorW / 2f).coerceIn(0f, (w - cursorW).coerceAtLeast(0f))
            drawRect(
                color = if (isPlaying || isDragging) CursedNotebookColors.Bone else CursedNotebookColors.Crimson,
                topLeft = Offset(cursorLeft, (h - cursorH) / 2f),
                size = Size(cursorW, cursorH)
            )
            drawRect(
                color = CursedNotebookColors.Crimson,
                topLeft = Offset(cursorLeft, (h - cursorH) / 2f),
                size = Size(cursorW, 2.dp.toPx())
            )
        }

        // Etiqueta seca de tiempo preciso al arrastrar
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
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = CursedCondensedFamily,
                        letterSpacing = 0.8.sp
                    )
                }
            }
        }
    }
}
