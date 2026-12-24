package com.auraplayer.ui.theme

/**
 * Escala de texto de accesibilidad elegida por el usuario.
 * Se multiplica sobre el fontScale del sistema en MainActivity, manteniendo el
 * suelo tipográfico de 12 sp y un tope para evitar desbordes extremos.
 */
enum class UiTextScale(
    val key: String,
    val label: String,
    val description: String,
    val multiplier: Float
) {
    NORMAL(
        key = "normal",
        label = "Normal",
        description = "Tamaño base legible (mínimo 12 sp)",
        multiplier = 1.0f
    ),
    LARGE(
        key = "large",
        label = "Grande",
        description = "Aumenta los textos un 20 %",
        multiplier = 1.2f
    ),
    XLARGE(
        key = "xlarge",
        label = "Extra grande",
        description = "Aumenta los textos un 40 %",
        multiplier = 1.4f
    );

    val percentLabel: String
        get() = "${(multiplier * 100).toInt()} %"

    companion object {
        fun fromKey(key: String?): UiTextScale =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: NORMAL
    }
}

object UiTextScaleLogic {
    const val MAX_LARGE_FONT_SCALE = 1.6f
    const val MAX_XLARGE_FONT_SCALE = 1.8f

    /**
     * Calcula el fontScale efectivo respetando el ajuste del sistema.
     * - Normal conserva exactamente el fontScale del sistema.
     * - Grande multiplica por 1.2 con tope 1.6.
     * - Extra grande multiplica por 1.4 con tope 1.8.
     */
    fun effectiveFontScale(baseFontScale: Float, scale: UiTextScale): Float {
        val base = baseFontScale.coerceAtLeast(0.5f)
        return when (scale) {
            UiTextScale.NORMAL -> base
            UiTextScale.LARGE -> (base * scale.multiplier).coerceAtMost(MAX_LARGE_FONT_SCALE)
            UiTextScale.XLARGE -> (base * scale.multiplier).coerceAtMost(MAX_XLARGE_FONT_SCALE)
        }
    }
}
