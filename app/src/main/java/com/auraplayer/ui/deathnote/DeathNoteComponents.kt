package com.auraplayer.ui.deathnote

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.audio.RealtimeVisualizerManager
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.model.TrackMetadata
import com.auraplayer.ui.motion.rememberInfiniteTransition
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion
import com.auraplayer.ui.viewmodel.PlayerEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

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
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val atEnd = durationMs > 0L && positionMs >= durationMs - 120L && positionMs > 0L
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
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    Canvas(modifier = modifier.fillMaxSize()) {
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

@Composable
fun DeathNoteHudRow(
    metadata: TrackMetadata?,
    fallbackSource: String,
    fallbackBitrate: Int,
    isPlaying: Boolean,
    lMode: Boolean,
    modifier: Modifier = Modifier
) {
    val source = metadata?.realSourceName?.takeIf { it.isNotBlank() }
        ?: fallbackSource.takeIf { it.isNotBlank() }
        ?: "local"
    val bitrate = metadata?.bitrateKbps?.takeIf { it > 0 } ?: fallbackBitrate.coerceAtLeast(0)
    val accent = deathNoteAccentColor(lMode)
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val live = isPlaying && inForeground && !reduced
    var tickIndex = 0
    if (live) {
        val transition = rememberInfiniteTransition(label = "dn_hud_ticks")
        val t by transition.animateFloat(
            initialValue = 0f,
            targetValue = 4f,
            animationSpec = infiniteRepeatable(
                animation = tween(800, easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_hud_tick"
        )
        tickIndex = t.toInt().coerceIn(0, 3)
    }
    val ticks = buildString {
        append("▮".repeat(tickIndex + 1))
        append("▯".repeat(3 - tickIndex))
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DeathNoteTypewriterText(
            text = "SYS://TRACK",
            color = DeathNoteColors.Bone.copy(alpha = 0.80f),
            fontFamily = DeathNoteHudFamily
        )
        HudSeparator(accent)
        DeathNoteTypewriterText(
            text = "SRC//${source.uppercase()}",
            color = accent,
            fontFamily = DeathNoteHudFamily
        )
        HudSeparator(accent)
        DeathNoteTypewriterText(
            text = "RATE//${bitrate}kbps",
            color = DeathNoteColors.HoloWhite.copy(alpha = 0.86f),
            fontFamily = DeathNoteHudFamily
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = ticks,
            fontFamily = DeathNoteHudFamily,
            fontSize = 8.sp,
            letterSpacing = 0.6.sp,
            color = accent.copy(alpha = 0.72f)
        )
    }
}

@Composable
private fun HudSeparator(accent: Color) {
    Text(
        text = " · ",
        fontFamily = DeathNoteHudFamily,
        fontSize = 9.sp,
        color = DeathNoteColors.Muted.copy(alpha = 0.8f)
    )
}

@Composable
fun DeathNoteTypewriterText(
    text: String,
    color: Color,
    fontFamily: androidx.compose.ui.text.font.FontFamily = DeathNoteHudFamily,
    fontSize: androidx.compose.ui.unit.TextUnit = 9.5.sp,
    fontWeight: FontWeight = FontWeight.Medium,
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(text, reduced) {
        if (reduced) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(DeathNoteLogic.HUD_TYPEWRITER_MS.toInt(), easing = LinearEasing))
        }
    }
    val visibleChars = (text.length * progress.value).toInt().coerceIn(0, text.length)
    val display = if (visibleChars >= text.length) text else text.take(visibleChars).padEnd(text.length, ' ')
    Text(
        text = display,
        fontFamily = fontFamily,
        fontSize = fontSize,
        fontWeight = fontWeight,
        letterSpacing = 0.9.sp,
        color = color,
        maxLines = 1,
        modifier = modifier
    )
}

// ---------------------------------------------------------------------------
// Shinigami Eyes: toggle, ojo parpadeante y panel de metadatos (blur -> sharp 120ms)
// ---------------------------------------------------------------------------

@Composable
fun ShinigamiEyesToggle(
    enabled: Boolean,
    lMode: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = deathNoteAccentColor(lMode)
    DeathNoteChamferButton(
        onClick = onToggle,
        modifier = modifier,
        lMode = lMode,
        active = enabled,
        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Visibility,
            contentDescription = "Shinigami Eyes",
            tint = if (enabled) accent else DeathNoteColors.Muted,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = "Shinigami Eyes",
            fontFamily = DeathNoteBodyFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = 0.6.sp,
            color = if (enabled) DeathNoteColors.Bone else DeathNoteColors.Muted
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = if (enabled) "ON" else "OFF",
            fontFamily = DeathNoteHudFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.5.sp,
            letterSpacing = 1.sp,
            color = if (enabled) accent else DeathNoteColors.Muted
        )
    }
}

