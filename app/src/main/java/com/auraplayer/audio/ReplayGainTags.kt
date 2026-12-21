package com.auraplayer.audio

import java.io.InputStream

/**
 * Lector ligero de etiquetas ReplayGain desde los primeros bytes de un archivo local.
 *
 * Soporta ID3v2 (frames TXXX `replaygain_track_gain` / `replaygain_album_gain`) y
 * comentarios Vorbis (FLAC/OGG: `REPLAYGAIN_TRACK_GAIN=-3.5 dB`) mediante una búsqueda
 * acotada y tolerante, sin cargar el archivo completo ni bloquear la reproducción.
 */
object ReplayGainTags {
    const val MAX_BYTES = 512 * 1024
    private val REGEX = Regex(
        "replaygain_(track|album)_gain[^0-9+\\-]{0,12}([+\\-]?\\d+(?:[.,]\\d+)?)",
        RegexOption.IGNORE_CASE
    )

    fun parseText(text: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        REGEX.findAll(text).forEach { match ->
            val kind = match.groupValues[1].lowercase()
            val value = match.groupValues[2].replace(',', '.')
            val key = if (kind == "album") "replaygain_album_gain" else "replaygain_track_gain"
            // Preferir la ganancia de pista sobre la de álbum si ambas están presentes.
            if (key !in result || key == "replaygain_track_gain") {
                result[key] = "$value dB"
            }
        }
        return result
    }

    fun parseBytes(bytes: ByteArray): Map<String, String> {
        if (bytes.isEmpty()) return emptyMap()
        return parseText(bytes.toString(Charsets.ISO_8859_1))
    }

    fun readFromStream(input: InputStream, maxBytes: Int = MAX_BYTES): Map<String, String> {
        val buffer = ByteArray(maxBytes.coerceAtLeast(1024))
        var total = 0
        while (total < buffer.size) {
            val read = input.read(buffer, total, buffer.size - total)
            if (read <= 0) break
            total += read
        }
        if (total <= 0) return emptyMap()
        return parseBytes(buffer.copyOf(total))
    }
}
