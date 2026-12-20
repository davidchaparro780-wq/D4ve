package com.auraplayer.audio

/**
 * Reglas puras de gating para efectos de audio (EQ/visualizer).
 * Sin sesión de audio válida se conservan los ajustes virtuales/persistidos,
 * pero no se adjunta hardware; con reduced motion o en segundo plano el
 * visualizador no consume CPU y se muestra un fallback estático.
 */
object AudioEffectsGating {
    const val FALLBACK_NO_SESSION =
        "Sin sesión de audio activa. Tus ajustes se guardarán y aplicarán al reproducir."
    const val FALLBACK_HARDWARE_UNAVAILABLE =
        "El ecualizador del sistema no está disponible en este dispositivo. Se usarán ajustes virtuales."

    fun shouldAttachEffects(audioSessionId: Int): Boolean = audioSessionId > 0

    fun shouldApplyHardware(enabled: Boolean, audioSessionId: Int): Boolean =
        enabled && shouldAttachEffects(audioSessionId)

    /** El visualizador real solo corre reproduciendo, en primer plano, sin reduced motion y con sesión. */
    fun shouldRunVisualizer(
        isPlaying: Boolean,
        isAppInForeground: Boolean,
        reducedMotion: Boolean,
        audioSessionId: Int
    ): Boolean = isPlaying && isAppInForeground && !reducedMotion && shouldAttachEffects(audioSessionId)

    /** Si no hay datos FFT recientes o no hay sesión, usar animación orgánica de bajo consumo. */
    fun useOrganicFallback(
        isPlaying: Boolean,
        hasRecentRealData: Boolean,
        hardwareAttached: Boolean
    ): Boolean = isPlaying && (!hasRecentRealData || !hardwareAttached)

    /** Gating de barras: con reduced motion o pausa se congela en un perfil estático. */
    fun barEnergy(
        liveEnergy: Float,
        barIndex: Int,
        totalBars: Int,
        active: Boolean
    ): Float {
        if (!active) return 0.06f
        val base = liveEnergy.coerceIn(0f, 1f)
        if (totalBars <= 0) return base
        val phase = (barIndex.toFloat() / totalBars.toFloat()) * Math.PI.toFloat()
        val envelope = 0.55f + 0.45f * kotlin.math.sin(phase)
        return (base * envelope).coerceIn(0.04f, 1f)
    }

    fun fallbackMessage(audioSessionId: Int, hardwareAvailable: Boolean): String? = when {
        !shouldAttachEffects(audioSessionId) -> FALLBACK_NO_SESSION
        !hardwareAvailable -> FALLBACK_HARDWARE_UNAVAILABLE
        else -> null
    }
}
