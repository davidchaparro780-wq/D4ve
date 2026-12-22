package com.auraplayer.ui.theme

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Paleta y geometría del HUD futurista de DaVE Player (tanda 7.5.4):
 * paneles de vidrio oscuro, neón cian/violeta, esquinas biseladas y corchetes de telemetría.
 */
object FuturisticHudColors {
    val Void = Color(0xFF03060F)
    val Panel = Color(0xFF081020)
    val PanelElevated = Color(0xFF0E1A38)
    val Cyan = Color(0xFF00E5FF)
    val Aqua = Color(0xFF22D3EE)
    val Blue = Color(0xFF3B82F6)
    val Violet = Color(0xFF8B5CF6)
    val Magenta = Color(0xFFFF2E9A)
    val Lime = Color(0xFF4DFFC3)
    val Grid = Color(0xFF1B2A52)
    val TextPrimary = Color(0xFFEAF6FF)
    /** Texto secundario aclarado para superar 7:1 de contraste sobre Void/Panel. */
    val TextMuted = Color(0xFFA9BEE3)
    /** Resalte ámbar HUD para rótulos y ayudas sobre superficies oscuras. */
    val Highlight = Color(0xFFFFD166)
}

/** Forma octogonal con esquinas biseladas: firma visual del HUD futurista. */
val FuturisticCutShape: Shape = GenericShape { size, _ ->
    val cut = minOf(size.width, size.height) * 0.18f
    moveTo(cut, 0f)
    lineTo(size.width - cut, 0f)
    lineTo(size.width, cut)
    lineTo(size.width, size.height - cut)
    lineTo(size.width - cut, size.height)
    lineTo(cut, size.height)
    lineTo(0f, size.height - cut)
    lineTo(0f, cut)
    close()
}

/** Corchetes de telemetría en las cuatro esquinas biseladas del panel. */
fun Modifier.hudCornerBrackets(
    color: Color = FuturisticHudColors.Cyan,
    length: Dp = 12.dp,
    strokeWidth: Dp = 1.5.dp
): Modifier = drawWithContent {
    drawContent()
    val w = size.width
    val h = size.height
    val cut = minOf(w, h) * 0.18f
    val len = length.toPx().coerceAtMost(minOf(w, h) * 0.28f)
    val stroke = strokeWidth.toPx().coerceAtLeast(1f)

    drawLine(color, Offset(cut, 0f), Offset((cut + len).coerceAtMost(w * 0.5f), 0f), stroke)
    drawLine(color, Offset(0f, cut), Offset(0f, (cut + len).coerceAtMost(h * 0.5f)), stroke)

    drawLine(color, Offset(w - cut, 0f), Offset((w - cut - len).coerceAtLeast(w * 0.5f), 0f), stroke)
    drawLine(color, Offset(w, cut), Offset(w, (cut + len).coerceAtMost(h * 0.5f)), stroke)

    drawLine(color, Offset(cut, h), Offset((cut + len).coerceAtMost(w * 0.5f), h), stroke)
    drawLine(color, Offset(0f, h - cut), Offset(0f, (h - cut - len).coerceAtLeast(h * 0.5f)), stroke)

    drawLine(color, Offset(w - cut, h), Offset((w - cut - len).coerceAtLeast(w * 0.5f), h), stroke)
    drawLine(color, Offset(w, h - cut), Offset(w, (h - cut - len).coerceAtLeast(h * 0.5f)), stroke)
}
