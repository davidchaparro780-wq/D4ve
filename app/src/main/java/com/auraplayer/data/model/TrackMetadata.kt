package com.auraplayer.data.model

/**
 * Normaliza la fuente real de una pista a uno de los identificadores estables
 * usados por la cadena de fuentes y los hooks de Phase 3:
 * "youtube", "audius", "archive", "jamendo", "soulseek", "ccmixter",
 * "deezer-preview" (y "local"/"radio" para contenido no online de la cadena).
 */
fun normalizeRealSourceName(source: String, audioUrl: String = ""): String {
    val s = source.trim().lowercase()
    val url = audioUrl.trim().lowercase()
    return when {
        s.contains("youtubemusic") || s.contains("youtube music") ||
            url.contains("music.youtube.com") -> "youtubemusic"
        s.contains("youtube") || url.contains("youtube.com") || url.contains("youtu.be") ||
            url.contains("googlevideo") -> "youtube"
        s.contains("audius") || url.contains("audius.co") || url.contains("api.audius") -> "audius"
        s.contains("archive") || url.contains("archive.org") -> "archive"
        s.contains("ccmixter") || url.contains("ccmixter.org") -> "ccmixter"
        s.contains("jamendo") || url.contains("jamendo.com") -> "jamendo"
        s.contains("soulseek") || s.contains("slsk") || url.startsWith("slsk://") ||
            url.startsWith("slskd://") -> "soulseek"
        s.contains("deezer") || s.contains("tiktok") || url.contains("deezer.com") ||
            url.contains("dzcdn.net") -> "deezer-preview"
        s.contains("radio") -> "radio"
        s.contains("local") -> "local"
        s.isNotBlank() -> s
        url.startsWith("content://") || url.startsWith("file://") || url.startsWith("/") -> "local"
        else -> "local"
    }
}

/** Etiqueta legible de UI para un [realSourceName] canónico. */
fun sourceDisplayName(realSourceName: String): String = when (realSourceName) {
    "youtube" -> "YouTube"
    "youtubemusic" -> "YouTube Music"
    "audius" -> "Audius"
    "archive" -> "Archive"
    "jamendo" -> "Jamendo"
    "soulseek" -> "Soulseek"
    "ccmixter" -> "ccMixter"
    "deezer-preview" -> "Deezer"
    "radio" -> "Radio"
    "local" -> "Local"
    else -> realSourceName.replaceFirstChar { it.uppercase() }
}

/** Infiere la extensión/formato de audio a partir de la URL o de la etiqueta de formato. */
fun inferAudioFormat(format: String, url: String): String {
    val cleanUrl = url.substringBefore('?').substringBefore('#')
    val fromUrl = cleanUrl.substringAfterLast('.', "").lowercase()
    if (fromUrl in setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "alac", "dsf", "dff")) {
        return fromUrl
    }
    val f = format.lowercase()
    return when {
        f.contains("flac") -> "flac"
        f.contains("wav") -> "wav"
        f.contains("alac") -> "alac"
        f.contains("dsd") || f.contains("dsf") -> "dsf"
        f.contains("opus") -> "opus"
        f.contains("ogg") -> "ogg"
        f.contains("m4a") || f.contains("aac") || f.contains("mp4") -> "m4a"
        f.contains("mp3") || f.contains("preview") || f.contains("stream") ||
            f.contains("libre") || f.contains("completo") || f.contains("full") ||
            f.contains("hd") || f.contains("cc") -> "mp3"
        else -> "mp3"
    }
}

/** MIME type asociado a un formato de audio (extensión normalizada). */
fun mimeTypeForAudioFormat(format: String): String = when (format.lowercase()) {
    "mp3" -> "audio/mpeg"
    "m4a", "aac", "mp4" -> "audio/mp4"
    "ogg", "opus" -> "audio/ogg"
    "flac" -> "audio/flac"
    "wav" -> "audio/wav"
    "alac" -> "audio/alac"
    "dsf", "dff" -> "audio/dsd"
    else -> "audio/$format"
}

/** True si la URL pertenece a un CDN de previews cortos (p. ej. Deezer 30s). */
fun isPreviewAudioUrl(audioUrl: String): Boolean {
    val url = audioUrl.trim().lowercase()
    return url.contains("dzcdn.net") ||
        url.contains("cdns-preview-") ||
        url.contains("cdnt-preview") ||
        url.contains("deezer.com")
}

/** Detecta si una pista online es un preview corto (p. ej. Deezer 30s). */
fun inferIsPreview(format: String, source: String, audioUrl: String): Boolean {
    val f = format.lowercase()
    val s = source.lowercase()
    val url = audioUrl.lowercase()
    val looksComplete = f.contains("completo") || f.contains("completa") || f.contains("full")
    return f.contains("preview") || s.contains("deezer") || (s.contains("tiktok") && !looksComplete) ||
        isPreviewAudioUrl(url)
}

