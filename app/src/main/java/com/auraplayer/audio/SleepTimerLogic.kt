package com.auraplayer.audio

/** Modos del temporizador "Hora de la Muerte". */
enum class SleepTimerMode(val minutes: Int?) {
    OFF(null),
    MIN_5(5),
    MIN_15(15),
    MIN_30(30),
    MIN_45(45),
    MIN_60(60),
    END_OF_TRACK(null),
    CUSTOM(null);

    val isTimed: Boolean
        get() = this == MIN_5 || this == MIN_15 || this == MIN_30 ||
            this == MIN_45 || this == MIN_60 || this == CUSTOM

    val isEndOfTrack: Boolean
        get() = this == END_OF_TRACK

    companion object {
        val PRESETS: List<SleepTimerMode> = listOf(MIN_5, MIN_15, MIN_30, MIN_45, MIN_60)

        fun fromMinutes(minutes: Int): SleepTimerMode = when (minutes) {
            5 -> MIN_5
            15 -> MIN_15
            30 -> MIN_30
            45 -> MIN_45
            60 -> MIN_60
            else -> CUSTOM
        }
    }
}

/**
 * Estado observable y dedicado del temporizador de sueño.
 * Los campos espejo de [com.auraplayer.ui.viewmodel.PlayerUiState] usan los mismos nombres.
 */
data class SleepTimerState(
    val sleepTimerMode: SleepTimerMode = SleepTimerMode.OFF,
    val sleepTimerRemainingMs: Long = 0L,
    val sleepTimerEndOfTrack: Boolean = false,
    val isSleepFadeActive: Boolean = false,
    val fadeFactor: Float = 1f,
    val isTimerActive: Boolean = false,
    val isSmartSensorActive: Boolean = false
)

/**
 * Lógica pura del temporizador de sueño (sin Android) para tests JVM deterministas.
 *
 * Política de pausa manual: el temporizador por tiempo corre con reloj real
 * (deadline absoluto). Pausar manualmente la reproducción NO detiene ni extiende
 * el temporizador; al llegar a 0 se solicita pausa/queda en pausa y el temporizador
 * vuelve a OFF. Esto es predecible y sobrevive cambios de configuración/background.
 */
object SleepTimerLogic {
    const val FADE_WINDOW_MS: Long = 10_000L
    const val END_OF_TRACK_FADE_WINDOW_MS: Long = 4_000L

    /**
     * Factor de volumen lineal 1f..0f: 1f fuera de la ventana, baja hasta 0f
     * exactamente al llegar a 0 ms restantes.
     */
    fun fadeFactorForRemaining(
        remainingMs: Long,
        fadeWindowMs: Long = FADE_WINDOW_MS
    ): Float {
        if (remainingMs <= 0L) return 0f
        if (fadeWindowMs <= 0L) return 1f
        if (remainingMs >= fadeWindowMs) return 1f
        return (remainingMs.toDouble() / fadeWindowMs.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    /** Factor de fade para el modo "al final de la pista" (últimos ~4 s). */
    fun endOfTrackFadeFactor(
        positionMs: Long,
        durationMs: Long,
        fadeWindowMs: Long = END_OF_TRACK_FADE_WINDOW_MS
    ): Float {
        if (durationMs <= 0L) return 1f
        val remaining = (durationMs - positionMs).coerceAtLeast(0L)
        if (remaining <= 0L) return 0f
        if (fadeWindowMs <= 0L) return 1f
        if (remaining >= fadeWindowMs) return 1f
        return (remaining.toDouble() / fadeWindowMs.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    fun remainingMs(deadlineMs: Long, nowMs: Long): Long =
        (deadlineMs - nowMs).coerceAtLeast(0L)

    fun isTimedFadeActive(mode: SleepTimerMode, remainingMs: Long): Boolean =
        mode.isTimed && remainingMs in 1..FADE_WINDOW_MS

    fun isEndOfTrackFadeActive(remainingTrackMs: Long): Boolean =
        remainingTrackMs in 1..END_OF_TRACK_FADE_WINDOW_MS

    /** Redondea hacia arriba para que un countdown de 5:00 muestre 05:00 hasta el último segundo. */
    fun formatMmSs(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSeconds = (safe + 999L) / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
    }

    /** Etiqueta HUD monospace: "HORA DE MUERTE // MM:SS". */
    fun hudLabel(remainingMs: Long): String = "HORA DE MUERTE // ${formatMmSs(remainingMs)}"
}
