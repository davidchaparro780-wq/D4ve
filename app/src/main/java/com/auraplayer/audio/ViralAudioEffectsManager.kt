package com.auraplayer.audio

import android.content.Context
import androidx.media3.session.MediaController

enum class ViralAudioMode(val displayName: String, val speed: Float, val tag: String) {
    NORMAL("Normal", 1.0f, "Original"),
    SLOWED_REVERB("Slowed + Reverb", 0.85f, "Lo-Fi Chill"),
    NIGHTCORE("Nightcore", 1.25f, "Sped Up")
}

/**
 * Gestor de Efectos Virales en 1 Toque: Slowed + Reverb & Nightcore / Sped Up.
 * Modula la velocidad de reproducción, reverberación espacial y ecualización Lo-Fi al compás.
 * El modo es temporal: no se guarda entre sesiones ni modifica los ajustes persistentes
 * de graves/espacial del ecualizador (usa capas temporales que se restauran al volver a NORMAL).
 */
class ViralAudioEffectsManager private constructor() {

    var currentMode: ViralAudioMode = ViralAudioMode.NORMAL
        private set

    fun applyMode(mode: ViralAudioMode, controller: MediaController?) {
        currentMode = mode
        controller?.let { c ->
            runCatching { c.setPlaybackSpeed(mode.speed) }
        }

        val eq = EqualizerManager.instance
        when (mode) {
            ViralAudioMode.SLOWED_REVERB -> {
                eq.setTemporaryBassBoostStrength(600.toShort())
                eq.setTemporarySpatial8DEnabled(true)
            }
            ViralAudioMode.NIGHTCORE -> {
                eq.setTemporaryBassBoostStrength(350.toShort())
                eq.setTemporarySpatial8DEnabled(false)
            }
            ViralAudioMode.NORMAL -> {
                eq.clearTemporaryBassBoost()
                eq.clearTemporarySpatial8D()
            }
        }
    }

    fun cycleMode(controller: MediaController?): ViralAudioMode {
        val next = when (currentMode) {
            ViralAudioMode.NORMAL -> ViralAudioMode.SLOWED_REVERB
            ViralAudioMode.SLOWED_REVERB -> ViralAudioMode.NIGHTCORE
            ViralAudioMode.NIGHTCORE -> ViralAudioMode.NORMAL
        }
        applyMode(next, controller)
        return next
    }

    companion object {
        @Volatile
        private var instance: ViralAudioEffectsManager? = null

        fun getInstance(@Suppress("UNUSED_PARAMETER") context: Context): ViralAudioEffectsManager {
            return instance ?: synchronized(this) {
                instance ?: ViralAudioEffectsManager().also { instance = it }
            }
        }
    }
}
