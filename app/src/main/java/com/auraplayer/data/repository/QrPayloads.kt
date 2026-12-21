package com.auraplayer.data.repository

/** Destino parseado de un enlace profundo `dave://` generado en códigos QR. */
sealed class QrDeepLink {
    data class Track(val trackId: Long) : QrDeepLink()
    data class Playlist(val playlistId: String) : QrDeepLink()
    data class ExternalUrl(val url: String) : QrDeepLink()
}

/**
 * Lógica pura de generación/parseo de payloads QR (Part 7):
 * - Pista: `dave://track/<id>`
 * - Playlist: `dave://playlist/<id>`
 * - App: URL de GitHub Releases `/latest` (para descargar/actualizar)
 */
object QrPayloads {
    const val RELEASES_LATEST_URL = "https://github.com/davidchaparro780-wq/D4ve/releases/latest"
    const val TRACK_SCHEME_PREFIX = "dave://track/"
    const val PLAYLIST_SCHEME_PREFIX = "dave://playlist/"

    fun trackDeepLink(trackId: Long): String {
        require(trackId > 0L) { "trackId debe ser positivo" }
        return "$TRACK_SCHEME_PREFIX$trackId"
    }

    fun playlistDeepLink(playlistId: String): String {
        val clean = playlistId.trim()
        require(clean.isNotBlank()) { "playlistId no puede estar vacío" }
        return "$PLAYLIST_SCHEME_PREFIX${java.net.URLEncoder.encode(clean, "UTF-8")}"
    }

    fun appUpdateQrPayload(): String = RELEASES_LATEST_URL

    fun trackQrPayload(trackId: Long, title: String, artist: String, album: String = ""): String =
        if (trackId > 0L) trackDeepLink(trackId) else trackTextPayload(title, artist, album)

    fun playlistQrPayload(playlistId: String, name: String): String =
        if (playlistId.isNotBlank()) playlistDeepLink(playlistId) else "🎵 DaVE Playlist: ${name.trim()}"

    fun trackTextPayload(title: String, artist: String, album: String = ""): String = buildString {
        append("🎵 DaVE Player: ${title.trim()} - ${artist.trim()}")
        if (album.isNotBlank()) append("\nÁlbum: ${album.trim()}")
    }

    fun trackShareText(trackId: Long, title: String, artist: String, album: String = ""): String {
        val base = trackTextPayload(title, artist, album)
        return if (trackId > 0L) "$base\n${trackDeepLink(trackId)}" else base
    }

    fun playlistShareText(playlistId: String, name: String): String {
        val base = "🎵 DaVE Playlist: ${name.trim()}"
        return if (playlistId.isNotBlank()) "$base\n${playlistDeepLink(playlistId)}" else base
    }

    fun appShareText(): String =
        "Descarga o actualiza DaVE Player desde GitHub Releases:\n$RELEASES_LATEST_URL"

    fun parse(raw: String?): QrDeepLink? {
        val value = raw?.trim().orEmpty()
        if (value.isBlank()) return null
        if (value.startsWith(TRACK_SCHEME_PREFIX, ignoreCase = true)) {
            val id = value.removePrefix(TRACK_SCHEME_PREFIX).substringBefore('?').substringBefore('/').toLongOrNull()
            return id?.takeIf { it > 0L }?.let { QrDeepLink.Track(it) }
        }
        if (value.startsWith(PLAYLIST_SCHEME_PREFIX, ignoreCase = true)) {
            val encoded = value.removePrefix(PLAYLIST_SCHEME_PREFIX).substringBefore('?').substringBefore('/')
            val decoded = runCatching { java.net.URLDecoder.decode(encoded, "UTF-8") }.getOrNull() ?: encoded
            return decoded.takeIf { it.isNotBlank() }?.let { QrDeepLink.Playlist(it) }
        }
        if (value.startsWith("https://", ignoreCase = true) || value.startsWith("http://", ignoreCase = true)) {
            return QrDeepLink.ExternalUrl(value)
        }
        return null
    }
}
