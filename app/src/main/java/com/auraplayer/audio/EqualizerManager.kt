@file:Suppress("DEPRECATION")
// Virtualizer de Android está deprecado en la plataforma y no tiene reemplazo directo equivalente.

package com.auraplayer.audio

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.os.Build
import com.auraplayer.data.repository.CloudSyncEvents
import com.auraplayer.util.AppLog

class EqualizerManager private constructor() {

    companion object {
        private const val TAG = "EqualizerManager"

        val instance: EqualizerManager by lazy { EqualizerManager() }

        val TEN_BAND_FREQUENCIES = listOf(
            "31 Hz", "62 Hz", "125 Hz", "250 Hz", "500 Hz",
            "1 kHz", "2 kHz", "4 kHz", "8 kHz", "16 kHz"
        )
    }

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var presetReverb: PresetReverb? = null
    private var prefs: SharedPreferences? = null

    var isEnabled: Boolean = true
        private set

    private var spatial8DEnabledPref: Boolean = false

    /** Estado efectivo (incluye efectos temporales como Viral Audio). */
    val isSpatial8DEnabled: Boolean
        get() = transientSpatial8D ?: spatial8DEnabledPref

    var isKaraokeMode: Boolean = false
        private set

    // Efectos temporales (karaoke/viral) aislados de los ajustes personales:
    // nunca se escriben en SharedPreferences ni pisan las bandas del usuario.
    private var transientBands: FloatArray? = null
    private var transientVirtualizer: Short? = null
    private var transientBass: Short? = null
    private var transientSpatial8D: Boolean? = null
    private var transientLoudnessGainMb: Int? = null

    var bassStrength: Short = 400
        private set

    var virtualizerStrength: Short = 300
        private set

    var loudnessGain: Int = 0 // in mB (0 to 1000)
        private set

    // 10 virtual band levels in dB (-12 dB to +12 dB)
val bandLevels = FloatArray(10) { 0f }

    var currentPresetIndex: Int = 0
        private set

    var currentProfileIndex: Int = -1
        private set

    fun setProfileIndex(index: Int) {
        if (currentProfileIndex == index) return
        currentProfileIndex = index
        persistSettings()
    }

    fun setCustomPreset() {
        if (currentPresetIndex == -1) return
        currentPresetIndex = -1
        persistSettings()
    }

    fun initPrefs(context: Context) {
        if (prefs == null) {
            prefs = context.getSharedPreferences("aura_equalizer_settings", Context.MODE_PRIVATE)
            loadSavedSettings()
        }
    }

    private fun loadSavedSettings() {
        prefs?.let { p ->
            isEnabled = p.getBoolean("eq_enabled", true)
            spatial8DEnabledPref = p.getBoolean("spatial_8d_enabled", false)
            // El modo karaoke es un efecto temporal de sesión: nunca se restaura del disco.
            isKaraokeMode = false
            runCatching { p.edit().remove("karaoke_mode_enabled").apply() }
            bassStrength = p.getInt("bass_strength", 400).toShort()
            virtualizerStrength = p.getInt("virtualizer_strength", 300).toShort()
            loudnessGain = p.getInt("loudness_gain", 0)
            for (i in 0 until 10) {
    bandLevels[i] = p.getFloat("band_$i", 0f)
            }
            currentPresetIndex = p.getInt("current_preset", 0)
            currentProfileIndex = p.getInt("current_profile", -1)
            
        }
    }

    private fun persistSettings() {
        prefs?.edit()?.apply {
            putBoolean("eq_enabled", isEnabled)
            putBoolean("spatial_8d_enabled", spatial8DEnabledPref)
            remove("karaoke_mode_enabled")
            putInt("bass_strength", bassStrength.toInt())
            putInt("virtualizer_strength", virtualizerStrength.toInt())
            putInt("loudness_gain", loudnessGain)
            for (i in 0 until 10) {
    putFloat("band_$i", bandLevels[i])
            }
            putInt("current_preset", currentPresetIndex)
            putInt("current_profile", currentProfileIndex)
            putLong("eq_updated_at", System.currentTimeMillis())
            apply()
        }
        CloudSyncEvents.notifyChanged()
    }

    /** Aplica un preset fusionado desde la nube sin re-disparar sincronización. */
    fun applyPresetFromSync(presetIndex: Int, updatedAt: Long) {
        CloudSyncEvents.suppressing {
            if (presetIndex in 0..17) {
                applyPreset(presetIndex)
            }
            prefs?.edit()?.putLong("eq_updated_at", updatedAt)?.apply()
        }
    }

