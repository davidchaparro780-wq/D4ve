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
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    lMode: Boolean = false,
    isCreator: Boolean = false
) {
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val live = isPlaying && inForeground && !reduced
    val creatorActive = CreatorCinematicsLogic.shouldRender(isCreator)
    var scanPhase = 0f
    var sweepPhase = 0f
    var rotation = 0f
    var hexPhase = 0f
    var rainPhase = 0f
    var presencePhase = 0f
    var creatorGlyphPhase = 0f
    var creatorEyePhase = 0f
    var creatorFeatherPhase = 0f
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
        val rn by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    DeathNoteCinematicsLogic.GLYPH_RAIN_PERIOD_MS.toInt(),
                    easing = LinearEasing
                ),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_glyph_rain"
        )
        val pr by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    DeathNoteCinematicsLogic.SHADOW_PRESENCE_PERIOD_MS.toInt(),
                    easing = LinearEasing
                ),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_ryuk_presence"
        )
        scanPhase = s
        sweepPhase = sw
        rotation = rot
        hexPhase = hx
        rainPhase = rn
        presencePhase = pr
    }
    if (live && creatorActive) {
        val creatorTransition = rememberInfiniteTransition(label = "dn_creator_atmosphere")
        val cg by creatorTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    CreatorCinematicsLogic.CREATOR_RAIN_PERIOD_MS.toInt(),
                    easing = LinearEasing
                ),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_creator_glyphs"
        )
        val ce by creatorTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    CreatorCinematicsLogic.EYE_BLINK_PERIOD_MS.toInt(),
                    easing = LinearEasing
                ),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_creator_eye"
        )
        val cf by creatorTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    CreatorCinematicsLogic.CREATOR_RAIN_PERIOD_MS.toInt(),
                    easing = LinearEasing
                ),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_creator_feathers"
        )
        creatorGlyphPhase = cg
        creatorEyePhase = ce
        creatorFeatherPhase = cf
    }
    val density = LocalDensity.current
    val glyphSizePx = remember(density) { with(density) { 13.5.sp.toPx() } }
    val glyphPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("serif", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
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
                color = DeathNoteColors.ColdTeal.copy(alpha = 0.10f),
                start = Offset(sx, 0f),
                end = Offset(sx - h * 0.55f, h),
                strokeWidth = 40.dp.toPx()
            )
            drawLine(
                color = DeathNoteColors.HoloWhite.copy(alpha = 0.18f),
                start = Offset(sx, 0f),
                end = Offset(sx - h * 0.55f, h),
                strokeWidth = 1.5.dp.toPx()
            )
        }
        // Reloj de arena / reloj de Light: rotación lenta (gated)
        val hourglassColor = DeathNoteColors.Bone.copy(alpha = 0.15f)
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
        val rainAccent = deathNoteAccentColor(lMode)
        // Ojo de Shinigami ampliado y columnas internas: exclusivo del creador.
        if (creatorActive) {
            val creatorEye = if (live) creatorEyePhase else 0.20f
            drawCreatorShinigamiEye(
                cx = w * 0.5f,
                cy = h * 0.42f,
                halfWidth = minOf(w * 0.34f, h * 0.30f),
                openness = CreatorCinematicsLogic.eyeBlinkOpenness(creatorEye),
                pupilShift = CreatorCinematicsLogic.eyePupilShift(creatorEye),
                accent = rainAccent,
                lMode = lMode,
                intensity = if (live) 1f else 0.6f
            )
        }
        // Lluvia de glifos Shinigami en bordes: letras/kanji en modo Luz y
        // piezas de ajedrez/hexágonos en modo L; nunca cruza el centro.
        val rainBasePhase = if (live) rainPhase else 0.32f
        val rainPool = DeathNoteCinematicsLogic.glyphPool(lMode)
        for (col in 0 until DeathNoteCinematicsLogic.RAIN_COLUMNS) {
            val colX = DeathNoteCinematicsLogic.glyphColumnX(col, w)
            for (row in 0 until DeathNoteCinematicsLogic.GLYPH_ROWS) {
                val seed = col * 31 + row * 17 + 5
                val cellPhase = DeathNoteCinematicsLogic.glyphCellPhase(rainBasePhase, col, row)
                val alpha = (DeathNoteCinematicsLogic.glyphAlpha(seed, cellPhase) *
                    (if (live) 1f else 0.55f)).coerceIn(0f, 0.92f)
                if (alpha <= 0.025f) continue
                val y = DeathNoteCinematicsLogic.glyphFallY(cellPhase, h)
                if (y < -24f || y > h + 24f) continue
                val glyph = rainPool[(seed + row) % rainPool.size]
                val isLead = cellPhase < 0.22f
                val glyphColor = when {
                    isLead -> DeathNoteColors.HoloWhite
                    (seed and 0x3) == 0 -> rainAccent
                    else -> DeathNoteColors.Bone
                }
                glyphPaint.textSize = if (isLead) glyphSizePx * 1.35f else glyphSizePx
                glyphPaint.color = glyphColor.copy(alpha = alpha).toArgb()
                drawContext.canvas.nativeCanvas.drawText(glyph, colX, y, glyphPaint)
            }
        }
        // Columnas internas de kanji/glifos de creador (más grandes y visibles).
        if (creatorActive) {
            val creatorPool = CreatorCinematicsLogic.creatorGlyphPool(lMode)
            val creatorBasePhase = if (live) creatorGlyphPhase else 0.36f
            for (col in 0 until CreatorCinematicsLogic.CREATOR_RAIN_COLUMNS) {
                val colX = CreatorCinematicsLogic.creatorRainX(col, w)
                for (row in 0 until DeathNoteCinematicsLogic.GLYPH_ROWS) {
                    val seed = 700 + col * 43 + row * 23
                    val cellPhase = DeathNoteCinematicsLogic.glyphCellPhase(creatorBasePhase, col + 2, row)
                    val alpha = (CreatorCinematicsLogic.creatorGlyphAlpha(seed, cellPhase) *
                        (if (live) 1f else 0.5f)).coerceIn(0f, 0.92f)
                    if (alpha <= 0.03f) continue
                    val y = DeathNoteCinematicsLogic.glyphFallY(cellPhase, h)
                    if (y < -28f || y > h + 28f) continue
                    val glyph = creatorPool[(seed + row) % creatorPool.size]
                    val isLead = cellPhase < 0.20f
                    val glyphColor = when {
                        isLead -> DeathNoteColors.HoloWhite
                        (seed and 0x1) == 0 -> rainAccent
                        else -> DeathNoteColors.Bone
                    }
                    glyphPaint.textSize = if (isLead) glyphSizePx * 1.55f else glyphSizePx * 1.20f
                    glyphPaint.color = glyphColor.copy(alpha = alpha).toArgb()
                    drawContext.canvas.nativeCanvas.drawText(glyph, colX, y, glyphPaint)
                }
            }
        }
        // Presencia de Ryuk: sombra alada con aura y ojos luminosos que parpadean.
        val presenceValue = DeathNoteCinematicsLogic.shadowPresenceAlpha(
            if (live) presencePhase else 0f
        )
        if (presenceValue > 0.01f) {
            val drift = DeathNoteCinematicsLogic.shadowDriftX(
                if (live) presencePhase else 0f,
                spanPx = w * 0.10f
            )
            val eyeOpen = DeathNoteCinematicsLogic.shadowEyeOpenness(
                if (live) presencePhase else 0f
            )
            drawRyukShadow(
                cx = w * 0.80f + drift,
                cy = h * 0.30f,
                unit = minOf(w, h) * 0.115f,
                presence = presenceValue,
                eyeOpen = eyeOpen,
                accent = rainAccent
            )
        }
        // Overdrive del creador: segunda sombra de Ryuk escoltando por la
        // izquierda, con fase desplazada y deriva opuesta.
        if (creatorActive && live) {
            val shifted = presencePhase + 0.42f
            val secondPhase = if (shifted >= 1f) shifted - 1f else shifted
            val secondPresence = DeathNoteCinematicsLogic.shadowPresenceAlpha(secondPhase)
            if (secondPresence > 0.01f) {
                val drift2 = DeathNoteCinematicsLogic.shadowDriftX(
                    secondPhase,
                    spanPx = w * 0.08f
                )
                val eyeOpen2 = DeathNoteCinematicsLogic.shadowEyeOpenness(secondPhase)
                drawRyukShadow(
                    cx = w * 0.17f - drift2,
                    cy = h * 0.26f,
                    unit = minOf(w, h) * 0.085f,
                    presence = secondPresence * 0.9f,
                    eyeOpen = eyeOpen2,
                    accent = rainAccent
                )
            }
        }
        // Overdrive del creador: plumas flotantes rojas/teal en todas las
        // pantallas con atmósfera (reproductor, letras y reglas).
        if (creatorActive && live) {
            for (i in 0 until CreatorCinematicsLogic.FEATHER_COUNT) {
                val fp = CreatorCinematicsLogic.featherSeedPhase(creatorFeatherPhase, i)
                val fa = CreatorCinematicsLogic.featherAlpha(fp)
                if (fa <= 0.02f) continue
                val fx = CreatorCinematicsLogic.featherX(i + 11, fp, w)
                val fy = CreatorCinematicsLogic.featherY(fp, h)
                if (fy < -30f || fy > h + 30f) continue
                val rot = CreatorCinematicsLogic.featherRotation(fp, i + 11)
                val fs = minOf(w, h) * (0.022f + (i % 3) * 0.005f)
                drawCreatorFeather(fx, fy, fs, rot, fa, rainAccent)
            }
        }
    }
}

