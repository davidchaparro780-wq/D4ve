package com.auraplayer.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.FavoritesManager
import com.auraplayer.data.repository.Playlist
import com.auraplayer.data.repository.PlaylistManager
import com.auraplayer.util.AlbumSearchMatch
import com.auraplayer.util.ArtistSearchMatch
import com.auraplayer.util.GlobalSearchLogic
import kotlinx.coroutines.delay

private object GlobalSearchRecent {
    private const val PREFS = "dave_global_search"
    private const val KEY_RECENT = "recent_queries"
    private const val SEP = "\u001F"

    fun load(context: android.content.Context): List<String> =
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .getString(KEY_RECENT, "")
            .orEmpty()
            .split(SEP)
            .filter { it.isNotBlank() }

    fun add(context: android.content.Context, query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        val next = (listOf(clean) + load(context).filterNot { it.equals(clean, ignoreCase = true) })
            .take(8)
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECENT, next.joinToString(SEP))
            .apply()
    }

    fun clear(context: android.content.Context) {
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_RECENT)
            .apply()
    }
}

/**
 * Búsqueda global v7.5.1: canciones, artistas, álbumes y playlists de toda la
 * biblioteca, accesible desde cualquier pestaña principal.
 */
@Composable
fun GlobalSearchOverlay(
    librarySongs: List<MediaModel>,
    playlistManager: PlaylistManager,
    favoritesManager: FavoritesManager,
    onDismiss: () -> Unit,
    onPlaySongs: (List<MediaModel>, Int) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenOnlineSearch: (String) -> Unit,
    isRestricted: Boolean = false
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val accent = MaterialTheme.colorScheme.primary
    val panel = Color(0xFF101422)
    val borderColor = Color.White.copy(alpha = 0.08f)

    var query by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableIntStateOf(0) } // 0 Todo, 1 Canciones, 2 Artistas, 3 Álbumes, 4 Listas
    var recent by remember { mutableStateOf(GlobalSearchRecent.load(context)) }

    val songResults = remember(librarySongs, query) { GlobalSearchLogic.filterSongs(librarySongs, query) }
    val artistResults = remember(librarySongs, query) { GlobalSearchLogic.filterArtists(librarySongs, query) }
    val albumResults = remember(librarySongs, query) { GlobalSearchLogic.filterAlbums(librarySongs, query) }
    val playlistResults = remember(librarySongs, query) {
        val q = GlobalSearchLogic.normalize(query)
        if (q.isBlank()) emptyList()
        else playlistManager.getPlaylists()
            .filter { GlobalSearchLogic.normalize(it.name).contains(q) }
            .sortedByDescending { it.songIds.size }
            .take(20)
    }
    val favoriteSongs = remember(librarySongs, recent) {
        GlobalSearchLogic.favoriteSongs(librarySongs, favoritesManager.getFavoriteIds())
    }
    val recentSongs = remember(librarySongs) {
        GlobalSearchLogic.recentSongs(librarySongs, playlistManager.getRecentlyPlayedIds())
    }

    val recordQuery: (String) -> Unit = { q ->
        if (q.isNotBlank()) {
            GlobalSearchRecent.add(context, q)
            recent = GlobalSearchRecent.load(context)
        }
    }

    BackHandler(onBack = onDismiss)
    LaunchedEffect(Unit) {
        delay(120)
        focusRequester.requestFocus()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF070A12)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF0C1120), Color(0xFF070A12), Color(0xFF05070E))
                        )
                    )
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Cabecera de búsqueda
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Cerrar búsqueda global",
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(panel)
                            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "Buscar canciones, artistas, álbumes o listas...",
                                    color = Color(0xFF94A3B8).copy(alpha = 0.75f),
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                                cursorBrush = SolidColor(accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        recordQuery(query)
                                        keyboard?.hide()
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .semantics { contentDescription = "Campo de búsqueda global" }
                            )
                        }
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { query = "" },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Limpiar búsqueda",
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Chips de filtro
                val filters = listOf("Todo", "Canciones", "Artistas", "Álbumes", "Listas")
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(filters) { index, label ->
                        val selected = selectedFilter == index
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) accent else panel)
                                .border(
                                    1.dp,
                                    if (selected) accent else borderColor,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable { selectedFilter = index }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                                .semantics {
                                    contentDescription = "Filtro $label"
                                }
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (selected) Color.Black else Color(0xFFE2E8F0)
                            )
                        }
                    }
                }

                if (query.isBlank()) {
                    // Accesos rápidos y búsquedas recientes
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Text(
                                text = "ACCESOS RÁPIDOS",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    QuickSearchAccessChip(
                                        icon = Icons.Default.PlayArrow,
                                        label = "Todas (${librarySongs.size})",
                                        enabled = librarySongs.isNotEmpty(),
                                        accent = accent,
                                        onClick = {
                                            keyboard?.hide()
                                            onPlaySongs(librarySongs, 0)
                                        }
                                    )
                                }
                                item {
                                    QuickSearchAccessChip(
                                        icon = Icons.Default.Shuffle,
                                        label = "Mezclar todo",
                                        enabled = librarySongs.isNotEmpty(),
                                        accent = accent,
                                        onClick = {
                                            keyboard?.hide()
                                            val shuffled = librarySongs.shuffled()
                                            onPlaySongs(shuffled, 0)
                                        }
                                    )
                                }
                                item {
                                    QuickSearchAccessChip(
                                        icon = Icons.Default.History,
                                        label = "Recientes (${recentSongs.size})",
                                        enabled = recentSongs.isNotEmpty(),
                                        accent = accent,
                                        onClick = {
                                            keyboard?.hide()
                                            onPlaySongs(recentSongs, 0)
                                        }
                                    )
                                }
                                item {
                                    QuickSearchAccessChip(
                                        icon = Icons.Default.PlayArrow,
                                        label = "Favoritos (${favoriteSongs.size})",
                                        enabled = favoriteSongs.isNotEmpty(),
                                        accent = accent,
                                        onClick = {
                                            keyboard?.hide()
                                            onPlaySongs(favoriteSongs, 0)
                                        }
                                    )
                                }
                            }
                        }
                        if (recent.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "BÚSQUEDAS RECIENTES",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp,
                                        color = Color(0xFF94A3B8)
                                    )
                                    Text(
                                        text = "Borrar",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFF87171),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                GlobalSearchRecent.clear(context)
                                                recent = emptyList()
                                            }
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(recent, key = { it }) { term ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(panel)
                                                .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                                                .clickable {
                                                    query = term
                                                    recordQuery(term)
                                                }
                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.History,
                                                    contentDescription = null,
                                                    tint = Color(0xFF94A3B8),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = term,
                                                    fontSize = 12.sp,
                                                    color = Color(0xFFE2E8F0),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Biblioteca: ${librarySongs.size} canciones · " +
                                    "${librarySongs.map { it.artist }.distinct().size} artistas · " +
                                    "${playlistManager.getPlaylists().size} listas",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }
                } else {
                    val showSongs = selectedFilter == 0 || selectedFilter == 1
                    val showArtists = selectedFilter == 0 || selectedFilter == 2
                    val showAlbums = selectedFilter == 0 || selectedFilter == 3
                    val showPlaylists = selectedFilter == 0 || selectedFilter == 4
                    val totalResults = (if (showSongs) songResults.size else 0) +
                        (if (showArtists) artistResults.size else 0) +
                        (if (showAlbums) albumResults.size else 0) +
                        (if (showPlaylists) playlistResults.size else 0)

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (totalResults == 0) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(top = 48.dp, bottom = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = Color(0xFF475569),
                                        modifier = Modifier.size(46.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Sin resultados en tu biblioteca",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "No encontramos «${query.trim()}» en canciones, artistas, álbumes ni listas.",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 24.dp)
                                    )
                                }
                            }
                        }

                        if (showSongs && songResults.isNotEmpty()) {
                            item {
                                SearchSectionHeader(
                                    title = "CANCIONES",
                                    count = songResults.size,
                                    accent = accent,
                                    onSeeAll = if (selectedFilter == 0) ({ selectedFilter = 1 }) else null
                                )
                            }
                            val visibleSongs = if (selectedFilter == 0) songResults.take(5) else songResults
                            itemsIndexed(visibleSongs, key = { _, s -> "song_${s.id}" }) { _, song ->
                                SearchSongRow(
                                    song = song,
                                    isFavorite = favoritesManager.isFavorite(song.id),
                                    accent = accent,
                                    panel = panel,
                                    borderColor = borderColor,
                                    onClick = {
                                        recordQuery(query)
                                        keyboard?.hide()
                                        val index = songResults.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                                        onPlaySongs(songResults, index)
                                    }
                                )
                            }
                        }

                        if (showArtists && artistResults.isNotEmpty()) {
                            item {
                                SearchSectionHeader(
                                    title = "ARTISTAS",
                                    count = artistResults.size,
                                    accent = accent,
                                    onSeeAll = if (selectedFilter == 0) ({ selectedFilter = 2 }) else null
                                )
                            }
                            val visibleArtists = if (selectedFilter == 0) artistResults.take(4) else artistResults
                            items(visibleArtists, key = { "artist_${it.name}" }) { artist ->
                                SearchArtistRow(
                                    artist = artist,
                                    accent = accent,
                                    panel = panel,
                                    borderColor = borderColor,
                                    onClick = {
                                        recordQuery(query)
                                        keyboard?.hide()
                                        onOpenArtist(artist.name)
                                    }
                                )
                            }
                        }

                        if (showAlbums && albumResults.isNotEmpty()) {
                            item {
                                SearchSectionHeader(
                                    title = "ÁLBUMES",
                                    count = albumResults.size,
                                    accent = accent,
                                    onSeeAll = if (selectedFilter == 0) ({ selectedFilter = 3 }) else null
                                )
                            }
                            val visibleAlbums = if (selectedFilter == 0) albumResults.take(4) else albumResults
                            items(visibleAlbums, key = { "album_${it.name}_${it.artist}" }) { album ->
                                SearchAlbumRow(
                                    album = album,
                                    accent = accent,
                                    panel = panel,
                                    borderColor = borderColor,
                                    onClick = {
                                        recordQuery(query)
                                        keyboard?.hide()
                                        onOpenAlbum(album.name)
                                    }
                                )
                            }
                        }

                        if (showPlaylists && playlistResults.isNotEmpty()) {
                            item {
                                SearchSectionHeader(
                                    title = "LISTAS",
                                    count = playlistResults.size,
                                    accent = accent,
                                    onSeeAll = if (selectedFilter == 0) ({ selectedFilter = 4 }) else null
                                )
                            }
                            val visiblePlaylists = if (selectedFilter == 0) playlistResults.take(4) else playlistResults
                            items(visiblePlaylists, key = { "playlist_${it.id}" }) { playlist ->
                                SearchPlaylistRow(
                                    playlist = playlist,
                                    accent = accent,
                                    panel = panel,
                                    borderColor = borderColor,
                                    onClick = {
                                        recordQuery(query)
                                        keyboard?.hide()
                                        onOpenPlaylist(playlist.id)
                                    }
                                )
                            }
                        }

                        if (!isRestricted && query.isNotBlank()) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(accent.copy(alpha = 0.12f))
                                        .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                        .clickable {
                                            recordQuery(query)
                                            keyboard?.hide()
                                            onOpenOnlineSearch(query.trim())
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.TravelExplore,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Buscar «${query.trim()}» en Explorar",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Buscar también en fuentes online y descargar",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        item { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSearchAccessChip(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.4f
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF131A2B).copy(alpha = alpha))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent.copy(alpha = alpha),
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = alpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SearchSectionHeader(
    title: String,
    count: Int,
    accent: Color,
    onSeeAll: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$title · $count",
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = accent
        )
        if (onSeeAll != null) {
            Text(
                text = "Ver todo",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF94A3B8),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun SearchSongRow(
    song: MediaModel,
    isFavorite: Boolean,
    accent: Color,
    panel: Color,
    borderColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(panel)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .semantics { contentDescription = "Reproducir ${song.title} de ${song.artist}" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1E293B)),
            contentAlignment = Alignment.Center
        ) {
            if (song.artworkUri != null) {
                AsyncImage(
                    model = song.artworkUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${song.artist} · ${song.album.ifBlank { "Archivo local" }}",
                color = Color(0xFF94A3B8),
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (song.duration > 0L) {
            Text(
                text = song.formattedDuration,
                color = Color(0xFF64748B),
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(
            imageVector = Icons.Default.PlayArrow,
            contentDescription = null,
            tint = if (isFavorite) Color(0xFFEC4899) else accent,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SearchArtistRow(
    artist: ArtistSearchMatch,
    accent: Color,
    panel: Color,
    borderColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(panel)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .semantics { contentDescription = "Abrir artista ${artist.name}" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.18f))
                .border(1.dp, accent.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (artist.artworkUri != null) {
                AsyncImage(
                    model = artist.artworkUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${artist.songCount} canciones en tu biblioteca",
                color = Color(0xFF94A3B8),
                fontSize = 11.5.sp
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = Color(0xFF94A3B8),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SearchAlbumRow(
    album: AlbumSearchMatch,
    accent: Color,
    panel: Color,
    borderColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(panel)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .semantics { contentDescription = "Abrir álbum ${album.name} de ${album.artist}" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1E293B)),
            contentAlignment = Alignment.Center
        ) {
            if (album.artworkUri != null) {
                AsyncImage(
                    model = album.artworkUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Album,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = album.name,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${album.artist} · ${album.songCount} canciones",
                color = Color(0xFF94A3B8),
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = Color(0xFF94A3B8),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SearchPlaylistRow(
    playlist: Playlist,
    accent: Color,
    panel: Color,
    borderColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(panel)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .semantics { contentDescription = "Abrir lista ${playlist.name}" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.QueueMusic,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${playlist.songIds.size} canciones",
                color = Color(0xFF94A3B8),
                fontSize = 11.5.sp
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = Color(0xFF94A3B8),
            modifier = Modifier.size(20.dp)
        )
    }
}
