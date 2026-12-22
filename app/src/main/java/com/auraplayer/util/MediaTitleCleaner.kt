package com.auraplayer.util

data class CleanedMediaTags(
    val title: String,
    val artist: String?,
    val wasCleaned: Boolean
)

/** Resultado de limpiar una pista completa (título y artista ya resueltos, nunca vacíos). */
data class CleanedTrackTags(
    val title: String,
    val artist: String
)

/**
 * Motor Inteligente de Limpieza de Etiquetas para canciones descargadas de YouTube, Snaptube, y2mate, etc.
 * Remueve automáticamente coletillas de video, calidad, resoluciones, sitios web de descarga y separa Artista - Título.
 */
object MediaTitleCleaner {

    private val JUNK_PATTERNS = listOf(
        // Parentesis o corchetes con etiquetas de video/audio
        Regex("""(?i)[\(\[\{]\s*(?:official\s*(?:(?:hd|4k|music)\s*)?video|video\s*oficial(?:\s*(?:hd|4k))?|audio\s*oficial|official\s*audio|official\s*(?:lyric|visualizer)\s*video|lyric\s*video|lyrics?|letra\s*(?:y\s*acordes)?|letra|videoclip(?:\s*oficial)?|clip\s*officiel|video\s*clip|visualizer|video|audio|hq|hd|4k|1080p(?:\s*60fps)?|720p|remastered(?:\s*\d{4})?|full\s*album|cover\s*audio|en\s*vivo|live\s*version|live)\s*[\)\]\}]"""),
        // Etiquetas independientes comunes al final
        Regex("""(?i)\b(?:official\s*(?:(?:hd|4k|music)\s*)?video|video\s*oficial(?:\s*(?:hd|4k))?|audio\s*oficial|official\s*audio|lyric\s*video|videoclip)\b"""),
        // Sitios de descarga y ripeadores comunes
        Regex("""(?i)^(?:y2mate(?:[.\-_]is|[.\-_]com|[.\-_]app)?|y2meta(?:[.\-_]com|[.\-_]app)?|snaptube|tubidy|savefrom|ssyoutube|mp3juice|flvto|spotidownloader|spotify-downloader\.com)[\s\-_:]+"""),
        Regex("""(?i)[\s\-_:]+(?:y2mate(?:[.\-_]is|[.\-_]com|[.\-_]app)?|snaptube|tubidy|savefrom)$"""),
        // Extensiones de archivo residuales
        Regex("""(?i)\.(mp3|m4a|aac|opus|flac|wav|ogg|webm|mp4|wma)$"""),
        // Bitrate tags
        Regex("""(?i)[\(\[]\s*\d{2,3}\s*kbps\s*[\)\]]"""),
        // Corchetes como [FREE], [PROD BY ...], [EXCLUSIVE]
        Regex("""(?i)\[(?:free|exclusive)\]""")
    )

    /**
     * Limpia nombres de canal típicos de YouTube: "MalumaVEVO" -> "Maluma",
     * "Maluma - Topic" -> "Maluma". Si el resultado queda vacío conserva el original.
     */
    fun cleanArtistName(rawArtist: String?): String {
        val original = rawArtist?.trim().orEmpty()
        if (original.isBlank()) return ""
        var artist = original.replace(Regex("""\s+"""), " ").trim()
        artist = artist.replace(Regex("""(?i)\s*[-–—|]\s*topic$"""), "").trim()
        val vevoMatch = Regex("""(?i)^(.{2,}?)\s*vevo$""").matchEntire(artist)
        if (vevoMatch != null) {
            val base = vevoMatch.groupValues[1].trim()
            if (base.isNotBlank()) artist = base
        }
        artist = artist.trim(' ', '-', '–', '—', '|', '/', ':', ',')
        return artist.ifBlank { original }
    }

    private fun normalizeForCompare(text: String?): String {
        val withoutMarks = java.text.Normalizer.normalize(text.orEmpty(), java.text.Normalizer.Form.NFD)
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
        return withoutMarks.lowercase()
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
    }

    /** Título limpio listo para UI; nunca vacío. */
    fun cleanTitle(rawTitle: String?, rawArtist: String?): String =
        cleanTrack(rawTitle, rawArtist).title

    /** Artista limpio listo para UI; nunca vacío. */
    fun cleanArtist(rawTitle: String?, rawArtist: String?): String =
        cleanTrack(rawTitle, rawArtist).artist

