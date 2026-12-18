package com.auraplayer.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.auraplayer.audio.RealtimeVisualizerManager
import com.auraplayer.ui.theme.CursedNotebookColors
import kotlin.math.abs
import kotlin.math.sin

/**
 * Visualizador de barras verticales finas estilo "Cursed Notebook":
 * hueso (#E6DFD3) y rojo sangre (#B31217), esquinas rectas (0dp),
 * movimiento orgánico contenido que reacciona al estado de reproducción.
 */
@Composable
fun WaveformVisualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 24,
    maxHeight: Dp = 42.dp,
    barWidth: Dp = 2.dp
) {
    val transition = rememberInfiniteTransition(label = "notebook_waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    val liveBass = if (isPlaying) {
        RealtimeVisualizerManager.instance.getBassEnergy(true).coerceIn(0f, 1f)
    } else 0f

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(maxHeight),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Bottom
    ) {
        for (i in 0 until barCount) {
            val scale = if (isPlaying) {
                val offset = i * 0.62f
                val waveA = abs(sin(phase + offset))
                val waveB = abs(sin(phase * 1.7f + offset * 0.55f))
                val centerBias = 1f - (abs(i - barCount / 2f) / (barCount / 2f)) * 0.45f
                ((0.18f + waveA * 0.44f + waveB * 0.24f + liveBass * 0.22f) * centerBias)
                    .coerceIn(0.10f, 0.96f)
            } else {
                0.08f
            }

            // Acentos rojos contenidos únicamente en crestas / cada cuarta barra
            val isCrimsonBar = isPlaying && (i % 4 == 1 || scale > 0.72f)
            val barColor: Color = when {
                !isPlaying -> CursedNotebookColors.Ash.copy(alpha = 0.45f)
                isCrimsonBar -> CursedNotebookColors.Crimson
                else -> CursedNotebookColors.Bone.copy(alpha = 0.85f)
            }

            Box(
                modifier = Modifier
                    .width(barWidth)
                    .fillMaxHeight(scale)
                    .background(barColor)
            )
        }
    }
}
