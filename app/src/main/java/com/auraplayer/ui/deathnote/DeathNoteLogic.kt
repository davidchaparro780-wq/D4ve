package com.auraplayer.ui.deathnote

import com.auraplayer.data.model.TrackMetadata
import com.auraplayer.data.model.sourceDisplayName
import com.auraplayer.ui.viewmodel.PlayerEvent

/** Flags visuales resueltos para el modo L vs. el modo Luz por defecto. */
data class DeathNoteVisualFlags(
    val accentArgb: Long,
    val showRedSeal: Boolean,
    val showRedAura: Boolean,
    val showHexOverlay: Boolean,
    val forceMonochrome: Boolean,
    val grayscaleContrast: Float
)

/** Estado puro de la línea de muerte de 40 segundos. */
data class DeathTimerVisualState(
    val visible: Boolean,
    val secondsRemaining: Int,
    val label: String?,
    val sealed: Boolean
)

/** Especificación pura de la bienvenida de creador (para test y UI). */
data class CreatorWelcomeSpec(
    val show: Boolean,
    val totalDurationMs: Long,
    val blinkDurationMs: Long,
    val opacityOnly: Boolean
)

/**
 * Lógica pura de Phase 3 (Death Note) sin dependencias de Android/Compose,
 * testeable en JVM y compartida por todas las pantallas.
 */
object DeathNoteLogic {
    const val FORTY_SECONDS_MS: Long = 40_000L
    const val DEATH_TIMER_PULSE_MS: Long = 400L
    const val CREATOR_WELCOME_TOTAL_MS: Long = 1_100L
    const val CREATOR_WELCOME_BLINK_MS: Long = 300L
    const val CREATOR_WELCOME_REDUCED_MS: Long = 500L
    const val GLYPH_RAIN_MS: Long = 1_200L
    const val HUD_TYPEWRITER_MS: Long = 500L
    const val PANEL_ENTRANCE_MS: Long = 320L
    const val CREATOR_BADGE_PULSE_MS: Long = 3_000L
    const val SCANLINE_DRIFT_MS: Long = 2_000L
    const val DATA_SWEEP_PERIOD_MS: Long = 17_000L

    const val ACCENT_RED_ARGB: Long = 0xFFB31217L
    const val ACCENT_TEAL_ARGB: Long = 0xFF2A9D8FL

    const val CREATOR_WELCOME_TEXT: String = "BIENVENIDO, CREADOR OFICIAL"
    const val CREATOR_SPLASH_TEXT: String = "Creador Oficial"
    const val SEAL_LABEL: String = "JUDGED"
    const val EMPTY_STATE_TEXT: String = "// SIN RESULTADOS — FUENTES EN COOLDOWN"

    // ------------------------------------------------------------------
    // Shinigami Eyes
    // ------------------------------------------------------------------

    /** Creador: activado por defecto. No creador: desactivado salvo toggle manual. */
    fun resolveShinigamiEyes(preference: Boolean?, isCreator: Boolean): Boolean =
        preference ?: isCreator

    /**
     * Metadatos técnicos que Shinigami Eyes expone en filas / Now Playing.
     * Vacío cuando el toggle está apagado.
     */
    fun shinigamiMetadataLines(metadata: TrackMetadata?, enabled: Boolean): List<Pair<String, String>> {
        if (!enabled || metadata == null) return emptyList()
        val realSource = metadata.realSourceName.ifBlank {
            sourceDisplayName(metadata.source).lowercase()
        }
        val bitrate = if (metadata.bitrateKbps > 0) "${metadata.bitrateKbps} kbps" else "— kbps"
        val format = metadata.format.ifBlank { "—" }.uppercase()
        return listOf(
            "REAL_SOURCE" to realSource,
            "BITRATE" to bitrate,
            "FORMAT" to format,
            "IS_PREVIEW" to metadata.isPreview.toString(),
            "IS_DOWNLOADABLE" to metadata.isDownloadable.toString(),
            "RAW_TRACK_ID" to metadata.rawTrackId.ifBlank { metadata.id.ifBlank { "—" } }
        )
    }

    // ------------------------------------------------------------------
    // Regla de 40 segundos / línea de muerte
    // ------------------------------------------------------------------

    /** Segundos restantes del contrato de 40s, redondeando hacia arriba (40 -> 0). */
    fun deathSecondsRemaining(positionMs: Long): Int {
        val remainingMs = (FORTY_SECONDS_MS - positionMs.coerceAtLeast(0L)).coerceAtLeast(0L)
        return ((remainingMs + 999L) / 1000L).toInt().coerceIn(0, 40)
    }

