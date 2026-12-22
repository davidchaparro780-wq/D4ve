package com.auraplayer.data.model

import java.security.MessageDigest
import java.util.Locale

/**
 * Identidad estable para pistas online y locales.
 *
 * Las pistas locales usan el id positivo de MediaStore. Las pistas online
 * reciben un id negativo determinista derivado de su fuente y de su
 * identificador crudo (o de título/artista/duración si la fuente no lo trae),
 * de modo que nunca colisionan con las locales ni comparten el antiguo -1.
 */
object MediaIdentity {

    private const val ONLINE_MEDIA_ID_PREFIX = "online_"
    private const val HASH_BYTES = 7
    private const val HASH_MASK = 0x00FF_FFFF_FFFF_FFFFL

    fun onlineId(
        source: String,
        realSourceName: String,
        rawTrackId: String,
        streamUrl: String,
        title: String,
        artist: String,
        durationMs: Long
    ): Long {
        val canonicalSource = realSourceName.ifBlank { source }.trim().lowercase(Locale.ROOT)
        val raw = rawTrackId.trim()
        val normTitle = normalize(title)
        val normArtist = normalize(artist)
        val basis = buildString {
            append(canonicalSource)
            append('|')
            if (raw.isNotEmpty()) {
                append("raw:")
                append(raw)
            } else {
                append("meta:")
                append(normTitle)
                append('|')
                append(normArtist)
                append('|')
                append((durationMs / 1000L).coerceAtLeast(0L))
                if (normTitle.isEmpty() && normArtist.isEmpty()) {
                    append('|')
                    append(normalize(streamUrl))
                }
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(basis.toByteArray(Charsets.UTF_8))
        var acc = 0L
        for (i in 0 until HASH_BYTES) {
            acc = (acc shl 8) or (digest[i].toLong() and 0xFFL)
        }
        val positive = acc and HASH_MASK
        // Rango negativo seguro: nunca 0 ni -1 (sentinel histórico).
        return -(positive + 2L)
    }

    /** mediaId de Media3 para una pista local (positiva) u online (negativa). */
    fun mediaItemId(id: Long): String =
        if (id > 0L) id.toString() else "$ONLINE_MEDIA_ID_PREFIX$id"

    /** Extrae el id estable de un mediaId numérico o "online_<id>". */
    fun parseId(mediaId: String?): Long? {
        val raw = mediaId?.trim().orEmpty()
        if (raw.isEmpty()) return null
        raw.toLongOrNull()?.let { return it }
        if (raw.startsWith(ONLINE_MEDIA_ID_PREFIX)) {
            val rest = raw.removePrefix(ONLINE_MEDIA_ID_PREFIX)
            // Solo los ids online negativos son válidos: "online_123" de versiones
            // antiguas (id crudo del proveedor) no debe confundirse con una pista local.
            rest.toLongOrNull()?.takeIf { it < 0L }?.let { return it }
        }
        return null
    }

    fun trackKey(song: MediaModel): String = trackKey(
        id = song.id,
        rawTrackId = song.rawTrackId,
        title = song.title,
        artist = song.artist,
        durationMs = song.duration
    )

    /**
     * Clave estable por pista para caché, offsets y estado de letras.
     * Mantiene las claves históricas raw_<id> e id_<id> para no perder datos
     * guardados de versiones anteriores.
     */
    fun trackKey(
        id: Long,
        rawTrackId: String,
        title: String,
        artist: String,
        durationMs: Long
    ): String {
        if (id > 0L) return "id_$id"
        val raw = rawTrackId.trim()
        if (raw.isNotEmpty()) return "raw_$raw"
        if (id < -1L) return "online_$id"
        val basis = buildString {
            append(normalize(title))
            append('|')
            append(normalize(artist))
            append('|')
            append((durationMs / 1000L).coerceAtLeast(0L))
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(basis.toByteArray(Charsets.UTF_8))
        var acc = 0L
        for (i in 0 until 4) {
            acc = (acc shl 8) or (digest[i].toLong() and 0xFFL)
        }
        return "fp_" + java.lang.Long.toHexString(acc)
    }

    private fun normalize(value: String): String =
        value.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
}

/** Id negativo estable de una pista online; reutiliza la resolución real si cambia la URL. */
fun OnlineTrack.stableMediaId(
    resolvedStreamUrl: String = streamUrl.ifBlank { audioUrl },
    durationMs: Long = durationSec.coerceAtLeast(0) * 1000L
): Long = MediaIdentity.onlineId(
    source = source,
    realSourceName = realSourceName,
    rawTrackId = rawTrackId,
    streamUrl = resolvedStreamUrl,
    title = title,
    artist = artist,
    durationMs = durationMs
)
