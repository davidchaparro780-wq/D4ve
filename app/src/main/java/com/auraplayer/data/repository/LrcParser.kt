package com.auraplayer.data.repository

/**
 * Resultado del parseo de un documento LRC.
 *
 * - [lines]: líneas sincronizadas ordenadas por [LyricLine.timeMs] (vacío si no hay marcas válidas).
 * - [plainLines]: líneas de texto plano de respaldo (sin marcas de tiempo).
 * - [metadata]: metadatos LRC normalizados en minúsculas (`ti`, `ar`, `al`, `offset`, ...).
 * - [offsetMs]: desplazamiento global aplicado a todas las marcas de tiempo.
 */
data class ParsedLyrics(
    val lines: List<LyricLine> = emptyList(),
    val plainLines: List<String> = emptyList(),
    val metadata: Map<String, String> = emptyMap(),
    val offsetMs: Long = 0L
) {
    val hasTimedLines: Boolean get() = lines.isNotEmpty()
    val isEmpty: Boolean get() = lines.isEmpty() && plainLines.isEmpty()
}

/**
 * Parser LRC puro y testeable (sin dependencias de Android).
 *
 * Soporta:
 * - Marcas `[mm:ss.xx]` y `[mm:ss.xxx]` (también `[mm:ss]`).
 * - Múltiples marcas de tiempo al inicio de una misma línea.
 * - Metadatos `[ti:...]`, `[ar:...]`, `[al:...]`, `[by:...]`, `[offset:...]`.
 * - `offset` en milisegundos: se suma a cada marca (positivo retrasa, negativo adelanta),
 *   con clamp a 0 para no producir tiempos negativos.
 * - Líneas malformadas o etiquetas desconocidas se ignoran sin abortar el parseo.
 * - Si no hay marcas válidas, las líneas de texto se exponen en [ParsedLyrics.plainLines].
 */
object LrcParser {

    private val timestampRegex = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]")
    private val enhancedTimestampRegex = Regex("<\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?>")
    private val whitespaceRegex = Regex("\\s+")
    private val metadataRegex = Regex("^\\[([a-zA-Z]{1,12}):(.*)]$")
    private val metadataKeys = setOf("ti", "ar", "al", "by", "offset", "length", "re", "ve", "tool", "au")

    fun parse(raw: String?): ParsedLyrics {
        if (raw.isNullOrBlank()) return ParsedLyrics()

        val metadata = linkedMapOf<String, String>()
        val rawEntries = mutableListOf<Pair<Long, String>>()
        val plainLines = mutableListOf<String>()
        var offsetMs = 0L

        raw.removePrefix("\uFEFF").lines().forEach { originalLine ->
            val line = originalLine.trim()
            if (line.isEmpty()) return@forEach

            // Metadatos [ti:...], [ar:...], [offset:...]
            val metaMatch = metadataRegex.matchEntire(line)
            if (metaMatch != null) {
                val key = metaMatch.groupValues[1].lowercase()
                val value = metaMatch.groupValues[2].trim()
                if (key in metadataKeys) {
                    metadata[key] = value
                    if (key == "offset") {
                        offsetMs = value.toLongOrNull() ?: offsetMs
                    }
                    return@forEach
                }
            }

            // Marcas de tiempo al inicio de la línea (una o varias).
            val timestamps = mutableListOf<Long>()
            var cursor = 0
            var lastConsumedEnd = 0
            var malformed = false
            while (true) {
                while (cursor < line.length && line[cursor].isWhitespace()) cursor++
                val match = timestampRegex.matchAt(line, cursor)
                if (match == null) {
                    // Si justo aquí hay un corchete con dígitos, es una marca inválida.
                    if (cursor < line.length && line[cursor] == '[') {
                        val closing = line.indexOf(']', cursor)
                        if (closing > cursor) {
                            val inner = line.substring(cursor + 1, closing)
                            if (inner.isNotEmpty() && inner.first().isDigit() && inner.contains(':')) {
                                malformed = true
                            }
                        }
                    }
                    break
                }
                val minutes = match.groupValues[1].toLongOrNull()
                val seconds = match.groupValues[2].toLongOrNull()
                val fraction = match.groupValues[3]
                if (minutes == null || seconds == null || seconds !in 0..59) {
                    malformed = true
                    cursor = match.range.last + 1
                    continue
                }
                val millis = when (fraction.length) {
                    0 -> 0L
                    1 -> (fraction.toLongOrNull() ?: 0L) * 100L
                    2 -> (fraction.toLongOrNull() ?: 0L) * 10L
                    else -> fraction.take(3).toLongOrNull() ?: 0L
                }
                timestamps += (minutes * 60L + seconds) * 1000L + millis
                cursor = match.range.last + 1
                lastConsumedEnd = cursor
            }

            if (timestamps.isNotEmpty() && !malformed) {
                val text = line.substring(lastConsumedEnd)
                    .replace(enhancedTimestampRegex, "")
                    .replace(whitespaceRegex, " ")
                    .trim()
                if (text.isNotEmpty()) {
                    timestamps.forEach { t -> rawEntries += t to text }
                }
            } else if (timestamps.isNotEmpty() && malformed) {
                // Línea con una marca válida y otra inválida: se ignora completa.
            } else if (!line.startsWith("[")) {
                // Texto plano (fallback cuando no hay LRC sincronizado).
                plainLines += line
            } else {
                // Empieza por '[': puede ser una marca malformada (se ignora),
                // una etiqueta LRC desconocida (se ignora) o texto tipo "[Verse 1]".
                val closing = line.indexOf(']')
                val inner = if (closing > 0) line.substring(1, closing) else ""
                val looksLikeTimestamp = inner.isNotEmpty() && inner.first().isDigit() && inner.contains(':')
                val looksLikeTag = metadataRegex.matches(line)
                if (!looksLikeTimestamp && !looksLikeTag && closing > 0) {
                    plainLines += line
                }
            }
        }

        val lines = rawEntries
            .map { (time, text) -> LyricLine((time + offsetMs).coerceAtLeast(0L), text) }
            .sortedBy { it.timeMs }

        return ParsedLyrics(
            lines = lines,
            plainLines = if (lines.isEmpty()) plainLines else emptyList(),
            metadata = metadata,
            offsetMs = offsetMs
        )
    }

    /** Índice de la última línea con `timeMs <= positionMs` (-1 antes de la primera). */
    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var answer = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                answer = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return answer
    }

    /** Formatea milisegundos como `[mm:ss.xx]` (para sidecars LRC generados desde caché). */
    fun formatTimestamp(timeMs: Long): String {
        val safe = timeMs.coerceAtLeast(0L)
        val totalSeconds = safe / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        val centis = ((safe % 1000L) / 10L).toInt()
        return String.format(java.util.Locale.US, "[%02d:%02d.%02d]", minutes, seconds, centis)
    }

    fun toLrcText(lines: List<LyricLine>): String =
        lines.joinToString("\n") { "${formatTimestamp(it.timeMs)}${it.text}" }
}
