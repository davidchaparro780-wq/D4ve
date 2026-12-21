package com.auraplayer.widget

import com.auraplayer.audio.SleepTimerLogic

/**
 * Estado puro del widget de escritorio Death Note HUD.
 * Sin dependencias Android para poder probarse en JVM.
 */
enum class WidgetPlayPauseIcon { PLAY, PAUSE }

data class WidgetDisplayState(
    val title: String,
    val artist: String,
    val isEmpty: Boolean,
    val playPauseIcon: WidgetPlayPauseIcon,
    val countdownLabel: String?,
    val showCountdown: Boolean
)

object WidgetStateMapper {
    const val EMPTY_TITLE = "// SIN REPRODUCCIÓN"
    const val EMPTY_ARTIST = "DaVE Player"
    const val END_OF_TRACK_LABEL = "HORA DE MUERTE // FIN DE PISTA"

    fun map(
        songTitle: String?,
        songArtist: String?,
        isPlaying: Boolean,
        timedDeadlineMs: Long = 0L,
        endOfTrackActive: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): WidgetDisplayState {
        val title = songTitle?.trim().orEmpty()
        val artist = songArtist?.trim().orEmpty()
        val empty = title.isBlank()
        val countdown = when {
            timedDeadlineMs > nowMs -> SleepTimerLogic.hudLabel(timedDeadlineMs - nowMs)
            endOfTrackActive -> END_OF_TRACK_LABEL
            else -> null
        }
        return WidgetDisplayState(
            title = if (empty) EMPTY_TITLE else title,
            artist = if (empty) EMPTY_ARTIST else artist.ifBlank { "Artista desconocido" },
            isEmpty = empty,
            playPauseIcon = if (!empty && isPlaying) WidgetPlayPauseIcon.PAUSE else WidgetPlayPauseIcon.PLAY,
            countdownLabel = countdown,
            showCountdown = countdown != null
        )
    }
}

/**
 * Lógica pura del Quick Settings Tile: alterna el temporizador "Hora de Muerte"
 * (15 minutos) o lo cancela si ya está activo.
 */
enum class TileAction { START_SLEEP_15, CANCEL_SLEEP }

data class TileDisplayState(
    val active: Boolean,
    val label: String,
    val subtitle: String,
    val action: TileAction
)

object TileStateMapper {
    const val START_LABEL = "Hora de Muerte"
    const val ACTIVE_PREFIX = "Hora de Muerte"

    fun map(
        timedDeadlineMs: Long = 0L,
        endOfTrackActive: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): TileDisplayState {
        val remaining = timedDeadlineMs - nowMs
        return when {
            remaining > 0L -> TileDisplayState(
                active = true,
                label = "$ACTIVE_PREFIX ${SleepTimerLogic.formatMmSs(remaining)}",
                subtitle = "Toca para cancelar",
                action = TileAction.CANCEL_SLEEP
            )
            endOfTrackActive -> TileDisplayState(
                active = true,
                label = "$ACTIVE_PREFIX · FIN",
                subtitle = "Toca para cancelar",
                action = TileAction.CANCEL_SLEEP
            )
            else -> TileDisplayState(
                active = false,
                label = START_LABEL,
                subtitle = "Toca para 15 min",
                action = TileAction.START_SLEEP_15
            )
        }
    }
}
