package com.auraplayer.util

import android.net.Uri
import com.auraplayer.data.model.MediaModel
import java.util.Locale

data class ArtistSearchMatch(
    val name: String,
    val songCount: Int,
    val artworkUri: Uri?
)

data class AlbumSearchMatch(
    val name: String,
    val artist: String,
    val songCount: Int,
    val artworkUri: Uri?
)

/**
 * Búsqueda global v7.5.1: lógica pura de filtrado y ordenación para canciones,
 * artistas y álbumes. Ignora mayúsculas, tildes y espacios repetidos.
 */
object GlobalSearchLogic {

    private val DIACRITICS = Regex("[áàäâã]", RegexOption.IGNORE_CASE)
    private val DIACRITICS_E = Regex("[éèëê]", RegexOption.IGNORE_CASE)
    private val DIACRITICS_I = Regex("[íìïî]", RegexOption.IGNORE_CASE)
    private val DIACRITICS_O = Regex("[óòöôõ]", RegexOption.IGNORE_CASE)
    private val DIACRITICS_U = Regex("[úùüû]", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE = Regex("\\s+")

    fun normalize(text: String): String {
        var out = text.lowercase(Locale.ROOT)
        out = DIACRITICS.replace(out, "a")
        out = DIACRITICS_E.replace(out, "e")
        out = DIACRITICS_I.replace(out, "i")
        out = DIACRITICS_O.replace(out, "o")
        out = DIACRITICS_U.replace(out, "u")
        out = out.replace("ñ", "n")
        return MULTI_SPACE.replace(out, " ").trim()
    }

    fun filterSongs(songs: List<MediaModel>, query: String, limit: Int = 40): List<MediaModel> {
        val q = normalize(query)
        if (q.isBlank()) return emptyList()
        val tokens = q.split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        return songs.asSequence()
            .filter { song ->
                val haystack = normalize(
                    "${song.title} ${song.artist} ${song.album} ${song.folderName}"
                )
                tokens.all { haystack.contains(it) }
            }
            .sortedWith(
                compareByDescending<MediaModel> { normalize(it.title).startsWith(q) }
                    .thenByDescending { normalize(it.artist).startsWith(q) }
                    .thenBy { normalize(it.title) }
                    .thenBy { it.id }
            )
            .take(limit)
            .toList()
    }

    fun filterArtists(songs: List<MediaModel>, query: String, limit: Int = 20): List<ArtistSearchMatch> {
        val q = normalize(query)
        if (q.isBlank()) return emptyList()
        return songs.asSequence()
            .groupBy { it.artist.ifBlank { "Artista desconocido" } }
            .map { (name, list) ->
                ArtistSearchMatch(
                    name = name,
                    songCount = list.size,
                    artworkUri = list.firstNotNullOfOrNull { it.artworkUri }
                )
            }
            .filter { normalize(it.name).contains(q) }
            .sortedWith(
                compareByDescending<ArtistSearchMatch> { normalize(it.name).startsWith(q) }
                    .thenByDescending { it.songCount }
                    .thenBy { normalize(it.name) }
            )
            .take(limit)
            .toList()
    }

    fun filterAlbums(songs: List<MediaModel>, query: String, limit: Int = 20): List<AlbumSearchMatch> {
        val q = normalize(query)
        if (q.isBlank()) return emptyList()
        return songs.asSequence()
            .filter { it.album.isNotBlank() }
            .groupBy { it.album.trim() to it.artist.ifBlank { "Artista desconocido" } }
            .map { (key, list) ->
                AlbumSearchMatch(
                    name = key.first,
                    artist = key.second,
                    songCount = list.size,
                    artworkUri = list.firstNotNullOfOrNull { it.artworkUri }
                )
            }
            .filter { normalize("${it.name} ${it.artist}").contains(q) }
            .sortedWith(
                compareByDescending<AlbumSearchMatch> { normalize(it.name).startsWith(q) }
                    .thenByDescending { it.songCount }
                    .thenBy { normalize(it.name) }
            )
            .take(limit)
            .toList()
    }

    fun favoriteSongs(songs: List<MediaModel>, favoriteIds: Set<Long>): List<MediaModel> =
        songs.filter { it.id in favoriteIds }

    fun recentSongs(songs: List<MediaModel>, recentIds: List<Long>): List<MediaModel> {
        if (recentIds.isEmpty()) return emptyList()
        val byId = songs.associateBy { it.id }
        val seen = HashSet<Long>()
        val out = ArrayList<MediaModel>()
        for (id in recentIds) {
            if (seen.add(id)) {
                byId[id]?.let { out.add(it) }
            }
        }
        return out
    }
}
