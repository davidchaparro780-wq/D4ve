package com.auraplayer.ui.deathnote

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Silueta de torre del reloj como marca de agua (alpha 0.04-0.08).
 * La manecilla de minutos avanza con positionMs/durationMs; al final de la pista
 * las manecillas se pausan y se emite un pulso rojo breve (600ms) gated.
 */
@Composable
fun ClockTowerWatermark(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    trackKey: Any?,
    lMode: Boolean,
    modifier: Modifier = Modifier,
    positionState: State<Long>? = null
) {
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    var atEnd by remember(positionState, positionMs, durationMs) {
        mutableStateOf(
            positionState == null && durationMs > 0L && positionMs >= durationMs - 120L && positionMs > 0L
        )
    }
    if (positionState != null) {
        LaunchedEffect(positionState, durationMs) {
            snapshotFlow {
                val pos = positionState.value
                durationMs > 0L && pos >= durationMs - 120L && pos > 0L
            }.distinctUntilChanged().collect { atEnd = it }
        }
    }
    var pulse by remember { mutableStateOf(false) }
    LaunchedEffect(atEnd, trackKey, reduced, inForeground) {
        if (atEnd && !reduced && inForeground) {
            pulse = true
            delay(600)
            pulse = false
        } else {
            pulse = false
        }
    }
    val accent = if (lMode) DeathNoteColors.ColdTeal else DeathNoteColors.BloodRed
    Canvas(modifier = modifier.fillMaxSize()) {
        val pos = positionState?.value ?: positionMs
        val progress = if (durationMs > 0L) (pos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val cx = w * 0.5f
        val baseY = h * 0.98f
        val towerW = min(w * 0.18f, 96.dp.toPx())
        val towerH = min(h * 0.36f, 250.dp.toPx())
        val silhouetteColor = if (pulse) {
            accent.copy(alpha = 0.30f)
        } else {
            DeathNoteColors.Bone.copy(alpha = if (lMode) 0.045f else 0.06f)
        }
        // Cuerpo de la torre
        val bodyLeft = cx - towerW * 0.36f
        val bodyRight = cx + towerW * 0.36f
        val bodyTop = baseY - towerH * 0.62f
        drawRect(
            color = silhouetteColor,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyRight - bodyLeft, baseY - bodyTop)
        )
        // Base escalonada
        drawRect(
            color = silhouetteColor,
            topLeft = Offset(cx - towerW * 0.52f, baseY - towerH * 0.16f),
            size = Size(towerW * 1.04f, towerH * 0.16f)
        )
        // Aguja / techo
        val spire = Path().apply {
            moveTo(cx - towerW * 0.46f, bodyTop)
            lineTo(cx, baseY - towerH)
            lineTo(cx + towerW * 0.46f, bodyTop)
            close()
        }
        drawPath(spire, silhouetteColor)
        // Almenas
        drawRect(
            color = silhouetteColor,
            topLeft = Offset(cx - towerW * 0.42f, bodyTop - towerH * 0.04f),
            size = Size(towerW * 0.84f, towerH * 0.05f)
        )
        // Esfera del reloj
        val faceCenter = Offset(cx, bodyTop + towerH * 0.18f)
        val faceRadius = towerW * 0.24f
        val faceColor = if (pulse) accent.copy(alpha = 0.45f) else DeathNoteColors.Bone.copy(alpha = 0.08f)
        drawCircle(color = faceColor, radius = faceRadius, center = faceCenter, style = Stroke(1.6.dp.toPx()))
        drawCircle(color = faceColor, radius = faceRadius * 0.78f, center = faceCenter, style = Stroke(0.8.dp.toPx()))
        // Manecillas: con reduced motion o fin de pista quedan pausadas
        val handProgress = if (reduced || atEnd) 0f else progress
        val minuteAngle = Math.toRadians((handProgress * 360.0 - 90.0))
        val hourAngle = Math.toRadians((handProgress * 30.0 - 90.0))
        val handColor = if (pulse) accent.copy(alpha = 0.55f) else DeathNoteColors.Bone.copy(alpha = 0.12f)
        drawLine(
            color = handColor,
            start = faceCenter,
            end = Offset(
                faceCenter.x + cos(minuteAngle).toFloat() * faceRadius * 0.70f,
                faceCenter.y + sin(minuteAngle).toFloat() * faceRadius * 0.70f
            ),
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = handColor,
            start = faceCenter,
            end = Offset(
                faceCenter.x + cos(hourAngle).toFloat() * faceRadius * 0.45f,
                faceCenter.y + sin(hourAngle).toFloat() * faceRadius * 0.45f
            ),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}
