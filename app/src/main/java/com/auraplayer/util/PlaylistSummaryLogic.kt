package com.auraplayer.util

import com.auraplayer.data.model.MediaModel

/** Cálculos puros para resúmenes de playlists (collage, contador y duración). */
object PlaylistSummaryLogic {
    private val TOKEN_SPLIT = Regex("\\s+")

    /** Duración total en milisegundos, ignorando valores negativos o corruptos. */
    fun totalDurationMs(songs: List<MediaModel>): Long = songs.sumOf { it.duration.coerceAtLeast(0L) }

    /** Formato legible y compacto: "1 h 12 min", "42 min" o "35 s". */
    fun formatTotalDuration(totalMs: Long): String {
        val totalSeconds = totalMs.coerceAtLeast(0L) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            totalSeconds <= 0L -> "0 min"
            hours > 0L -> "$hours h $minutes min"
            minutes > 0L -> "$minutes min"
            else -> "$seconds s"
        }
    }

    /** Hasta [max] canciones existentes de la playlist para construir el collage. */
    fun collageSongs(
        songIds: List<Long>,
        songs: List<MediaModel>,
        max: Int = 4,
    ): List<MediaModel> {
        if (songIds.isEmpty() || songs.isEmpty() || max <= 0) return emptyList()
        val byId = songs.associateBy { it.id }
        return songIds.asSequence()
            .mapNotNull { byId[it] }
            .take(max)
            .toList()
    }

    /** Filtra playlists por nombre ignorando tildes y mayúsculas; todos los términos deben aparecer. */
    fun <T> filterByName(
        items: List<T>,
        query: String,
        nameOf: (T) -> String,
    ): List<T> {
        val tokens =
            LibrarySearchLogic.normalize(query.trim())
                .split(TOKEN_SPLIT)
                .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return items
        return items.filter { item ->
            val name = LibrarySearchLogic.normalize(nameOf(item))
            tokens.all { name.contains(it) }
        }
    }
}
