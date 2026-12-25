package com.auraplayer.data.model

import java.util.Locale

data class OnlineTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Int,
    val audioUrl: String,
    val coverUrl: String,
    val format: String = "MP3",
    val bitrateKbps: Int = 320,
    val license: String = "Open / CC",
    val source: String = "Jamendo", // "Jamendo", "Deezer", "Archive", "TikTok"
    val isDownloadable: Boolean = true,
    /** Fuente real canónica: audius, archive, ccmixter, youtube, jamendo, soulseek, deezer-preview. */
    val realSourceName: String = normalizeRealSourceName(source, audioUrl),
    /** Identificador crudo original dentro de la fuente (videoId, uploadId, identifier...). */
    val rawTrackId: String = id,
    /** URL de streaming efectiva (puede resolverse distinto a [audioUrl] en algunos proveedores). */
    val streamUrl: String = audioUrl,
    /** True si la pista es un preview corto (Deezer 30s, etc.). */
    val isPreview: Boolean = inferIsPreview(format, source, audioUrl),
    /** Formato de audio normalizado como extensión (mp3, m4a, flac...). */
    val audioFormat: String = inferAudioFormat(format, audioUrl)
) {
    /**
     * Descarga efectiva: un preview (Deezer 30s, etc.) nunca puede descargarse,
     * aunque la fuente haya marcado [isDownloadable] por defecto.
     */
    val effectiveDownloadable: Boolean
        get() = isDownloadable && !isPreview

    val durationFormatted: String
        get() {
            if (durationSec <= 0) return "--:--"
            val minutes = durationSec / 60
            val seconds = durationSec % 60
            return String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }

    /** MIME type derivado del formato de audio. */
    val mimeType: String
        get() = mimeTypeForAudioFormat(audioFormat)
}
