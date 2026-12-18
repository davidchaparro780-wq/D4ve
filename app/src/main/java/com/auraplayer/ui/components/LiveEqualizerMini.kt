package com.auraplayer.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.auraplayer.ui.theme.CursedNotebookColors

/**
 * Indicador miniatura de barras verticales rectas en hueso y rojo sangre.
 */
@Composable
fun LiveEqualizerMini(
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    barColor: Color = CursedNotebookColors.Crimson,
    width: Dp = 15.dp,
    height: Dp = 14.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "eq_bars_mini")
    val h1 by infiniteTransition.animateFloat(
        initialValue = 0.2f, targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "h1"
    )
    val h2 by infiniteTransition.animateFloat(
        initialValue = 0.85f, targetValue = 0.18f,
        animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
        label = "h2"
    )
    val h3 by infiniteTransition.animateFloat(
        initialValue = 0.28f, targetValue = 0.90f,
        animationSpec = infiniteRepeatable(tween(490, easing = LinearEasing), RepeatMode.Reverse),
        label = "h3"
    )
    val h4 by infiniteTransition.animateFloat(
        initialValue = 0.68f, targetValue = 0.22f,
        animationSpec = infiniteRepeatable(tween(400, easing = LinearEasing), RepeatMode.Reverse),
        label = "h4"
    )

    Canvas(
        modifier = modifier.size(width = width, height = height)
    ) {
        val barWidth = 2.dp.toPx()
        val spacing = 2.dp.toPx()
        val heights = if (isPlaying) floatArrayOf(h1, h2, h3, h4) else floatArrayOf(0.18f, 0.18f, 0.18f, 0.18f)

        for (i in 0 until 4) {
            val barH = (heights[i] * size.height).coerceAtLeast(2.dp.toPx())
            val left = i * (barWidth + spacing)
            val top = size.height - barH
            val color = if (isPlaying && i % 2 == 0) barColor else CursedNotebookColors.Bone.copy(alpha = if (isPlaying) 0.9f else 0.45f)
            drawRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(barWidth, barH)
            )
        }
    }
}
