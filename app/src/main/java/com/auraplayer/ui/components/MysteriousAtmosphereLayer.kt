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
 * Capa atmosférica misteriosa ligera (neblina etérea + partículas arcanas flotantes)
 * que tiñe suavemente el fondo de cualquier pantalla con la paleta misteriosa activa.
 */
@Composable
fun MysteriousAtmosphereLayer(
    modifier: Modifier = Modifier,
    intensity: Float = 1.0f
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    val transition = rememberInfiniteTransition(label = "mystic_atmosphere")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mist_drift"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.7f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mist_pulse"
    )

    val motes = remember {
        listOf(
            ArcaneMote(0.14f, 0.18f, 2.2f, 1.0f, 0.3f, false),
            ArcaneMote(0.82f, 0.12f, 1.8f, 1.3f, 1.7f, true),
            ArcaneMote(0.38f, 0.32f, 2.5f, 0.9f, 2.5f, false),
            ArcaneMote(0.68f, 0.45f, 1.7f, 1.5f, 4.1f, true),
            ArcaneMote(0.22f, 0.62f, 2.0f, 1.1f, 0.9f, true),
            ArcaneMote(0.88f, 0.70f, 2.3f, 0.8f, 3.3f, false),
            ArcaneMote(0.50f, 0.82f, 1.6f, 1.4f, 5.2f, true),
            ArcaneMote(0.11f, 0.88f, 2.1f, 1.2f, 2.1f, false)
        )
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Orbe de neblina arcana superior
        val topOrbCenter = Offset(
            x = w * (0.28f + 0.12f * cos(drift)),
            y = h * (0.14f + 0.04f * sin(drift))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primary.copy(alpha = 0.16f * intensity),
                    tertiary.copy(alpha = 0.06f * intensity),
                    Color.Transparent
                ),
                center = topOrbCenter,
                radius = w * 0.65f * pulse
            ),
            radius = w * 0.65f * pulse,
            center = topOrbCenter
        )

        // Orbe espectral inferior-derecho
        val bottomOrbCenter = Offset(
            x = w * (0.76f + 0.10f * sin(drift * 0.8f)),
            y = h * (0.74f + 0.05f * cos(drift * 0.8f))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    secondary.copy(alpha = 0.12f * intensity),
                    primary.copy(alpha = 0.04f * intensity),
                    Color.Transparent
                ),
                center = bottomOrbCenter,
                radius = w * 0.55f
            ),
            radius = w * 0.55f,
            center = bottomOrbCenter
        )

        // Partículas estelares / arcanas flotantes
        motes.forEach { mote ->
            val t = drift * mote.speed + mote.phase
            val cx = w * ((mote.xFraction + 0.03f * sin(t)).coerceIn(0.02f, 0.98f))
            val cy = h * ((mote.yFraction - ((t / (2f * PI.toFloat())) * 0.12f) % 0.18f + 0.18f) % 1f)
            val moteAlpha = (0.28f + 0.22f * sin(t * 2f)) * intensity
            val color = (if (mote.useSecondary) secondary else primary).copy(alpha = moteAlpha.coerceIn(0f, 0.6f))
            drawCircle(
                color = color,
                radius = mote.radius * density,
                center = Offset(cx, cy)
            )
        }
    }
}