private fun DrawScope.drawCreatorFeather(
    cx: Float,
    cy: Float,
    size: Float,
    rotationDeg: Float,
    alpha: Float,
    accent: Color
) {
    if (size <= 0f || alpha <= 0f) return
    drawCircle(
        color = accent.copy(alpha = 0.09f * alpha),
        radius = size * 2.2f,
        center = Offset(cx, cy)
    )
    rotate(degrees = rotationDeg, pivot = Offset(cx, cy)) {
        val feather = Path().apply {
            moveTo(cx, cy - size * 1.5f)
            quadraticTo(cx + size * 0.85f, cy - size * 0.2f, cx, cy + size * 1.7f)
            quadraticTo(cx - size * 0.85f, cy - size * 0.2f, cx, cy - size * 1.5f)
            close()
        }
        drawPath(feather, accent.copy(alpha = 0.55f * alpha))
        drawPath(
            path = feather,
            color = DeathNoteColors.HoloWhite.copy(alpha = 0.34f * alpha),
            style = Stroke(width = 1.dp.toPx())
        )
        drawLine(
            color = DeathNoteColors.Void.copy(alpha = 0.50f * alpha),
            start = Offset(cx, cy - size * 1.3f),
            end = Offset(cx, cy + size * 1.5f),
            strokeWidth = 1.1.dp.toPx()
        )
        for (k in 0 until 3) {
            val by = cy - size * 0.5f + k * size * 0.55f
            drawLine(
                color = accent.copy(alpha = 0.36f * alpha),
                start = Offset(cx, by),
                end = Offset(cx + size * 0.40f, by - size * 0.24f),
                strokeWidth = 0.85.dp.toPx()
            )
            drawLine(
                color = accent.copy(alpha = 0.36f * alpha),
                start = Offset(cx, by),
                end = Offset(cx - size * 0.40f, by - size * 0.24f),
                strokeWidth = 0.85.dp.toPx()
            )
        }
    }
}

