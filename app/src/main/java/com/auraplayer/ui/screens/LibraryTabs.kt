package com.auraplayer.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalView
import com.auraplayer.audio.AuraHaptic
import com.auraplayer.audio.StemMixerManager
import com.auraplayer.audio.SmartSleepSensorManager
import com.auraplayer.ui.components.AlphabetFastScroller
import com.auraplayer.ui.components.DaveRadarDialog
import com.auraplayer.ui.components.OledSaverDialog
import com.auraplayer.ui.components.RelaxAmbienceDialog
import com.auraplayer.ui.components.ShimmerListPlaceholder
import com.auraplayer.ui.components.StemMixerDialog
import com.auraplayer.ui.components.MysteriousThemeDialog
import com.auraplayer.ui.components.StoryCardDialog
import com.auraplayer.ui.components.TikTokDownloaderDialog
import com.auraplayer.ui.components.InstagramDownloaderDialog
import com.auraplayer.ui.components.FacebookDownloaderDialog
import com.auraplayer.ui.components.WhatsAppStatusDialog
import com.auraplayer.ui.components.ViralAudioStudioDialog
import com.auraplayer.ui.components.CoverFlowAlbumsCarousel
import com.auraplayer.ui.components.AlbumModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import com.auraplayer.ui.components.AudioCutterDialog
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.FiberNew
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storage
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import com.auraplayer.ui.motion.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.auraplayer.util.DynamicArtworkTheme
import coil.request.ImageRequest
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WorkspacePremium
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.FavoritesManager
import com.auraplayer.data.repository.SettingsManager
import com.auraplayer.data.model.toTrackMetadata
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.deathnote.DeathNoteLogic
import com.auraplayer.ui.deathnote.DeathNoteSeal
import com.auraplayer.data.repository.Playlist
import com.auraplayer.data.repository.PlaylistManager
import com.auraplayer.ui.components.TagEditorDialog
import androidx.compose.material.icons.filled.QrCode2
import com.auraplayer.ui.components.QrShareDialog
import com.auraplayer.ui.components.DaveMagicHubSheet
import com.auraplayer.ui.components.SongOptionsBottomSheet
import com.auraplayer.ui.components.DaveSortBottomSheet
import java.io.File