    fun getSyncUpdatedAt(): Long = prefs?.getLong("eq_updated_at", 0L) ?: 0L

    fun currentPresetIndexSafe(): Int = currentPresetIndex.coerceAtLeast(0)

    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        release()

        try {
            equalizer = Equalizer(0, audioSessionId).apply {
                enabled = isEnabled
            }
        } catch (e: Exception) {
            AppLog.e(TAG, "No se pudo inicializar Equalizer en sesión $audioSessionId", e)
            equalizer = null
        }

        try {
            bassBoost = BassBoost(0, audioSessionId).apply {
                enabled = isEnabled
                if (strengthSupported) {
                    setStrength(bassStrength)
                }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "BassBoost no soportado en esta sesión", e)
            bassBoost = null
        }

        try {
            virtualizer = Virtualizer(0, audioSessionId).apply {
                enabled = isEnabled
                if (strengthSupported) {
                    setStrength(effectiveVirtualizerStrength())
                }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Virtualizer no soportado en esta sesión", e)
            virtualizer = null
        }

        try {
            presetReverb = PresetReverb(0, audioSessionId).apply {
                enabled = isEnabled && isSpatial8DEnabled
                if (isSpatial8DEnabled) {
                    preset = 6 // PresetReverb.PRESET_CONCERTHALL (Concert Hall)
                }
            }
        } catch (e: Exception) {
            presetReverb = null
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            try {
                loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply {
                    enabled = isEnabled && effectiveLoudnessGainMb() > 0
                    if (effectiveLoudnessGainMb() > 0) setTargetGain(effectiveLoudnessGainMb())
                }
            } catch (e: Exception) {
                loudnessEnhancer = null
            }
        }

        try {
            applyBandsToHardware()
            applyBassBoostToHardware()
            applyVirtualizerToHardware()
            applyLoudnessToHardware()
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudieron aplicar las bandas al hardware del ecualizador", e)
        }
    }

    fun setEnabled(enable: Boolean) {
        if (isEnabled == enable) return
        isEnabled = enable
        equalizer?.enabled = enable
        bassBoost?.enabled = enable
        virtualizer?.enabled = enable
        presetReverb?.enabled = enable && isSpatial8DEnabled
        loudnessEnhancer?.enabled = enable && effectiveLoudnessGainMb() > 0
        persistSettings()
    }

    /**
     * ReplayGain se aplica como factor de volumen en PlaybackService; aquí solo se
     * reaplica la ganancia real del usuario sin inventar un refuerzo de +300 mB.
     */
    @Suppress("UNUSED_PARAMETER")
    fun setReplayGainEnabled(enabled: Boolean) {
        try {
            applyLoudnessToHardware()
        } catch (e: Exception) {
            AppLog.e(TAG, "No se pudo aplicar la ganancia de reproducción (ReplayGain)", e)
        }
    }

    fun setSpatial8DEnabled(enabled: Boolean) {
        if (spatial8DEnabledPref == enabled) return
        spatial8DEnabledPref = enabled
        try {
            applySpatial8DToHardware(enabled)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo cambiar el modo Spatial 8D del ecualizador", e)
        }
        persistSettings()
    }

    /** Variante temporal (sin persistir) para efectos como Viral Audio. */
    fun setTemporarySpatial8DEnabled(enabled: Boolean) {
        transientSpatial8D = enabled
        try {
            applySpatial8DToHardware(enabled)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo aplicar el Spatial 8D temporal", e)
        }
    }

    fun clearTemporarySpatial8D() {
        if (transientSpatial8D == null) return
        transientSpatial8D = null
        try {
            applySpatial8DToHardware(spatial8DEnabledPref)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo restaurar el Spatial 8D del usuario", e)
        }
    }

    private fun applySpatial8DToHardware(enabled: Boolean) {
        presetReverb?.enabled = isEnabled && enabled
        if (enabled) {
            presetReverb?.preset = 6 // PresetReverb.PRESET_CONCERTHALL (Concert Hall)
            virtualizer?.let {
                try {
                    it.forceVirtualizationMode(Virtualizer.VIRTUALIZATION_MODE_BINAURAL)
                } catch (_: Exception) {}
                if (it.strengthSupported) {
                    it.setStrength(1000.toShort())
                }
                it.enabled = isEnabled
            }
        } else {
            presetReverb?.preset = PresetReverb.PRESET_NONE
            virtualizer?.let {
                if (it.strengthSupported) {
                    it.setStrength(effectiveVirtualizerStrength())
                }
                it.enabled = isEnabled
            }
        }
    }

