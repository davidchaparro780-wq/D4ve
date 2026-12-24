package com.auraplayer.util

import com.auraplayer.data.model.MediaModel

/**
 * Filtros combinables por artista y álbum para la biblioteca local.
 * Se pueden activar a la vez y se combinan con la búsqueda y el filtro rápido.
 */
object LibraryFacetFilters {
    data class FacetOption(
        val value: String,
        val label: String,
        val count: Int
    )

    data class Selection(
        val artist: String? = null,
        val album: String? = null
    ) {
        val isActive: Boolean
            get() = !artist.isNullOrBlank() || !album.isNullOrBlank()

        fun toggleArtist(value: String): Selection {
            val next = if (artist != null && normalize(artist) == normalize(value)) null else value
            return copy(artist = next)
        }

        fun toggleAlbum(value: String): Selection {
            val next = if (album != null && normalize(album) == normalize(value)) null else value
            return copy(album = next)
        }

        fun clear(): Selection = Selection()
    }

    fun normalize(value: String): String = LibrarySearchLogic.normalize(value.trim())

    fun artistOptions(songs: List<MediaModel>, limit: Int = 8): List<FacetOption> =
        options(songs, limit) { song ->
            if (SmartLibraryFilters.isMissingArtist(song)) "" else song.artist
        }

    fun albumOptions(songs: List<MediaModel>, limit: Int = 8): List<FacetOption> =
        options(songs, limit) { song -> song.album }

    private fun options(
        songs: List<MediaModel>,
        limit: Int,
        valueOf: (MediaModel) -> String
    ): List<FacetOption> {
        if (songs.isEmpty() || limit <= 0) return emptyList()
        val counts = LinkedHashMap<String, Pair<String, Int>>()
        for (song in songs) {
            val raw = valueOf(song).trim()
            if (raw.isBlank()) continue
            val key = normalize(raw)
            if (key.isBlank()) continue
            val existing = counts[key]
            counts[key] = if (existing == null) raw to 1 else existing.first to existing.second + 1
        }
        return counts.entries
            .map { (key, pair) -> FacetOption(value = key, label = pair.first, count = pair.second) }
            .sortedWith(
                compareByDescending<FacetOption> { it.count }
                    .thenBy { it.label.lowercase() }
            )
            .take(limit)
    }

    fun matches(song: MediaModel, selection: Selection): Boolean {
        val artistFilter = selection.artist?.takeIf { it.isNotBlank() }?.let(::normalize)
        if (artistFilter != null && normalize(song.artist) != artistFilter) return false
        val albumFilter = selection.album?.takeIf { it.isNotBlank() }?.let(::normalize)
        if (albumFilter != null && normalize(song.album) != albumFilter) return false
        return true
    }

    fun apply(songs: List<MediaModel>, selection: Selection): List<MediaModel> {
        if (!selection.isActive) return songs
        return songs.filter { matches(it, selection) }
    }
}
