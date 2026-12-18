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
import com.auraplayer.ui.theme.rememberIsAppInForeground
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
 * - Viñeta roja: respira 0.05 <-> 0.10 (4s infinite) SOLO al reproducir en primer plano;
 *   0.03 fija cuando está en pausa.
 * - Grano de papel se desplaza 1–2px cada 800ms (solo en primer plano y sin reduced motion).
 * - Línea diagonal de escaneo muy tenue (1px hueso, 0->0.08->0 en 1.4s cada 12s).
 */
@Composable
fun MysteriousAtmosphereLayer(
    modifier: Modifier = Modifier,
    intensity: Float = 1.0f,
    isPlaying: Boolean = false
) {
    val reducedMotion = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val shouldAnimateLoops = isPlaying && inForeground && !reducedMotion

    // Red vignette: 0.05 <-> 0.10 breathing when playing; fixed 0.03 when paused
    val vignetteAlpha = if (shouldAnimateLoops) {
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
    } else {
        0.03f
    }

    // Diagonal faint bone scan line sweeps once every 12s (1.4s linear)
    val scanProgress = remember { Animatable(-1f) }
    LaunchedEffect(inForeground, reducedMotion) {
        if (!inForeground || reducedMotion) {
            scanProgress.snapTo(-1f)
            return@LaunchedEffect
        }
        while (isActive) {
            delay(10_600L)
            scanProgress.snapTo(0f)
            scanProgress.animateTo(1f, tween(1400, easing = LinearEasing))
            scanProgress.snapTo(-1f)
        }
    }

    // Barely-visible grain shift (1-2px every 800ms while playing/foreground)
    var grainShiftX by remember { mutableFloatStateOf(0f) }
    var grainShiftY by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(shouldAnimateLoops) {
        if (!shouldAnimateLoops) {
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

        // 2. Viñeta roja (0.03 fija en pausa; 0.05<->0.10 respirando en reproducción)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.Transparent,
                    CursedNotebookColors.Crimson.copy(alpha = (vignetteAlpha * intensity).coerceIn(0f, 0.14f))
                ),
                center = Offset(w * 0.5f, h * 0.45f),
                radius = w.coerceAtLeast(h) * 0.85f
            )
        )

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

        // 5. Línea diagonal de escaneo (1px hueso, opacity 0->0.08->0 cada 12s)
        val sp = scanProgress.value
        if (sp in 0f..1f) {
            val scanAlpha = (if (sp < 0.5f) sp * 2f else (1f - sp) * 2f) * 0.08f
            val xOff = -w * 0.35f + sp * (w * 1.7f)
            drawLine(
                color = CursedNotebookColors.Bone.copy(alpha = scanAlpha),
                start = Offset(xOff, 0f),
                end = Offset(xOff - w * 0.32f, h),
                strokeWidth = 1.dp.toPx()
            )
        }

        // 6. Textura de grano / ruido de papel envejecido (shift 1-2px solo al reproducir)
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

        // 7. Viñeta radial oscura en los bordes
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