private fun DrawScope.drawRyukShadow(
    cx: Float,
    cy: Float,
    unit: Float,
    presence: Float,
    eyeOpen: Float,
    accent: Color
) {
    // Aura de humo roja/teal detrás de la silueta
    val auraRadius = unit * 2.2f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = 0.24f * presence),
                accent.copy(alpha = 0.08f * presence),
                Color.Transparent
            ),
            center = Offset(cx, cy),
            radius = auraRadius
        ),
        radius = auraRadius,
        center = Offset(cx, cy)
    )
    val body = Color.Black.copy(alpha = 0.82f * presence)
    val rim = DeathNoteColors.Bone.copy(alpha = 0.32f * presence)
    val rimFeather = DeathNoteColors.Bone.copy(alpha = 0.16f * presence)
    val stroke = Stroke(width = 1.6.dp.toPx())
    val leftWing = Path().apply {
        moveTo(cx - unit * 0.16f, cy - unit * 0.02f)
        quadraticTo(cx - unit * 1.15f, cy - unit * 0.80f, cx - unit * 1.70f, cy - unit * 0.18f)
        quadraticTo(cx - unit * 1.08f, cy - unit * 0.20f, cx - unit * 1.30f, cy + unit * 0.16f)
        quadraticTo(cx - unit * 0.86f, cy + unit * 0.00f, cx - unit * 0.94f, cy + unit * 0.40f)
        quadraticTo(cx - unit * 0.48f, cy + unit * 0.18f, cx - unit * 0.16f, cy + unit * 0.34f)
        close()
    }
    val rightWing = Path().apply {
        moveTo(cx + unit * 0.16f, cy - unit * 0.02f)
        quadraticTo(cx + unit * 1.15f, cy - unit * 0.80f, cx + unit * 1.70f, cy - unit * 0.18f)
        quadraticTo(cx + unit * 1.08f, cy - unit * 0.20f, cx + unit * 1.30f, cy + unit * 0.16f)
        quadraticTo(cx + unit * 0.86f, cy + unit * 0.00f, cx + unit * 0.94f, cy + unit * 0.40f)
        quadraticTo(cx + unit * 0.48f, cy + unit * 0.18f, cx + unit * 0.16f, cy + unit * 0.34f)
        close()
    }
    drawPath(leftWing, body)
    drawPath(rightWing, body)
    drawPath(leftWing, rim, style = stroke)
    drawPath(rightWing, rim, style = stroke)
    // Líneas de plumas para que el ala se lea sobre el fondo oscuro
    for (i in 0 until 2) {
        val off = (0.18f + i * 0.20f) * unit
        drawLine(
            color = rimFeather,
            start = Offset(cx - unit * 0.28f, cy + unit * 0.06f),
            end = Offset(cx - unit * 1.25f, cy - unit * 0.20f + off * 0.4f),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = rimFeather,
            start = Offset(cx + unit * 0.28f, cy + unit * 0.06f),
            end = Offset(cx + unit * 1.25f, cy - unit * 0.20f + off * 0.4f),
            strokeWidth = 1.dp.toPx()
        )
    }
    drawOval(
        color = body,
        topLeft = Offset(cx - unit * 0.20f, cy - unit * 0.42f),
        size = Size(unit * 0.40f, unit * 0.66f)
    )
    val earL = Path().apply {
        moveTo(cx - unit * 0.18f, cy - unit * 0.28f)
        lineTo(cx - unit * 0.32f, cy - unit * 0.74f)
        lineTo(cx - unit * 0.05f, cy - unit * 0.38f)
        close()
    }
    val earR = Path().apply {
        moveTo(cx + unit * 0.18f, cy - unit * 0.28f)
        lineTo(cx + unit * 0.32f, cy - unit * 0.74f)
        lineTo(cx + unit * 0.05f, cy - unit * 0.38f)
        close()
    }
    drawPath(earL, body)
    drawPath(earR, body)
    drawPath(earL, rim, style = stroke)
    drawPath(earR, rim, style = stroke)
    // Ojos brillantes que parpadean
    val eyeAlpha = (presence * eyeOpen).coerceIn(0f, 1f)
    if (eyeAlpha > 0.02f) {
        val eyeY = cy - unit * 0.14f
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * unit * 0.12f
            drawCircle(
                color = accent.copy(alpha = 0.30f * eyeAlpha),
                radius = unit * 0.14f,
                center = Offset(ex, eyeY)
            )
            drawOval(
                color = accent.copy(alpha = 0.95f * eyeAlpha),
                topLeft = Offset(ex - unit * 0.105f, eyeY - unit * 0.058f),
                size = Size(unit * 0.21f, unit * 0.116f)
            )
            drawOval(
                color = Color.Black.copy(alpha = 0.88f * eyeAlpha),
                topLeft = Offset(ex - unit * 0.026f, eyeY - unit * 0.052f),
                size = Size(unit * 0.052f, unit * 0.104f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.80f * eyeAlpha),
                radius = unit * 0.020f,
                center = Offset(ex - unit * 0.032f, eyeY - unit * 0.022f)
            )
        }
    }
}

