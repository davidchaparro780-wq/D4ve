package com.auraplayer.data.repository

import com.auraplayer.data.model.OnlineTrack
import java.text.Normalizer
import java.util.Locale

/**
 * Criterios puros de coincidencia entre una pista candidata y la pista/consulta esperada.
 *
 * Se usan para evitar que un fallback (Audius, Archive, Jamendo, Deezer, etc.) reproduzca
 * o descargue una canción distinta bajo los metadatos de la pista seleccionada.
 */
internal object TrackMatchPolicy {
    private val DIACRITICS = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val BRACKETS = Regex("\\([^)]*\\)|\\[[^\\]]*\\]|\\{[^}]*\\}")
    private val NON_ALNUM = Regex("[^a-z0-9]+")

    private val NOISE_TOKENS = setOf(
        "official", "oficial", "video", "videoclip", "audio", "lyrics", "lyric", "letra",
        "hd", "4k", "mv", "visualizer", "visualiser", "full", "completo", "clip",
        "vevo", "topic"
    )
    private val CONNECTOR_TOKENS = setOf(
        "de", "del", "la", "el", "los", "las", "y", "and", "the", "a", "an", "of",
        "feat", "ft", "featuring", "with", "con", "by", "en"
    )

    /** Tokens normalizados (sin acentos, signos, corchetes ni ruido de títulos de YouTube). */
    fun normalizeTokens(raw: String?): List<String> {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return emptyList()
        // Separa camelCase y dígitos para que "BadBunnyVEVO" o "TitíMePreguntó"
        // tokenicen igual que sus formas con espacios.
        val spaced = text
            .replace(Regex("([a-záéíóúüñ])([A-ZÁÉÍÓÚÜÑ])"), "$1 $2")
            .replace(Regex("([A-Za-zÁÉÍÓÚÜÑáéíóúüñ])([0-9])"), "$1 $2")
            .replace(Regex("([0-9])([A-Za-zÁÉÍÓÚÜÑáéíóúüñ])"), "$1 $2")
        val lower = spaced.lowercase(Locale.ROOT)
        val decomposed = Normalizer.normalize(lower, Normalizer.Form.NFD).replace(DIACRITICS, "")
        val withoutBrackets = BRACKETS.replace(decomposed, " ")
        return withoutBrackets.split(NON_ALNUM)
            .filter { it.isNotBlank() && it !in NOISE_TOKENS }
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(
                    current[j - 1] + 1,
                    previous[j] + 1,
                    previous[j - 1] + cost
                )
            }
            val tmp = previous
            previous = current
            current = tmp
        }
        return previous[b.length]
    }

    private fun similarity(a: String, b: String): Double {
        val maxLen = maxOf(a.length, b.length)
        if (maxLen == 0) return 1.0
        return 1.0 - levenshtein(a, b).toDouble() / maxLen.toDouble()
    }

    private fun tokenEquivalent(a: String, b: String): Boolean {
        if (a == b) return true
        val maxLen = maxOf(a.length, b.length)
        if (maxLen < 4) return false
        return similarity(a, b) >= 0.78
    }

    private fun containsToken(tokens: List<String>, expected: String): Boolean =
        tokens.any { tokenEquivalent(it, expected) }

    fun titleMatches(candidateTitle: String?, expectedTitle: String?): Boolean {
        val expected = normalizeTokens(expectedTitle).distinct()
        if (expected.isEmpty()) return true
        val candidate = normalizeTokens(candidateTitle).distinct()
        if (candidate.isEmpty()) return false
        if (candidate == expected) return true

        val shorter = if (candidate.size <= expected.size) candidate else expected
        val longer = if (candidate.size <= expected.size) expected else candidate
        if (shorter.isNotEmpty() && shorter.all { containsToken(longer, it) }) return true

        val candText = candidate.joinToString(" ")
        val expText = expected.joinToString(" ")
        if (similarity(candText, expText) >= 0.70) return true

        val hits = expected.count { containsToken(candidate, it) }
        return hits.toDouble() / expected.size.toDouble() >= 0.75
    }

    fun artistMatches(candidateArtist: String?, expectedArtist: String?): Boolean {
        val expectedAll = normalizeTokens(expectedArtist).distinct()
        if (expectedAll.isEmpty()) return true
        val candidate = normalizeTokens(candidateArtist).distinct()
        if (candidate.isEmpty()) return false
        if (candidate == expectedAll) return true

        val shorter = if (candidate.size <= expectedAll.size) candidate else expectedAll
        val longer = if (candidate.size <= expectedAll.size) expectedAll else candidate
        if (shorter.isNotEmpty() && shorter.all { containsToken(longer, it) }) return true

        val meaningful = expectedAll.filterNot { it in CONNECTOR_TOKENS && expectedAll.size > 1 }
            .ifEmpty { expectedAll }
        val hits = meaningful.count { containsToken(candidate, it) }
        if (hits > 0 && hits.toDouble() / meaningful.size.toDouble() >= 0.5) return true

        return similarity(candidate.joinToString(" "), expectedAll.joinToString(" ")) >= 0.72
    }

    /** True si la pista candidata corresponde al título/artista esperados. */
    fun matches(
        candidateTitle: String?,
        candidateArtist: String?,
        expectedTitle: String?,
        expectedArtist: String?
    ): Boolean {
        val hasTitle = normalizeTokens(expectedTitle).isNotEmpty()
        val hasArtist = normalizeTokens(expectedArtist).isNotEmpty()
        if (!hasTitle && !hasArtist) return false
        if (hasTitle && !titleMatches(candidateTitle, expectedTitle)) return false
        if (hasArtist && !artistMatches(candidateArtist, expectedArtist)) return false
        return true
    }

    fun matches(candidate: OnlineTrack, expectedTitle: String?, expectedArtist: String?): Boolean =
        matches(candidate.title, candidate.artist, expectedTitle, expectedArtist)

    /**
     * Relevancia mínima de un resultado de búsqueda de proveedor frente a la consulta.
     * Filtra pistas que no comparten tokens significativos con lo que el usuario buscó,
     * sin descartar variaciones razonables (tildes, remixes, títulos con extras).
     */
    fun isRelevantToQuery(title: String?, artist: String?, query: String?): Boolean {
        val queryTokens = normalizeTokens(query).distinct()
        if (queryTokens.isEmpty()) return true
        val candidateTokens = normalizeTokens("${title.orEmpty()} ${artist.orEmpty()}").distinct()
        if (candidateTokens.isEmpty()) return false
        if (candidateTokens == queryTokens) return true

        val meaningfulQuery = queryTokens.filterNot { it in CONNECTOR_TOKENS && queryTokens.size > 1 }
            .ifEmpty { queryTokens }
        val meaningfulCandidate = candidateTokens.filterNot { it in CONNECTOR_TOKENS && candidateTokens.size > 1 }
            .ifEmpty { candidateTokens }

        val queryHits = meaningfulQuery.count { containsToken(candidateTokens, it) }
        if (queryHits > 0) {
            if (queryHits == meaningfulQuery.size) return true
            if (queryHits.toDouble() / meaningfulQuery.size.toDouble() >= 0.6) return true
        }

        // La consulta puede incluir el artista y un título largo de YouTube con álbum/sufijos:
        // una pista cuyo título+artista esté contenido en la consulta también es relevante.
        val candidateHits = meaningfulCandidate.count { containsToken(meaningfulQuery, it) }
        return candidateHits >= 2 &&
            candidateHits.toDouble() / meaningfulCandidate.size.toDouble() >= 0.6
    }
}
