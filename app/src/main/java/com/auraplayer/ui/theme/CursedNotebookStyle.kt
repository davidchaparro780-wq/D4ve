package com.auraplayer.ui.theme

import android.graphics.Typeface
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Typography
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.auraplayer.R
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Paleta estricta "Cursed Notebook": tinta negra, papel envejecido, hueso y rojo sangre contenido.
 * El rojo (#B31217) se reserva únicamente para acciones, estados activos y detalles de tensión.
 */
object CursedNotebookColors {
    val Void = Color(0xFF050505)          // Fondo principal Death Note
    val Panel = Color(0xFF0E0E10)         // Paneles y superficies
    val Hover = Color(0xFF131316)         // Estado activo / hover de filas
    val Bone = Color(0xFFE6DFD3)          // Texto primario y líneas de hueso
    val Ash = Color(0xFFA8A29A)           // Texto secundario legible (>= 7:1 sobre paneles oscuros)
    val Crimson = Color(0xFFB31217)       // Acento rojo sangre (acciones/activo/tensión)
    val ColdTeal = Color(0xFF2A9D8F)      // Acento frío HUD / modo L
    val HoloWhite = Color(0xFFF5F5F0)     // Blanco holográfico (uso escaso)
    val InkBlack = Color(0xFF000000)      // Sombras sólidas desplazadas
    val InkStroke = Color(0x28E6DFD3)     // Borde fino de tinta hueso
    val RuledLine = Color(0x16E6DFD3)     // Renglones finos de cuaderno
}

/**
 * Familia serif editorial/gótica para títulos y nombres de pistas.
 */
val CursedSerifFamily: FontFamily = FontFamily(
    Font(R.font.cinzel, FontWeight.Normal),
    Font(R.font.cinzel, FontWeight.Bold)
)

/**
 * Familia sans-serif condensada (Roboto Condensed del sistema) para controles y UI.
 */
val CursedCondensedFamily: FontFamily = FontFamily(
    Font(R.font.barlow_condensed_regular, FontWeight.Normal),
    Font(R.font.barlow_condensed_medium, FontWeight.Medium),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold)
)

/** HUD / datos técnicos: Chakra Petch (estética Orbitron/monospace). */
val CursedHudFamily: FontFamily = FontFamily(
    Font(R.font.chakra_petch_regular, FontWeight.Normal),
    Font(R.font.chakra_petch_medium, FontWeight.Medium),
    Font(R.font.chakra_petch_bold, FontWeight.Bold)
)

/**
 * Tipografía del sistema Cursed Notebook:
 * títulos en Serif de carácter gótico/editorial; controles y cuerpo en sans-serif condensada.
 */
val CursedTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = CursedSerifFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = 1.4.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = CursedSerifFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.9.sp
    ),
    titleLarge = TextStyle(
        fontFamily = CursedSerifFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.6.sp
    ),
    titleMedium = TextStyle(
        fontFamily = CursedSerifFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.35.sp
    ),
    titleSmall = TextStyle(
        fontFamily = CursedSerifFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.3.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = CursedCondensedFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.25.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = CursedCondensedFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.2.sp
    ),
    bodySmall = TextStyle(
        fontFamily = CursedCondensedFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.3.sp
    ),
    labelLarge = TextStyle(
        fontFamily = CursedCondensedFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.8.sp
    ),
    labelMedium = TextStyle(
        fontFamily = CursedCondensedFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.7.sp
    ),
    labelSmall = TextStyle(
        fontFamily = CursedCondensedFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.6.sp
    )
)

/**
 * Formas casi rectas (0–4dp) para cortes secos de tinta y papel.
 */
val CursedCutShapeSmall = RoundedCornerShape(0.dp)
val CursedCutShape = RoundedCornerShape(1.dp)
val CursedCutShapeSoft = RoundedCornerShape(2.dp)

/**
 * Matriz grayscale + contraste 1.2 equivalente a CSS `filter: grayscale(1) contrast(1.2)`.
 */
val GrayscaleHighContrastFilter: ColorFilter = run {
    val contrast = 1.2f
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

/**
 * Sombra sólida desplazada (sin desenfoque) equivalente a `box-shadow: 6px 6px 0 #000`.
 */
fun Modifier.notebookHardShadow(
    offsetX: Dp = 6.dp,
    offsetY: Dp = 6.dp,
    cornerRadius: Dp = 2.dp,
    color: Color = CursedNotebookColors.InkBlack,
    isCircle: Boolean = false
): Modifier = drawBehind {
    val dx = offsetX.toPx()
    val dy = offsetY.toPx()
    if (isCircle) {
        val radius = size.minDimension / 2f
        drawCircle(
            color = color,
            radius = radius,
            center = Offset(size.width / 2f + dx, size.height / 2f + dy)
        )
    } else {
        drawRoundRect(
            color = color,
            topLeft = Offset(dx, dy),
            size = size,
            cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())
        )
    }
}

/**
 * Dibuja una marca de agua muy tenue de alas / pluma estilizada de cuervo en tinta hueso.
 */
fun DrawScope.drawCrowWingWatermark(
    color: Color = CursedNotebookColors.Bone.copy(alpha = 0.042f),
    strokeColor: Color = CursedNotebookColors.Bone.copy(alpha = 0.055f)
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    // Pluma / ala estilizada inferior-derecha
    val wing = Path().apply {
        moveTo(w * 0.98f, h * 0.34f)
        cubicTo(w * 0.72f, h * 0.38f, w * 0.56f, h * 0.49f, w * 0.42f, h * 0.68f)
        lineTo(w * 0.54f, h * 0.64f)
        cubicTo(w * 0.64f, h * 0.57f, w * 0.75f, h * 0.53f, w * 0.92f, h * 0.52f)
        cubicTo(w * 0.74f, h * 0.57f, w * 0.58f, h * 0.65f, w * 0.48f, h * 0.76f)
        lineTo(w * 0.62f, h * 0.72f)
        cubicTo(w * 0.74f, h * 0.67f, w * 0.85f, h * 0.65f, w * 0.98f, h * 0.65f)
        close()
    }
    drawPath(wing, color = color)
    drawPath(wing, color = strokeColor, style = Stroke(width = 1.dp.toPx()))

    // Silueta simétrica secundaria muy tenue superior-izquierda
    val feather = Path().apply {
        moveTo(w * 0.06f, h * 0.14f)
        cubicTo(w * 0.16f, h * 0.16f, w * 0.24f, h * 0.22f, w * 0.30f, h * 0.31f)
        cubicTo(w * 0.22f, h * 0.27f, w * 0.14f, h * 0.25f, w * 0.05f, h * 0.25f)
        close()
    }
    drawPath(feather, color = color.copy(alpha = color.alpha * 0.8f))

    // Raquis diagonal fino de pluma
    drawLine(
        color = strokeColor,
        start = Offset(w * 0.96f, h * 0.36f),
        end = Offset(w * 0.44f, h * 0.75f),
        strokeWidth = 0.8.dp.toPx()
    )
}
