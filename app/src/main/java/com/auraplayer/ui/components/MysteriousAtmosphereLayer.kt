package com.auraplayer.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.auraplayer.ui.theme.CursedNotebookColors
import com.auraplayer.ui.theme.drawCrowWingWatermark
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
 * - Fondo de tinta negra (#070707) que respira profundidad.
 * - Textura sutil de grano de papel (opacidad 0.03–0.06).
 * - Renglones finos de cuaderno y margen vertical muy tenue.
 * - Marca de agua de ala / pluma de cuervo.
 * - Viñeta radial oscura en los bordes.
 * - Pulso rojo sangre (#B31217) muy contenido únicamente mientras la música está sonando.
 */
@Composable
fun MysteriousAtmosphereLayer(
    modifier: Modifier = Modifier,
    intensity: Float = 1.0f,
    isPlaying: Boolean = false
) {
    val transition = rememberInfiniteTransition(label = "notebook_pulse")
    val redPulse by transition.animateFloat(
        initialValue = 0.025f,
        targetValue = 0.085f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "crimson_pulse"
    )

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

        // 1. Base oscura de tinta negra (#070707)
        drawRect(color = CursedNotebookColors.Void)

        // 2. Pulso rojo sangre sutil únicamente cuando está reproduciendo
        if (isPlaying) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CursedNotebookColors.Crimson.copy(alpha = redPulse * intensity),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.42f),
                    radius = w.coerceAtLeast(h) * 0.62f
                ),
                radius = w.coerceAtLeast(h) * 0.62f,
                center = Offset(w * 0.5f, h * 0.42f)
            )
        }

        // 3. Renglones finos de cuaderno envejecido + línea vertical de margen tenue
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

        // 5. Textura de grano / ruido de papel envejecido (opacidad 0.03–0.06)
        grain.forEach { speck ->
            val speckColor = if (speck.isLight) CursedNotebookColors.Bone else CursedNotebookColors.InkBlack
            drawCircle(
                color = speckColor.copy(alpha = (speck.alpha * intensity).coerceIn(0.01f, 0.06f)),
                radius = speck.size * density,
                center = Offset(speck.x * w, speck.y * h)
            )
        }

        // 6. Viñeta radial oscura en los bordes para dar tensión y profundidad
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.Transparent,
                    CursedNotebookColors.InkBlack.copy(alpha = 0.42f),
                    CursedNotebookColors.InkBlack.copy(alpha = 0.84f)
                ),
                center = Offset(w * 0.5f, h * 0.46f),
                radius = (w.coerceAtLeast(h) * 0.82f)
            )
        )
    }
}