    fun deathTimerState(positionMs: Long, fortySecondMarkReached: Boolean): DeathTimerVisualState {
        if (fortySecondMarkReached) {
            return DeathTimerVisualState(
                visible = false,
                secondsRemaining = 0,
                label = "SELLADO",
                sealed = true
            )
        }
        val seconds = deathSecondsRemaining(positionMs)
        return DeathTimerVisualState(
            visible = true,
            secondsRemaining = seconds,
            label = "TIEMPO DE MUERTE: ${seconds.toString().padStart(2, '0')}s",
            sealed = false
        )
    }

    /** Texto mostrado al recibir SkipBeforeFortySeconds (usa la posición donde se saltó). */
    fun skipEventTimerText(event: PlayerEvent.SkipBeforeFortySeconds): String =
        "TIEMPO DE MUERTE: ${deathSecondsRemaining(event.positionMs).toString().padStart(2, '0')}s"

    /** Con reduced motion el pulso es solo opacidad (sin escala). */
    fun deathPulseScale(reducedMotion: Boolean, pulseAlpha: Float): Float =
        if (reducedMotion) 1f else 1f + (pulseAlpha.coerceIn(0f, 1f) * 0.6f)

    // ------------------------------------------------------------------
    // Carátula oculta (máscara L) y modo L
    // ------------------------------------------------------------------

    /**
     * Fracción de carátula revelada para UI. Con reduced motion se muestra la
     * carátula completa de inmediato (fallback accesible).
     */
    fun resolveArtRevealFraction(trackArtRevealFraction: Float, reducedMotion: Boolean): Float =
        if (reducedMotion) 1f else trackArtRevealFraction.coerceIn(0f, 1f)

    fun visualFlags(lMode: Boolean): DeathNoteVisualFlags =
        if (lMode) {
            DeathNoteVisualFlags(
                accentArgb = ACCENT_TEAL_ARGB,
                showRedSeal = false,
                showRedAura = false,
                showHexOverlay = true,
                forceMonochrome = true,
                grayscaleContrast = 1.3f
            )
        } else {
            DeathNoteVisualFlags(
                accentArgb = ACCENT_RED_ARGB,
                showRedSeal = true,
                showRedAura = true,
                showHexOverlay = false,
                forceMonochrome = true,
                grayscaleContrast = 1.2f
            )
        }

    /** El sello rojo se oculta en modo L; el estado juzgado subyacente no cambia. */
    fun sealVisible(judged: Boolean, lMode: Boolean): Boolean = judged && !lMode

    /** Guardar en favoritos marca como juzgado; perder favorito no borra el juicio. */
    fun judgedAfterFavorite(currentJudged: Boolean, becomingFavorite: Boolean): Boolean =
        currentJudged || becomingFavorite

    // ------------------------------------------------------------------
    // Bienvenida de creador y lluvia de glifos
    // ------------------------------------------------------------------

    fun shouldShowCreatorWelcome(
        isCreator: Boolean,
        lastWelcomeDay: String?,
        todayKey: String
    ): Boolean = isCreator && lastWelcomeDay != todayKey

    fun creatorWelcomeSpec(
        isCreator: Boolean,
        lastWelcomeDay: String?,
        todayKey: String,
        reducedMotion: Boolean
    ): CreatorWelcomeSpec {
        val show = shouldShowCreatorWelcome(isCreator, lastWelcomeDay, todayKey)
        if (!show) return CreatorWelcomeSpec(false, 0L, 0L, true)
        return if (reducedMotion) {
            CreatorWelcomeSpec(
                show = true,
                totalDurationMs = CREATOR_WELCOME_REDUCED_MS,
                blinkDurationMs = 0L,
                opacityOnly = true
            )
        } else {
            CreatorWelcomeSpec(
                show = true,
                totalDurationMs = CREATOR_WELCOME_TOTAL_MS,
                blinkDurationMs = CREATOR_WELCOME_BLINK_MS,
                opacityOnly = false
            )
        }
    }

    /** Lluvia de glifos en bordes: 1.2s, alpha 0.08, nunca con reduced motion. */
    fun glyphRainAlpha(progress: Float, reducedMotion: Boolean): Float {
        if (reducedMotion || progress <= 0f || progress >= 1f) return 0f
        val envelope = when {
            progress < 0.15f -> progress / 0.15f
            progress > 0.8f -> (1f - progress) / 0.2f
            else -> 1f
        }.coerceIn(0f, 1f)
        return 0.08f * envelope
    }

    fun glyphRainActive(reducedMotion: Boolean, isStartingUp: Boolean): Boolean =
        isStartingUp && !reducedMotion
}
