package com.auraplayer.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class ArcaneMote(
    val xFraction: Float,
    val yFraction: Float,
    val radius: Float,
    val speed: Float,
    val phase: Float,
    val useSecondary: Boolean
)

/**
 * Capa atmosférica estética de alto acabado: cinta aurora etérea, orbes difusos,
 * partículas bioluminiscentes con halo y viñeta inferior de profundidad.
 */
@Composable
fun MysteriousAtmosphereLayer(
    modifier: Modifier = Modifier,
    intensity: Float = 1.0f
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val bg = MaterialTheme.colorScheme.background

    val transition = rememberInfiniteTransition(label = "mystic_atmosphere")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 20000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mist_drift"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.16f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mist_pulse"
    )

    val motes = remember {
        listOf(
            ArcaneMote(0.12f, 0.14f, 2.0f, 1.0f, 0.3f, false),
            ArcaneMote(0.84f, 0.10f, 1.6f, 1.3f, 1.7f, true),
            ArcaneMote(0.36f, 0.28f, 2.3f, 0.85f, 2.5f, false),
            ArcaneMote(0.70f, 0.42f, 1.5f, 1.45f, 4.1f, true),
            ArcaneMote(0.20f, 0.56f, 1.9f, 1.05f, 0.9f, true),
            ArcaneMote(0.90f, 0.66f, 2.1f, 0.8f, 3.3f, false),
            ArcaneMote(0.48f, 0.78f, 1.4f, 1.35f, 5.2f, true),
            ArcaneMote(0.09f, 0.86f, 2.0f, 1.15f, 2.1f, false),
            ArcaneMote(0.62f, 0.20f, 1.3f, 1.6f, 0.8f, false),
            ArcaneMote(0.28f, 0.74f, 1.7f, 0.95f, 4.8f, true)
        )
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // 1. Cinta aurora diagonal sutil (estilo editorial dark-glass)
        val auroraOffsetY = h * (0.04f * sin(drift))
        val auroraPath = Path().apply {
            moveTo(-w * 0.1f, h * 0.22f + auroraOffsetY)
            cubicTo(
                w * 0.28f, h * 0.04f - auroraOffsetY,
                w * 0.68f, h * 0.34f + auroraOffsetY,
                w * 1.1f, h * 0.14f - auroraOffsetY
            )
            lineTo(w * 1.1f, h * 0.46f)
            cubicTo(
                w * 0.65f, h * 0.58f + auroraOffsetY,
                w * 0.25f, h * 0.26f - auroraOffsetY,
                -w * 0.1f, h * 0.44f
            )
            close()
        }
        drawPath(
            path = auroraPath,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    primary.copy(alpha = 0.075f * intensity),
                    tertiary.copy(alpha = 0.055f * intensity),
                    secondary.copy(alpha = 0.045f * intensity),
                    Color.Transparent
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h * 0.55f)
            )
        )

        // 2. Orbe de neblina arcana superior
        val topOrbCenter = Offset(
            x = w * (0.26f + 0.13f * cos(drift)),
            y = h * (0.12f + 0.04f * sin(drift))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primary.copy(alpha = 0.19f * intensity),
                    tertiary.copy(alpha = 0.07f * intensity),
                    Color.Transparent
                ),
                center = topOrbCenter,
                radius = w * 0.68f * pulse
            ),
            radius = w * 0.68f * pulse,
            center = topOrbCenter
        )

        // 3. Orbe espectral inferior-derecho
        val bottomOrbCenter = Offset(
            x = w * (0.78f + 0.10f * sin(drift * 0.75f)),
            y = h * (0.72f + 0.05f * cos(drift * 0.75f))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    secondary.copy(alpha = 0.13f * intensity),
                    primary.copy(alpha = 0.04f * intensity),
                    Color.Transparent
                ),
                center = bottomOrbCenter,
                radius = w * 0.58f
            ),
            radius = w * 0.58f,
            center = bottomOrbCenter
        )

        // 4. Partículas bioluminiscentes con halo suave + núcleo brillante
        motes.forEach { mote ->
            val t = drift * mote.speed + mote.phase
            val cx = w * ((mote.xFraction + 0.032f * sin(t)).coerceIn(0.02f, 0.98f))
            val cy = h * ((mote.yFraction - ((t / (2f * PI.toFloat())) * 0.14f) % 0.22f + 0.22f) % 1f)
            val moteAlpha = (0.26f + 0.24f * sin(t * 2f)) * intensity
            val baseColor = if (mote.useSecondary) secondary else primary
            val center = Offset(cx, cy)
            val coreRadius = mote.radius * density

            drawCircle(
                color = baseColor.copy(alpha = (moteAlpha * 0.30f).coerceIn(0f, 0.22f)),
                radius = coreRadius * 2.8f,
                center = center
            )
            drawCircle(
                color = baseColor.copy(alpha = moteAlpha.coerceIn(0f, 0.62f)),
                radius = coreRadius * 0.85f,
                center = center
            )
        }

        // 5. Viñeta inferior de profundidad para hacer resaltar el Glass Pill y el Dock
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    bg.copy(alpha = 0.58f)
                ),
                startY = h * 0.72f,
                endY = h
            )
        )
    }
}
