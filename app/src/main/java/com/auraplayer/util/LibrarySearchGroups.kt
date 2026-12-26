package com.auraplayer.util

import android.net.Uri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.Playlist

/**
 * Resultados agrupados de la búsqueda de biblioteca (álbumes, artistas y playlists)
 * y sugerencias derivadas del catálogo local. La lógica es pura para poder probarla
 * sin UI ni Android.
 */
object LibrarySearchGroups {
    data class AlbumResult(
        val name: String,
        val artist: String,
        val trackCount: Int,
        val artworkUri: Uri?,
    )

    data class ArtistResult(
        val name: String,
        val trackCount: Int,
    )

    data class PlaylistResult(
        val id: String,
        val name: String,
        val trackCount: Int,
    )

    data class Results(
        val albums: List<AlbumResult> = emptyList(),
        val artists: List<ArtistResult> = emptyList(),
        val playlists: List<PlaylistResult> = emptyList(),
    ) {
        val isEmpty: Boolean get() = albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()
    }

    private const val UNKNOWN_ALBUM = "Álbum Desconocido"

    fun search(
        songs: List<MediaModel>,
        playlists: List<Playlist>,
        query: String,
        limitPerGroup: Int = 6,
    ): Results {
        val normalized = LibrarySearchLogic.normalize(query.trim())
        if (normalized.isEmpty()) return Results()

        val albums =
            songs
                .groupBy { it.album.trim().ifBlank { UNKNOWN_ALBUM } }
                .map { (name, albumSongs) ->
                    AlbumResult(
                        name = name,
                        artist = albumSongs.firstOrNull { it.artist.isNotBlank() }?.artist.orEmpty(),
                        trackCount = albumSongs.size,
                        artworkUri = albumSongs.firstNotNullOfOrNull { it.artworkUri },
                    )
                }
                .filter { LibrarySearchLogic.normalize(it.name).contains(normalized) }
                .sortedWith(
                    compareBy<AlbumResult> {
                        !LibrarySearchLogic.normalize(it.name).startsWith(normalized)
                    }.thenBy { it.name.lowercase() },
                )
                .take(limitPerGroup)

        val artists =
            songs
                .filter { it.artist.isNotBlank() }
                .groupBy { it.artist.trim() }
                .map { (name, artistSongs) -> ArtistResult(name = name, trackCount = artistSongs.size) }
                .filter { LibrarySearchLogic.normalize(it.name).contains(normalized) }
                .sortedWith(
                    compareBy<ArtistResult> {
                        !LibrarySearchLogic.normalize(
                            it.name,
                        ).startsWith(normalized)
                    }.thenBy { it.name.lowercase() },
                )
                .take(limitPerGroup)

        val matchedPlaylists =
            playlists
                .filter { LibrarySearchLogic.normalize(it.name).contains(normalized) }
                .sortedWith(
                    compareBy<Playlist> { !LibrarySearchLogic.normalize(it.name).startsWith(normalized) }.thenBy { it.name.lowercase() },
                )
                .take(limitPerGroup)
                .map { PlaylistResult(id = it.id, name = it.name, trackCount = it.songIds.size) }

        return Results(albums = albums, artists = artists, playlists = matchedPlaylists)
    }

    /**
     * Sugerencias para el buscador: nombres de artistas, álbumes y playlists.
     * Con consulta vacía propone una muestra del catálogo; con consulta filtra por coincidencia.
     */
    fun suggestions(
        songs: List<MediaModel>,
        playlists: List<Playlist>,
        query: String,
        limit: Int = 6,
    ): List<String> {
        if (limit <= 0) return emptyList()
        val normalized = LibrarySearchLogic.normalize(query.trim())
        val artistNames =
            songs.asSequence()
                .map { it.artist.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .toList()
        val albumNames =
            songs.asSequence()
                .map { it.album.trim().ifBlank { UNKNOWN_ALBUM } }
                .distinct()
                .toList()
        val playlistNames = playlists.map { it.name.trim() }.filter { it.isNotBlank() }

        fun rank(values: List<String>): List<String> {
            if (normalized.isEmpty()) return values.sortedBy { it.lowercase() }
            return values
                .map { it to LibrarySearchLogic.normalize(it) }
                .filter { it.second.contains(normalized) }
                .sortedWith(compareBy<Pair<String, String>> { !it.second.startsWith(normalized) }.thenBy { it.second })
                .map { it.first }
        }

        val rankedArtists = rank(artistNames).take(limit)
        val rankedAlbums = rank(albumNames).take(limit)
        val rankedPlaylists = rank(playlistNames).take(limit)

        val out = LinkedHashSet<String>()
        var index = 0
        while (out.size < limit && index < limit) {
            rankedArtists.getOrNull(index)?.let { out.add(it) }
            if (out.size < limit) rankedAlbums.getOrNull(index)?.let { out.add(it) }
            if (out.size < limit) rankedPlaylists.getOrNull(index)?.let { out.add(it) }
            index++
        }
        return out.toList()
    }
}
