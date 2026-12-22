package com.auraplayer.util

import com.auraplayer.data.model.MediaModel
import java.text.Normalizer

/**
 * Búsqueda de biblioteca con normalización precalculada.
 * Antes se normalizaban título, artista y álbum de cada canción en cada tecla,
 * compilando además la expresión regular de marcas diacríticas por llamada.
 */
object LibrarySearchLogic {
    private val COMBINING_MARKS = Regex("\\p{InCombiningDiacriticalMarks}+")

    data class NormalizedSong(
        val title: String,
        val artist: String,
        val album: String
    )

    fun normalize(text: String): String {
        if (text.isEmpty()) return ""
        return Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .lowercase()
    }

    fun normalizeSong(song: MediaModel): NormalizedSong = NormalizedSong(
        title = normalize(song.title),
        artist = normalize(song.artist),
        album = normalize(song.album)
    )

    fun buildIndex(songs: List<MediaModel>): Map<MediaModel, NormalizedSong> {
        if (songs.isEmpty()) return emptyMap()
        val index = HashMap<MediaModel, NormalizedSong>(songs.size * 2)
        for (song in songs) {
            index[song] = normalizeSong(song)
        }
        return index
    }

    fun matches(
        song: MediaModel,
        rawQuery: String,
        normalizedQuery: String,
        normalizedSong: NormalizedSong?,
        lyricsMatch: () -> Boolean
    ): Boolean {
        val norm = normalizedSong ?: normalizeSong(song)
        return norm.title.contains(normalizedQuery) ||
            norm.artist.contains(normalizedQuery) ||
            norm.album.contains(normalizedQuery) ||
            song.title.contains(rawQuery, ignoreCase = true) ||
            song.artist.contains(rawQuery, ignoreCase = true) ||
            lyricsMatch()
    }

    fun filter(
        songs: List<MediaModel>,
        query: String,
        index: Map<MediaModel, NormalizedSong>,
        lyricsMatch: (MediaModel) -> Boolean = { false }
    ): List<MediaModel> {
        if (query.isBlank()) return songs
        val normalizedQuery = normalize(query.trim())
        return songs.filter { song ->
            matches(
                song = song,
                rawQuery = query,
                normalizedQuery = normalizedQuery,
                normalizedSong = index[song],
                lyricsMatch = { lyricsMatch(song) }
            )
        }
    }
}
