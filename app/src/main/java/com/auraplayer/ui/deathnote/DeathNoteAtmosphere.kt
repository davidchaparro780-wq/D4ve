package com.auraplayer.ui.deathnote

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.auraplayer.audio.RealtimeVisualizerManager
import com.auraplayer.ui.motion.rememberInfiniteTransition
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Fondo y visualizadores: atmósfera, torre del reloj, waveform holográfico y progreso.
// ---------------------------------------------------------------------------
// Fondo: papel granulado, scanlines, barrido diagonal, rejilla, reloj de arena,
// hexagonal drift (modo L) y torre del reloj.
// ---------------------------------------------------------------------------
@Composable
fun DeathNoteAtmosphereLayer(
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    lMode: Boolean = false
) {
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val live = isPlaying && inForeground && !reduced
    var scanPhase = 0f
    var sweepPhase = 0f
    var rotation = 0f
    var hexPhase = 0f
    if (live) {
        val transition = rememberInfiniteTransition(label = "dn_atmosphere")
        val s by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(DeathNoteLogic.SCANLINE_DRIFT_MS.toInt(), easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_scan_drift"
        )
        val sw by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(DeathNoteLogic.DATA_SWEEP_PERIOD_MS.toInt(), easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_data_sweep"
        )
        val rot by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(180_000, easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_hourglass"
        )
        val hx by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(16_000, easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_hex_drift"
        )
        scanPhase = s
        sweepPhase = sw
        rotation = rot
        hexPhase = hx
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        // Rejilla geométrica fría muy tenue
        val gridStep = 72.dp.toPx()
        var gx = 0f
        while (gx <= w) {
            drawLine(
                color = DeathNoteColors.ColdTeal.copy(alpha = 0.022f),
                start = Offset(gx, 0f),
                end = Offset(gx, h),
                strokeWidth = 0.6.dp.toPx()
            )
            gx += gridStep
        }
        var gy = 0f
        while (gy <= h) {
            drawLine(
                color = DeathNoteColors.ColdTeal.copy(alpha = 0.018f),
                start = Offset(0f, gy),
                end = Offset(w, gy),
                strokeWidth = 0.6.dp.toPx()
            )
            gy += gridStep
        }
        // Renglones de cuaderno (alpha 0.02-0.04)
        val ruledStep = 30.dp.toPx()
        var lineY = ruledStep
        while (lineY < h) {
            drawLine(
                color = DeathNoteColors.Bone.copy(alpha = 0.026f),
                start = Offset(0f, lineY),
                end = Offset(w, lineY),
                strokeWidth = 0.7.dp.toPx()
            )
            lineY += ruledStep
        }
        // Scanlines gated (alpha 0.02-0.04); drift 1px/2s solo si live
        val scanStep = 4.dp.toPx()
        val scanOffset = scanPhase * 1f
        var sy = scanOffset
        while (sy < h) {
            drawLine(
                color = DeathNoteColors.Bone.copy(alpha = 0.030f),
                start = Offset(0f, sy),
                end = Offset(w, sy),
                strokeWidth = 1f
            )
            sy += scanStep
        }
        // Grano de papel determinista (estático, alpha 0.03)
        for (i in 0 until 96) {
            val px = (((i * 37 + 13) % 101) / 100f) * w
            val py = (((i * 61 + 7) % 103) / 102f) * h
            drawCircle(
                color = DeathNoteColors.Bone.copy(alpha = 0.030f),
                radius = 0.65.dp.toPx(),
                center = Offset(px, py)
            )
        }
        // Barrido diagonal de datos cada 17s (alpha <= 0.05, solo live)
        if (live && sweepPhase > 0f) {
            val sx = -h + sweepPhase * (w + h * 2f)
            drawLine(
                color = DeathNoteColors.ColdTeal.copy(alpha = 0.035f),
                start = Offset(sx, 0f),
                end = Offset(sx - h * 0.55f, h),
                strokeWidth = 26.dp.toPx()
            )
            drawLine(
                color = DeathNoteColors.HoloWhite.copy(alpha = 0.05f),
                start = Offset(sx, 0f),
                end = Offset(sx - h * 0.55f, h),
                strokeWidth = 1.dp.toPx()
            )
        }
        // Reloj de arena / reloj de Light: rotación lenta (gated)
        val hourglassColor = DeathNoteColors.Bone.copy(alpha = 0.06f)
        val hgX = w * 0.88f
        val hgY = h * 0.18f
        val hgW = 15.dp.toPx()
        val hgH = 34.dp.toPx()
        rotate(degrees = rotation, pivot = Offset(hgX, hgY)) {
            val top = Path().apply {
                moveTo(hgX - hgW, hgY - hgH)
                lineTo(hgX + hgW, hgY - hgH)
                lineTo(hgX, hgY)
                close()
            }
            val bottom = Path().apply {
                moveTo(hgX - hgW, hgY + hgH)
                lineTo(hgX + hgW, hgY + hgH)
                lineTo(hgX, hgY)
                close()
            }
            drawPath(top, hourglassColor, style = Stroke(width = 1.2.dp.toPx()))
            drawPath(bottom, hourglassColor, style = Stroke(width = 1.2.dp.toPx()))
            drawLine(hourglassColor, Offset(hgX - hgW * 1.2f, hgY - hgH), Offset(hgX + hgW * 1.2f, hgY - hgH), 1.2.dp.toPx())
            drawLine(hourglassColor, Offset(hgX - hgW * 1.2f, hgY + hgH), Offset(hgX + hgW * 1.2f, hgY + hgH), 1.2.dp.toPx())
        }
        // Reloj auxiliar superior izquierdo (manecillas lentas)
        val clkX = w * 0.10f
        val clkY = h * 0.13f
        val clkR = 17.dp.toPx()
        drawCircle(hourglassColor, radius = clkR, center = Offset(clkX, clkY), style = Stroke(1.2.dp.toPx()))
        val minuteAngle = Math.toRadians((rotation * 12f - 90f).toDouble())
        val hourAngle = Math.toRadians((rotation - 90f).toDouble())
        drawLine(hourglassColor, Offset(clkX, clkY), Offset(clkX + cos(minuteAngle).toFloat() * clkR * 0.75f, clkY + sin(minuteAngle).toFloat() * clkR * 0.75f), 1.dp.toPx())
        drawLine(hourglassColor, Offset(clkX, clkY), Offset(clkX + cos(hourAngle).toFloat() * clkR * 0.48f, clkY + sin(hourAngle).toFloat() * clkR * 0.48f), 1.2.dp.toPx())
        // Deriva hexagonal de L en esquina (alpha 0.05, solo modo L)
        if (lMode) {
            drawHexCorner(
                originX = w - 108.dp.toPx(),
                originY = 96.dp.toPx(),
                radius = 16.dp.toPx(),
                phase = hexPhase
            )
            drawHexCorner(
                originX = 16.dp.toPx(),
                originY = h - 92.dp.toPx(),
                radius = 13.dp.toPx(),
                phase = 1f - hexPhase
            )
        }
    }
}
private fun DrawScope.drawHexCorner(
    originX: Float,
    originY: Float,
    radius: Float,
    phase: Float
) {
    val color = DeathNoteColors.ColdTeal.copy(alpha = 0.05f)
    val drift = (phase - 0.5f) * radius * 0.9f
    val dx = radius * 1.732f
    val dy = radius * 1.5f
    for (row in 0 until 4) {
        for (col in 0 until 3) {
            val cx = originX + col * dx + (if (row % 2 == 0) 0f else dx / 2f) + drift
            val cy = originY + row * dy
            val path = Path().apply {
                for (i in 0..5) {
                    val a = Math.toRadians((60.0 * i - 90.0))
                    val x = cx + cos(a).toFloat() * radius
                    val y = cy + sin(a).toFloat() * radius
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            drawPath(path, color, style = Stroke(width = 1.dp.toPx()))
        }
    }
}
// ---------------------------------------------------------------------------
// Visualizador con reflejo holográfico (alpha < 0.15, blur, gated)
// ---------------------------------------------------------------------------
@Composable
fun HoloWaveform(
    isPlaying: Boolean,
    lMode: Boolean,
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val live = isPlaying && inForeground && !reduced
    var phase = 0f
    if (live) {
        val transition = rememberInfiniteTransition(label = "dn_holo_wave")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_holo_wave_phase"
        )
        phase = p
    }
    val accent = deathNoteAccentColor(lMode)
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
        ) {
            drawHoloBars(
                phase = phase,
                live = live,
                lMode = lMode,
                accent = accent,
                isPlaying = isPlaying,
                reflection = false
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(13.dp)
                .alpha(if (live) 0.12f else 0.05f)
                .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(2.dp) else Modifier)
        ) {
            drawHoloBars(
                phase = phase,
                live = live,
                lMode = lMode,
                accent = accent,
                isPlaying = isPlaying,
                reflection = true
            )
        }
    }
}
private fun DrawScope.drawHoloBars(
    phase: Float,
    live: Boolean,
    lMode: Boolean,
    accent: Color,
    isPlaying: Boolean,
    reflection: Boolean
) {
    val w = size.width
    val h = size.height
    val barCount = 28
    val barWidth = 2.dp.toPx()
    val totalBars = barCount * barWidth
    val gap = ((w - totalBars) / (barCount - 1)).coerceAtLeast(1f)
    val startX = (w - (totalBars + gap * (barCount - 1))) / 2f
    val bass = if (isPlaying) RealtimeVisualizerManager.instance.getBassEnergy(true).coerceIn(0f, 1f) else 0f
    val anchorY = if (reflection) 0f else h
    for (i in 0 until barCount) {
        val wave = if (live) {
            val a = kotlin.math.abs(sin(phase + i * 0.58f))
            val b = kotlin.math.abs(sin(phase * 1.63f + i * 0.31f))
            (0.16f + a * 0.58f + b * 0.20f + bass * 0.16f).coerceIn(0.12f, 1f)
        } else {
            (0.18f + ((i * 7) % 5) * 0.035f + bass * 0.12f).coerceIn(0.12f, 0.55f)
        }
        val barH = h * wave * if (reflection) 0.85f else 1f
        val color = when {
            !isPlaying -> DeathNoteColors.Muted.copy(alpha = if (reflection) 0.6f else 0.55f)
            i % 4 == 1 -> accent.copy(alpha = if (reflection) 0.8f else 0.95f)
            else -> DeathNoteColors.Bone.copy(alpha = if (reflection) 0.7f else 0.86f)
        }
        val x = startX + i * (barWidth + gap)
        val y = if (reflection) anchorY else anchorY - barH
        drawRoundRect(
            color = color,
            topLeft = Offset(x, y),
            size = Size(barWidth, barH.coerceAtLeast(1.5f)),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(0.8.dp.toPx(), 0.8f.dp.toPx())
        )
    }
}
// ---------------------------------------------------------------------------
// Progreso fino hueso/rojo con tick de escaneo en movimiento
// ---------------------------------------------------------------------------
@Composable
fun DeathNoteProgressOverlay(
    progress: Float,
    isPlaying: Boolean,
    lMode: Boolean,
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val live = isPlaying && inForeground && !reduced
    var tickPhase = 0f
    if (live) {
        val transition = rememberInfiniteTransition(label = "dn_progress_tick")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1600, easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_scan_tick"
        )
        tickPhase = p
    }
    val accent = deathNoteAccentColor(lMode)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(7.dp)
    ) {
        val w = size.width
        val y = size.height / 2f
        val p = progress.coerceIn(0f, 1f)
        drawLine(
            color = DeathNoteColors.Bone.copy(alpha = 0.18f),
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = 1.dp.toPx()
        )
        if (p > 0f) {
            drawLine(
                color = accent,
                start = Offset(0f, y),
                end = Offset(w * p, y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Square
            )
        }
        // Tick de escaneo desplazándose por la línea
        if (live) {
            val tx = w * tickPhase
            drawLine(
                color = DeathNoteColors.HoloWhite.copy(alpha = 0.55f),
                start = Offset(tx, 0f),
                end = Offset(tx, size.height),
                strokeWidth = 1.dp.toPx()
            )
        }
        // Cabeza de progreso
        val headX = w * p
        drawLine(
            color = accent,
            start = Offset(headX, 0f),
            end = Offset(headX, size.height),
            strokeWidth = 1.5.dp.toPx()
        )
    }
}
// ---------------------------------------------------------------------------
// HUD técnico + typewriter
// ---------------------------------------------------------------------------
