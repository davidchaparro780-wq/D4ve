package com.auraplayer.audio

import android.media.MediaCodec
import android.media.MediaExtractor

/**
 * Traduce las banderas de muestra de [MediaExtractor] a las banderas de salida
 * que espera [android.media.MediaMuxer]. Las constantes de ambas APIs comparten
 * algunos valores numéricos, pero no significan lo mismo; mapearlas explícitamente
 * evita pasar bits desconocidos al muxer y deja clara la intención del código.
 */
internal object MuxerSampleFlags {
    fun forMuxer(sampleFlags: Int): Int {
        var flags = 0
        if (sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if (sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }
        return flags
    }
}
