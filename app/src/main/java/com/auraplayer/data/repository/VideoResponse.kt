package com.auraplayer.data.repository

import java.io.IOException
import java.io.Reader

// Apply the limit after decompression, even for responses without Content-Length.
internal fun Reader.readVideoResponse(maxChars: Int = 4 * 1024 * 1024): String {
    val chunk = CharArray(8192)
    val result = StringBuilder()
    while (true) {
        val count = read(chunk)
        if (count < 0) return result.toString()
        if (count > maxChars - result.length) throw IOException("Respuesta de vídeo demasiado grande")
        result.append(chunk, 0, count)
    }
}
