package com.auraplayer.data.repository

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.model.inferIsPreview
import com.auraplayer.data.model.isPreviewAudioUrl
import com.auraplayer.util.AppLog
import kotlinx.coroutines.CancellationException

/** Resultado de la cadena de fallback de descarga con la fuente registrada. */
internal data class FallbackAudio(
    val url: String,
    val source: String
)

/**
 * Cadena de fallback de descargas cuando YouTube está bloqueado o no resuelve stream:
 * 1) Fuentes abiertas completas (Audius → Archive), 2) Jamendo, 3) ccMixter.
 * Solo devuelve pistas completas y descargables: los previews de Deezer (30s) son
 * exclusivamente para reproducción y nunca se aceptan como canción completa.
 * Cada paso respeta SourceChainConfig y registra la fuente usada; los proveedores
 * son inyectables para pruebas JVM.
 */
internal class DownloadFallbackResolver(
    private val openTrackProvider: suspend (String, String) -> OnlineTrack?,
    private val jamendoProvider: suspend (String, String) -> OnlineTrack?,
    private val ccMixterProvider: suspend (String, String) -> OnlineTrack?,
    private val tag: String = "DownloadEngine"
) {
    private fun isFullDownloadable(track: OnlineTrack?): Boolean {
        if (track == null || track.audioUrl.isBlank()) return false
        if (!track.effectiveDownloadable) return false
        if (track.source.contains("Deezer", ignoreCase = true)) return false
        if (track.realSourceName.contains("deezer", ignoreCase = true)) return false
        if (isPreviewAudioUrl(track.audioUrl)) return false
        if (inferIsPreview(track.format, track.source, track.audioUrl)) return false
        return true
    }

    suspend fun resolve(artist: String, title: String): FallbackAudio? {
        // 1. Fuentes abiertas completas: Audius (descargable) e Internet Archive
        try {
            val openTrack = openTrackProvider(artist, title)
            if (isFullDownloadable(openTrack)) {
                val track = openTrack!!
                if (TrackMatchPolicy.matches(track.title, track.artist, title, artist)) {
                    AppLog.d(tag, "Alternativa abierta encontrada (${track.source})")
                    val source = SourceChainConfig.detectSourceForUrl(track.audioUrl, track.source)
                    SourceChainConfig.recordSourceUsed(source)
                    return FallbackAudio(url = track.audioUrl, source = source)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(tag, "No se pudo buscar alternativa abierta (Audius/Archive): ${e.message}")
        }

        // 2. Jamendo (MP3 completo Creative Commons)
        if (SourceChainConfig.isEnabled("Jamendo") && !SourceChainConfig.isInCooldown("Jamendo")) {
            try {
                val jamendoTrack = jamendoProvider(artist, title)
                if (isFullDownloadable(jamendoTrack)) {
                    val track = jamendoTrack!!
                    if (TrackMatchPolicy.matches(track.title, track.artist, title, artist)) {
                        AppLog.d(tag, "Alternativa Jamendo encontrada")
                        SourceChainConfig.recordSourceUsed("Jamendo")
                        return FallbackAudio(url = track.audioUrl, source = "Jamendo")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(tag, "No se pudo buscar alternativa en Jamendo: ${e.message}")
            }
        }

        // 3. ccMixter (MP3 completo Creative Commons, requiere Referer manejado en performDownload)
        if (SourceChainConfig.isEnabled("ccMixter") && !SourceChainConfig.isInCooldown("ccMixter")) {
            try {
                val ccTrack = ccMixterProvider(artist, title)
                if (isFullDownloadable(ccTrack)) {
                    val track = ccTrack!!
                    if (TrackMatchPolicy.matches(track.title, track.artist, title, artist)) {
                        AppLog.d(tag, "Alternativa ccMixter encontrada")
                        SourceChainConfig.recordSourceUsed("ccMixter")
                        return FallbackAudio(url = track.audioUrl, source = "ccMixter")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(tag, "No se pudo buscar alternativa en ccMixter: ${e.message}")
            }
        }

        // Los previews de Deezer (30s) nunca son un fallback de descarga completa.
        return null
    }
}
