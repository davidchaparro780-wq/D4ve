package com.auraplayer.ui.deathnote

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Lógica pura de las cinemáticas Death Note (sin Android/Compose), testeable en
 * JVM: giro de página + tajo de tinta al cambiar de pista, flash de inversión
 * al alternar modo L/Luz, lluvia de glifos en bordes y presencia de Ryuk.
 */
object DeathNoteCinematicsLogic {
    const val TRACK_TURN_DURATION_MS = 700L
    const val MODE_SWITCH_DURATION_MS = 640L
    const val GLYPH_RAIN_PERIOD_MS = 10_000L
    const val SHADOW_PRESENCE_PERIOD_MS = 18_000L
    const val RAIN_COLUMNS = 6
    const val GLYPH_ROWS = 11

    /** Alpha base de la cola de cada glifo; el glifo cabeza llega hasta MAX_LEAD_GLYPH_ALPHA. */
    const val MAX_GLYPH_ALPHA = 0.40f
    const val MAX_LEAD_GLYPH_ALPHA = 0.80f

    private val RAIN_FRACTIONS = floatArrayOf(0.035f, 0.088f, 0.145f, 0.855f, 0.912f, 0.965f)
    private val GLYPHS_LIGHT = listOf("K", "I", "R", "A", "X", "7", "0", "†", "死", "N")
    private val GLYPHS_L = listOf("L", "♞", "♜", "♛", "♝", "♟", "♚", "⬡", "0", "1")

    fun normalize01(value: Float): Float =
        if (value.isNaN()) 0f else value.coerceIn(0f, 1f)

    // --- Cambio de pista: página que gira + tajo de tinta ---

    fun shouldPlayTrackTurn(reducedMotion: Boolean): Boolean = !reducedMotion

    fun trackTurnEnvelope(progress: Float): Float {
        val p = normalize01(progress)
        if (p <= 0f || p >= 1f) return 0f
        return if (p < 0.18f) {
            p / 0.18f
        } else {
            val t = (p - 0.18f) / 0.82f
            (1f - t) * (1f - t)
        }
    }

    fun trackTurnSweepX(progress: Float, width: Float): Float {
        val p = normalize01(progress)
        return width * (1.05f - 1.30f * p)
    }

    // --- Cambio de modo L / Luz ---

    fun shouldPlayModeSwitch(
        previousLMode: Boolean?,
        currentLMode: Boolean,
        reducedMotion: Boolean
    ): Boolean = !reducedMotion && previousLMode != null && previousLMode != currentLMode

    fun modeSwitchEnvelope(progress: Float): Float {
        val p = normalize01(progress)
        if (p <= 0f || p >= 1f) return 0f
        return if (p < 0.12f) p / 0.12f else {
            val t = (p - 0.12f) / 0.88f
            (1f - t) * (1f - t)
        }
    }

    fun modeSwitchSlitHeight(progress: Float, maxHeight: Float): Float {
        val p = normalize01(progress)
        if (p <= 0f || p >= 1f) return 0f
        return maxHeight * sin(PI * p).toFloat().coerceIn(0f, 1f)
    }

    // --- Lluvia de glifos en bordes ---

    fun glyphPool(lMode: Boolean): List<String> = if (lMode) GLYPHS_L else GLYPHS_LIGHT

    fun glyphColumnX(column: Int, width: Float): Float {
        val idx = column.coerceIn(0, RAIN_COLUMNS - 1)
        return width * RAIN_FRACTIONS[idx]
    }

    fun glyphCellPhase(basePhase: Float, column: Int, row: Int): Float {
        val speed = 0.85f + (column.coerceIn(0, RAIN_COLUMNS - 1) % 3) * 0.35f
        val raw = normalize01(basePhase) * speed + row * 0.115f + column * 0.19f
        return raw - kotlin.math.floor(raw)
    }

