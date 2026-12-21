package com.auraplayer.audio

import kotlin.math.pow

/**
 * Lógica pura del pulido de reproducción (Part 4):
 * - Crossfade corto configurable 0–3 s (por defecto 1 s) + gapless cuando está desactivado.
 * - Combinación limpia de fade de Sleep Timer, pausa manual y audio espacial.
 * - ReplayGain por etiquetas (`replaygain_track_gain`) con fallback seguro (ganancia 1.0).
 */
object PlaybackPolishLogic {
    const val DEFAULT_CROSSFADE_SECONDS = 1
    const val MIN_CROSSFADE_SECONDS = 0
    const val MAX_CROSSFADE_SECONDS = 3
    const val MIN_GAIN_DB = -15f
    const val MAX_GAIN_DB = 15f
    const val MIN_LINEAR_GAIN = 0.25f
    const val MAX_LINEAR_GAIN = 4.0f
    const val REPLAYGAIN_TAG_KEYS = "replaygain_track_gain,REPLAYGAIN_TRACK_GAIN,replaygain_album_gain,REPLAYGAIN_ALBUM_GAIN"

    fun normalizeCrossfadeSeconds(value: Int): Int =
        value.coerceIn(MIN_CROSSFADE_SECONDS, MAX_CROSSFADE_SECONDS)

    /** Gapless activo cuando el crossfade está en 0 s (Media3/ExoPlayer hace transiciones sin hueco). */
    fun shouldUseGapless(crossfadeSeconds: Int): Boolean =
        normalizeCrossfadeSeconds(crossfadeSeconds) == 0

    fun shouldApplyCrossfade(
        crossfadeSeconds: Int,
        durationMs: Long,
        repeatOne: Boolean,
        hasNext: Boolean,
        nextIndexDiffers: Boolean,
        sleepEndOfTrackActive: Boolean
    ): Boolean {
        val sec = normalizeCrossfadeSeconds(crossfadeSeconds)
        if (sec <= 0) return false
        if (sleepEndOfTrackActive) return false
        if (durationMs <= 15_000L) return false
        if (repeatOne) return false
        if (!hasNext || !nextIndexDiffers) return false
        return true
    }

    /**
     * Factor de volumen efectivo combinando audio espacial, fade del Sleep Timer y
     * ReplayGain. La pausa manual restaura el volumen base (sin fade de sueño).
     */
    fun effectiveVolumeFactor(
        spatialFactor: Float,
        sleepFade: Float,
        replayGainFactor: Float = 1f,
        manuallyPaused: Boolean = false
    ): Float {
        if (manuallyPaused) return 1f
        val s = spatialFactor.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
        val f = sleepFade.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
        val rg = replayGainFactor.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
        return (s * f * rg).coerceIn(0f, 1f)
    }

    /** Parsea etiquetas tipo "-3.5 dB", "+2.1 dB" o "-4.25" a dB; null si no es válida. */
    fun parseReplayGainDb(raw: String?): Float? {
        val text = raw?.trim()?.removeSuffix("dB")?.removeSuffix("db")?.removeSuffix("DB")?.trim()
            ?: return null
        if (text.isBlank()) return null
        val normalized = text.replace('−', '-').replace(',', '.').removePrefix("+")
        val value = normalized.toFloatOrNull() ?: return null
        if (!value.isFinite()) return null
        return value.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
    }

    /**
     * Convierte dB de ReplayGain en ganancia lineal segura.
     * Si no hay etiqueta, está desactivado o el valor es inválido devuelve [fallback] (1f).
     */
    fun replayGainLinearGain(
        trackGainDb: Float?,
        enabled: Boolean = true,
        fallback: Float = 1f
    ): Float {
        if (!enabled) return fallback.coerceIn(MIN_LINEAR_GAIN, MAX_LINEAR_GAIN)
        val db = trackGainDb?.takeIf { it.isFinite() }?.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB) ?: return fallback
        val linear = 10.0.pow(db / 20.0).toFloat()
        return linear.coerceIn(MIN_LINEAR_GAIN, MAX_LINEAR_GAIN)
    }

    /** Busca la primera etiqueta ReplayGain disponible en el mapa de extras. */
    fun replayGainDbFromTags(tags: Map<String, String>?): Float? {
        if (tags.isNullOrEmpty()) return null
        for ((key, value) in tags) {
            if (key.equals("replaygain_track_gain", ignoreCase = true) ||
                key.equals("replaygain_album_gain", ignoreCase = true)
            ) {
                parseReplayGainDb(value)?.let { return it }
            }
        }
        return null
    }
}
