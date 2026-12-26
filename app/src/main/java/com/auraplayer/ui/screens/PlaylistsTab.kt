package com.auraplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.R
import com.auraplayer.audio.AuraHaptic
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.CuadernoReglasInput
import com.auraplayer.data.repository.FavoritesManager
import com.auraplayer.data.repository.Playlist
import com.auraplayer.data.repository.PlaylistManager
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.util.PlaylistSummaryLogic
import com.auraplayer.util.QueueHudLogic

private const val PLAYLIST_COLLAGE_MAX = 4
private const val PLAYLIST_DRAG_SCALE = 1.015f
private const val PLAYLIST_DRAG_ALPHA = 0.96f

/**
 * Pestaña Playlists: hub con un único LazyColumn (chips, Cuaderno de Reglas,
 * colecciones personalizadas y subcategorías) y vista de detalle de playlist.
 *
 * Se extrajo de MusicScreen para aligerar el archivo y evitar LazyColumn
 * anidados dentro de Column (scroll más fluido y sin saltos).
 */
@Composable
internal fun PlaylistsTabContent(
    songs: List<MediaModel>,
    currentMedia: MediaModel?,
    favoritesManager: FavoritesManager,
    playlistManager: PlaylistManager,
    playlists: List<Playlist>,
    cuadernoInput: CuadernoReglasInput,
    remoteNotebookRules: List<String>,
    isCreator: Boolean,
    lMode: Boolean,
    shinigamiEyes: Boolean,
    dnAccent: Color,
    isMysterious: Boolean,
    selectedPlaylistId: String?,
    onSelectPlaylist: (String?) -> Unit,
    playlistSubCategory: Int,
    onSubCategoryChange: (Int) -> Unit,
    onCreatePlaylist: () -> Unit,
    onSharePlaylistQr: (String, String) -> Unit,
    onExportM3u8: (Playlist) -> Unit,
    onExportXspf: (Playlist) -> Unit,
    onSongClick: (MediaModel) -> Unit,
    onPlayQueue: (List<MediaModel>, Boolean) -> Unit,
    onContinueContext: (List<MediaModel>, Int, Long) -> Unit,
    onSongOptions: (MediaModel) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val playlist = selectedPlaylistId?.let { id -> playlists.firstOrNull { it.id == id } }
    if (playlist != null) {
        PlaylistDetail(
            playlist = playlist,
            songs = songs,
            currentMedia = currentMedia,
            favoritesManager = favoritesManager,
            playlistManager = playlistManager,
            lMode = lMode,
            shinigamiEyes = shinigamiEyes,
            isMysterious = isMysterious,
            onBack = { onSelectPlaylist(null) },
            onSharePlaylistQr = onSharePlaylistQr,
            onExportM3u8 = onExportM3u8,
            onExportXspf = onExportXspf,
            onPlayQueue = onPlayQueue,
            onContinueContext = onContinueContext,
            onSongOptions = onSongOptions,
            modifier = modifier
        )
        return
    }

    PlaylistsHub(
        songs = songs,
        currentMedia = currentMedia,
        favoritesManager = favoritesManager,
        playlistManager = playlistManager,
        playlists = playlists,
        cuadernoInput = cuadernoInput,
        remoteNotebookRules = remoteNotebookRules,
        isCreator = isCreator,
        lMode = lMode,
        dnAccent = dnAccent,
        isMysterious = isMysterious,
        playlistSubCategory = playlistSubCategory,
        onSubCategoryChange = onSubCategoryChange,
        onCreatePlaylist = {
            AuraHaptic.click(view)
            onCreatePlaylist()
        },
        onOpenPlaylist = { id -> onSelectPlaylist(id) },
        onDeletedPlaylist = { onSelectPlaylist(null) },
        onSongClick = onSongClick,
        onPlayQueue = onPlayQueue,
        onContinueContext = onContinueContext,
        onSongOptions = onSongOptions,
        modifier = modifier
    )
}