    /** Limpia título y artista de una pista de YouTube/descarga y garantiza valores no vacíos. */
    fun cleanTrack(
        rawTitle: String?,
        rawArtist: String?,
        fallbackTitle: String = "Canción",
        fallbackArtist: String = "Artista"
    ): CleanedTrackTags {
        val title = rawTitle?.trim().orEmpty()
        val artist = cleanArtistName(rawArtist)
        val cleaned = clean(title, artist)
        return CleanedTrackTags(
            title = cleaned.title.ifBlank { title }.ifBlank { fallbackTitle },
            artist = (cleaned.artist ?: artist).ifBlank { rawArtist?.trim().orEmpty() }.ifBlank { fallbackArtist }
        )
    }

    fun clean(rawTitle: String, currentArtist: String? = null): CleanedMediaTags {
        var cleanTitle = rawTitle.trim()
        val cleanedCurrentArtist = cleanArtistName(currentArtist)

        // Reemplazar guiones bajos por espacios si parece un nombre de archivo
        if (cleanTitle.contains('_') && !cleanTitle.contains(' ')) {
            cleanTitle = cleanTitle.replace('_', ' ')
        }

        val originalTrimmed = cleanTitle

        // Aplicar patrones de basura
        for (pattern in JUNK_PATTERNS) {
            cleanTitle = pattern.replace(cleanTitle, "").trim()
        }

        // Limpiar comillas dobles y comillas en los extremos (preservando apóstrofes internos como "Don't")
        cleanTitle = cleanTitle.replace("\"", "").replace("“", "").replace("”", "").trim('\'', '‘', '’')

        // Limpiar espacios múltiples
        cleanTitle = cleanTitle.replace(Regex("""\s+"""), " ").trim()

        // Detectar si el título tiene formato "Artista - Canción"
        var detectedArtist: String? = null
        val separators = listOf(" - ", " – ", " — ")
        for (sep in separators) {
            if (cleanTitle.contains(sep)) {
                val parts = cleanTitle.split(sep, limit = 2)
                if (parts.size == 2) {
                    val possibleArtist = parts[0].trim()
                    val possibleTitle = parts[1].trim()
                    if (possibleArtist.isNotBlank() && possibleTitle.isNotBlank()) {
                        val genericNames = setOf(
                            "unknown", "<unknown>", "desconocido", "artista desconocido",
                            "artista", "artist", "snaptube", "youtube", "youtube music"
                        )
                        val normalizedCurrent = normalizeForCompare(cleanedCurrentArtist)
                        val normalizedPossible = normalizeForCompare(possibleArtist)
                        val isCurrentArtistGeneric = cleanedCurrentArtist.isBlank() ||
                                normalizedCurrent in genericNames ||
                                normalizedCurrent == normalizeForCompare(rawTitle)

                        if (isCurrentArtistGeneric) {
                            detectedArtist = possibleArtist
                            cleanTitle = possibleTitle
                        } else if (normalizedCurrent.isNotBlank() && normalizedCurrent == normalizedPossible) {
                            // Si el artista ya coincide con la izquierda (aunque el canal sea "XVEVO" o "X - Topic"),
                            // el título debe ser solo la parte derecha.
                            cleanTitle = possibleTitle
                        }
                    }
                }
                break
            }
        }

        // Limpiar puntuación sobrante en bordes
        cleanTitle = cleanTitle.trimEnd('-', '–', '—', '|', '/', ':', ' ', '\'', '"', '‘', '’', '“', '”')
        cleanTitle = cleanTitle.trimStart('-', '–', '—', '|', '/', ':', ' ', '\'', '"', '‘', '’', '“', '”')

        // Capitalizar primera letra si empieza en minúscula
        if (cleanTitle.isNotEmpty() && cleanTitle[0].isLowerCase()) {
            cleanTitle = cleanTitle.replaceFirstChar { it.uppercase() }
        }

        val finalTitle = if (cleanTitle.isNotBlank()) cleanTitle else rawTitle.trim()

        // Si solo cambió el nombre del canal (p. ej. "MalumaVEVO" -> "Maluma"), devolverlo limpio.
        val artistChanged = cleanedCurrentArtist.isNotBlank() && cleanedCurrentArtist != currentArtist?.trim()
        val finalArtist = detectedArtist ?: if (artistChanged) cleanedCurrentArtist else null

        return CleanedMediaTags(
            title = finalTitle,
            artist = finalArtist,
            wasCleaned = (finalTitle != originalTrimmed) || (finalArtist != null)
        )
    }
}