    fun glyphFallY(phase: Float, heightPx: Float): Float {
        val p = normalize01(phase)
        return (p * 1.10f - 0.05f) * heightPx
    }

    fun glyphAlpha(seed: Int, phase: Float): Float {
        val p = normalize01(phase)
        if (p <= 0f || p >= 1f) return 0f
        val envelope = when {
            p < 0.08f -> p / 0.08f
            p > 0.92f -> (1f - p) / 0.08f
            else -> 1f
        }
        val flicker = 0.55f + 0.45f * abs(sin((p * 9f + seed * 0.73f) * PI.toFloat()))
        // La cabeza de cada glifo (tercio superior) brilla como entrada de créditos.
        val lead = if (p < 0.22f) 1f + 1.1f * (1f - p / 0.22f) else 1f
        return (MAX_GLYPH_ALPHA * envelope * flicker * lead)
            .coerceIn(0f, MAX_LEAD_GLYPH_ALPHA)
    }

    // --- Presencia de Ryuk ---

    fun shadowPresenceAlpha(phase: Float): Float {
        val p = normalize01(phase)
        if (p <= 0f || p >= 1f) return 0f
        return when {
            p < 0.10f -> p / 0.10f
            p > 0.82f -> (1f - p) / 0.18f
            else -> 1f
        }.coerceIn(0f, 1f)
    }

    fun shadowEyeOpenness(phase: Float): Float {
        val p = normalize01(phase)
        val dist = abs(p - 0.46f)
        return if (dist < 0.035f) (dist / 0.035f).coerceIn(0.08f, 1f) else 1f
    }

    fun shadowDriftX(phase: Float, spanPx: Float): Float {
        val p = normalize01(phase)
        return sin(p * 2f * PI.toFloat()) * spanPx * 0.5f
    }
}

/**
 * Transición de pista: una hoja de cuaderno gira de derecha a izquierda con
 * borde hueso, tajo de tinta y glifos glitcheados. Gated por reduced motion,
 * primer plano y cambio real de clave; nunca bloquea toques.
 */