@Suppress("CyclomaticComplexMethod")
@Composable
private fun PlaylistDetail(
    playlist: Playlist,
    songs: List<MediaModel>,
    currentMedia: MediaModel?,
    favoritesManager: FavoritesManager,
    playlistManager: PlaylistManager,
    lMode: Boolean,
    shinigamiEyes: Boolean,
    isMysterious: Boolean,
    onBack: () -> Unit,
    onSharePlaylistQr: (String, String) -> Unit,
    onExportM3u8: (Playlist) -> Unit,
    onExportXspf: (Playlist) -> Unit,
    onPlayQueue: (List<MediaModel>, Boolean) -> Unit,
    onContinueContext: (List<MediaModel>, Int, Long) -> Unit,
    onSongOptions: (MediaModel) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val pl = playlist
    val plSongs = remember(pl, songs) {
        val byId = songs.associateBy { it.id }
        pl.songIds.mapNotNull { byId[it] }
    }
    val totalDurationMs = remember(plSongs) { PlaylistSummaryLogic.totalDurationMs(plSongs) }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val latestSongs = rememberUpdatedState(plSongs)
    val playlistRowHeightPx = with(LocalDensity.current) { 76.dp.toPx() }
    val detailListState = rememberLazyListState()

    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás", tint = Color.White)
            }
            Spacer(modifier = Modifier.width(6.dp))
            PlaylistCollageCover(
                songs = plSongs.take(PLAYLIST_COLLAGE_MAX),
                modifier = Modifier.size(52.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = pl.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    text = "${plSongs.size} canciones • ${PlaylistSummaryLogic.formatTotalDuration(totalDurationMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            IconButton(onClick = { onSharePlaylistQr(pl.id, pl.name) }) {
                Icon(Icons.Filled.QrCode2, contentDescription = "Compartir playlist con QR")
            }
            if (plSongs.isNotEmpty()) {
                IconButton(onClick = { onExportM3u8(pl) }) {
                    Icon(Icons.Filled.Download, contentDescription = "Exportar lista M3U8")
                }
                Button(
                    onClick = {
                        if (plSongs.isNotEmpty()) {
                            onPlayQueue(plSongs, false)
                            com.auraplayer.util.PlaybackContextStore.set(
                                context,
                                com.auraplayer.util.PlaybackContextStore.TYPE_PLAYLIST,
                                pl.id,
                                pl.name
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.action_play), fontWeight = FontWeight.Bold)
                }
            }
        }

        if (plSongs.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Compartir lista",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .semantics { role = Role.Button }
                        .clickable {
                            AuraHaptic.click(view)
                            val portable = com.auraplayer.util.PlaylistPortability.fromMedia(pl.name, pl.songIds, songs)
                            val text = com.auraplayer.util.PlaylistPortability.shareText(portable.name, portable.tracks)
                            val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_SUBJECT, pl.name)
                                putExtra(android.content.Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(android.content.Intent.createChooser(shareIntent, "Compartir lista"))
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Exportar XSPF",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .semantics { role = Role.Button }
                        .clickable {
                            AuraHaptic.click(view)
                            onExportXspf(pl)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val plResume = com.auraplayer.util.PlaybackContextStore.getResume(context)
        val plResumeIdx = if (
            plResume != null &&
            plResume.type == com.auraplayer.util.PlaybackContextStore.TYPE_PLAYLIST &&
            plResume.id == pl.id
        ) plSongs.indexOfFirst { it.id == plResume.songId } else -1
        if (plResume != null && plResumeIdx >= 0) {
            ContinuePlaybackCard(
                songTitle = plSongs[plResumeIdx].title,
                contextLabel = pl.name,
                onClick = {
                    com.auraplayer.util.PlaybackContextStore.set(
                        context,
                        com.auraplayer.util.PlaybackContextStore.TYPE_PLAYLIST,
                        pl.id,
                        pl.name
                    )
                    onContinueContext(plSongs, plResumeIdx, plResume.posMs)
                }
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        if (plSongs.isEmpty()) {
            EmptyListMessage(stringResource(R.string.empty_playlist))
        } else {
            LazyColumn(
                state = detailListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 140.dp)
            ) {
                itemsIndexed(plSongs, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { songIndex, song ->
                    val isDraggingThis = draggingIndex == songIndex
                    val latestIndex = rememberUpdatedState(songIndex)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationY = if (isDraggingThis) dragOffsetY else 0f
                                scaleX = if (isDraggingThis) PLAYLIST_DRAG_SCALE else 1f
                                scaleY = if (isDraggingThis) PLAYLIST_DRAG_SCALE else 1f
                                alpha = if (isDraggingThis) PLAYLIST_DRAG_ALPHA else 1f
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            SongListItem(
                                song = song,
                                isSelected = currentMedia?.id == song.id,
                                isFavorite = favoritesManager.isFavorite(song.id),
                                lMode = lMode,
                                shinigamiEyes = shinigamiEyes,
                                isMysterious = isMysterious,
                                onClick = {
                                    com.auraplayer.util.PlaybackContextStore.set(
                                        context,
                                        com.auraplayer.util.PlaybackContextStore.TYPE_PLAYLIST,
                                        pl.id,
                                        pl.name
                                    )
                                    onContinueContext(plSongs, songIndex, 0L)
                                },
                                onLongClick = { onSongOptions(song) },
                                onOptionsClick = { onSongOptions(song) }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .semantics {
                                    contentDescription = "Mantén y arrastra para reordenar ${song.title}"
                                }
                                .pointerInput(pl.id, song.id) {
                                    detectDragGestures(
                                        onDragStart = {
                                            AuraHaptic.tick(view)
                                            draggingIndex = latestIndex.value
                                            dragOffsetY = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val currentList = latestSongs.value
                                            val from = latestIndex.value.coerceIn(0, (currentList.size - 1).coerceAtLeast(0))
                                            val baseOffset = if (draggingIndex == from) dragOffsetY else 0f
                                            val newOffset = baseOffset + dragAmount.y
                                            dragOffsetY = newOffset
                                            val target = QueueHudLogic.targetIndex(
                                                fromIndex = from,
                                                dragDeltaY = newOffset,
                                                rowHeightPx = playlistRowHeightPx,
                                                itemCount = currentList.size
                                            )
                                            if (target != from && target in currentList.indices) {
                                                AuraHaptic.click(view)
                                                if (playlistManager.moveSongInPlaylist(pl.id, from, target)) {
                                                    draggingIndex = target
                                                    dragOffsetY = 0f
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            draggingIndex = -1
                                            dragOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            draggingIndex = -1
                                            dragOffsetY = 0f
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DragHandle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistsHub(
    songs: List<MediaModel>,
    currentMedia: MediaModel?,
    favoritesManager: FavoritesManager,
    playlistManager: PlaylistManager,
    playlists: List<Playlist>,
    cuadernoInput: CuadernoReglasInput,
    remoteNotebookRules: List<String>,
    isCreator: Boolean,
    lMode: Boolean,
    dnAccent: Color,
    isMysterious: Boolean,
    playlistSubCategory: Int,
    onSubCategoryChange: (Int) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onDeletedPlaylist: () -> Unit,
    onSongClick: (MediaModel) -> Unit,
    onPlayQueue: (List<MediaModel>, Boolean) -> Unit,
    onContinueContext: (List<MediaModel>, Int, Long) -> Unit,
    onSongOptions: (MediaModel) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val topSongs = remember(songs, playlistSubCategory, playlists) {
        if (playlistSubCategory != 1) emptyList()
        else songs.filter { playlistManager.getPlayCount(it.id) > 0 }
            .sortedByDescending { playlistManager.getPlayCount(it.id) }
    }
    val recentSongs = remember(songs, playlistSubCategory) {
        if (playlistSubCategory != 2) emptyList()
        else playlistManager.getRecentlyPlayedIds().mapNotNull { id -> songs.find { it.id == id } }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 140.dp)
    ) {
        item(key = "playlist_sub_chips") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = playlistSubCategory == 0,
                    onClick = { onSubCategoryChange(0) },
                    label = { Text("Mis Playlists") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = Color.White)
                )
                FilterChip(
                    selected = playlistSubCategory == 1,
                    onClick = { onSubCategoryChange(1) },
                    label = { Text("Top") },
                    leadingIcon = { Icon(Icons.Default.Whatshot, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = Color.White)
                )
                FilterChip(
                    selected = playlistSubCategory == 2,
                    onClick = { onSubCategoryChange(2) },
                    label = { Text("Historial") },
                    leadingIcon = { Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = Color.White)
                )
            }
        }

        when (playlistSubCategory) {
            0 -> {
                item(key = "playlist_cuaderno") {
                    Spacer(modifier = Modifier.height(14.dp))
                    CuadernoReglasSection(
                        input = cuadernoInput,
                        remoteRules = remoteNotebookRules,
                        currentMediaId = currentMedia?.id,
                        lMode = lMode,
                        isMysterious = isMysterious,
                        onSongClick = onSongClick,
                        onPlayQueue = onPlayQueue,
                        onSongOptions = onSongOptions,
                        isCreator = isCreator,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                }

                item(key = "playlist_custom_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "Colecciones Personalizadas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Button(
                            onClick = onCreatePlaylist,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Nueva", fontSize = 13.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (playlists.isEmpty()) {
                    item(key = "playlist_empty") {
                        EmptyListMessage(stringResource(R.string.empty_playlists))
                    }
                } else {
                    items(playlists, key = { "playlist_${it.id}" }, contentType = { "playlist_card" }) { pl ->
                        PlaylistCard(
                            playlist = pl,
                            songs = songs,
                            onOpen = { onOpenPlaylist(pl.id) },
                            onDelete = {
                                playlistManager.deletePlaylist(pl.id)
                                onDeletedPlaylist()
                            }
                        )
                    }
                }
            }
            1 -> {
                if (topSongs.isEmpty()) {
                    item(key = "playlist_top_empty") {
                        Spacer(modifier = Modifier.height(14.dp))
                        EmptyListMessage(stringResource(R.string.empty_history_plays))
                    }
                } else {
                    itemsIndexed(topSongs, key = { _, song -> "top_${song.id}" }, contentType = { _, _ -> "song" }) { songIndex, song ->
                        val count = playlistManager.getPlayCount(song.id)
                        SongListItem(
                            song = song,
                            extraBadge = "$count reproducciones",
                            isSelected = currentMedia?.id == song.id,
                            isFavorite = favoritesManager.isFavorite(song.id),
                            isMysterious = isMysterious,
                            onClick = {
                                com.auraplayer.util.PlaybackContextStore.clear(context)
                                onContinueContext(topSongs, songIndex, 0L)
                            },
                            onLongClick = { onSongOptions(song) },
                            onOptionsClick = { onSongOptions(song) }
                        )
                    }
                }
            }
            else -> {
                if (recentSongs.isEmpty()) {
                    item(key = "playlist_recent_empty") {
                        Spacer(modifier = Modifier.height(14.dp))
                        EmptyListMessage(stringResource(R.string.empty_history))
                    }
                } else {
                    itemsIndexed(recentSongs, key = { _, song -> "recent_${song.id}" }, contentType = { _, _ -> "song" }) { songIndex, song ->
                        SongListItem(
                            song = song,
                            extraBadge = "Reciente",
                            isSelected = currentMedia?.id == song.id,
                            isFavorite = favoritesManager.isFavorite(song.id),
                            isMysterious = isMysterious,
                            onClick = {
                                com.auraplayer.util.PlaybackContextStore.clear(context)
                                onContinueContext(recentSongs, songIndex, 0L)
                            },
                            onLongClick = { onSongOptions(song) },
                            onOptionsClick = { onSongOptions(song) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistCard(
    playlist: Playlist,
    songs: List<MediaModel>,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 5.dp)
            .shadow(
                elevation = 4.dp,
                shape = RoundedCornerShape(16.dp),
                spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                ambientColor = Color.Black
            )
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF1C2538),
                        Color(0xFF0F1422)
                    )
                )
            )
            .semantics {
                contentDescription = "Abrir playlist ${playlist.name}, ${playlist.songIds.size} canciones"
                role = Role.Button
            }
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val coverSongs = remember(playlist.songIds, songs) {
                    PlaylistSummaryLogic.collageSongs(playlist.songIds, songs, 4)
                }
                val totalMs = remember(playlist.songIds, songs) {
                    val byId = songs.associateBy { it.id }
                    PlaylistSummaryLogic.totalDurationMs(playlist.songIds.mapNotNull { byId[it] })
                }
                PlaylistCollageCover(
                    songs = coverSongs,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                    Text(
                        text = "${playlist.songIds.size} canciones • ${PlaylistSummaryLogic.formatTotalDuration(totalMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFC5D2E0),
                        maxLines = 1
                    )
                }
            }

            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Eliminar playlist ${playlist.name}",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/**
 * Portada collage 2x2 de la playlist. Rellena los huecos con el icono HUD si
 * hay menos de cuatro canciones con carátula.
 */
@Suppress("LongMethod")
@Composable
private fun PlaylistCollageCover(
    songs: List<MediaModel>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val artworkSongs = remember(songs) { songs.filter { it.artworkUri != null }.take(4) }
    Box(
        modifier = modifier
            .shadow(3.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1E2840))
    ) {
        if (artworkSongs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                for (row in 0 until 2) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        for (col in 0 until 2) {
                            val idx = row * 2 + col
                            val song = artworkSongs.getOrNull(idx)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .background(Color(0xFF1E2840))
                            ) {
                                if (song?.artworkUri != null) {
                                    val imageRequest = remember(song.artworkUri) {
                                        coil.request.ImageRequest.Builder(context)
                                            .data(song.artworkUri)
                                            .size(96, 96)
                                            .crossfade(false)
                                            .build()
                                    }
                                    coil.compose.AsyncImage(
                                        model = imageRequest,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else if (idx == 0) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.QueueMusic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                                        modifier = Modifier
                                            .size(18.dp)
                                            .align(Alignment.Center)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(3.dp)
                .size(16.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.AutoMirrored.Filled.QueueMusic,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(10.dp)
            )
        }
    }
}
