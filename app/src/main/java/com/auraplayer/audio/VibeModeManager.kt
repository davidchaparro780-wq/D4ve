package com.auraplayer.audio

import android.content.Context
import android.content.SharedPreferences
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player

enum class AudioVibe(val label: String, val icon: String, val speed: Float, val pitch: Float) {
    NORMAL("Normal", "●", 1.0f, 1.0f),
    SLOWED_REVERB("Slowed + Reverb", "○", 0.85f, 0.85f),
    NIGHTCORE("Nightcore", "◆", 1.25f, 1.25f),
    VOCAL_BOOST("Vocal Boost", "◈", 1.0f, 1.05f)
}

/**
 * Modos de vibe (Slowed/Nightcore/Vocal). Son efectos temporales: no se restauran
 * entre sesiones para que la música nunca arranque acelerada o con reverb pegado.
 */
object VibeModeManager {
    private const val PREFS_NAME = "aura_vibe_settings"
    private const val KEY_VIBE = "current_vibe"
    private var prefs: SharedPreferences? = null
    private var vibeForcedSpatial8D = false

    var currentVibe: AudioVibe = AudioVibe.NORMAL
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs?.getString(KEY_VIBE, null)
        val legacyViralPrefs = context.getSharedPreferences("dave_viral_audio_effects", Context.MODE_PRIVATE)
        val savedViral = legacyViralPrefs.getString("viral_mode", null)
        // Migración: si una versión anterior dejó Slowed + Reverb activo (vibe o viral),
        // limpiar también el 8D/reverb que activaba automáticamente.
        if ((saved == AudioVibe.SLOWED_REVERB.name || savedViral == "SLOWED_REVERB") &&
            EqualizerManager.instance.isSpatial8DEnabled
        ) {
            EqualizerManager.instance.setSpatial8DEnabled(false)
        }
        currentVibe = AudioVibe.NORMAL
        vibeForcedSpatial8D = false
        prefs?.edit()?.remove(KEY_VIBE)?.apply()
        legacyViralPrefs.edit().remove("viral_mode").apply()
    }

    fun setVibe(vibe: AudioVibe, player: Player?) {
        currentVibe = vibe
        player?.playbackParameters = PlaybackParameters(vibe.speed, vibe.pitch)

        // Slowed + Reverb activa el espacio 8D solo mientras ese vibe está vigente.
        if (vibe == AudioVibe.SLOWED_REVERB) {
            if (!EqualizerManager.instance.isSpatial8DEnabled) {
                vibeForcedSpatial8D = true
                EqualizerManager.instance.setSpatial8DEnabled(true)
            }
        } else if (vibeForcedSpatial8D) {
            vibeForcedSpatial8D = false
            EqualizerManager.instance.setSpatial8DEnabled(false)
        }
    }

    fun cycleNext(player: Player?): AudioVibe {
        val next = when (currentVibe) {
            AudioVibe.NORMAL -> AudioVibe.SLOWED_REVERB
            AudioVibe.SLOWED_REVERB -> AudioVibe.NIGHTCORE
            AudioVibe.NIGHTCORE -> AudioVibe.VOCAL_BOOST
            AudioVibe.VOCAL_BOOST -> AudioVibe.NORMAL
        }
        setVibe(next, player)
        return next
    }
}
