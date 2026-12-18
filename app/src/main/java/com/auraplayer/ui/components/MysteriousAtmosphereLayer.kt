package com.auraplayer.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.auraplayer.ui.theme.CursedNotebookColors
import com.auraplayer.ui.theme.drawCrowWingWatermark
import com.auraplayer.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.random.Random

private data class PaperGrainSpeck(
    val x: Float,
    val y: Float,
    val size: Float,
    val alpha: Float,
    val isLight: Boolean
)

/**
 * Capa atmosférica "Cursed Notebook":
 * - #10 Ambient tension: viñeta roja muy tenue respira (0.05 <-> 0.10, 4s ease-in-out)
 *   y grano de papel se desplaza 1–2px cada 800ms SOLO mientras reproduce (se apaga al pausar).
 * - Respeta preferencias de movimiento reducido.
 */
@Composable
fun MysteriousAtmosphereLayer(
    modifier: Modifier = Modifier,
    intensity: Float = 1.0f,
    isPlaying: Boolean = false
) {
    val reducedMotion = rememberReducedMotion()

    // #10 Kill all infinite loops immediately when paused or reduced motion
    val pulseAlpha = if (isPlaying && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "notebook_ambient_tension")
        val value by transition.animateFloat(
            initialValue = 0.05f,
            targetValue = 0.10f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "crimson_ambient_alpha"
        )
        value
    } else if (isPlaying) {
        0.07f
    } else {
        0f
    }

    // #10 Barely-visible grain shift (1-2px every 800ms while playing, disabled on reduced motion)
    var grainShiftX by remember { mutableFloatStateOf(0f) }
    var grainShiftY by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, reducedMotion) {
        if (!isPlaying || reducedMotion) {
            grainShiftX = 0f
            grainShiftY = 0f
            return@LaunchedEffect
        }
        val rng = Random(707)
        while (isActive) {
            grainShiftX = (rng.nextInt(-2, 3)).toFloat()
            grainShiftY = (rng.nextInt(-2, 3)).toFloat()
            delay(800L)
        }
    }

    val fadePulse = remember { Animatable(0f) }
    LaunchedEffect(isPlaying) {
        fadePulse.animateTo(if (isPlaying) 1f else 0f, tween(220))
    }

    val grain = remember {
        val rng = Random(1309)
        List(260) {
            PaperGrainSpeck(
                x = rng.nextFloat(),
                y = rng.nextFloat(),
                size = 0.7f + rng.nextFloat() * 1.4f,
                alpha = 0.03f + rng.nextFloat() * 0.03f,
                isLight = rng.nextBoolean()
            )
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // 1. Base de tinta negra (#070707)
        drawRect(color = CursedNotebookColors.Void)

        // 2. Viñeta roja respirando muy tenue SOLO mientras está reproduciendo (0.05 <-> 0.10)
        val effectivePulse = pulseAlpha * fadePulse.value * intensity
        if (effectivePulse > 0.002f) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        CursedNotebookColors.Crimson.copy(alpha = effectivePulse)
                    ),
                    center = Offset(w * 0.5f, h * 0.45f),
                    radius = w.coerceAtLeast(h) * 0.85f
                )
            )
        }

        // 3. Renglones finos de cuaderno envejecido + margen vertical carmesí tenue
        val lineSpacing = 34.dp.toPx()
        var y = lineSpacing
        while (y < h) {
            drawLine(
                color = CursedNotebookColors.Bone.copy(alpha = 0.038f * intensity),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 0.6.dp.toPx()
            )
            y += lineSpacing
        }
        drawLine(
            color = CursedNotebookColors.Crimson.copy(alpha = 0.08f * intensity),
            start = Offset(24.dp.toPx(), 0f),
            end = Offset(24.dp.toPx(), h),
            strokeWidth = 0.7.dp.toPx()
        )

        // 4. Marca de agua estilizada de alas / pluma de cuervo
        drawCrowWingWatermark(
            color = CursedNotebookColors.Bone.copy(alpha = 0.038f * intensity),
            strokeColor = CursedNotebookColors.Bone.copy(alpha = 0.052f * intensity)
        )

        // 5. Textura de grano / ruido de papel envejecido (shift 1-2px solo al reproducir)
        val sx = grainShiftX * density
        val sy = grainShiftY * density
        grain.forEach { speck ->
            val speckColor = if (speck.isLight) CursedNotebookColors.Bone else CursedNotebookColors.InkBlack
            drawCircle(
                color = speckColor.copy(alpha = (speck.alpha * intensity).coerceIn(0.01f, 0.06f)),
                radius = speck.size * density,
                center = Offset(
                    (speck.x * w + sx).coerceIn(0f, w),
                    (speck.y * h + sy).coerceIn(0f, h)
                )
            )
        }

        // 6. Viñeta radial oscura en los bordes
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.Transparent,
                    CursedNotebookColors.InkBlack.copy(alpha = 0.42f),
                    CursedNotebookColors.InkBlack.copy(alpha = 0.84f)
                ),
                center = Offset(w * 0.5f, h * 0.46f),
                radius = w.coerceAtLeast(h) * 0.82f
            )
        )
    }
}
