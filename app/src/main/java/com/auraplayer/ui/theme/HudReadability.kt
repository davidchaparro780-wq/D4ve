package com.auraplayer.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Garantías de contraste para texto sobre arte dinámico (carátulas, degradados y blur).
 * Los scrims oscuros se colocan entre el arte y el texto; incluso sobre una carátula
 * blanca pura, el peor caso compuesto mantiene contraste AAA (>7:1) con texto claro.
 */
object HudReadability {
    const val SCRIM_TOP_ALPHA = 0.86f
    const val SCRIM_BOTTOM_ALPHA = 0.90f
    const val TITLE_SCRIM_ALPHA = 0.84f
    const val LYRICS_TOP_ALPHA = 0.84f
    const val LYRICS_BOTTOM_ALPHA = 0.90f

    val ScrimBase = Color(0xFF05070D)
    val ScrimTop: Color get() = ScrimBase.copy(alpha = SCRIM_TOP_ALPHA)
    val ScrimBottom: Color get() = ScrimBase.copy(alpha = SCRIM_BOTTOM_ALPHA)
    val TitleScrim: Color get() = ScrimBase.copy(alpha = TITLE_SCRIM_ALPHA)
    val TitleText: Color = Color(0xFFF5F0E6)
    val SecondaryText: Color = Color(0xFFC5D2E0)
    val AccentText: Color = Color(0xFFFFD166)

    fun topScrimBrush(): Brush = Brush.verticalGradient(
        listOf(ScrimTop, ScrimBottom.copy(alpha = 0.35f), Color.Transparent)
    )

    fun titleScrimBrush(): Brush = Brush.verticalGradient(
        listOf(TitleScrim, TitleScrim.copy(alpha = 0.72f), Color.Transparent)
    )

    /** Color resultante de componer el scrim sobre el peor fondo posible (blanco puro). */
    fun worstCaseComposite(alpha: Float, base: Color = ScrimBase, backdrop: Color = Color.White): Color {
        val a = alpha.coerceIn(0f, 1f)
        fun blend(fg: Float, bg: Float) = fg * a + bg * (1f - a)
        return Color(
            red = blend(base.red, backdrop.red),
            green = blend(base.green, backdrop.green),
            blue = blend(base.blue, backdrop.blue),
            alpha = 1f
        )
    }
}
