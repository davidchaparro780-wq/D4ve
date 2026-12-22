package com.auraplayer.ui.deathnote

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
    const val TRACK_TURN_DURATION_MS = 560L
    const val MODE_SWITCH_DURATION_MS = 480L
    const val GLYPH_RAIN_PERIOD_MS = 16_000L
    const val SHADOW_PRESENCE_PERIOD_MS = 22_000L
    const val RAIN_COLUMNS = 4
    const val GLYPH_ROWS = 9
    const val MAX_GLYPH_ALPHA = 0.14f

    private val RAIN_FRACTIONS = floatArrayOf(0.04f, 0.105f, 0.895f, 0.96f)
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
        val speed = 0.80f + (column.coerceIn(0, RAIN_COLUMNS - 1) % 2) * 0.35f
        val raw = normalize01(basePhase) * speed + row * 0.137f + column * 0.23f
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
            p < 0.12f -> p / 0.12f
            p > 0.88f -> (1f - p) / 0.12f
            else -> 1f
        }
        val flicker = 0.55f + 0.45f * abs(sin((p * 9f + seed * 0.73f) * PI.toFloat()))
        return (MAX_GLYPH_ALPHA * envelope * flicker).coerceIn(0f, MAX_GLYPH_ALPHA)
    }

    // --- Presencia de Ryuk ---

    fun shadowPresenceAlpha(phase: Float): Float {
        val p = normalize01(phase)
        if (p <= 0f || p >= 1f) return 0f
        return when {
            p < 0.18f -> p / 0.18f
            p > 0.78f -> (1f - p) / 0.22f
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
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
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
                durationMillis = DeathNoteCinematicsLogic.TRACK_TURN_DURATION_MS.toInt(),
                easing = LinearEasing
            )
        )
    }

    val p = progress.value
    if (reduced || p >= 1f || p <= 0f) return
    val envelope = DeathNoteCinematicsLogic.trackTurnEnvelope(p)
    if (envelope <= 0.01f) return
    val accent = deathNoteAccentColor(lMode)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val sweepX = DeathNoteCinematicsLogic.trackTurnSweepX(p, w)
        val foldWidth = w * 0.24f
        val skew = h * 0.14f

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
                    Color.Black.copy(alpha = 0.55f * envelope),
                    DeathNoteColors.Panel.copy(alpha = 0.85f * envelope),
                    Color.Black.copy(alpha = 0.30f * envelope)
                ),
                startX = sweepX - skew,
                endX = sweepX + foldWidth
            )
        )
        drawLine(
            color = DeathNoteColors.Bone.copy(alpha = 0.42f * envelope),
            start = Offset(sweepX, 0f),
            end = Offset(sweepX - skew, h),
            strokeWidth = 1.2.dp.toPx()
        )
        // Tajo de tinta diagonal (rojo sangre en modo Luz, teal en modo L)
        val slashY = h * (0.16f + 0.68f * p)
        drawLine(
            color = accent.copy(alpha = 0.55f * envelope),
            start = Offset(0f, slashY),
            end = Offset(w, slashY - h * 0.10f),
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Square
        )
        drawLine(
            color = DeathNoteColors.HoloWhite.copy(alpha = 0.22f * envelope),
            start = Offset(0f, slashY - 2.dp.toPx()),
            end = Offset(w, slashY - h * 0.10f - 2.dp.toPx()),
            strokeWidth = 1.dp.toPx()
        )
        // Glifos glitcheados junto al borde de la página
        val glyphCount = 7
        for (i in 0 until glyphCount) {
            val gy = h * ((i + 0.5f) / glyphCount)
            val gx = sweepX - skew * (gy / h) - 8.dp.toPx()
            val seed = trackKey.hashCode() + i * 29
            val glitchW = ((seed and 0x7) + 3) * 1.5.dp.toPx() * (0.5f + envelope)
            drawRect(
                color = (if (i % 3 == 0) accent else DeathNoteColors.Bone)
                    .copy(alpha = 0.30f * envelope),
                topLeft = Offset(gx - glitchW, gy),
                size = Size(glitchW, 1.4.dp.toPx())
            )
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
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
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
                durationMillis = DeathNoteCinematicsLogic.MODE_SWITCH_DURATION_MS.toInt(),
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
            val slit = DeathNoteCinematicsLogic.modeSwitchSlitHeight(p, h * 0.34f)
            if (slit > 0.5f) {
                drawRect(
                    color = Color.Black.copy(alpha = 0.55f * envelope),
                    topLeft = Offset(0f, cy - slit / 2f),
                    size = Size(w, slit)
                )
                drawLine(
                    color = accent.copy(alpha = 0.85f * envelope),
                    start = Offset(0f, cy),
                    end = Offset(w, cy),
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Square
                )
                drawLine(
                    color = opposite.copy(alpha = 0.45f * envelope),
                    start = Offset(0f, cy - 3.dp.toPx()),
                    end = Offset(w, cy - 3.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = DeathNoteColors.HoloWhite.copy(alpha = 0.30f * envelope),
                    start = Offset(0f, cy + 3.dp.toPx()),
                    end = Offset(w, cy + 3.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
                val markCount = 6
                for (i in 0 until markCount) {
                    val x = w * ((i + 0.5f) / markCount)
                    if (lMode) {
                        val r = 5.dp.toPx()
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
                            color = accent.copy(alpha = 0.55f * envelope),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    } else {
                        drawLine(
                            color = accent.copy(alpha = 0.50f * envelope),
                            start = Offset(x - 7.dp.toPx(), cy + slit * 0.30f),
                            end = Offset(x + 7.dp.toPx(), cy + slit * 0.30f),
                            strokeWidth = 1.6.dp.toPx()
                        )
                    }
                }
            }
        }
        Text(
            text = if (lMode) "// MODO L" else "// MODO LUZ",
            fontFamily = DeathNoteHudFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.2.sp,
            color = accent.copy(alpha = 0.92f * envelope),
            modifier = Modifier
                .padding(top = 120.dp)
                .graphicsLayer { alpha = envelope }
        )
    }
}