/** Ojo rojo/teal que parpadea en la esquina; gated por reduced motion/foreground. */
@Composable
fun ShinigamiEyeCorner(
    active: Boolean,
    lMode: Boolean,
    modifier: Modifier = Modifier
) {
    if (!active) return
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val live = inForeground && !reduced
    var phase = 0f
    if (live) {
        val transition = rememberInfiniteTransition(label = "dn_eye_blink")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(2400, easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_eye_blink_phase"
        )
        phase = p
    }
    val blinkScaleY = if (live && phase in 0.86f..0.92f) 0.12f else 1f
    val accent = deathNoteAccentColor(lMode)
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(ChamferShape(6.dp))
            .background(DeathNoteColors.Panel.copy(alpha = 0.88f))
            .border(1.dp, accent.copy(alpha = 0.70f), ChamferShape(6.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Esquinas y punto de estado
            drawLine(accent, Offset(0f, 6.dp.toPx()), Offset(0f, 0f), 1.dp.toPx())
            drawLine(accent, Offset(0f, 0f), Offset(6.dp.toPx(), 0f), 1.dp.toPx())
            drawCircle(
                color = accent,
                radius = 1.8.dp.toPx(),
                center = Offset(size.width - 5.dp.toPx(), 5.dp.toPx())
            )
        }
        Icon(
            imageVector = Icons.Default.Visibility,
            contentDescription = "Shinigami Eyes activo",
            tint = accent,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { scaleY = blinkScaleY }
        )
    }
}

@Composable
fun DeathNoteMetadataPanel(
    metadata: TrackMetadata?,
    enabled: Boolean,
    lMode: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val reduced = rememberReducedMotion()
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduced) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(120, easing = FastOutSlowInEasing))
        }
    }
    val accent = deathNoteAccentColor(lMode)
    val lines = remember(metadata, enabled) {
        DeathNoteLogic.shinigamiMetadataLines(metadata, true)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = progress.value }
            .then(
                if (!reduced && progress.value < 0.99f) Modifier.blur(5.dp * (1f - progress.value))
                else Modifier
            )
            .deathNoteChamferPanel(
                cut = 8.dp,
                background = DeathNoteColors.Panel.copy(alpha = 0.92f),
                glowColor = accent.copy(alpha = 0.42f),
                borderWidth = 1.dp,
                hardShadow = 0.dp
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "// SHINIGAMI EYES · DATOS REALES",
                fontFamily = DeathNoteHudFamily,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = accent
            )
            Text(
                text = "RAW",
                fontFamily = DeathNoteHudFamily,
                fontSize = 8.sp,
                letterSpacing = 1.sp,
                color = DeathNoteColors.Muted
            )
        }
        lines.forEach { (label, value) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 9.sp,
                    letterSpacing = 0.5.sp,
                    color = DeathNoteColors.Muted,
                    modifier = Modifier.width(112.dp)
                )
                Text(
                    text = value,
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = DeathNoteColors.HoloWhite,
                    maxLines = 1
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Sello JUDGED (persistente, gated, oculto en modo L)
// ---------------------------------------------------------------------------

@Composable
fun DeathNoteSeal(
    visible: Boolean,
    lMode: Boolean,
    modifier: Modifier = Modifier,
    label: String = DeathNoteLogic.SEAL_LABEL,
    compact: Boolean = false
) {
    val show = visible && DeathNoteLogic.sealVisible(visible, lMode)
    if (!show) return
    val reduced = rememberReducedMotion()
    val scale = remember { Animatable(if (reduced) 1f else 1.8f) }
    val alpha = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduced) {
            scale.snapTo(1f)
            alpha.snapTo(1f)
        } else {
            launch { scale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 520f)) }
            alpha.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
        }
    }
    val shape = RoundedCornerShape(1.dp)
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
                rotationZ = -8f
            }
            .clip(shape)
            .background(DeathNoteColors.BloodRed.copy(alpha = 0.14f))
            .border(2.dp, DeathNoteColors.BloodRed, shape)
            .padding(horizontal = if (compact) 4.dp else 7.dp, vertical = if (compact) 2.dp else 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val pad = 3.dp.toPx()
            drawLine(
                color = DeathNoteColors.BloodRed.copy(alpha = 0.75f),
                start = Offset(pad, pad),
                end = Offset(w - pad, h - pad),
                strokeWidth = 1.1.dp.toPx()
            )
            drawLine(
                color = DeathNoteColors.BloodRed.copy(alpha = 0.75f),
                start = Offset(w - pad, pad),
                end = Offset(pad, h - pad),
                strokeWidth = 1.1.dp.toPx()
            )
        }
        Text(
            text = label,
            fontFamily = DeathNoteHudFamily,
            fontSize = if (compact) 7.5.sp else 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = if (compact) 1.sp else 1.6.sp,
            color = DeathNoteColors.BloodRed
        )
    }
}

