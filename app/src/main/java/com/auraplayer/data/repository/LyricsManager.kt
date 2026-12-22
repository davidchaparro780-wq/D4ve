package com.auraplayer.data.repository

import android.content.Context
import com.auraplayer.data.model.MediaModel
import java.io.File

data class LyricLine(
    val timeMs: Long,
    val text: String
)

data class SongLyrics(
    val isSynced: Boolean,
    val lines: List<LyricLine>,
    val plainLyrics: String?
)

/** Convierte el documento rico de [SyncedLyricsManager] al modelo histórico de la UI. */
fun LyricsDocument.toSongLyrics(): SongLyrics? {
    if (isEmpty) return null
    return if (hasTimedLines) {
        SongLyrics(
            isSynced = true,
            lines = lines,
            plainLyrics = plainLines.takeIf { it.isNotEmpty() }?.joinToString("\n")
        )
    } else {
        SongLyrics(
            isSynced = false,
            lines = emptyList(),
            plainLyrics = plainLines.joinToString("\n").ifBlank { null }
        )
    }
}

/**
 * Fachada histórica de letras para la vista principal del reproductor, la descarga
 * anticipada y la búsqueda por letra en la biblioteca.
 *
 * Todo el trabajo real (sidecars offline, caché por huella de pista, LRCLIB
 * `/api/get` + `/api/search`, parser LRC completo y texto plano) vive en
 * [SyncedLyricsManager], de modo que la vista principal y la Página del Cuaderno
 * comparten exactamente la misma fuente y nunca se pisan entre pistas online.
 */
class LyricsManager(private val context: Context) {

    private val delegate = SyncedLyricsManager(context)
    private val legacyDir = File(context.filesDir, "lyrics")

    suspend fun getLyrics(song: MediaModel): SongLyrics? =
        delegate.fetchLyricsDocument(song).toSongLyrics()

    fun hasCachedLyricsMatching(song: MediaModel, query: String): Boolean {
        if (query.isBlank() || query.length < 3) return false
        val doc = delegate.getCachedDocument(song)
        if (doc != null) {
            if (doc.lines.any { it.text.contains(query, ignoreCase = true) }) return true
            if (doc.plainLines.any { it.contains(query, ignoreCase = true) }) return true
        }
        return hasLegacyCacheMatching(song.id, query)
    }

    /** Compatibilidad con llamadas antiguas que solo tenían el id de la pista. */
    fun hasCachedLyricsMatching(songId: Long, query: String): Boolean {
        if (query.isBlank() || query.length < 3) return false
        return hasLegacyCacheMatching(songId, query)
    }

    private fun hasLegacyCacheMatching(songId: Long, query: String): Boolean {
        if (songId <= 0L) return false
        val file = File(legacyDir, "$songId.json")
        if (!file.exists() || file.length() <= 0L) return false
        return try {
            file.readText().contains(query, ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }
}