/**
 * Metadatos técnicos y de origen de la pista actual expuestos por [PlayerUiState].
 * Modelo inmutable y puro (sin dependencias de Android) para poder consumirlo
 * desde la UI, los hooks de Phase 3 y tests JVM.
 */
data class TrackMetadata(
    /** Identificador estable de la pista (rawTrackId si existe, o id local/URL). */
    val id: String = "",
    /** Título visible de la pista. */
    val title: String = "",
    /** Artista/intérprete de la pista. */
    val artist: String = "",
    /** Álbum o colección de origen (puede estar vacío). */
    val album: String = "",
    /** Fuente legible para UI ("YouTube", "Audius", "Archive", "Local"...). */
    val source: String = "",
    /** Fuente real canónica: audius, archive, ccmixter, youtube, jamendo, soulseek o deezer-preview. */
    val realSourceName: String = "",
    /** Bitrate de audio en kbps (0 si se desconoce). */
    val bitrateKbps: Int = 0,
    /** Formato de audio como extensión normalizada (mp3, m4a, flac...). */
    val format: String = "",
    /** True si la pista es un preview corto (p. ej. Deezer 30s). */
    val isPreview: Boolean = false,
    /** True si la fuente permite descarga/almacenamiento local. */
    val isDownloadable: Boolean = false,
    /** Identificador crudo original de la fuente (videoId, uploadId, identifier...). */
    val rawTrackId: String = "",
    /** URL real de streaming usada para reproducir la pista. */
    val streamUrl: String = "",
    /** Duración conocida en milisegundos (0 si se desconoce). */
    val durationMs: Long = 0L,
    /** URL de carátula/arte de la pista, si existe. */
    val artworkUrl: String? = null
) {
    /** MIME type derivado del formato de audio. */
    val mimeType: String
        get() = mimeTypeForAudioFormat(format)
}

/** Convierte una pista online en [TrackMetadata] preservando la fuente real y calidad. */
fun OnlineTrack.toTrackMetadata(): TrackMetadata {
    val inferredPreview = isPreview || inferIsPreview(format, source, audioUrl)
    return TrackMetadata(
        id = rawTrackId.ifBlank { id },
        title = title,
        artist = artist,
        album = album,
        source = source,
        realSourceName = realSourceName.ifBlank { normalizeRealSourceName(source, audioUrl) },
        bitrateKbps = bitrateKbps,
        format = audioFormat.ifBlank { inferAudioFormat(format, audioUrl) },
        isPreview = inferredPreview,
        isDownloadable = isDownloadable && !inferredPreview,
        rawTrackId = rawTrackId.ifBlank { id },
        streamUrl = streamUrl.ifBlank { audioUrl },
        durationMs = durationSec.coerceAtLeast(0) * 1000L,
        artworkUrl = coverUrl.takeIf { it.isNotBlank() }
    )
}

/** Convierte una pista local/MediaStore en [TrackMetadata] con valores derivados seguros. */
fun MediaModel.toTrackMetadata(): TrackMetadata {
    val urlForInference = streamUrl.ifBlank { path }.ifBlank {
        runCatching { uri.toString() }.getOrDefault("")
    }
    val realSource = realSourceName.ifBlank {
        normalizeRealSourceName(source, urlForInference)
    }
    val displaySource = source.ifBlank { sourceDisplayName(realSource) }
    val estimatedBitrate = bitrateKbps.takeIf { it > 0 } ?: run {
        if (size > 0L && duration > 0L) {
            ((size * 8L) / (duration / 1000L).coerceAtLeast(1L) / 1000L).toInt()
        } else {
            0
        }
    }
    val normalizedFormat = audioFormat.ifBlank {
        inferAudioFormat(audioFormatBadge, urlForInference.ifBlank { path })
    }
    return TrackMetadata(
        id = rawTrackId.ifBlank {
            if (id > 0L) id.toString() else path.ifBlank { urlForInference }
        },
        title = title,
        artist = artist,
        album = album,
        source = displaySource,
        realSourceName = realSource,
        bitrateKbps = estimatedBitrate,
        format = normalizedFormat,
        isPreview = isPreview || inferIsPreview(normalizedFormat, displaySource, urlForInference),
        isDownloadable = isDownloadable,
        rawTrackId = rawTrackId.ifBlank { if (id > 0L) id.toString() else "" },
        streamUrl = urlForInference,
        durationMs = duration.coerceAtLeast(0L),
        artworkUrl = artworkUri?.let { runCatching { it.toString() }.getOrNull() }
    )
}
