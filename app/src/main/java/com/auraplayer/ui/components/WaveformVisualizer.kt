package com.auraplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.auraplayer.audio.RealtimeVisualizerManager
import com.auraplayer.ui.theme.CursedNotebookColors
import com.auraplayer.ui.theme.rememberReducedMotion
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * #7 Visualizador de barras verticales finas (hueso + rojo sangre):
 * - Física real de resorte (stiffness = 180, damping = 22).
 * - Jitter aleatorio del 20% por barra para sensación orgánica.
 * - Al pausar se asienta a una línea base plana de 4dp en ~300ms y DETIENE el bucle.
 * - Anima únicamente scaleY (GPU transform, sin relayout).
 */
@Composable
fun WaveformVisualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 24,
    maxHeight: Dp = 42.dp,
    barWidth: Dp = 2.dp
) {
    val reducedMotion = rememberReducedMotion()
    val restingScale = remember(maxHeight) { (4f / maxHeight.value.coerceAtLeast(4f)).coerceIn(0.08f, 0.25f) }
    val heights = remember(barCount) { mutableStateListOf<Float>().apply { repeat(barCount) { add(restingScale) } } }
    val velocities = remember(barCount) { FloatArray(barCount) }
    val jitters = remember(barCount) {
        val rng = Random(404)
        FloatArray(barCount) { 0.8f + rng.nextFloat() * 0.4f } // ±20% jitter
    }

    LaunchedEffect(isPlaying, reducedMotion, barCount, restingScale) {
        val stiffness = 180f
        val damping = 22f
        val rng = Random(System.currentTimeMillis())
        var lastNs = 0L
        var elapsed = 0f
        var jitterTimer = 0f
        val liveTargets = FloatArray(barCount) { restingScale }

        if (reducedMotion) {
            for (i in 0 until barCount) {
                heights[i] = if (isPlaying) 0.45f else restingScale
            }
            return@LaunchedEffect
        }

        while (isActive) {
            val frameNs = withFrameNanos { it }
            if (lastNs == 0L) {
                lastNs = frameNs
                continue
            }
            val dt = ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            lastNs = frameNs
            elapsed += dt
            jitterTimer += dt

            if (isPlaying && jitterTimer >= 0.09f) {
                jitterTimer = 0f
                for (i in 0 until barCount) {
                    jitters[i] = 0.80f + rng.nextFloat() * 0.40f // 20% organic random jitter
                }
            }

            val bass = if (isPlaying) RealtimeVisualizerManager.instance.getBassEnergy(true).coerceIn(0f, 1f) else 0f
            var allSettled = true

            for (i in 0 until barCount) {
                val target = if (isPlaying) {
                    val centerBias = 1f - (abs(i - barCount / 2f) / (barCount / 2f)) * 0.40f
                    val waveA = abs(sin(elapsed * 3.1f + i * 0.62f))
                    val waveB = abs(sin(elapsed * 5.2f + i * 0.37f))
                    ((0.18f + waveA * 0.42f + waveB * 0.22f + bass * 0.24f) * centerBias * jitters[i])
                        .coerceIn(restingScale, 0.96f)
                } else {
                    restingScale
                }
                liveTargets[i] = target

                // Spring integrator: a = k*(target - x) - c*v
                val x = heights[i]
                val v = velocities[i]
                val acc = stiffness * (target - x) - damping * v
                val nextV = v + acc * dt
                val nextX = (x + nextV * dt).coerceIn(restingScale * 0.8f, 1.0f)
                velocities[i] = nextV
                heights[i] = nextX

                if (abs(nextX - target) > 0.006f || abs(nextV) > 0.02f) {
                    allSettled = false
                }
            }

            // Kill loop completely once paused and settled onto the flat 4px baseline
            if (!isPlaying && allSettled) {
                for (i in 0 until barCount) {
                    heights[i] = restingScale
                    velocities[i] = 0f
                }
                break
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(maxHeight),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Bottom
    ) {
        for (i in 0 until barCount) {
            val h = heights[i]
            val isCrimson = isPlaying && (i % 4 == 1 || h > 0.72f)
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleY = h
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .background(
                        when {
                            !isPlaying -> CursedNotebookColors.Ash.copy(alpha = 0.50f)
                            isCrimson -> CursedNotebookColors.Crimson
                            else -> CursedNotebookColors.Bone.copy(alpha = 0.86f)
                        }
                    )
            )
        }
    }
}