@Composable
fun DeathNoteTrackChangeOverlay(
    trackKey: String,
    lMode: Boolean,
    isCreator: Boolean = false,
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val stampPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("serif", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    var lastKey by remember { mutableStateOf<String?>(null) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(trackKey, reduced, inForeground) {
        val changed = trackKey.isNotBlank() && lastKey != trackKey
        val canAnimate = DeathNoteCinematicsLogic.shouldPlayTrackTurn(reduced) &&
            inForeground && changed
        lastKey = trackKey
        if (!canAnimate) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = CreatorCinematicsLogic.creatorTrackTurnDurationMs(isCreator).toInt(),
                easing = LinearEasing
            )
        )
    }

    val p = progress.value
    if (reduced || p >= 1f || p <= 0f) return
    val envelope = DeathNoteCinematicsLogic.trackTurnEnvelope(p)
    if (envelope <= 0.01f) return
    val accent = deathNoteAccentColor(lMode)
    val opposite = if (lMode) DeathNoteColors.BloodRed else DeathNoteColors.ColdTeal

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val sweepX = DeathNoteCinematicsLogic.trackTurnSweepX(p, w)
            val foldWidth = w * 0.30f
            val skew = h * 0.18f

            // Oscurecimiento rápido para que el giro de página se lea entero.
            drawRect(Color.Black.copy(alpha = 0.28f * envelope))
            val page = Path().apply {
                moveTo(sweepX + foldWidth, 0f)
                lineTo(sweepX, 0f)
                lineTo(sweepX - skew, h)
                lineTo(sweepX + foldWidth - skew, h)
                close()
            }
            drawPath(
                path = page,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.75f * envelope),
                        DeathNoteColors.Panel.copy(alpha = 0.92f * envelope),
                        Color.Black.copy(alpha = 0.45f * envelope)
                    ),
                    startX = sweepX - skew,
                    endX = sweepX + foldWidth
                )
            )
            // Borde de página hueso bien marcado
            drawLine(
                color = DeathNoteColors.Bone.copy(alpha = 0.78f * envelope),
                start = Offset(sweepX, 0f),
                end = Offset(sweepX - skew, h),
                strokeWidth = 2.dp.toPx()
            )
            drawLine(
                color = accent.copy(alpha = 0.50f * envelope),
                start = Offset(sweepX + 4.dp.toPx(), 0f),
                end = Offset(sweepX - skew + 4.dp.toPx(), h),
                strokeWidth = 1.dp.toPx()
            )
            // Tajo de tinta diagonal doble (rojo sangre / teal)
            val slashY = h * (0.16f + 0.68f * p)
            drawLine(
                color = accent.copy(alpha = 0.92f * envelope),
                start = Offset(0f, slashY),
                end = Offset(w, slashY - h * 0.10f),
                strokeWidth = 3.6.dp.toPx(),
                cap = StrokeCap.Square
            )
            drawLine(
                color = DeathNoteColors.HoloWhite.copy(alpha = 0.55f * envelope),
                start = Offset(0f, slashY - 4.dp.toPx()),
                end = Offset(w, slashY - h * 0.10f - 4.dp.toPx()),
                strokeWidth = 1.4.dp.toPx()
            )
            drawLine(
                color = accent.copy(alpha = 0.45f * envelope),
                start = Offset(0f, slashY + 9.dp.toPx()),
                end = Offset(w, slashY - h * 0.10f + 9.dp.toPx()),
                strokeWidth = 1.4.dp.toPx()
            )
            // Glifos glitcheados junto al borde de la página
            val glyphCount = 9
            for (i in 0 until glyphCount) {
                val gy = h * ((i + 0.5f) / glyphCount)
                val gx = sweepX - skew * (gy / h) - 10.dp.toPx()
                val seed = trackKey.hashCode() + i * 29
                val glitchW = ((seed and 0x7) + 4) * 2.dp.toPx() * (0.5f + envelope)
                drawRect(
                    color = (if (i % 3 == 0) accent else DeathNoteColors.Bone)
                        .copy(alpha = 0.58f * envelope),
                    topLeft = Offset(gx - glitchW, gy),
                    size = Size(glitchW, 2.2.dp.toPx())
                )
            }
            // Extras exclusivos del creador: tinte, segundo tajo, runas y
            // glitch reforzado; los demás usuarios mantienen el giro base.
            if (CreatorCinematicsLogic.shouldRender(isCreator)) {
                drawRect(accent.copy(alpha = 0.06f * envelope))
                val slash2 = h * (0.58f - 0.30f * p)
                drawLine(
                    color = accent.copy(alpha = 0.52f * envelope),
                    start = Offset(0f, slash2),
                    end = Offset(w, slash2 + h * 0.14f),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Square
                )
                for (i in 0 until 8) {
                    val ry = h * ((i + 0.5f) / 8f)
                    val seed = trackKey.hashCode() + i * 53
                    val jitter = CreatorCinematicsLogic.glitchOffset(p, seed) * 6.dp.toPx()
                    val rx = 14.dp.toPx() + jitter
                    drawRect(
                        color = (if (i % 2 == 0) accent else DeathNoteColors.HoloWhite)
                            .copy(alpha = 0.62f * envelope),
                        topLeft = Offset(rx, ry),
                        size = Size((6 + (i * 3) % 10).dp.toPx(), 2.4.dp.toPx())
                    )
                    drawRect(
                        color = accent.copy(alpha = 0.42f * envelope),
                        topLeft = Offset(w - 22.dp.toPx() - jitter, ry + 4.dp.toPx()),
                        size = Size((10 + (i * 4) % 12).dp.toPx(), 2.dp.toPx())
                    )
                }
                // Overdrive: onda de choque + sello gigante 死 / L con glitch.
                val cx = w * 0.5f
                val cy = h * 0.46f
                val shockR = CreatorCinematicsLogic.shockwaveRadius(p, minOf(w, h) * 0.55f)
                val shockA = CreatorCinematicsLogic.shockwaveAlpha(p) * envelope
                if (shockA > 0.01f) {
                    drawCircle(
                        color = opposite.copy(alpha = (shockA * 0.65f).coerceIn(0f, 1f)),
                        radius = shockR,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = accent.copy(alpha = (shockA * 0.55f).coerceIn(0f, 1f)),
                        radius = shockR * 0.72f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
                val stampA = CreatorCinematicsLogic.stampEnvelope(p) * 0.55f
                if (stampA > 0.02f) {
                    val stampText = if (lMode) "L" else "死"
                    val ts = minOf(w, h) * 0.42f * CreatorCinematicsLogic.stampScale(p)
                    stampPaint.textSize = ts
                    val glitch = CreatorCinematicsLogic.glitchOffset(p, 9) * 5.dp.toPx()
                    val baseY = cy + ts * 0.33f
                    stampPaint.color = opposite.copy(alpha = (stampA * 0.65f).coerceIn(0f, 1f)).toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        stampText, cx + 4.dp.toPx() + glitch, baseY, stampPaint
                    )
                    stampPaint.color = accent.copy(alpha = stampA.coerceIn(0f, 1f)).toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        stampText, cx - glitch, baseY, stampPaint
                    )
                    stampPaint.color = DeathNoteColors.HoloWhite.copy(alpha = (stampA * 0.55f).coerceIn(0f, 1f)).toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        stampText, cx, baseY - 2.dp.toPx(), stampPaint
                    )
                }
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "// NUEVA PISTA",
                fontFamily = DeathNoteHudFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.6.sp,
                color = accent.copy(alpha = 0.96f * envelope),
                modifier = Modifier
                    .graphicsLayer { alpha = envelope }
                    .clip(ChamferShape(6.dp))
                    .background(DeathNoteColors.Void.copy(alpha = 0.78f))
                    .border(1.dp, accent.copy(alpha = 0.70f), ChamferShape(6.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            )
            if (CreatorCinematicsLogic.shouldRender(isCreator)) {
                Text(
                    text = "SYS://CREATOR",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                    color = accent.copy(alpha = 0.90f * envelope),
                    modifier = Modifier
                        .graphicsLayer { alpha = envelope }
                        .clip(ChamferShape(4.dp))
                        .background(DeathNoteColors.Void.copy(alpha = 0.72f))
                        .border(1.dp, accent.copy(alpha = 0.55f), ChamferShape(4.dp))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                )
                Text(
                    text = "// PROTOCOLO SHINIGAMI",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                    color = opposite.copy(alpha = 0.88f * envelope),
                    modifier = Modifier.graphicsLayer { alpha = envelope }
                )
            }
        }
    }
}

