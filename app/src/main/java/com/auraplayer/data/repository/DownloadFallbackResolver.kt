package com.auraplayer.data.repository

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.util.AppLog
import kotlinx.coroutines.CancellationException

/** Resultado de la cadena de fallback de descarga con la fuente registrada. */
internal data class FallbackAudio(
    val url: String,
    val source: String
)

/**
 * Cadena de fallback de descargas cuando YouTube está bloqueado o no resuelve stream:
 * 1) Fuentes abiertas completas (Audius → Archive), 2) Jamendo, 3) ccMixter,
 * 4) preview oficial de Deezer (30s). Cada paso respeta SourceChainConfig y
 * registra la fuente usada; los proveedores son inyectables para pruebas JVM.
 */
internal class DownloadFallbackResolver(
    private val openTrackProvider: suspend (String, String) -> OnlineTrack?,
    private val jamendoProvider: suspend (String, String) -> OnlineTrack?,
    private val ccMixterProvider: suspend (String, String) -> OnlineTrack?,
    private val deezerPreviewProvider: (String, String) -> String?,
    private val tag: String = "DownloadEngine"
) {
    suspend fun resolve(artist: String, title: String): FallbackAudio? {
        // 1. Fuentes abiertas completas: Audius (descargable) e Internet Archive
        try {
            val openTrack = openTrackProvider(artist, title)
            if (openTrack != null && openTrack.audioUrl.isNotBlank()) {
                AppLog.d(tag, "Alternativa abierta encontrada (${openTrack.source})")
                val source = SourceChainConfig.detectSourceForUrl(openTrack.audioUrl, openTrack.source)
                SourceChainConfig.recordSourceUsed(source)
                return FallbackAudio(url = openTrack.audioUrl, source = source)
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
                if (jamendoTrack != null && jamendoTrack.effectiveDownloadable && jamendoTrack.audioUrl.isNotBlank()) {
                    AppLog.d(tag, "Alternativa Jamendo encontrada")
                    SourceChainConfig.recordSourceUsed("Jamendo")
                    return FallbackAudio(url = jamendoTrack.audioUrl, source = "Jamendo")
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
                if (ccTrack != null && ccTrack.effectiveDownloadable && ccTrack.audioUrl.isNotBlank()) {
                    AppLog.d(tag, "Alternativa ccMixter encontrada")
                    SourceChainConfig.recordSourceUsed("ccMixter")
                    return FallbackAudio(url = ccTrack.audioUrl, source = "ccMixter")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(tag, "No se pudo buscar alternativa en ccMixter: ${e.message}")
            }
        }

        // 4. Último recurso: preview oficial de Deezer (30s)
        if (SourceChainConfig.isEnabled("Deezer") && !SourceChainConfig.isInCooldown("Deezer")) {
            try {
                val preview = deezerPreviewProvider(artist, title)
                if (!preview.isNullOrBlank()) {
                    SourceChainConfig.recordSourceUsed("Deezer")
                    return FallbackAudio(url = preview, source = "Deezer")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(tag, "No se pudo buscar una URL de audio alternativa en Deezer", e)
            }
        }
        return null
    }
}