// ---------------------------------------------------------------------------
// Regla de 40 segundos: línea de muerte + pulso SkipBeforeFortySeconds + SELLADO
// ---------------------------------------------------------------------------

@Composable
fun DeathNoteDeathTimer(
    positionMs: Long,
    durationMs: Long,
    fortySecondMarkReached: Boolean,
    skipEvent: PlayerEvent.SkipBeforeFortySeconds?,
    lMode: Boolean,
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    val accent = deathNoteAccentColor(lMode)
    val timerState = DeathNoteLogic.deathTimerState(positionMs, fortySecondMarkReached)
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(skipEvent) {
        if (skipEvent != null) {
            // Pulso de 400ms (solo opacidad con reduced motion)
            pulse.snapTo(1f)
            pulse.animateTo(0f, tween(DeathNoteLogic.DEATH_TIMER_PULSE_MS.toInt(), easing = FastOutSlowInEasing))
        }
    }
    val pulseValue = pulse.value
    val pulseText = skipEvent?.let { DeathNoteLogic.skipEventTimerText(it) }
    val pulseScale = DeathNoteLogic.deathPulseScale(reduced, pulseValue)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        // Línea roja de muerte cerca de la barra de progreso
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (timerState.sealed) 4.dp else 10.dp)
                .graphicsLayer {
                    scaleY = if (timerState.sealed) 1f else pulseScale
                    alpha = if (pulseValue > 0.01f) (0.45f + 0.55f * pulseValue) else 1f
                }
        ) {
            val w = size.width
            val h = size.height
            val y = h / 2f
            if (timerState.sealed) {
                drawLine(
                    color = DeathNoteColors.BloodRed.copy(alpha = 0.30f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
                // Marca de tinta sutil
                drawCircle(
                    color = DeathNoteColors.BloodRed.copy(alpha = 0.40f),
                    radius = h * 0.38f,
                    center = Offset(w * 0.5f, y)
                )
            } else {
                val remainingFraction = (timerState.secondsRemaining / 40f).coerceIn(0f, 1f)
                drawLine(
                    color = DeathNoteColors.BloodRed.copy(alpha = 0.22f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = accent.copy(alpha = (0.65f + 0.35f * pulseValue).coerceIn(0f, 1f)),
                    start = Offset(0f, y),
                    end = Offset(w * remainingFraction, y),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Square
                )
                // Punta de la línea
                val tipX = w * remainingFraction
                drawLine(
                    color = accent,
                    start = Offset(tipX, 0f),
                    end = Offset(tipX, h),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (timerState.sealed) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "✕",
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = DeathNoteColors.BloodRed
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "SELLADO",
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                        color = DeathNoteColors.BloodRed
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "†",
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 9.sp,
                        color = accent
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = timerState.label.orEmpty(),
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.1.sp,
                        color = accent
                    )
                }
            }
            if (pulseValue > 0.01f && pulseText != null) {
                Text(
                    text = pulseText,
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = accent,
                    modifier = Modifier.graphicsLayer { alpha = pulseValue }
                )
            } else {
                Text(
                    text = if (timerState.sealed) "SYS://SEALED" else "SYS://40s-RULE",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 8.5.sp,
                    letterSpacing = 0.8.sp,
                    color = DeathNoteColors.Muted
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Insignia de creador con pulso suave de 3s (solo creador, gated)
// ---------------------------------------------------------------------------

@Composable
fun DeathNoteCreatorBadge(
    isCreator: Boolean,
    lMode: Boolean,
    modifier: Modifier = Modifier
) {
    if (!isCreator) return
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val live = inForeground && !reduced
    var pulse = 0f
    if (live) {
        val transition = rememberInfiniteTransition(label = "dn_creator_badge")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(DeathNoteLogic.CREATOR_BADGE_PULSE_MS.toInt(), easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_creator_badge_phase"
        )
        pulse = ((sin(phase) + 1f) / 2f).coerceIn(0f, 1f)
    }
    val accent = if (lMode) DeathNoteColors.ColdTeal else DeathNoteColors.BloodRed
    val alpha = if (live) 0.62f + 0.38f * pulse else 0.92f
    Row(
        modifier = modifier
            .graphicsLayer { this.alpha = alpha }
            .clip(ChamferShape(5.dp))
            .background(accent.copy(alpha = 0.10f))
            .border(1.dp, accent.copy(alpha = 0.60f), ChamferShape(5.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(RoundedCornerShape(50))
                .background(accent)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = "CREADOR OFICIAL",
            fontFamily = DeathNoteHudFamily,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.1.sp,
            color = accent
        )
    }
}

// ---------------------------------------------------------------------------
// Bienvenida de creador (primera sesión del día)
// ---------------------------------------------------------------------------

@Composable
fun CreatorWelcomeOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    val view = LocalView.current
    val flashAlpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val eyeAlpha = remember { Animatable(0f) }
    val finished = remember { mutableStateOf(false) }
    val spec = DeathNoteLogic.creatorWelcomeSpec(
        isCreator = true,
        lastWelcomeDay = null,
        todayKey = "today",
        reducedMotion = reduced
    )

    LaunchedEffect(reduced) {
        if (finished.value) return@LaunchedEffect
        if (reduced) {
            // Reduced motion: sin flash rojo ni parpadeo; solo fade de opacidad.
            flashAlpha.snapTo(0f)
            eyeAlpha.snapTo(0.55f)
            textAlpha.snapTo(0f)
            textAlpha.animateTo(1f, tween(120))
            delay(120)
            textAlpha.animateTo(0f, tween(260))
            eyeAlpha.animateTo(0f, tween(260))
        } else {
            launch {
                flashAlpha.snapTo(0f)
                flashAlpha.animateTo(0.88f, tween(150, easing = FastOutSlowInEasing))
                flashAlpha.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
            }
            launch {
                eyeAlpha.snapTo(0f)
                eyeAlpha.animateTo(1f, tween(120))
                delay(120)
                eyeAlpha.animateTo(0f, tween(180))
            }
            launch {
                textAlpha.snapTo(0f)
                delay(180)
                textAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
                delay(360)
                textAlpha.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
            }
        }
        delay(spec.totalDurationMs)
        finished.value = true
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.90f)),
        contentAlignment = Alignment.Center
    ) {
        // Flash rojo full-screen de 300ms (opacidad animada, gated)
        if (!reduced && flashAlpha.value > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = flashAlpha.value }
                    .background(
                        Brush.radialGradient(
                            listOf(
                                DeathNoteColors.BloodRed.copy(alpha = 0.90f),
                                DeathNoteColors.BloodRed.copy(alpha = 0.35f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
        // Ojo de shinigami (parpadeo / blink)
        if (eyeAlpha.value > 0.005f) {
            Canvas(
                modifier = Modifier
                    .size(128.dp)
                    .graphicsLayer {
                        alpha = eyeAlpha.value
                        val blink = if (flashAlpha.value > 0.2f) 0.35f else 1f
                        scaleY = blink
                    }
            ) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val cy = h / 2f
                val eye = Path().apply {
                    moveTo(w * 0.06f, cy)
                    quadraticBezierTo(cx, h * 0.05f, w * 0.94f, cy)
                    quadraticBezierTo(cx, h * 0.95f, w * 0.06f, cy)
                    close()
                }
                drawPath(eye, DeathNoteColors.BloodRed.copy(alpha = 0.75f), style = Stroke(2.5.dp.toPx()))
                drawCircle(DeathNoteColors.BloodRed, radius = w * 0.17f, center = Offset(cx, cy))
                drawCircle(DeathNoteColors.Void, radius = w * 0.06f, center = Offset(cx, cy))
            }
        }
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .graphicsLayer { alpha = textAlpha.value },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "SYS://ACCESS // CREATOR",
                fontFamily = DeathNoteHudFamily,
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                color = DeathNoteColors.BloodRed
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = DeathNoteLogic.CREATOR_WELCOME_TEXT,
                fontFamily = DeathNoteTitleFamily,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp,
                color = DeathNoteColors.Bone,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(1.dp)
                    .background(DeathNoteColors.BloodRed)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Botón chamferado con corner ticks, glow y glitch micro de 60ms
// ---------------------------------------------------------------------------

@Composable
fun DeathNoteChamferButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    lMode: Boolean = false,
    active: Boolean = false,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    content: @Composable RowScope.() -> Unit
) {
    val accent = deathNoteAccentColor(lMode)
    val shape = ChamferShape(7.dp)
    val borderColor = if (active) accent.copy(alpha = 0.85f) else DeathNoteColors.PanelBorder
    val bgColor = if (active) accent.copy(alpha = 0.14f) else DeathNoteColors.Panel.copy(alpha = 0.92f)
    val tickColor = if (active) accent.copy(alpha = 0.85f) else DeathNoteColors.Bone.copy(alpha = 0.35f)
    Row(
        modifier = modifier
            .deathNoteGlitchPress(enabled = enabled)
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .deathNoteCornerTicks(color = tickColor, length = 5.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}