/**
 * Flash de inversión al alternar modo L / modo Luz: franja de tinta que se abre
 * y cierra con split cromático, hexágonos en modo L o muescas rojas en modo Luz.
 */
@Composable
fun DeathNoteModeSwitchOverlay(
    lMode: Boolean,
    isCreator: Boolean = false,
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    val stampPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("serif", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    var previousLMode by remember { mutableStateOf<Boolean?>(null) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(lMode, reduced) {
        val canAnimate = DeathNoteCinematicsLogic.shouldPlayModeSwitch(
            previousLMode = previousLMode,
            currentLMode = lMode,
            reducedMotion = reduced
        )
        previousLMode = lMode
        if (!canAnimate) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = CreatorCinematicsLogic.creatorModeSwitchDurationMs(isCreator).toInt(),
                easing = LinearEasing
            )
        )
    }

    val p = progress.value
    if (reduced || p >= 1f || p <= 0f) return
    val envelope = DeathNoteCinematicsLogic.modeSwitchEnvelope(p)
    if (envelope <= 0.01f) return
    val accent = deathNoteAccentColor(lMode)
    val opposite = if (lMode) DeathNoteColors.BloodRed else DeathNoteColors.ColdTeal

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val cy = h * 0.5f
            // Tinte de pantalla completa para que la inversión se sienta.
            drawRect(accent.copy(alpha = 0.10f * envelope))
            // Líneas de glitch verticales
            for (i in 0 until 8) {
                val gx = w * ((i * 37 + 11) % 100) / 100f
                drawLine(
                    color = accent.copy(alpha = 0.30f * envelope),
                    start = Offset(gx, 0f),
                    end = Offset(gx, h),
                    strokeWidth = 1.dp.toPx()
                )
            }
            val slit = DeathNoteCinematicsLogic.modeSwitchSlitHeight(p, h * 0.52f)
            if (slit > 0.5f) {
                drawRect(
                    color = Color.Black.copy(alpha = 0.74f * envelope),
                    topLeft = Offset(0f, cy - slit / 2f),
                    size = Size(w, slit)
                )
                // Borde luminoso de la franja
                drawLine(
                    color = accent.copy(alpha = 0.70f * envelope),
                    start = Offset(0f, cy - slit / 2f),
                    end = Offset(w, cy - slit / 2f),
                    strokeWidth = 1.4.dp.toPx()
                )
                drawLine(
                    color = accent.copy(alpha = 0.70f * envelope),
                    start = Offset(0f, cy + slit / 2f),
                    end = Offset(w, cy + slit / 2f),
                    strokeWidth = 1.4.dp.toPx()
                )
                drawLine(
                    color = accent.copy(alpha = 0.95f * envelope),
                    start = Offset(0f, cy),
                    end = Offset(w, cy),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Square
                )
                drawLine(
                    color = opposite.copy(alpha = 0.60f * envelope),
                    start = Offset(0f, cy - 6.dp.toPx()),
                    end = Offset(w, cy - 6.dp.toPx()),
                    strokeWidth = 2.dp.toPx()
                )
                drawLine(
                    color = DeathNoteColors.HoloWhite.copy(alpha = 0.45f * envelope),
                    start = Offset(0f, cy + 7.dp.toPx()),
                    end = Offset(w, cy + 7.dp.toPx()),
                    strokeWidth = 1.4.dp.toPx()
                )
                val markCount = 6
                for (i in 0 until markCount) {
                    val x = w * ((i + 0.5f) / markCount)
                    if (lMode) {
                        val r = 8.dp.toPx()
                        val hex = Path().apply {
                            for (k in 0..5) {
                                val a = Math.toRadians(60.0 * k - 90.0)
                                val px = x + kotlin.math.cos(a).toFloat() * r
                                val py = cy - slit * 0.30f + kotlin.math.sin(a).toFloat() * r
                                if (k == 0) moveTo(px, py) else lineTo(px, py)
                            }
                            close()
                        }
                        drawPath(
                            path = hex,
                            color = accent.copy(alpha = 0.75f * envelope),
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                    } else {
                        drawLine(
                            color = accent.copy(alpha = 0.75f * envelope),
                            start = Offset(x - 10.dp.toPx(), cy + slit * 0.30f),
                            end = Offset(x + 10.dp.toPx(), cy + slit * 0.30f),
                            strokeWidth = 2.4.dp.toPx()
                        )
                    }
                }
            }
            // Extras exclusivos del creador: doble anillo hexagonal, líneas de
            // energía y mayor split cromático; el resto conserva el flash base.
            if (CreatorCinematicsLogic.shouldRender(isCreator)) {
                val cx = w * 0.5f
                val baseR = minOf(w, h) * 0.22f
                val rot = p * 90f
                for (ring in 0..1) {
                    val rr = baseR * (1f - ring * 0.28f)
                    val path = Path().apply {
                        for (k in 0..5) {
                            val a = Math.toRadians(60.0 * k - 90.0 + rot * (if (ring == 0) 1.0 else -1.4))
                            val px = cx + kotlin.math.cos(a).toFloat() * rr
                            val py = cy + kotlin.math.sin(a).toFloat() * rr
                            if (k == 0) moveTo(px, py) else lineTo(px, py)
                        }
                        close()
                    }
                    drawPath(
                        path = path,
                        color = accent.copy(alpha = (0.42f - ring * 0.12f) * envelope),
                        style = Stroke(width = (1.8f - ring * 0.5f).dp.toPx())
                    )
                }
                drawLine(
                    color = opposite.copy(alpha = 0.40f * envelope),
                    start = Offset(0f, h * 0.16f),
                    end = Offset(w, h * 0.16f),
                    strokeWidth = 1.4.dp.toPx()
                )
                drawLine(
                    color = opposite.copy(alpha = 0.40f * envelope),
                    start = Offset(0f, h * 0.84f),
                    end = Offset(w, h * 0.84f),
                    strokeWidth = 1.4.dp.toPx()
                )
                // Overdrive: onda de choque y sello gigante KIRA / L con split.
                val shockR = CreatorCinematicsLogic.shockwaveRadius(p, minOf(w, h) * 0.62f)
                val shockA = CreatorCinematicsLogic.shockwaveAlpha(p) * envelope
                if (shockA > 0.01f) {
                    drawCircle(
                        color = accent.copy(alpha = (shockA * 0.6f).coerceIn(0f, 1f)),
                        radius = shockR,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = opposite.copy(alpha = (shockA * 0.5f).coerceIn(0f, 1f)),
                        radius = shockR * 0.70f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
                val stampA = CreatorCinematicsLogic.stampEnvelope(p) * 0.44f
                if (stampA > 0.02f) {
                    val stampText = if (lMode) "L" else "KIRA"
                    val ts = minOf(w, h) * (if (lMode) 0.56f else 0.34f) *
                        CreatorCinematicsLogic.stampScale(p)
                    stampPaint.textSize = ts
                    val glitch = CreatorCinematicsLogic.glitchOffset(p, 11) * 6.dp.toPx()
                    val baseY = cy + ts * 0.33f
                    stampPaint.color = opposite.copy(alpha = (stampA * 0.75f).coerceIn(0f, 1f)).toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        stampText, cx + 7.dp.toPx() + glitch, baseY, stampPaint
                    )
                    stampPaint.color = accent.copy(alpha = stampA.coerceIn(0f, 1f)).toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        stampText, cx - 7.dp.toPx() - glitch, baseY, stampPaint
                    )
                    stampPaint.color = DeathNoteColors.HoloWhite.copy(alpha = (stampA * 0.85f).coerceIn(0f, 1f)).toArgb()
                    drawContext.canvas.nativeCanvas.drawText(stampText, cx, baseY, stampPaint)
                }
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = if (lMode) "// MODO L" else "// MODO LUZ",
                fontFamily = DeathNoteHudFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
                color = accent.copy(alpha = 0.98f * envelope),
                modifier = Modifier
                    .graphicsLayer { alpha = envelope }
                    .clip(ChamferShape(6.dp))
                    .background(DeathNoteColors.Void.copy(alpha = 0.78f))
                    .border(1.dp, accent.copy(alpha = 0.75f), ChamferShape(6.dp))
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            )
            if (CreatorCinematicsLogic.shouldRender(isCreator)) {
                Text(
                    text = "SYS://CREATOR · ACCESO TOTAL",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.8.sp,
                    color = opposite.copy(alpha = 0.92f * envelope),
                    modifier = Modifier
                        .graphicsLayer { alpha = envelope }
                        .clip(ChamferShape(4.dp))
                        .background(DeathNoteColors.Void.copy(alpha = 0.72f))
                        .border(1.dp, accent.copy(alpha = 0.55f), ChamferShape(4.dp))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
    }
}
