package com.auraplayer.audio

import android.content.Context
import android.widget.Toast

/**
 * Fachada única del modo Karaoke. El estado real vive en [EqualizerManager]
 * como efecto temporal de sesión (no se persiste ni pisa el ecualizador del usuario).
 */
class KaraokeVocalManager private constructor() {

    companion object {
        val instance: KaraokeVocalManager by lazy { KaraokeVocalManager() }
    }

    val isKaraokeEnabled: Boolean
        get() = EqualizerManager.instance.isKaraokeMode

    fun setKaraokeEnabled(enabled: Boolean, context: Context? = null): Boolean {
        EqualizerManager.instance.setKaraokeMode(enabled)
        context?.let {
            val msg = if (enabled) "Modo Karaoke ACTIVO: Voz atenuada" else "Modo Karaoke DESACTIVADO"
            Toast.makeText(it, msg, Toast.LENGTH_SHORT).show()
        }
        return isKaraokeEnabled
    }

    fun toggleKaraoke(context: Context? = null): Boolean {
        return setKaraokeEnabled(!isKaraokeEnabled, context)
    }
}