/**
 * Ojo de Shinigami gigante y tenue exclusivo del creador: almendra doble con
 * iris radial, pupila que se desplaza con el ritmo y parpadeo periódico. En
 * modo L añade retícula hexagonal teal; en modo Luz, dos muescas rojas.
 */
private fun DrawScope.drawCreatorShinigamiEye(
    cx: Float,
    cy: Float,
    halfWidth: Float,
    openness: Float,
    pupilShift: Float,
    accent: Color,
    lMode: Boolean,
    intensity: Float = 1f
) {
    if (halfWidth <= 0f) return
    val open = openness.coerceIn(0.05f, 1f)
    val halfHeight = halfWidth * 0.36f * open
    val lineAlpha = 0.24f * intensity
    val irisAlpha = 0.22f * intensity
    val eye = Path().apply {
        moveTo(cx - halfWidth, cy)
        quadraticTo(cx, cy - halfHeight * 1.35f, cx + halfWidth, cy)
        quadraticTo(cx, cy + halfHeight * 1.35f, cx - halfWidth, cy)
        close()
    }
    drawPath(eye, accent.copy(alpha = lineAlpha), style = Stroke(width = 1.8.dp.toPx()))
    val inner = Path().apply {
        moveTo(cx - halfWidth * 0.82f, cy)
        quadraticTo(cx, cy - halfHeight * 0.95f, cx + halfWidth * 0.82f, cy)
        quadraticTo(cx, cy + halfHeight * 0.95f, cx - halfWidth * 0.82f, cy)
        close()
    }
    drawPath(
        path = inner,
        color = DeathNoteColors.Bone.copy(alpha = 0.10f * intensity),
        style = Stroke(width = 1.dp.toPx())
    )
    val irisR = halfWidth * 0.24f * (0.55f + 0.45f * open)
    val ix = cx + pupilShift * halfWidth * 0.34f
    drawCircle(
        color = accent.copy(alpha = irisAlpha),
        radius = irisR,
        center = Offset(ix, cy)
    )
    drawCircle(
        color = accent.copy(alpha = (irisAlpha * 1.15f).coerceIn(0f, 1f)),
        radius = irisR,
        center = Offset(ix, cy),
        style = Stroke(width = 1.4.dp.toPx())
    )
    drawCircle(
        color = DeathNoteColors.Void.copy(alpha = 0.72f * intensity),
        radius = irisR * 0.48f,
        center = Offset(ix, cy)
    )
    drawCircle(
        color = DeathNoteColors.HoloWhite.copy(alpha = 0.45f * intensity),
        radius = irisR * 0.13f,
        center = Offset(ix - irisR * 0.28f, cy - irisR * 0.28f)
    )
    for (i in 0 until 12) {
        val a = Math.toRadians(i * 30.0)
        val startR = irisR * 0.55f
        val endR = irisR * 0.95f
        drawLine(
            color = accent.copy(alpha = 0.14f * intensity),
            start = Offset(ix + cos(a).toFloat() * startR, cy + sin(a).toFloat() * startR),
            end = Offset(ix + cos(a).toFloat() * endR, cy + sin(a).toFloat() * endR),
            strokeWidth = 1.dp.toPx()
        )
    }
    if (lMode) {
        val hexR = halfWidth * 0.52f
        for (k in 0..5) {
            val a1 = Math.toRadians(60.0 * k - 90.0)
            val a2 = Math.toRadians(60.0 * (k + 2) - 90.0)
            drawLine(
                color = accent.copy(alpha = 0.16f * intensity),
                start = Offset(cx + cos(a1).toFloat() * hexR, cy + sin(a1).toFloat() * hexR),
                end = Offset(cx + cos(a2).toFloat() * hexR, cy + sin(a2).toFloat() * hexR),
                strokeWidth = 1.2.dp.toPx()
            )
        }
    } else {
        for (side in listOf(-1f, 1f)) {
            val x = cx + side * halfWidth * 0.58f
            drawLine(
                color = accent.copy(alpha = 0.18f * intensity),
                start = Offset(x, cy - halfHeight * 1.05f),
                end = Offset(x, cy + halfHeight * 1.05f),
                strokeWidth = 1.2.dp.toPx()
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
    val color = DeathNoteColors.ColdTeal.copy(alpha = 0.10f)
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