private const val COMPACT_ALBUM_COLUMNS = 3
private const val COMFORT_ALBUM_COLUMNS = 2
private val AlbumGridPlaceholder = Color(0xFF1E2840)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlbumsTabContent(
    songs: List<MediaModel>,
    currentMedia: MediaModel?,
    favoritesManager: FavoritesManager,
    selectedAlbumForView: String?,
    onSelectAlbum: (String?) -> Unit,
    isMysterious: Boolean,
    onPlayQueue: (List<MediaModel>, Boolean) -> Unit,
    onShuffleAll: (List<MediaModel>) -> Unit,
    onContinueContext: (List<MediaModel>, Int, Long) -> Unit,
    onSongOptions: (MediaModel) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val albumSettings = remember(context) { SettingsManager.getInstance(context) }
    val albumGridView = albumSettings.albumGridView
    val compactDensity = albumSettings.compactDensity
                    val currentAlbumName = selectedAlbumForView
                    if (currentAlbumName != null) {
                        val albumSongs = remember(currentAlbumName, songs) {
                            songs.filter { (it.album.ifBlank { "Álbum Desconocido" }) == currentAlbumName }
                        }
                        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
                            // Sub-header with Back Button, Album Name, Artist, Play and Shuffle
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { onSelectAlbum(null) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Volver a Álbumes",
                                            tint = Color.White
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = currentAlbumName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${albumSongs.size} canciones • ${albumSongs.firstOrNull()?.artist ?:"Varios Artistas"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF00F0FF)
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Button(
                                        onClick = {
                                            if (albumSongs.isNotEmpty()) {
                                                onPlayQueue(albumSongs, false)
                                                com.auraplayer.util.PlaybackContextStore.set(
                                                    context,
                                                    com.auraplayer.util.PlaybackContextStore.TYPE_ALBUM,
                                                    currentAlbumName,
                                                    currentAlbumName
                                                )
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(androidx.compose.ui.res.stringResource(com.auraplayer.R.string.action_play), fontSize = 12.sp)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    IconButton(
                                        onClick = {
                                            if (albumSongs.isNotEmpty()) {
                                                onShuffleAll(albumSongs)
                                                com.auraplayer.util.PlaybackContextStore.set(
                                                    context,
                                                    com.auraplayer.util.PlaybackContextStore.TYPE_ALBUM,
                                                    currentAlbumName,
                                                    currentAlbumName
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF00F0FF).copy(alpha = 0.2f))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Shuffle,
                                            contentDescription = "Mezclar álbum",
                                            tint = Color(0xFF00F0FF),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            val albumResume = com.auraplayer.util.PlaybackContextStore.getResume(context)
                            val albumResumeIdx = if (
                                albumResume != null &&
                                albumResume.type == com.auraplayer.util.PlaybackContextStore.TYPE_ALBUM &&
                                albumResume.id == currentAlbumName
                            ) albumSongs.indexOfFirst { it.id == albumResume.songId } else -1
                            if (albumResume != null && albumResumeIdx >= 0) {
                                ContinuePlaybackCard(
                                    songTitle = albumSongs[albumResumeIdx].title,
                                    contextLabel = currentAlbumName,
                                    onClick = {
                                        com.auraplayer.util.PlaybackContextStore.set(
                                            context,
                                            com.auraplayer.util.PlaybackContextStore.TYPE_ALBUM,
                                            currentAlbumName,
                                            currentAlbumName
                                        )
                                        onContinueContext(albumSongs, albumResumeIdx, albumResume.posMs)
                                    }
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }

                            if (albumSongs.isEmpty()) {
                                EmptyListMessage(androidx.compose.ui.res.stringResource(com.auraplayer.R.string.empty_album_songs))
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = 140.dp)
                                ) {
                                    itemsIndexed(albumSongs, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { songIndex, song ->
                                        SongListItem(
                                            song = song,
                                            isSelected = currentMedia?.id == song.id,
                                            isFavorite = favoritesManager.isFavorite(song.id),
                                            isMysterious = isMysterious,
                                            onClick = {
                                                com.auraplayer.util.PlaybackContextStore.set(
                                                    context,
                                                    com.auraplayer.util.PlaybackContextStore.TYPE_ALBUM,
                                                    currentAlbumName,
                                                    currentAlbumName
                                                )
                                                onContinueContext(albumSongs, songIndex, 0L)
                                            },
                                            onLongClick = { onSongOptions(song) },
                                            onOptionsClick = { onSongOptions(song) }
                                        )
                                    }
                                }
                            }
                        }
                    } else if (albumGridView) {
                        AlbumsGridContent(
                            songs = songs,
                            compact = compactDensity,
                            onOpenAlbum = { name -> onSelectAlbum(name) },
                            onPlayAlbum = { name ->
                                val albSongs = songs.filter { (it.album.ifBlank { "Álbum Desconocido" }) == name }
                                if (albSongs.isNotEmpty()) {
                                    com.auraplayer.util.PlaybackContextStore.set(
                                        context,
                                        com.auraplayer.util.PlaybackContextStore.TYPE_ALBUM,
                                        name,
                                        name
                                    )
                                    onContinueContext(albSongs, 0, 0L)
                                }
                            }
                        )
                    } else {
                        CoverFlowAlbumsCarousel(
                            songs = songs,
                            onPlayAlbum = { albSongs, startIdx ->
                                if (albSongs.isNotEmpty()) {
                                    val safeIndex = startIdx.coerceIn(0, albSongs.lastIndex)
                                    val songToPlay = albSongs[safeIndex]
                                    val albumName = songToPlay.album.ifBlank { "Álbum Desconocido" }
                                    com.auraplayer.util.PlaybackContextStore.set(
                                        context,
                                        com.auraplayer.util.PlaybackContextStore.TYPE_ALBUM,
                                        albumName,
                                        albumName
                                    )
                                    onContinueContext(albSongs, safeIndex, 0L)
                                }
                            },
                            onOpenAlbumDetail = { album ->
                                onSelectAlbum(album.name)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

private data class AlbumGridEntry(
    val name: String,
    val artist: String,
    val songCount: Int,
    val artworkUri: android.net.Uri?
)

@Suppress("LongMethod")
@Composable
private fun AlbumsGridContent(
    songs: List<MediaModel>,
    compact: Boolean,
    onOpenAlbum: (String) -> Unit,
    onPlayAlbum: (String) -> Unit
) {
    val entries = remember(songs) {
        songs.groupBy { it.album.ifBlank { "Álbum Desconocido" } }
            .map { (name, tracks) ->
                AlbumGridEntry(
                    name = name,
                    artist = tracks.firstOrNull()?.artist?.ifBlank { "Varios Artistas" } ?: "Varios Artistas",
                    songCount = tracks.size,
                    artworkUri = tracks.firstOrNull { it.artworkUri != null }?.artworkUri
                )
            }
            .sortedBy { it.name.lowercase() }
    }
    if (entries.isEmpty()) {
        EmptyListMessage("Sin álbumes en tu biblioteca")
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (compact) COMPACT_ALBUM_COLUMNS else COMFORT_ALBUM_COLUMNS),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 140.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        gridItems(entries, key = { "album_grid_${it.name}" }) { album ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .semantics {
                        contentDescription = "Álbum ${album.name}, ${album.songCount} canciones"
                        role = Role.Button
                    }
                    .clickable { onOpenAlbum(album.name) }
                    .padding(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AlbumGridPlaceholder),
                    contentAlignment = Alignment.Center
                ) {
                    if (album.artworkUri != null) {
                        coil.compose.AsyncImage(
                            model = album.artworkUri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Album,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.62f))
                            .clickable { onPlayAlbum(album.name) }
                            .semantics {
                                contentDescription = "Reproducir álbum ${album.name}"
                                role = Role.Button
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(if (compact) 4.dp else 6.dp))
                Text(
                    text = album.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${album.artist} • ${album.songCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFC5D2E0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FavoritesTabContent(
    songs: List<MediaModel>,
    favoriteSongs: List<MediaModel>,
    currentMedia: MediaModel?,
    favoritesManager: FavoritesManager,
    lMode: Boolean,
    shinigamiEyes: Boolean,
    dnAccent: Color,
    isMysterious: Boolean,
    onContinueContext: (List<MediaModel>, Int, Long) -> Unit,
    onSongOptions: (MediaModel) -> Unit,
    favoritesRevision: Int = 0,
) {
    val context = LocalContext.current
    val view = LocalView.current
                    val judgedExtraSongs = remember(songs, favoriteSongs, favoritesRevision) {
                        songs.filter { song ->
                            favoritesManager.isJudged(song.id) && favoriteSongs.none { it.id == song.id }
                        }
                    }
                    if (favoriteSongs.isEmpty() && judgedExtraSongs.isEmpty()) {
                        EmptyListMessage(androidx.compose.ui.res.stringResource(com.auraplayer.R.string.empty_favorites))
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 140.dp)
                        ) {
                            item(key = "dn_escritos_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "ESCRITOS // JUZGADOS",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.2.sp,
                                        color = dnAccent
                                    )
                                    Text(
                                        text = "${favoriteSongs.size + judgedExtraSongs.size}",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 12.sp,
                                        letterSpacing = 0.8.sp,
                                        color = DeathNoteColors.Muted
                                    )
                                }
                            }
                            itemsIndexed(favoriteSongs, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { songIndex, song ->
                                SongListItem(
                                    song = song,
                                    isSelected = currentMedia?.id == song.id,
                                    isFavorite = true,
                                    isJudged = true,
                                    rowIndex = songIndex,
                                    lMode = lMode,
                                    shinigamiEyes = shinigamiEyes,
                                    isMysterious = isMysterious,
                                    onClick = {
                                        com.auraplayer.util.PlaybackContextStore.clear(context)
                                        onContinueContext(favoriteSongs, songIndex, 0L)
                                    },
                                    onLongClick = { onSongOptions(song) },
                                    onOptionsClick = { onSongOptions(song) }
                                )
                            }
                            if (judgedExtraSongs.isNotEmpty()) {
                                item(key = "dn_judged_header") {
                                    Text(
                                        text = "JUZGADOS SIN FAVORITO",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.1.sp,
                                        color = DeathNoteColors.Muted,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                                itemsIndexed(judgedExtraSongs, key = { _, song -> "j_${song.id}" }, contentType = { _, _ -> "song" }) { songIndex, song ->
                                    SongListItem(
                                        song = song,
                                        isSelected = currentMedia?.id == song.id,
                                        isFavorite = favoritesRevision.let { favoritesManager.isFavorite(song.id) },
                                        isJudged = true,
                                        rowIndex = favoriteSongs.size + songIndex,
                                        lMode = lMode,
                                        shinigamiEyes = shinigamiEyes,
                                        isMysterious = isMysterious,
                                        onClick = {
                                            com.auraplayer.util.PlaybackContextStore.clear(context)
                                            onContinueContext(judgedExtraSongs, songIndex, 0L)
                                        },
                                        onLongClick = { onSongOptions(song) },
                                        onOptionsClick = { onSongOptions(song) }
                                    )
                                }
                            }
                        }
                    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FoldersTabContent(
    songs: List<MediaModel>,
    currentMedia: MediaModel?,
    favoritesManager: FavoritesManager,
    selectedFolderForView: String?,
    onSelectFolder: (String?) -> Unit,
    isMysterious: Boolean,
    onSongClick: (MediaModel) -> Unit,
    onShuffleAll: (List<MediaModel>) -> Unit,
    onContinueContext: (List<MediaModel>, Int, Long) -> Unit,
    onSongOptions: (MediaModel) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
                    val folderGroups = remember(songs) {
                        songs.groupBy { it.folderName.ifEmpty { "Música" } }
                    }
                    val currentFolder = selectedFolderForView
                    if (currentFolder != null) {
                        val folderSongs = folderGroups[currentFolder] ?: emptyList()
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Sub-header with Back Button and Quick Play / Shuffle
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { onSelectFolder(null) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Volver",
                                            tint = Color.White
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = currentFolder,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${folderSongs.size} canciones",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF38BDF8)
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    // Play All
                                    Button(
                                        onClick = { folderSongs.firstOrNull()?.let { onSongClick(it) } },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(androidx.compose.ui.res.stringResource(com.auraplayer.R.string.action_play), fontSize = 12.sp)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    // Shuffle Folder
                                    IconButton(
                                        onClick = { onShuffleAll(folderSongs) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF8B5CF6).copy(alpha = 0.2f))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Shuffle,
                                            contentDescription = "Mezclar carpeta",
                                            tint = Color(0xFFA78BFA),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            if (folderSongs.isEmpty()) {
                                EmptyListMessage(androidx.compose.ui.res.stringResource(com.auraplayer.R.string.empty_folder))
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = 140.dp)
                                ) {
                                    itemsIndexed(folderSongs, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { songIndex, song ->
                                        SongListItem(
                                            song = song,
                                            isSelected = currentMedia?.id == song.id,
                                            isFavorite = favoritesManager.isFavorite(song.id),
                                            isMysterious = isMysterious,
                                            onClick = {
                                                com.auraplayer.util.PlaybackContextStore.clear(context)
                                                onContinueContext(folderSongs, songIndex, 0L)
                                            },
                                            onLongClick = { onSongOptions(song) },
                                            onOptionsClick = { onSongOptions(song) }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 140.dp)
                        ) {
                            items(folderGroups.keys.toList(), key = { it }) { folderName ->
                                val folderSongs = folderGroups[folderName] ?: emptyList()
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 5.dp)
                                        .shadow(
                                            elevation = if (isMysterious) 8.dp else 4.dp,
                                            shape = RoundedCornerShape(18.dp),
                                            spotColor = if (isMysterious) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                            ambientColor = Color.Black
                                        )
                                        .clip(RoundedCornerShape(18.dp))
                                        .border(
                                            width = 0.8.dp,
                                            color = if (isMysterious) Color(0xFFB388FF).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                        .background(
                                            if (isMysterious) SongItemBgMystUnselected
                                            else Brush.verticalGradient(
                                                listOf(
                                                    Color(0xFF1C2538),
                                                    Color(0xFF0F1420)
                                                )
                                            )
                                        )
                                        .clickable {
                                            AuraHaptic.click(view)
                                            onSelectFolder(folderName)
                                        }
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
                                            Box(
                                                modifier = Modifier
                                                    .size(46.dp)
                                                    .shadow(3.dp, RoundedCornerShape(12.dp))
                                                    .clip(RoundedCornerShape(12.dp))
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
                                                    imageVector = Icons.Default.Folder,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Column {
                                                Text(
                                                    text = folderName,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White
                                                )
                                                Text(
                                                    text = "${folderSongs.size} canciones",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color(0xFFC5D2E0)
                                                )
                                            }
                                        }

                                        IconButton(
                                            onClick = {
                                                AuraHaptic.click(view)
                                                onShuffleAll(folderSongs)
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Shuffle,
                                                contentDescription = "Mezclar carpeta",
                                                tint = Color(0xFF38BDF8).copy(alpha = 0.8f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArtistsTabContent(
    songs: List<MediaModel>,
    currentMedia: MediaModel?,
    favoritesManager: FavoritesManager,
    playlistManager: PlaylistManager,
    selectedArtistForView: String?,
    onSelectArtist: (String?) -> Unit,
    isMysterious: Boolean,
    onPlayQueue: (List<MediaModel>, Boolean) -> Unit,
    onShuffleAll: (List<MediaModel>) -> Unit,
    onContinueContext: (List<MediaModel>, Int, Long) -> Unit,
    onSongOptions: (MediaModel) -> Unit,
    onOpenAlbum: (String) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
                    val artistGroups = remember(songs) {
                        songs.groupBy { it.artist.ifEmpty { "Artista desconocido" } }
                    }
                    val currentArtist = selectedArtistForView
                    if (currentArtist != null) {
                        val artistSongs = artistGroups[currentArtist] ?: emptyList()
                        val playCounts = remember(artistSongs) { playlistManager.getAllPlayCounts() }
                        val topSongs = remember(artistSongs, playCounts) {
                            artistSongs
                                .sortedWith(
                                    compareByDescending<MediaModel> { playCounts[it.id] ?: 0 }
                                        .thenBy { it.title.lowercase() }
                                )
                                .take(5)
                        }
                        val artistAlbums = remember(artistSongs) {
                            artistSongs
                                .filter { it.album.isNotBlank() }
                                .groupBy { it.album.trim() }
                                .map { (albumName, list) ->
                                    Triple(albumName, list.size, list.firstNotNullOfOrNull { it.artworkUri })
                                }
                                .sortedByDescending { it.second }
                        }
                        val albumNames = remember(artistAlbums) { artistAlbums.map { it.first }.toSet() }
                        val similarArtists = remember(artistGroups, currentArtist, albumNames) {
                            artistGroups.keys
                                .filter { it != currentArtist }
                                .sortedWith(
                                    compareByDescending<String> { other ->
                                        artistGroups[other].orEmpty()
                                            .count { it.album.trim() in albumNames }
                                    }.thenByDescending { artistGroups[it].orEmpty().size }
                                )
                                .take(8)
                        }
                        val artistArtwork = remember(artistSongs) {
                            artistSongs.firstNotNullOfOrNull { it.artworkUri }
                        }
                        val totalDurationMs = artistSongs.sumOf { it.duration }
                        val totalPlays = artistSongs.sumOf { playCounts[it.id] ?: 0 }
                        val totalMinutes = (totalDurationMs / 60000L)
                        val durationLabel = if (totalMinutes >= 60) {
                            "${totalMinutes / 60} h ${totalMinutes % 60} min"
                        } else {
                            "$totalMinutes min"
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 140.dp)
                        ) {
                            // Cabecera hero del artista
                            item(key = "artist_hero") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .shadow(6.dp, RoundedCornerShape(22.dp))
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.38f),
                                                    Color(0xFF1B1438),
                                                    Color(0xFF0D1020)
                                                )
                                            )
                                        )
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
                                            RoundedCornerShape(22.dp)
                                        )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(
                                                onClick = { onSelectArtist(null) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color.Black.copy(alpha = 0.3f))
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                    contentDescription = "Volver a artistas",
                                                    tint = Color.White
                                                )
                                            }
                                            Spacer(modifier = Modifier.weight(1f))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color.Black.copy(alpha = 0.3f))
                                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                            ) {
                                                Text(
                                                    text = "ARTISTA",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 1.2.sp,
                                                    color = MaterialTheme.colorScheme.secondary
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(10.dp))

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(92.dp)
                                                    .shadow(5.dp, CircleShape, spotColor = Color.Black)
                                                    .clip(CircleShape)
                                                    .background(
                                                        Brush.verticalGradient(
                                                            listOf(
                                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f),
                                                                Color(0xFF2A1B5E)
                                                            )
                                                        )
                                                    )
                                                    .border(
                                                        2.dp,
                                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f),
                                                        CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (artistArtwork != null) {
                                                    AsyncImage(
                                                        model = artistArtwork,
                                                        contentDescription = "Imagen de $currentArtist",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .clip(CircleShape)
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Default.Person,
                                                        contentDescription = null,
                                                        tint = Color.White.copy(alpha = 0.9f),
                                                        modifier = Modifier.size(46.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = currentArtist,
                                                    style = MaterialTheme.typography.headlineSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color.White,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = "En tu biblioteca",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color.White.copy(alpha = 0.72f)
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(14.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    AuraHaptic.click(view)
                                                    if (artistSongs.isNotEmpty()) {
                                                        onPlayQueue(artistSongs, false)
                                                    }
                                                },
                                                enabled = artistSongs.isNotEmpty(),
                                                shape = RoundedCornerShape(14.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = MaterialTheme.colorScheme.secondary
                                                ),
                                                modifier = Modifier.weight(1f).height(42.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.PlayArrow,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "Reproducir",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    AuraHaptic.click(view)
                                                    onShuffleAll(artistSongs)
                                                },
                                                enabled = artistSongs.isNotEmpty(),
                                                shape = RoundedCornerShape(14.dp),
                                                border = androidx.compose.foundation.BorderStroke(
                                                    1.dp,
                                                    Color.White.copy(alpha = 0.25f)
                                                ),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = Color.White
                                                ),
                                                modifier = Modifier.weight(1f).height(42.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Shuffle,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "Mezclar",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(12.dp))

                                        // Estadísticas del artista
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            ArtistStatChip(value = "${artistSongs.size}", label = "canciones", modifier = Modifier.weight(1f))
                                            ArtistStatChip(value = "${artistAlbums.size}", label = "álbumes", modifier = Modifier.weight(1f))
                                            ArtistStatChip(value = durationLabel, label = "duración", modifier = Modifier.weight(1f))
                                            ArtistStatChip(value = "$totalPlays", label = "escuchas", modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }

                            if (artistSongs.isEmpty()) {
                                item(key = "artist_empty") {
                                    EmptyListMessage(
                                        androidx.compose.ui.res.stringResource(com.auraplayer.R.string.no_songs),
                                        isMysterious
                                    )
                                }
                            } else {
                                // Top canciones por reproducciones
                                item(key = "artist_top_header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "TOP CANCIONES",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.1.sp,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                        Text(
                                            text = "Más escuchadas",
                                            fontSize = 12.sp,
                                            color = Color(0xFFC5D2E0)
                                        )
                                    }
                                }
                                items(topSongs, key = { "top_${it.id}" }, contentType = { "top_song" }) { song ->
                                    Box(modifier = Modifier.padding(horizontal = 4.dp)) {
                                        SongListItem(
                                            song = song,
                                            isSelected = currentMedia?.id == song.id,
                                            isFavorite = favoritesManager.isFavorite(song.id),
                                            isMysterious = isMysterious,
                                            onClick = {
                                                val artistSongIndex = artistSongs
                                                    .indexOfFirst { it.id == song.id }
                                                    .coerceAtLeast(0)
                                                com.auraplayer.util.PlaybackContextStore.clear(context)
                                                onContinueContext(artistSongs, artistSongIndex, 0L)
                                            },
                                            onLongClick = { onSongOptions(song) },
                                            onOptionsClick = { onSongOptions(song) }
                                        )
                                    }
                                }

                                // Álbumes del artista
                                if (artistAlbums.isNotEmpty()) {
                                    item(key = "artist_albums_header") {
                                        Text(
                                            text = "ÁLBUMES",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.1.sp,
                                            color = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)
                                        )
                                    }
                                    item(key = "artist_albums_row") {
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            items(artistAlbums, key = { it.first }) { (albumName, count, artwork) ->
                                                Column(
                                                    modifier = Modifier
                                                        .width(116.dp)
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .background(Color(0xFF141A2A))
                                                        .clickable {
                                                            AuraHaptic.click(view)
                                                            onOpenAlbum(albumName)
                                                        }
                                                        .padding(8.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .aspectRatio(1f)
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .background(Color(0xFF1E293B)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        if (artwork != null) {
                                                            AsyncImage(
                                                                model = artwork,
                                                                contentDescription = "Álbum $albumName",
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxSize()
                                                            )
                                                        } else {
                                                            Icon(
                                                                imageVector = Icons.Default.Album,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.secondary,
                                                                modifier = Modifier.size(30.dp)
                                                            )
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = albumName,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = Color.White,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "$count canciones",
                                                        fontSize = 12.sp,
                                                        color = Color(0xFFC5D2E0),
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Artistas similares / en tu biblioteca
                                if (similarArtists.isNotEmpty()) {
                                    item(key = "artist_similar_header") {
                                        Text(
                                            text = "TAMBIÉN EN TU BIBLIOTECA",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.1.sp,
                                            color = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                                        )
                                    }
                                    item(key = "artist_similar_row") {
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            items(similarArtists, key = { "similar_$it" }) { otherName ->
                                                val otherSongs = artistGroups[otherName].orEmpty()
                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(Color(0xFF141A2A))
                                                        .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
                                                        .clickable {
                                                            AuraHaptic.click(view)
                                                            onSelectArtist(otherName)
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Person,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.secondary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Column {
                                                        Text(
                                                            text = otherName,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = Color.White,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${otherSongs.size} canciones",
                                                            fontSize = 12.sp,
                                                            color = Color(0xFFC5D2E0)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Todas las canciones
                                item(key = "artist_all_header") {
                                    Text(
                                        text = "TODAS LAS CANCIONES",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.1.sp,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)
                                    )
                                }
                                itemsIndexed(artistSongs, key = { _, song -> "all_${song.id}" }, contentType = { _, _ -> "song" }) { songIndex, song ->
                                    SongListItem(
                                        song = song,
                                        isSelected = currentMedia?.id == song.id,
                                        isFavorite = favoritesManager.isFavorite(song.id),
                                        isMysterious = isMysterious,
                                        onClick = {
                                            com.auraplayer.util.PlaybackContextStore.clear(context)
                                            onContinueContext(artistSongs, songIndex, 0L)
                                        },
                                        onLongClick = { onSongOptions(song) },
                                        onOptionsClick = { onSongOptions(song) }
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 140.dp)
                        ) {
                            items(artistGroups.keys.toList(), key = { it }) { artistName ->
                                val artistSongs = artistGroups[artistName] ?: emptyList()
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 5.dp)
                                        .shadow(
                                            elevation = 4.dp,
                                            shape = RoundedCornerShape(16.dp),
                                            spotColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f),
                                            ambientColor = Color.Black
                                        )
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color(0xFF1C2538),
                                                    Color(0xFF0F1420)
                                                )
                                            )
                                        )
                                        .clickable {
                                            AuraHaptic.click(view)
                                            onSelectArtist(artistName)
                                        }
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
                                            Box(
                                                modifier = Modifier
                                                    .size(46.dp)
                                                    .shadow(3.dp, RoundedCornerShape(12.dp))
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(
                                                        Brush.verticalGradient(
                                                            listOf(
                                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f),
                                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f)
                                                            )
                                                        )
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Person,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.secondary,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Column {
                                                Text(
                                                    text = artistName,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White
                                                )
                                                Text(
                                                    text = "${artistSongs.size} canciones",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color(0xFFC5D2E0)
                                                )
                                            }
                                        }

                                        IconButton(
                                            onClick = {
                                                AuraHaptic.click(view)
                                                onShuffleAll(artistSongs)
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Shuffle,
                                                contentDescription = "Mezclar artista",
                                                tint = Color(0xFFA78BFA).copy(alpha = 0.8f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
}