    /**
     * Modulación dinámica de profundidad y reverberación para Audio Espacial 8D rotativo
     */
    fun updateSpatial8DDynamics(strength: Short) {
        if (!isSpatial8DEnabled) return
        try {
            virtualizer?.let {
                if (it.strengthSupported && it.enabled) {
                    it.setStrength(strength)
                }
            }
        } catch (_: Exception) {}
    }

    fun setKaraokeMode(enabled: Boolean) {
        if (isKaraokeMode == enabled) return
        isKaraokeMode = enabled
        try {
            if (enabled) {
                // DSP Vocal Attenuation curve (temporal, no pisa los ajustes del usuario):
                // Atenúa voz (250Hz - 4kHz), realza graves/agudos y maximiza el virtualizador.
                transientBands = floatArrayOf(
                    5f,    // 31 Hz: sub kick boost
                    5f,    // 62 Hz: bass boost
                    2f,    // 125 Hz: warmth
                    -8f,   // 250 Hz: lower chest voice notch
                    -12f,  // 500 Hz: deep vocal center notch
                    -12f,  // 1 kHz: deep vocal presence notch
                    -10f,  // 2 kHz: vocal harmonic notch
                    -6f,   // 4 kHz: presence attenuation
                    4f,    // 8 kHz: crisp percussion/instruments
                    5f     // 16 kHz: airy brilliance
                )
                transientVirtualizer = 1000
            } else {
                transientBands = null
                transientVirtualizer = null
            }
            applyBandsToHardware()
            applyVirtualizerToHardware()
            applyBassBoostToHardware()
        } catch (e: Exception) {
            AppLog.e(TAG, "No se pudo cambiar el modo Karaoke del ecualizador", e)
        }
        // Efecto temporal de sesión: no se persiste en SharedPreferences.
    }

    fun setBandLevel(bandIndex: Int, levelDb: Float) {
        if (bandIndex in 0 until 10) {
            val clamped = levelDb.coerceIn(-12f, 12f)
            if (bandLevels[bandIndex] == clamped && currentPresetIndex == -1) return
            bandLevels[bandIndex] = clamped
            currentPresetIndex = -1
            applyBandsToHardware()
            persistSettings()
        }
    }

    private fun applyBandsToHardware() {
        val eq = equalizer ?: return
        val hwBands = eq.numberOfBands.toInt()
        val range = eq.bandLevelRange // in millibels, e.g. -1500 to +1500
        val minMb = range[0]
        val maxMb = range[1]

        val activeBands = transientBands ?: bandLevels
        if (hwBands >= 10) {
            // Direct 1-to-1 mapping
            for (i in 0 until 10.coerceAtMost(hwBands)) {
                val mb = (activeBands[i] * 100).toInt().coerceIn(minMb.toInt(), maxMb.toInt()).toShort()
                try {
                    eq.setBandLevel(i.toShort(), mb)
                } catch (e: Exception) {
                    AppLog.e(TAG, "No se pudo aplicar la banda del ecualizador", e)
                }
            }
        } else if (hwBands > 0) {
            // Map 10 bands down into available hardware bands (typically 5)
            for (hw in 0 until hwBands) {
                // Map hw index (0..hwBands-1) to virtual range
                val startV = (hw * 10) / hwBands
                val endV = (((hw + 1) * 10) / hwBands).coerceAtMost(10)
                var avg = 0f
                var count = 0
                for (v in startV until endV) {
                    avg += activeBands[v]
                    count++
                }
                if (count > 0) avg /= count
                val mb = (avg * 100).toInt().coerceIn(minMb.toInt(), maxMb.toInt()).toShort()
                try {
                    eq.setBandLevel(hw.toShort(), mb)
                } catch (e: Exception) {
                    AppLog.e(TAG, "No se pudo aplicar la banda mapeada del ecualizador", e)
                }
            }
        }
    }

    private fun effectiveBassStrength(): Short = transientBass ?: bassStrength

    private fun effectiveVirtualizerStrength(): Short = when {
        isKaraokeMode || isSpatial8DEnabled -> 1000
        else -> transientVirtualizer ?: virtualizerStrength
    }

