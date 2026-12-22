package com.auraplayer.data.repository

import java.net.URLDecoder
import java.util.Locale

/**
 * Detección y extracción pura de enlaces pegados en la búsqueda:
 * - YouTube / YouTube Music (`watch?v=`, `youtu.be/`, `/shorts/`, `/live/`, `/embed/`, playlist)
 * - Enlaces directos a audio (`mp3`, `m4a`, `aac`, `ogg`, `opus`, `flac`, `wav`, `alac`, `dsf`)
 *
 * Sin dependencias de Android para poder probarse en JVM.
 */
object SearchLinkParser {
    private val KNOWN_HOSTS = listOf(
        "youtube.com",
        "youtu.be",
        "youtube-nocookie.com",
        "deezer.com",
        "spotify.com",
        "tiktok.com",
        "soundcloud.com"
    )

    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "alac", "dsf", "dff"
    )

    private val YT_ID_CHARS = Regex("[A-Za-z0-9_-]{6,}")
    private val BARE_DOMAIN = Regex("^[a-z0-9-]+(\\.[a-z0-9-]+)+(/.*)?$", RegexOption.IGNORE_CASE)
    private val URL_IN_TEXT = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)
    private val TRAILING_URL_PUNCTUATION = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']', '}', '>', '"', '\'')

    /** Añade `https://` cuando el usuario pega un enlace sin esquema (`youtu.be/...`). */
    fun normalizeInput(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        return if (looksLikeBareLink(trimmed)) "https://$trimmed" else trimmed
    }

    private fun looksLikeBareLink(text: String): Boolean {
        if (text.contains(" ")) return false
        val lower = text.lowercase(Locale.ROOT)
        if (KNOWN_HOSTS.any { host -> lower == host || lower.startsWith("$host/") || lower.startsWith("www.$host/") || lower.contains(".$host/") }) {
            return true
        }
        if (!BARE_DOMAIN.matches(text)) return false
        return audioExtensionRaw(text) != null
    }

    /**
     * Primer enlace encontrado en el texto (aunque venga rodeado de texto como
     * "mira esta canción: https://youtu.be/..." o "song.flac" como dominio sin esquema).
     * Devuelve null si el texto es una consulta normal.
     */
    fun firstUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val match = URL_IN_TEXT.find(trimmed)?.value?.trimEnd(*TRAILING_URL_PUNCTUATION)
        if (!match.isNullOrBlank()) return match.trimEnd(*TRAILING_URL_PUNCTUATION)
        // Enlaces sin esquema: primer token que sea un dominio conocido o audio directo.
        trimmed.split(Regex("\\s+")).forEach { token ->
            val clean = token.trim(*TRAILING_URL_PUNCTUATION)
            if (looksLikeBareLink(clean)) return normalizeInput(clean)
        }
        return null
    }

    /** True si el texto de búsqueda contiene un enlace (o dominio enlazable) en vez de una consulta. */
    fun isUrlInput(raw: String): Boolean = firstUrl(raw) != null

    fun isYouTubeUrl(raw: String): Boolean {
        val normalized = normalizeInput(raw).lowercase(Locale.ROOT)
        if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) return false
        val host = hostOf(normalized)
        return host == "youtu.be" ||
            host == "youtube.com" ||
            host.endsWith(".youtube.com") ||
            host == "youtube-nocookie.com" ||
            host.endsWith(".youtube-nocookie.com")
    }

    private fun hostOf(normalizedUrl: String): String {
        val afterScheme = normalizedUrl.substringAfter("://", normalizedUrl)
        return afterScheme.substringBefore("/").substringBefore(":").lowercase(Locale.ROOT)
    }

    private fun sanitizeVideoId(raw: String): String? {
        val clean = raw.substringBefore("?").substringBefore("#").substringBefore("/").substringBefore("&").trim()
        if (clean.isBlank()) return null
        return YT_ID_CHARS.matchEntire(clean)?.value
    }

    /** Extrae el videoId de cualquier formato de enlace de YouTube / YouTube Music. */
    fun extractYouTubeVideoId(raw: String): String? {
        val normalized = normalizeInput(raw)
        if (!isYouTubeUrl(normalized)) return null
        val noScheme = normalized.substringAfter("://", normalized)
        val host = noScheme.substringBefore("/").substringBefore(":").lowercase(Locale.ROOT)
        val pathAndQuery = noScheme.substringAfter("/", "")
        val query = pathAndQuery.substringAfter("?", "").substringBefore("#")
        val path = pathAndQuery.substringBefore("?").substringBefore("#")

        if (host == "youtu.be") {
            return sanitizeVideoId(path)
        }

        val queryParams = query.split("&")
        val vParam = queryParams
            .firstOrNull { it.substringBefore("=").equals("v", ignoreCase = true) }
            ?.substringAfter("=")
        if (!vParam.isNullOrBlank()) return sanitizeVideoId(vParam)

        val segments = path.split("/").filter { it.isNotBlank() }
        val markerIndex = segments.indexOfFirst {
            it.equals("shorts", true) || it.equals("live", true) || it.equals("embed", true) || it.equals("v", true)
        }
        if (markerIndex >= 0 && markerIndex + 1 < segments.size) {
            return sanitizeVideoId(segments[markerIndex + 1])
        }
        return null
    }

    /** Extrae `list=` de un enlace de playlist/álbum de YouTube o YouTube Music. */
    fun extractYouTubePlaylistId(raw: String): String? {
        val normalized = normalizeInput(raw)
        if (!isYouTubeUrl(normalized)) return null
        val query = normalized.substringAfter("?", "").substringBefore("#")
        val list = query.split("&")
            .firstOrNull { it.substringBefore("=").equals("list", ignoreCase = true) }
            ?.substringAfter("=")
            ?.trim()
            .orEmpty()
        return list.takeIf { it.isNotBlank() && it.length >= 2 }
    }

    private fun audioExtensionRaw(text: String): String? {
        val withoutScheme = text.substringAfter("://", text)
        val path = withoutScheme.substringBefore("?").substringBefore("#")
        val lastSegment = path.substringAfterLast("/")
        if (!lastSegment.contains(".")) return null
        val ext = lastSegment.substringAfterLast(".").lowercase(Locale.ROOT)
        return ext.takeIf { it in AUDIO_EXTENSIONS }
    }

    /** Extensión de audio directa (sin query/fragmento) o null si no es un archivo de audio directo. */
    fun audioExtension(raw: String): String? {
        val normalized = normalizeInput(raw)
        if (normalized.isBlank()) return null
        return audioExtensionRaw(normalized)
    }

    fun isDirectAudioUrl(raw: String): Boolean {
        val normalized = normalizeInput(raw)
        if (normalized.isBlank()) return false
        val hasScheme = normalized.startsWith("http://", ignoreCase = true) ||
            normalized.startsWith("https://", ignoreCase = true)
        if (!hasScheme) return false
        return audioExtensionRaw(normalized) != null
    }

    /** Nombre legible de archivo para un enlace directo (decodifica %20, etc.). */
    fun directAudioTitle(raw: String): String {
        val normalized = normalizeInput(raw)
        val path = normalized.substringAfter("://", normalized).substringBefore("?").substringBefore("#")
        val encoded = path.substringAfterLast("/").ifBlank { "Pista Completa Web" }
        return runCatching { URLDecoder.decode(encoded.replace("+", "%2B"), "UTF-8") }
            .getOrElse { encoded }
            .trim()
            .ifBlank { "Pista Completa Web" }
    }
}
