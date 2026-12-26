package com.auraplayer.util

import com.auraplayer.data.model.MediaModel

enum class PaletteCommandKind { NAVIGATION, ACTION, SONG }

data class PaletteCommand(
    val id: String,
    val title: String,
    val subtitle: String,
    val kind: PaletteCommandKind,
    val tabIndex: Int? = null,
    val songId: Long? = null,
)

data class PaletteSearchResult(
    val commands: List<PaletteCommand>,
    val songs: List<PaletteCommand>,
) {
    val isEmpty: Boolean get() = commands.isEmpty() && songs.isEmpty()
    val all: List<PaletteCommand> get() = commands + songs
}

/**
 * Lógica pura de la command palette global: acciones de navegación/reproducción
 * y búsqueda de canciones por título, artista o álbum.
 */
object CommandPaletteLogic {
    const val MAX_SONGS = 12

    val builtInCommands: List<PaletteCommand> =
        listOf(
            PaletteCommand("nav_library", "Ir a Biblioteca", "Canciones, álbumes y playlists", PaletteCommandKind.NAVIGATION, tabIndex = 0),
            PaletteCommand("nav_discover", "Ir a Explorar", "Descubrir música y tendencias", PaletteCommandKind.NAVIGATION, tabIndex = 1),
            PaletteCommand("nav_videos", "Ir a Videos", "Videoclips y videos locales", PaletteCommandKind.NAVIGATION, tabIndex = 2),
            PaletteCommand(
                "nav_equalizer",
                "Ir a Ecualizador",
                "Curva, efectos y perfiles acústicos",
                PaletteCommandKind.NAVIGATION,
                tabIndex = 3,
            ),
            PaletteCommand("open_settings", "Abrir Ajustes", "Preferencias de la app", PaletteCommandKind.ACTION),
            PaletteCommand("toggle_play", "Reproducir o pausar", "Control de reproducción actual", PaletteCommandKind.ACTION),
            PaletteCommand("next_track", "Siguiente canción", "Saltar a la siguiente pista", PaletteCommandKind.ACTION),
            PaletteCommand("prev_track", "Canción anterior", "Volver a la pista anterior", PaletteCommandKind.ACTION),
            PaletteCommand("open_player", "Abrir reproductor", "Pantalla completa de reproducción", PaletteCommandKind.ACTION),
        )

    private val TOKEN_SPLIT = Regex("\\s+")

    private fun tokens(query: String): List<String> =
        LibrarySearchLogic.normalize(query.trim()).split(TOKEN_SPLIT).filter { it.isNotEmpty() }

    private fun matches(
        tokens: List<String>,
        vararg fields: String,
    ): Boolean {
        if (tokens.isEmpty()) return true
        val haystack = LibrarySearchLogic.normalize(fields.joinToString(" "))
        return tokens.all { haystack.contains(it) }
    }

    fun search(
        query: String,
        songs: List<MediaModel>,
        limitSongs: Int = MAX_SONGS,
    ): PaletteSearchResult {
        val toks = tokens(query)
        val commands = builtInCommands.filter { matches(toks, it.title, it.subtitle) }
        val songCommands =
            if (limitSongs <= 0) {
                emptyList()
            } else {
                songs.asSequence()
                    .filter { matches(toks, it.title, it.artist, it.album) }
                    .take(limitSongs)
                    .map { song ->
                        PaletteCommand(
                            id = "song_${song.id}",
                            title = song.title,
                            subtitle = listOf(song.artist, song.album).filter { it.isNotBlank() }.joinToString(" • "),
                            kind = PaletteCommandKind.SONG,
                            songId = song.id,
                        )
                    }
                    .toList()
            }
        return PaletteSearchResult(commands = commands, songs = songCommands)
    }
}
