package com.auraplayer.ui.deathnote

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.auraplayer.R
import com.auraplayer.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch

/**
 * Tokens estrictos del sistema visual Death Note (Phase 3).
 * El rojo sangre se reserva para acciones, estados activos y tensión;
 * el teal frío aparece con moderación en HUD y modo L.
 */
object DeathNoteColors {
    val Void = Color(0xFF050505)
    val Panel = Color(0xFF0E0E10)
    val PanelElevated = Color(0xFF131316)
    val Bone = Color(0xFFE6DFD3)
    val Muted = Color(0xFFA8A29A)
    val BloodRed = Color(0xFFB31217)
    val ColdTeal = Color(0xFF2A9D8F)
    val HoloWhite = Color(0xFFF5F5F0)
    /** Resalte HUD de alto contraste para rótulos y texto sobre superficies oscuras. */
    val Highlight = Color(0xFFFFD166)
    val InkBlack = Color(0xFF000000)
    val PanelBorder = Color(0x33E6DFD3)
    val PanelBorderSoft = Color(0x1FE6DFD3)
}

/** Títulos: Cinzel (con fallback serif si la fuente no estuviera disponible). */
val DeathNoteTitleFamily: FontFamily = FontFamily(
    Font(R.font.cinzel, FontWeight.Normal),
    Font(R.font.cinzel, FontWeight.Bold)
)

/** HUD / datos técnicos: Chakra Petch (estética Orbitron/monospace). */
val DeathNoteHudFamily: FontFamily = FontFamily(
    Font(R.font.chakra_petch_regular, FontWeight.Normal),
    Font(R.font.chakra_petch_medium, FontWeight.Medium),
    Font(R.font.chakra_petch_bold, FontWeight.Bold)
)

/** Cuerpo y controles: Barlow Condensed. */
val DeathNoteBodyFamily: FontFamily = FontFamily(
    Font(R.font.barlow_condensed_regular, FontWeight.Normal),
    Font(R.font.barlow_condensed_medium, FontWeight.Medium),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold)
)

/** Color de acento resuelto para modo L / modo Luz. */
fun DeathNoteVisualFlags.accentColor(): Color = Color(accentArgb)

fun deathNoteAccentColor(lMode: Boolean): Color = Color(DeathNoteLogic.visualFlags(lMode).accentArgb)

/**
 * Matriz grayscale + contraste configurable (1.2 por defecto, 1.3 en modo L).
 */
fun grayscaleContrastFilter(contrast: Float): ColorFilter = run {
    val translate = (-0.5f * contrast + 0.5f) * 255f
    val rLum = 0.2126f * contrast
    val gLum = 0.7152f * contrast
    val bLum = 0.0722f * contrast
    ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                rLum, gLum, bLum, 0f, translate,
                rLum, gLum, bLum, 0f, translate,
                rLum, gLum, bLum, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
}

/** Filtro de modo L: grayscale(1) contrast(1.3). */
val LModeGrayscaleFilter: ColorFilter = grayscaleContrastFilter(1.3f)

/**
 * Forma de panel casi rectangular con esquina(s) cortadas a 45° (chamfer).
 */
class ChamferShape(
    private val cut: Dp = 10.dp,
    private val cutTopStart: Boolean = false,
    private val cutTopEnd: Boolean = true,
    private val cutBottomEnd: Boolean = false,
    private val cutBottomStart: Boolean = true
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val c = with(density) { cut.toPx() }
            .coerceAtMost(minOf(size.width, size.height) / 2f)
            .coerceAtLeast(0f)
        val path = Path().apply {
            moveTo(if (cutTopStart) c else 0f, 0f)
            lineTo(if (cutTopEnd) size.width - c else size.width, 0f)
            if (cutTopEnd) lineTo(size.width, c)
            lineTo(size.width, if (cutBottomEnd) size.height - c else size.height)
            if (cutBottomEnd) lineTo(size.width - c, size.height)
            lineTo(if (cutBottomStart) c else 0f, size.height)
            if (cutBottomStart) lineTo(0f, size.height - c)
            lineTo(0f, if (cutTopStart) c else 0f)
            if (cutTopStart) lineTo(c, 0f)
            close()
        }
        return Outline.Generic(path)
    }
}

fun chamferPath(size: Size, cutPx: Float, cutTopStart: Boolean = false, cutTopEnd: Boolean = true, cutBottomEnd: Boolean = false, cutBottomStart: Boolean = true): Path {
    val c = cutPx.coerceAtMost(minOf(size.width, size.height) / 2f).coerceAtLeast(0f)
    return Path().apply {
        moveTo(if (cutTopStart) c else 0f, 0f)
        lineTo(if (cutTopEnd) size.width - c else size.width, 0f)
        if (cutTopEnd) lineTo(size.width, c)
        lineTo(size.width, if (cutBottomEnd) size.height - c else size.height)
        if (cutBottomEnd) lineTo(size.width - c, size.height)
        lineTo(if (cutBottomStart) c else 0f, size.height)
        if (cutBottomStart) lineTo(0f, size.height - c)
        lineTo(0f, if (cutTopStart) c else 0f)
        if (cutTopStart) lineTo(c, 0f)
        close()
    }
}