    private fun effectiveLoudnessGainMb(): Int = (transientLoudnessGainMb ?: loudnessGain).coerceIn(0, 1000)

    private fun applyBassBoostToHardware() {
        try {
            if (bassBoost?.strengthSupported == true) {
                bassBoost?.setStrength(effectiveBassStrength())
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo aplicar la intensidad de graves", e)
        }
    }

    private fun applyVirtualizerToHardware() {
        try {
            if (virtualizer?.strengthSupported == true) {
                virtualizer?.setStrength(effectiveVirtualizerStrength())
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo aplicar la intensidad del virtualizador", e)
        }
    }

    private fun applyLoudnessToHardware() {
        try {
            val gain = effectiveLoudnessGainMb()
            if (gain > 0) loudnessEnhancer?.setTargetGain(gain)
            loudnessEnhancer?.enabled = isEnabled && gain > 0
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo aplicar la sonoridad (Loudness Enhancer)", e)
        }
    }

    fun setBassBoostStrength(strength: Short) {
        val clamped = strength.coerceIn(0, 1000)
        if (bassStrength == clamped) return
        bassStrength = clamped
        applyBassBoostToHardware()
        persistSettings()
    }

    /** Graves temporales (sin persistir) para efectos como Viral Audio. */
    fun setTemporaryBassBoostStrength(strength: Short) {
        transientBass = strength.coerceIn(0, 1000)
        applyBassBoostToHardware()
    }

    fun clearTemporaryBassBoost() {
        if (transientBass == null) return
        transientBass = null
        applyBassBoostToHardware()
    }

    fun setVirtualizerStrength(strength: Short) {
        val clamped = strength.coerceIn(0, 1000)
        if (virtualizerStrength == clamped) return
        virtualizerStrength = clamped
        applyVirtualizerToHardware()
        persistSettings()
    }

    fun setLoudnessGain(gainMb: Int) {
        val clamped = gainMb.coerceIn(0, 1000)
        if (loudnessGain == clamped) return run { applyLoudnessToHardware() }
        loudnessGain = clamped
        applyLoudnessToHardware()
        persistSettings()
    }

    /** Ganancia de sonoridad temporal (p. ej. Loudness Normalizer) sin tocar el preset del usuario. */
    fun setTemporaryLoudnessGain(gainMb: Int?) {
        transientLoudnessGainMb = gainMb?.coerceIn(0, 1000)
        applyLoudnessToHardware()
    }

    fun applyPreset(presetIndex: Int) {
        when (presetIndex) {
            0 -> { // Flat
                for (i in 0 until 10) bandLevels[i] = 0f
                bassStrength = 0
                virtualizerStrength = 0
                loudnessGain = 0
            }
            1 -> { // Cyber Bass
                val preset = floatArrayOf(8f, 7f, 5f, 3f, 1f, 0f, 1f, 2f, 3f, 4f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 800
                virtualizerStrength = 400
                loudnessGain = 200
            }
            2 -> { // Vocal Glow
                val preset = floatArrayOf(-2f, -1f, 1f, 4f, 7f, 6f, 5f, 3f, 2f, 1f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 200
                virtualizerStrength = 500
                loudnessGain = 100
            }
            3 -> { // Neon Pop
                val preset = floatArrayOf(4f, 3f, 2f, 1f, 3f, 5f, 6f, 5f, 4f, 3f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 500
                virtualizerStrength = 600
                loudnessGain = 150
            }
            4 -> { // Rock Velvet
                val preset = floatArrayOf(7f, 5f, 3f, -1f, -2f, 1f, 4f, 6f, 7f, 8f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 600
                virtualizerStrength = 300
                loudnessGain = 250
            }
            5 -> { // Lo-Fi Lounge
                val preset = floatArrayOf(5f, 4f, 3f, 1f, 0f, -1f, -2f, -3f, -4f, -5f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 400
                virtualizerStrength = 200
                loudnessGain = 0
            }
            6 -> { // Electronic
                val preset = floatArrayOf(7f, 6f, 2f, 0f, -1f, 2f, 4f, 6f, 8f, 8f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 750
                virtualizerStrength = 700
                loudnessGain = 300
            }
            7 -> { // Audiophile Hi-Fi
                val preset = floatArrayOf(2f, 1f, 0f, 0f, 1f, 2f, 2f, 3f, 3f, 4f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 300
                virtualizerStrength = 400
                loudnessGain = 100
            }
            8 -> { // AirPods / AirPods Pro
                val preset = floatArrayOf(4f, 3f, 2f, 0f, -1f, 1f, 2f, 3f, 4f, 5f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 450
                virtualizerStrength = 550
                loudnessGain = 150
            }
            9 -> { // Sony WH/WF-1000XM4 & XM5
                val preset = floatArrayOf(5f, 4f, 1f, -2f, -1f, 2f, 3f, 4f, 5f, 6f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 600
                virtualizerStrength = 650
                loudnessGain = 200
            }
            10 -> { // Samsung Galaxy Buds
                val preset = floatArrayOf(3f, 2f, 1f, 1f, 0f, 1f, 2f, 3f, 4f, 4f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 400
                virtualizerStrength = 500
                loudnessGain = 120
            }
            11 -> { // JBL Tune Series
                val preset = floatArrayOf(6f, 5f, 2f, 0f, -1f, 1f, 3f, 5f, 6f, 7f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 650
                virtualizerStrength = 550
                loudnessGain = 220
            }
            12 -> { // Monitores In-Ear (KZ / IEM Studio)
                val preset = floatArrayOf(1f, 1f, 0f, -1f, 0f, 1f, 1f, 2f, 2f, 3f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 250
                virtualizerStrength = 750
                loudnessGain = 50
            }
            13 -> { // Beats Studio & Solo
                val preset = floatArrayOf(7f, 6f, 3f, 0f, -1f, 1f, 3f, 4f, 6f, 7f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 700
                virtualizerStrength = 500
                loudnessGain = 200
            }
            14 -> { // Sennheiser Momentum / HD
                val preset = floatArrayOf(3f, 2f, 1f, 0f, 1f, 2f, 3f, 4f, 5f, 6f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 350
                virtualizerStrength = 600
                loudnessGain = 100
            }
            15 -> { // Altavoz Bluetooth Portátil (Party Boost)
                val preset = floatArrayOf(6f, 5f, 4f, 2f, 1f, 2f, 4f, 5f, 7f, 8f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 750
                virtualizerStrength = 400
                loudnessGain = 350
            }
            16 -> { // Moondrop / Audiophile Harman Target
                val preset = floatArrayOf(2f, 1f, 0f, 0f, 1f, 2f, 3f, 4f, 4f, 5f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 300
                virtualizerStrength = 650
                loudnessGain = 80
            }
            17 -> { // Audio-Technica ATH-M50x Studio Reference
                val preset = floatArrayOf(3f, 2f, 0f, -1f, 0f, 1f, 2f, 3f, 3f, 4f)
                System.arraycopy(preset, 0, bandLevels, 0, 10)
                bassStrength = 400
                virtualizerStrength = 500
                loudnessGain = 100
            }
        }
        currentPresetIndex = presetIndex
        applyBandsToHardware()
        applyBassBoostToHardware()
        applyVirtualizerToHardware()
        applyLoudnessToHardware()
        persistSettings()
    }

    fun applyGenrePreset(genreName: String) {
        when {
            genreName.contains("Urbano", ignoreCase = true) -> applyPreset(1) // Cyber Bass
            genreName.contains("Rock", ignoreCase = true) -> applyPreset(4) // Rock Velvet
            genreName.contains("Electro", ignoreCase = true) -> applyPreset(6) // Electronic
            genreName.contains("Acústico", ignoreCase = true) || genreName.contains("Acoustic", ignoreCase = true) -> applyPreset(7) // Audiophile Hi-Fi
            genreName.contains("Pop", ignoreCase = true) -> applyPreset(3) // Neon Pop
            else -> applyPreset(0) // Flat
        }
    }


    fun release() {
        try { equalizer?.release() } catch (e: Exception) { AppLog.d(TAG, "Error liberando equalizer", e) }
        try { bassBoost?.release() } catch (e: Exception) { AppLog.d(TAG, "Error liberando bassBoost", e) }
        try { virtualizer?.release() } catch (e: Exception) { AppLog.d(TAG, "Error liberando virtualizer", e) }
        try { loudnessEnhancer?.release() } catch (e: Exception) { AppLog.d(TAG, "Error liberando loudnessEnhancer", e) }
        try { presetReverb?.release() } catch (e: Exception) { AppLog.d(TAG, "Error liberando presetReverb", e) }
        presetReverb = null
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudnessEnhancer = null
    }
}