/**
 * Panel chamferado con sombra dura negra (sin blur) y borde/glow de 1px.
 */
fun Modifier.deathNoteChamferPanel(
    cut: Dp = 10.dp,
    background: Color = DeathNoteColors.Panel,
    borderColor: Color = DeathNoteColors.PanelBorder,
    glowColor: Color? = null,
    borderWidth: Dp = 1.dp,
    hardShadow: Dp = 4.dp
): Modifier {
    val shape = ChamferShape(cut)
    return this
        .then(
            if (hardShadow > 0.dp) Modifier.drawWithContent {
                val path = chamferPath(size, 10.dp.toPx())
                translate(hardShadow.toPx(), hardShadow.toPx()) {
                    drawPath(path, color = DeathNoteColors.InkBlack)
                }
                this@drawWithContent.drawContent()
            } else Modifier
        )
        .clip(shape)
        .background(background)
        .border(borderWidth, glowColor ?: borderColor, shape)
}

/** Esquinas técnicas (corner ticks) de 1px para botones y paneles. */
fun Modifier.deathNoteCornerTicks(
    color: Color = DeathNoteColors.Bone.copy(alpha = 0.55f),
    length: Dp = 6.dp,
    stroke: Dp = 1.dp
): Modifier = drawWithContent {
    drawContent()
    val l = length.toPx()
    val sw = stroke.toPx()
    val w = size.width
    val h = size.height
    // Top-left & bottom-right ticks
    drawLine(color, Offset(0f, l), Offset(0f, 0f), sw)
    drawLine(color, Offset(0f, 0f), Offset(l, 0f), sw)
    drawLine(color, Offset(w, h - l), Offset(w, h), sw)
    drawLine(color, Offset(w, h), Offset(w - l, h), sw)
}

/**
 * Glitch micro de 60ms al presionar: translateX ±0.5px y offset cromático de 1px.
 * Con reduced motion no se aplica ningún desplazamiento ni glitch.
 */
fun Modifier.deathNoteGlitchPress(enabled: Boolean = true): Modifier = composed {
    val reduced = rememberReducedMotion()
    var pressed by remember { mutableStateOf(false) }
    val glitchX = remember { Animatable(0f) }

    LaunchedEffect(pressed, reduced) {
        if (reduced || !enabled) {
            pressed = false
            glitchX.snapTo(0f)
            return@LaunchedEffect
        }
        if (pressed) {
            glitchX.snapTo(0f)
            launch {
                glitchX.animateTo(0.5f, tween(20))
                glitchX.animateTo(-0.5f, tween(20))
                glitchX.animateTo(0f, tween(20))
            }
        } else {
            glitchX.animateTo(0f, tween(20))
        }
    }

    this
        .pointerInput(enabled, reduced) {
            if (!enabled || reduced) return@pointerInput
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                pressed = true
                waitForUpOrCancellation()
                pressed = false
            }
        }
        .graphicsLayer { translationX = glitchX.value }
        .drawWithContent {
            drawContent()
            if (pressed && enabled && !reduced) {
                // 1px chromatic offset simulado en los bordes (rojo/teal)
                val w = size.width
                val h = size.height
                drawLine(
                    color = DeathNoteColors.BloodRed.copy(alpha = 0.70f),
                    start = Offset(1f, 0f),
                    end = Offset(1f, h),
                    strokeWidth = 1f
                )
                drawLine(
                    color = DeathNoteColors.ColdTeal.copy(alpha = 0.70f),
                    start = Offset(w - 1f, 0f),
                    end = Offset(w - 1f, h),
                    strokeWidth = 1f
                )
            }
        }
}

/**
 * Entrada de panel holográfico: clip-path chamfer + opacity/translate en 320ms.
 */
fun Modifier.deathNotePanelEntrance(durationMs: Int = DeathNoteLogic.PANEL_ENTRANCE_MS.toInt()): Modifier = composed {
    val reduced = rememberReducedMotion()
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(reduced) {
        if (reduced) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMs))
        }
    }
    this
        .graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * 8.dp.toPx()
        }
        .drawWithContent {
            if (progress.value >= 0.999f) {
                drawContent()
            } else {
                val p = progress.value
                val cut = 12.dp.toPx() * (1f - p) + 4.dp.toPx()
                val path = chamferPath(size, cut)
                clipPath(path) {
                    this@drawWithContent.drawContent()
                }
            }
        }
}

/** Sombra dura sencilla para filas/controles chamferados. */
fun Modifier.deathNoteHardShadow(offset: Dp = 4.dp, cut: Dp = 8.dp): Modifier = drawWithContent {
    val path = chamferPath(size, cut.toPx())
    translate(offset.toPx(), offset.toPx()) {
        drawPath(path, color = DeathNoteColors.InkBlack)
    }
    this@drawWithContent.drawContent()
}

/** Contorno chamferado sin relleno (para overlays o marcos). */
fun Modifier.deathNoteChamferOutline(
    cut: Dp = 10.dp,
    color: Color = DeathNoteColors.PanelBorder,
    width: Dp = 1.dp
): Modifier = drawWithContent {
    drawContent()
    val path = chamferPath(size, cut.toPx())
    drawPath(path, color = color, style = Stroke(width = width.toPx()))
}
