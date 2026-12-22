package com.auraplayer.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicScreen(
    songs: List<MediaModel>,
    isLoading: Boolean,
    currentMedia: MediaModel?,
    favoritesManager: FavoritesManager,
    playlistManager: PlaylistManager,
    onSongClick: (MediaModel) -> Unit,
    onPlayNext: (MediaModel) -> Unit,
    onAddToQueue: (MediaModel) -> Unit,
    onSaveTags: (song: MediaModel, title: String, artist: String, album: String, genre: String, year: String, coverUri: android.net.Uri?) -> Unit,
    onDeleteSong: (MediaModel) -> Unit,
    onFetchCover: (MediaModel) -> Unit,
    onOpenSleepTimer: () -> Unit,
    onCheckUpdates: () -> Unit = {},
    onOpenRoulette: () -> Unit = {},
    onOpenDiagnostic: () -> Unit = {},
    onOpenTournament: () -> Unit = {},
    onOpenJukebox: () -> Unit = {},
    onOpenOracle: () -> Unit = {},
    onOpenAlarm: () -> Unit = {},
    onToggleWifiServer: () -> Unit = {},
    isWifiServerRunning: Boolean = false,
    onOpenQuiz: () -> Unit = {},
    onOpenAchievements: () -> Unit = {},
    onOpenBpmWorkout: () -> Unit = {},
    onOpenBinaural: () -> Unit = {},
    onOpenTimeCapsule: () -> Unit = {},
    onOpenBatchCleaner: () -> Unit = {},
    onToggleAirGestures: () -> Unit = {},
    isAirGesturesActive: Boolean = false,
    onToggleShake: () -> Unit = {},
    isShakeActive: Boolean = false,
    onToggleFlashlight: () -> Unit = {},
    isFlashlightActive: Boolean = false,
    onToggleVirtualDj: () -> Unit = {},
    isVirtualDjActive: Boolean = false,
    onToggleBubble: () -> Unit = {},
    isBubbleActive: Boolean = false,
    onOpenHeadphones: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenAiPlaylist: () -> Unit = {},
    onOpenDuplicateCleaner: () -> Unit = {},
    onOpenBackupRestore: () -> Unit = {},
    onOpenFolderShield: () -> Unit = {},
    onOpenInsights: () -> Unit = {},
    onOpenBatchCovers: () -> Unit = {},
    onOpenKaraokeDj: () -> Unit = {},
    onOpenCarMode: () -> Unit = {},
    onOpenZap: () -> Unit = {},
    onOpenMoodWheel: () -> Unit = {},
    onOpenVideoExtractor: () -> Unit = {},
    onOpenPartyLink: () -> Unit = {},
    userManager: com.auraplayer.data.repository.UserManager,
    onOpenAuth: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onRefreshLibrary: () -> Unit = {},
    onShuffleAll: (List<MediaModel>) -> Unit = {},
    onSearchOnline: (String) -> Unit = {},
    cuadernoInput: com.auraplayer.data.repository.CuadernoReglasInput = com.auraplayer.data.repository.CuadernoReglasInput(),
    remoteNotebookRules: List<String> = emptyList(),
    onPlayQueue: (List<MediaModel>, Boolean) -> Unit = { _, _ -> },
    onFavoritesChanged: () -> Unit = {},
    onFavoriteToggled: (MediaModel, Boolean) -> Unit = { _, _ -> },
    currentAccent: String = "MYSTIC_OBSIDIAN",
    onAccentChange: (String) -> Unit = {},
    onContinueContext: (List<MediaModel>, Int, Long) -> Unit = { _, _, _ -> },
    searchFocusRequest: Int = 0,
    isRestricted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val songsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
    stringResource(com.auraplayer.R.string.tab_songs),
    stringResource(com.auraplayer.R.string.tab_albums),
    stringResource(com.auraplayer.R.string.tab_playlists),
    stringResource(com.auraplayer.R.string.tab_favorites),
    stringResource(com.auraplayer.R.string.tab_folders),
    stringResource(com.auraplayer.R.string.tab_artists)
)

    // Filter & Sort States
    // 0: Todas, 1: Descargas, 2: Recientes, 3: Más Escuchadas, 4: HD/Lossless, 5: Favoritas, 6: Cortas, 7: Largas
    var selectedFilterIndex by rememberSaveable { mutableIntStateOf(0) }
    var selectedSortMode by rememberSaveable { mutableIntStateOf(0) } // 0: Recién Descargadas, 1: Título, 2: Artista, 3: Duración, 4: Más Escuchadas
    var showSortMenu by remember { mutableStateOf(false) }
    var showToolsMenu by remember { mutableStateOf(false) }
    var showMysteriousThemeDialog by remember { mutableStateOf(false) }
    var showRelaxDialog by remember { mutableStateOf(false) }
    var showRadarDialog by remember { mutableStateOf(false) }
    var showViralStudio by remember { mutableStateOf(false) }
    var showOledSaver by remember { mutableStateOf(false) }
    var showStemMixer by remember { mutableStateOf(false) }
    var showTikTokDownloader by remember { mutableStateOf(false) }
    var showInstagramDownloader by remember { mutableStateOf(false) }
    var showFacebookDownloader by remember { mutableStateOf(false) }
    var showWhatsAppStatusDialog by remember { mutableStateOf(false) }
    var songForStoryMaker by remember { mutableStateOf<MediaModel?>(null) }
    val stemManager = remember { StemMixerManager.getInstance(context) }
    val sleepSensorManager = remember { SmartSleepSensorManager(context) }
    val lyricsManager = remember { com.auraplayer.data.repository.LyricsManager(context) }
    val searchHistoryManager = remember { com.auraplayer.data.repository.SearchHistoryManager.getInstance(context) }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var incognitoEnabled by remember { mutableStateOf(com.auraplayer.util.IncognitoMode.isEnabled(context)) }
    val musicLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(musicLifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                incognitoEnabled = com.auraplayer.util.IncognitoMode.isEnabled(context)
            }
        }
        musicLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { musicLifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(searchFocusRequest) {
        if (searchFocusRequest > 0) {
            selectedTab = 0
            try {
                delay(250L)
                searchFocusRequester.requestFocus()
                keyboardController?.show()
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(searchQuery) {
        if (searchQuery.trim().length >= 3) {
            delay(1200)
            searchHistoryManager.addQuery(searchQuery.trim())
        }
    }

    var selectedSongForMenu by remember { mutableStateOf<MediaModel?>(null) }
    var songToDelete by remember { mutableStateOf<MediaModel?>(null) }
    var songForQrShare by remember { mutableStateOf<MediaModel?>(null) }
    var playlistForQrShare by remember { mutableStateOf<Pair<String, String>?>(null) }
    var songForDetails by remember { mutableStateOf<MediaModel?>(null) }
    var selectedSongForTagEdit by remember { mutableStateOf<MediaModel?>(null) }
    var songToAddToPlaylist by remember { mutableStateOf<MediaModel?>(null) }
    var songToCut by remember { mutableStateOf<MediaModel?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedSongIds by remember { mutableStateOf(setOf<Long>()) }

    // Custom Playlist & Album view / create state
    var exportPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    val exportM3u8 = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.apple.mpegurl")
    ) { destination ->
        val id = exportPlaylistId
        exportPlaylistId = null
        if (destination != null && id != null) {
            scope.launch {
                val message = try {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        val list = playlistManager.getPlaylists().first { it.id == id }
                        val ids = list.songIds.toHashSet()
                        val available = songs.filter { it.id in ids }
                        playlistManager.exportPlaylistToM3u8(context, destination, list, available)
                        val missing = ids.size - available.size
                        "M3U8 guardado · ${available.size} canciones" +
                            if (missing > 0) " · $missing no disponibles" else ""
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    "No se pudo guardar la lista M3U8"
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }
    var exportXspfPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    val exportXspf = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/xspf+xml")
    ) { destination ->
        val id = exportXspfPlaylistId
        exportXspfPlaylistId = null
        if (destination != null && id != null) {
            scope.launch {
                val message = try {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        val list = playlistManager.getPlaylists().first { it.id == id }
                        val portable = com.auraplayer.util.PlaylistPortability.fromMedia(list.name, list.songIds, songs)
                        val xml = com.auraplayer.util.PlaylistPortability.encodeXspf(portable)
                        context.contentResolver.openOutputStream(destination)?.use { out ->
                            out.write(xml.toByteArray(Charsets.UTF_8))
                        } ?: throw IllegalStateException("No se pudo abrir el destino")
                        "XSPF guardado · ${portable.tracks.size} canciones"
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    "No se pudo guardar la lista XSPF"
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }
    var selectedPlaylistForView by remember { mutableStateOf<Playlist?>(null) }
    var selectedAlbumForView by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedFolderForView by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedArtistForView by rememberSaveable { mutableStateOf<String?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var playlistSubCategory by rememberSaveable { mutableIntStateOf(0) } // 0: Mis Playlists, 1: Top Escuchadas, 2: Historial
    var playlistsRevision by remember { mutableIntStateOf(0) }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val spokenMatches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = spokenMatches?.firstOrNull()?.trim()
            if (!spoken.isNullOrBlank()) {
                searchQuery = spoken
                AuraHaptic.click(view)
                Toast.makeText(context, "Buscando: \"$spoken\"", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // BackHandler to handle playlist view, album view, folder view, artist view, search query, or sub-tab navigation
    BackHandler(enabled = selectedPlaylistForView != null || selectedAlbumForView != null || selectedFolderForView != null || selectedArtistForView != null || searchQuery.isNotBlank() || selectedTab != 0 || selectedFilterIndex != 0) {
        if (selectedPlaylistForView != null) {
            selectedPlaylistForView = null
        } else if (selectedAlbumForView != null) {
            selectedAlbumForView = null
        } else if (selectedFolderForView != null) {
            selectedFolderForView = null
        } else if (selectedArtistForView != null) {
            selectedArtistForView = null
        } else if (searchQuery.isNotBlank()) {
            searchQuery = ""
        } else if (selectedFilterIndex != 0) {
            selectedFilterIndex = 0
        } else if (selectedTab != 0) {
            selectedTab = 0
        }
    }

    val settings = remember { com.auraplayer.data.repository.SettingsManager.getInstance(context) }
    var dnFavoritesRevision by remember { mutableIntStateOf(0) }
    val dnUserManager = remember { com.auraplayer.data.repository.UserManager(context) }
    val dnLMode = settings.lModeEnabled
    val dnShinigamiEyes = settings.isShinigamiEyesEnabled(dnUserManager.currentUser?.isCreator == true)
    val dnAccent = if (dnLMode) DeathNoteColors.ColdTeal else com.auraplayer.ui.theme.CursedNotebookColors.Crimson
    val folderShield = remember { com.auraplayer.data.repository.FolderShieldManager.getInstance(context) }

    // Process Filter and Sort
    val filteredSongs = remember(
        songs,
        searchQuery,
        selectedFilterIndex,
        selectedSortMode,
        favoritesManager,
        settings.hideShortAudioDurationSec,
        folderShield.isShortTracksFilterEnabled,
        folderShield.minTrackDurationSeconds,
        folderShield.isWhatsAppFilterEnabled,
        folderShield.isTelegramFilterEnabled,
        folderShield.isRingtonesFilterEnabled,
        folderShield.isVideoAudioFilterEnabled,
        folderShield.isCallRecordingsFilterEnabled
    ) {
        val shieldFiltered = folderShield.filterSongs(songs)
        val baseSongs = shieldFiltered

        var list = if (searchQuery.isBlank()) baseSongs
        else {
            val normQuery = normalizeSearchText(searchQuery.trim())
            baseSongs.filter {
                val normTitle = normalizeSearchText(it.title)
                val normArtist = normalizeSearchText(it.artist)
                val normAlbum = normalizeSearchText(it.album)
                normTitle.contains(normQuery) ||
                normArtist.contains(normQuery) ||
                normAlbum.contains(normQuery) ||
                it.title.contains(searchQuery, ignoreCase = true) ||
                it.artist.contains(searchQuery, ignoreCase = true) ||
                lyricsManager.hasCachedLyricsMatching(it, searchQuery)
            }
        }

        // Apply quick filter
        list = when (selectedFilterIndex) {
            1 -> list.filter {
                val p = it.path.lowercase()
                p.contains("/download") || p.contains("snaptube") || p.contains("descargas") || it.folderName.equals("download", true) || it.folderName.equals("snaptube", true)
            }
            2 -> {
                val recentIds = playlistManager.getRecentlyPlayedIds()
                val idMap = list.associateBy { it.id }
                recentIds.mapNotNull { idMap[it] }
            }
            3 -> playlistManager.getMostPlayedSongs(list)
            4 -> list.filter {
                val ext = File(it.path).extension.lowercase()
                ext in listOf("flac","wav","m4a","alac","dsf","dff")
            }
            5 -> list.filter { playlistManager.getPlayCount(it.id) == 0 } // Joyas Olvidadas
            6 -> list.filter { it.duration in 1..150000L } // < 2.5 min
            7 -> list.filter { it.duration >= 240000L } // > 4 min
            8 -> list.filter { com.auraplayer.data.repository.LocalMusicMapper.isLocalTrack(it) } // Locales
            com.auraplayer.util.SmartLibraryFilters.INDEX_NO_COVER,
            com.auraplayer.util.SmartLibraryFilters.INDEX_NO_ARTIST,
            com.auraplayer.util.SmartLibraryFilters.INDEX_ADDED_THIS_MONTH ->
                com.auraplayer.util.SmartLibraryFilters.apply(selectedFilterIndex, list) ?: list
            else -> list
        }

        // Apply sort (keep chronological order for Recientes escuchadas)
        if (selectedFilterIndex == 2) {
            list
        } else {
            when (selectedSortMode) {
                0 -> list.sortedWith(compareByDescending<MediaModel> { it.dateAdded }.thenBy { it.title.lowercase() }) // Recién Descargadas / Más nuevas
                1 -> list.sortedBy { it.title.lowercase() }
                2 -> list.sortedBy { it.artist.lowercase() }
                3 -> list.sortedByDescending { it.duration }
                4 -> list.sortedByDescending { playlistManager.getPlayCount(it.id) }
                else -> list.sortedWith(compareByDescending<MediaModel> { it.dateAdded }.thenBy { it.title.lowercase() })
            }
        }
    }

    val favoriteSongs = remember(songs, favoritesManager) {
        val favIds = favoritesManager.getFavoriteIds()
        songs.filter { favIds.contains(it.id) }
    }

    val totalDurationFormatted = remember(songs) {
        val totalMs = songs.sumOf { it.duration }
        val hours = totalMs / (1000 * 60 * 60)
        val minutes = (totalMs / (1000 * 60)) % 60
        if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
    }

    val themePrimary = MaterialTheme.colorScheme.primary
    val themeSecondary = MaterialTheme.colorScheme.secondary
    val themeTertiary = MaterialTheme.colorScheme.tertiary
    val isMysterious = com.auraplayer.ui.theme.isMysteriousAccent(currentAccent)

    // Canción destinada por el azar cósmico: cambia cada día del año
    val dailyArcaneSong = remember(songs) {
        if (songs.isEmpty()) null
        else songs[java.time.LocalDate.now().dayOfYear % songs.size]
    }

    Box(modifier = modifier.fillMaxSize().background(com.auraplayer.ui.theme.CursedNotebookColors.Void)) {
        if (isMysterious) {
            com.auraplayer.ui.components.MysteriousAtmosphereLayer(intensity = 1.0f, isPlaying = false)
        }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        // Top Header Bar: Branding & Quick Action Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App Branding (Cursed Notebook Serif)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "DaVE",
                    fontFamily = com.auraplayer.ui.theme.CursedSerifFamily,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                    color = com.auraplayer.ui.theme.CursedNotebookColors.Bone
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "PLAYER",
                    fontFamily = com.auraplayer.ui.theme.CursedCondensedFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.0.sp,
                    color = com.auraplayer.ui.theme.CursedNotebookColors.Crimson
                )
            }

            // Quick Actions Cluster (desplazable en pantallas estrechas para que Perfil y Ajustes siempre queden accesibles)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                // Real-time Lunar Phase Button
                val lunarPhase = remember { com.auraplayer.audio.LunarPhaseManager.getCurrentPhase() }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .clickable {
                            AuraHaptic.click(view)
                            android.widget.Toast.makeText(
                                context,
                                "${lunarPhase.phaseEmoji} ${lunarPhase.phaseName} (${lunarPhase.illuminationPercent}% iluminada)\n${lunarPhase.mysticAuraDescription}",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.DarkMode,
                        contentDescription = "Fase lunar: ${lunarPhase.phaseName}",
                        tint = themeSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Modo incógnito (no guarda historial ni reanudación)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (incognitoEnabled) themePrimary.copy(alpha = 0.22f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        )
                        .border(
                            1.dp,
                            if (incognitoEnabled) themePrimary.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.08f),
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            AuraHaptic.click(view)
                            incognitoEnabled = !incognitoEnabled
                            com.auraplayer.util.IncognitoMode.setEnabled(context, incognitoEnabled)
                            Toast.makeText(
                                context,
                                if (incognitoEnabled) "Modo incógnito activado: no se guardará tu historial"
                                else "Modo incógnito desactivado",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (incognitoEnabled) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (incognitoEnabled) "Desactivar modo incógnito" else "Activar modo incógnito",
                        tint = if (incognitoEnabled) themePrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Sleep Timer Button
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .clickable {
                            AuraHaptic.click(view)
                            onOpenSleepTimer()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = "Temporizador",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Magic Tools Button
                Box {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                            .clickable {
                                AuraHaptic.click(view)
                                showToolsMenu = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Whatshot,
                            contentDescription = "Herramientas Pro",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (showToolsMenu) {
                        DaveMagicHubSheet(
                            onDismiss = { showToolsMenu = false },
                            // Social / Downloaders
                            onOpenTikTok = { showToolsMenu = false; showTikTokDownloader = true },
                            onOpenInstagram = { showToolsMenu = false; showInstagramDownloader = true },
                            onOpenFacebook = { showToolsMenu = false; showFacebookDownloader = true },
                            onOpenWhatsAppStatus = { showToolsMenu = false; showWhatsAppStatusDialog = true },
                            onOpenVideoExtractor = { showToolsMenu = false; onOpenVideoExtractor() },
                            // Audio Lab
                            onOpenStemMixer = { showToolsMenu = false; showStemMixer = true },
                            onOpenViralStudio = { showToolsMenu = false; showViralStudio = true },
                            onOpenZap = { showToolsMenu = false; onOpenZap() },
                            onOpenBinaural = { showToolsMenu = false; onOpenBinaural() },
                            onOpenRelaxAmbience = { showToolsMenu = false; showRelaxDialog = true },
                            onOpenHeadphones = { showToolsMenu = false; onOpenHeadphones() },
                            onOpenBpmWorkout = { showToolsMenu = false; onOpenBpmWorkout() },
                            // Fiesta & Juegos
                            onOpenPartyLink = { showToolsMenu = false; onOpenPartyLink() },
                            onOpenKaraoke = { showToolsMenu = false; onOpenKaraokeDj() },
                            onOpenQuiz = { showToolsMenu = false; onOpenQuiz() },
                            onOpenRoulette = { showToolsMenu = false; onOpenRoulette() },
                            onOpenTournament = { showToolsMenu = false; onOpenTournament() },
                            onOpenMoodWheel = { showToolsMenu = false; onOpenMoodWheel() },
                            isFlashlightActive = isFlashlightActive,
                            onToggleFlashlight = onToggleFlashlight,
                            isVirtualDjActive = isVirtualDjActive,
                            onToggleVirtualDj = onToggleVirtualDj,
                            onOpenJukebox = { showToolsMenu = false; onOpenJukebox() },
                            onOpenOracle = { showToolsMenu = false; onOpenOracle() },
                            // Utilidades
                            onOpenRadar = { showToolsMenu = false; showRadarDialog = true },
                            onOpenInsights = { showToolsMenu = false; onOpenInsights() },
                            onOpenTimeCapsule = { showToolsMenu = false; onOpenTimeCapsule() },
                            onOpenAlarm = { showToolsMenu = false; onOpenAlarm() },
                            onOpenBatchCovers = { showToolsMenu = false; onOpenBatchCovers() },
                            onOpenDiagnostic = { showToolsMenu = false; onOpenDiagnostic() },
                            isWifiServerRunning = isWifiServerRunning,
                            onToggleWifiServer = onToggleWifiServer,
                            onOpenStoryMaker = {
                                showToolsMenu = false
                                if (currentMedia != null) {
                                    songForStoryMaker = currentMedia
                                } else if (songs.isNotEmpty()) {
                                    songForStoryMaker = songs.first()
                                } else {
                                    Toast.makeText(context, "Elige o reproduce una canción primero", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onOpenFolderShield = { showToolsMenu = false; onOpenFolderShield() },
                            isBubbleActive = isBubbleActive,
                            onToggleBubble = onToggleBubble,
                            isAirGesturesActive = isAirGesturesActive,
                            onToggleAirGestures = onToggleAirGestures,
                            isShakeActive = isShakeActive,
                            onToggleShake = onToggleShake,
                            isSleepSensorActive = sleepSensorManager.isMonitoring,
                            onToggleSleepSensor = {
                                if (sleepSensorManager.isMonitoring) {
                                    sleepSensorManager.stopMonitoring()
                                    Toast.makeText(context, "Detector de sueño desactivado", Toast.LENGTH_SHORT).show()
                                } else {
                                    val started = sleepSensorManager.startMonitoring(minutesInactivity = 15) {
                                        val controller = com.auraplayer.MainActivity.activeController
                                        if (controller != null) {
                                            com.auraplayer.audio.CrossfadeManager.getInstance(context).smoothPause(controller)
                                        } else {
                                            com.auraplayer.service.PlaybackService.activePlayer?.pause()
                                        }
                                        Toast.makeText(context, "Inactividad detectada: música pausada suavemente", Toast.LENGTH_LONG).show()
                                    }
                                    if (started) {
                                        Toast.makeText(context, "Detector de sueño activado (15 min inmóvil)", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "Sensor de acelerómetro no disponible", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            isFlipToPauseActive = settings.flipToPause,
                            onToggleFlipToPause = {
                                val nextState = !settings.flipToPause
                                settings.setFlipToPauseEnabled(nextState)
                                val msg = if (nextState) "'Voltear para Pausar' activado" else "'Voltear para Pausar' desactivado"
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            },
                            onOpenThemes = { showToolsMenu = false; showMysteriousThemeDialog = true },
                            onOpenOledSaver = { showToolsMenu = false; showOledSaver = true },
                            dailySong = if (isMysterious) dailyArcaneSong else null,
                            onPlayDailySong = { daily ->
                                showToolsMenu = false
                                onSongClick(daily)
                            }
                        )
                    }
                }

                // User Profile / Auth Button
                val activeUser = userManager.currentUser
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .clickable {
                            if (activeUser != null) onOpenProfile() else onOpenAuth()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (activeUser != null) {
                        Text(activeUser.avatarEmoji, fontSize = 18.sp)
                        if (activeUser.isCreator) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(13.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFFD700)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = "Creador Oficial",
                                    tint = Color(0xFF3B2F00),
                                    modifier = Modifier.size(9.dp)
                                )
                            }
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = "Iniciar Sesión",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Settings Button
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .clickable {
                            AuraHaptic.click(view)
                            onOpenSettings()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Ajustes",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Aviso discreto de modo incógnito activo
        if (incognitoEnabled) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(themePrimary.copy(alpha = 0.14f))
                    .border(1.dp, themePrimary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = themePrimary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Modo incógnito activo · no se guarda historial ni reanudación",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = themePrimary
                )
            }
        }

        // Necronomic Scroll: susurros esotéricos rotativos bajo la cabecera
        if (isMysterious) {
            com.auraplayer.ui.components.NecronomicScrollText(
                accentColor = themeSecondary,
                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
            )
        }

        // Search Input Field & Integrated Sort Action
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = androidx.compose.ui.res.stringResource(com.auraplayer.R.string.action_search),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = androidx.compose.ui.res.stringResource(com.auraplayer.R.string.search_hint),
                                fontSize = 14.sp,
                                color = Color(0xFF94A3B8).copy(alpha = 0.7f),
                                maxLines = 1
                            )
                        }
                        androidx.compose.foundation.text.BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Normal
                            ),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (searchQuery.trim().length >= 2) {
                                        searchHistoryManager.addQuery(searchQuery.trim())
                                    }
                                    keyboardController?.hide()
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                        )
                    }

                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                searchQuery = ""
                                AuraHaptic.click(view)
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Limpiar",
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                AuraHaptic.click(view)
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Di el nombre de una canción o artista...")
                                }
                                try {
                                    voiceLauncher.launch(intent)
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Reconocimiento de voz no disponible", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Búsqueda por voz",
                                tint = themePrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Integrated Sort Button
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .border(
                        1.dp,
                        if (selectedSortMode != 0) themePrimary.copy(alpha = 0.75f)
                        else Color.White.copy(alpha = 0.08f),
                        RoundedCornerShape(16.dp)
                    )
                    .clickable {
                        AuraHaptic.click(view)
                        showSortMenu = true
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Sort,
                    contentDescription = "Ordenar biblioteca",
                    tint = if (selectedSortMode != 0) themePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        if (showSortMenu) {
            DaveSortBottomSheet(
                selectedSortMode = selectedSortMode,
                onSortSelected = { selectedSortMode = it },
                onDismiss = { showSortMenu = false }
            )
        }

        // Recent Search History Chips
        if (searchHistoryManager.historyList.isNotEmpty() && selectedTab == 0) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(searchHistoryManager.historyList, key = { it }) { historyItem ->
                    val isCurrent = searchQuery.equals(historyItem, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .shadow(if (isCurrent) 4.dp else 2.dp, RoundedCornerShape(12.dp), spotColor = if (isCurrent) Color(0xFF8B5CF6).copy(alpha = 0.4f) else Color.Black)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.verticalGradient(
                                    if (isCurrent) listOf(Color(0xFF3B2A68), Color(0xFF221742))
                                    else listOf(Color(0xFF202A3C), Color(0xFF121724))
                                )
                            )
                            .clickable {
                                AuraHaptic.click(view)
                                searchQuery = historyItem
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = historyItem,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCurrent) Color(0xFF38BDF8) else Color(0xFFE2E8F0)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Eliminar",
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier
                                    .size(12.dp)
                                    .clickable {
                                        AuraHaptic.tick(view)
                                        searchHistoryManager.removeQuery(historyItem)
                                    }
                            )
                        }
                    }
                }
                item {
                    Text(
                        text = "Borrar",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFEF4444).copy(alpha = 0.8f),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable {
                                AuraHaptic.click(view)
                                searchHistoryManager.clear()
                            }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Tab Row with Dynamic Theme Accent Indicator (Floating Pill Style)
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = Color.Transparent,
            divider = {},
            indicator = { tabPositions ->
                if (selectedTab < tabPositions.size) {
                    Box(
                        Modifier
                            .tabIndicatorOffset(tabPositions[selectedTab])
                            .fillMaxHeight()
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(themePrimary.copy(alpha = 0.16f))
                            .border(1.dp, themePrimary.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = {
                        AuraHaptic.tick(view)
                        selectedTab = index
                        selectedPlaylistForView = null
                        selectedAlbumForView = null
                    },
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)),
                    text = {
                        Text(
                            text = title,
                            fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == index) themePrimary else Color(0xFF94A3B8),
                            fontSize = 13.5.sp
                        )
                    }
                )
            }
        }

        // Aesthetic Quick Filter Chips (When in Canciones tab)
        if (selectedTab == 0) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val filters = listOf(
                    "Todas" to Icons.AutoMirrored.Filled.QueueMusic,
                    "Descargas" to Icons.Default.Download,
                    "Recientes" to Icons.Default.Schedule,
                    "Más Escuchadas" to Icons.Default.Whatshot,
                    "Lossless" to Icons.Default.Diamond,
                    "Olvidadas" to Icons.Default.HourglassEmpty,
                    "Cortas" to Icons.Default.Bolt,
                    "Largas" to Icons.Default.HourglassBottom,
                    "Locales" to Icons.Default.Storage,
                    "Sin carátula" to Icons.Default.BrokenImage,
                    "Sin artista" to Icons.Default.PersonOff,
                    "Añadidas este mes" to Icons.Default.FiberNew
                )
                itemsIndexed(filters) { index, filter ->
                    val label = filter.first
                    val filterIcon = filter.second
                    val isSelected = selectedFilterIndex == index
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .background(
                                if (isSelected) themePrimary
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (isSelected) themePrimary else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(percent = 50)
                            )
                            .clickable {
                                AuraHaptic.tick(view)
                                selectedFilterIndex = index
                            }
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = filterIcon,
                                contentDescription = null,
                                tint = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                item {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF0EA5E9), Color(0xFF6366F1))
                                )
                            )
                            .clickable {
                                AuraHaptic.tick(view)
                                onOpenHeadphones()
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Headphones,
                                contentDescription = "Mis Audífonos",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Mis Audífonos",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        if (isLoading && songs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                ShimmerListPlaceholder(count = 10)
            }
        } else if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInHorizontally(
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                            initialOffsetX = { fullWidth -> fullWidth / 4 }
                        ) + fadeIn(tween(160))) togetherWith (
                            slideOutHorizontally(
                                animationSpec = tween(160, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> -fullWidth / 4 }
                            ) + fadeOut(tween(140))
                        )
                    } else {
                        (slideInHorizontally(
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                            initialOffsetX = { fullWidth -> -fullWidth / 4 }
                        ) + fadeIn(tween(160))) togetherWith (
                            slideOutHorizontally(
                                animationSpec = tween(160, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> fullWidth / 4 }
                            ) + fadeOut(tween(140))
                        )
                    }
                },
                label = "MusicTabTransition",
                modifier = Modifier.fillMaxSize()
            ) { currentTab ->
                when (currentTab) {
                    0 -> { // Canciones
                        if (filteredSongs.isEmpty()) {
                            if (searchQuery.isNotBlank()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "Sin resultados para \"$searchQuery\"",
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Esta canción aún no está descargada en tu dispositivo",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(18.dp))
                                    Button(
                                        onClick = { onSearchOnline(searchQuery) },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF38BDF8),
                                            contentColor = Color.White
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Download,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Buscar y descargar en línea", fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                EmptyListMessage(androidx.compose.ui.res.stringResource(com.auraplayer.R.string.no_songs), isMysterious)
                            }
                        } else {
                            Box(modifier = Modifier.fillMaxSize()) {
                                LazyColumn(
                                    state = songsListState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        bottom = 140.dp,
                                        end = if (searchQuery.isBlank() && filteredSongs.size > 10) 22.dp else 0.dp
                                    )
                                ) {
                                    item {
                                        if (searchQuery.isBlank() && selectedFilterIndex == 0 && !isSelectionMode) {
                                            com.auraplayer.ui.components.DailyMixesSection(
                                                songs = songs,
                                                favoritesManager = favoritesManager,
                                                playlistManager = playlistManager,
                                                favoritesRevision = dnFavoritesRevision,
                                                themePrimary = themePrimary,
                                                onPlayQueue = onPlayQueue
                                            )
                                        }
                                    }
                                    item {
                                        if (isSelectionMode) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${selectedSongIds.size} seleccionadas",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                IconButton(
                                                    onClick = {
                                                        AuraHaptic.click(view)
                                                        isSelectionMode = false
                                                        selectedSongIds = emptySet()
                                                    },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = "Salir de la selección",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 2.dp),
                                                horizontalArrangement = Arrangement.End,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                IconButton(
                                                    onClick = {
                                                        AuraHaptic.click(view)
                                                        isSelectionMode = true
                                                        selectedSongIds = emptySet()
                                                    },
                                                    modifier = Modifier.size(34.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Checklist,
                                                        contentDescription = "Seleccionar canciones",
                                                        tint = themePrimary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    item {
                                        // Header Action Bar: Stats, Current Sort, Refresh & Smart Shuffle
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(
                                                    text = "${filteredSongs.size} canciones • $totalDurationFormatted",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                val sortLabel = when (selectedSortMode) {
                                                    0 -> "Recién descargadas"
                                                    1 -> "A-Z"
                                                    2 -> "Artista"
                                                    3 -> "Duración"
                                                    4 -> "Populares"
                                                    else -> "Nuevas"
                                                }
                                                Text(
                                                    text = sortLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = themeSecondary
                                                )
                                            }

                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                // Quick Refresh Button
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                                        .clickable {
                                                            AuraHaptic.click(view)
                                                            onRefreshLibrary()
                                                        }
                                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(
                                                            imageVector = Icons.Default.Refresh,
                                                            contentDescription = "Refrescar canciones",
                                                            tint = themePrimary,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            text = "Refrescar",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = themePrimary
                                                        )
                                                    }
                                                }

                                                Spacer(modifier = Modifier.width(6.dp))

                                                // Smart Shuffle Button
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(themePrimary)
                                                        .clickable {
                                                            AuraHaptic.click(view)
                                                            if (filteredSongs.isNotEmpty()) {
                                                                onShuffleAll(filteredSongs)
                                                            }
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(
                                                            imageVector = Icons.Default.Shuffle,
                                                            contentDescription = "Mezclar Todo",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            text = "Mezclar Todo",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color.White
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (searchQuery.isBlank() && !isSelectionMode) {
                                        item(key = "quick_access_shelf") {
                                            val quickShelfSongs = remember(songs, favoriteSongs) {
                                                val byId = songs.associateBy { it.id }
                                                val recents = playlistManager.getRecentlyPlayedIds().mapNotNull { byId[it] }
                                                (recents + favoriteSongs).distinctBy { it.id }.take(10)
                                            }
                                            if (quickShelfSongs.isNotEmpty()) {
                                                val dynamicAccent = DynamicArtworkTheme.current?.accent ?: themePrimary
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(top = 4.dp, bottom = 10.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            Icon(
                                                                imageVector = Icons.Default.Bolt,
                                                                contentDescription = null,
                                                                tint = dynamicAccent,
                                                                modifier = Modifier.size(15.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(5.dp))
                                                            Text(
                                                                text = "Recientes y Favoritos",
                                                                fontSize = 13.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = Color.White
                                                            )
                                                        }
                                                        Text(
                                                            text = "${quickShelfSongs.size} pistas",
                                                            fontSize = 11.sp,
                                                            color = dynamicAccent
                                                        )
                                                    }
                                                    LazyRow(
                                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        items(quickShelfSongs, key = { "shelf_${it.id}" }) { shelfSong ->
                                                            val isPlayingThis = currentMedia?.id == shelfSong.id
                                                            Column(
                                                                modifier = Modifier
                                                                    .width(106.dp)
                                                                    .clip(RoundedCornerShape(16.dp))
                                                                    .background(
                                                                        if (isPlayingThis) dynamicAccent.copy(alpha = 0.16f)
                                                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                                                    )
                                                                    .border(
                                                                        width = 1.dp,
                                                                        color = if (isPlayingThis) dynamicAccent.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.08f),
                                                                        shape = RoundedCornerShape(16.dp)
                                                                    )
                                                                    .clickable {
                                                                        AuraHaptic.click(view)
                                                                        onSongClick(shelfSong)
                                                                    }
                                                                    .padding(7.dp)
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .fillMaxWidth()
                                                                        .height(88.dp)
                                                                        .clip(RoundedCornerShape(12.dp))
                                                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                                                    contentAlignment = Alignment.Center
                                                                ) {
                                                                    if (shelfSong.artworkUri != null) {
                                                                        AsyncImage(
                                                                            model = shelfSong.artworkUri,
                                                                            contentDescription = shelfSong.title,
                                                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                                                            modifier = Modifier.fillMaxSize()
                                                                        )
                                                                    } else {
                                                                        Icon(
                                                                            imageVector = Icons.Default.MusicNote,
                                                                            contentDescription = null,
                                                                            tint = dynamicAccent,
                                                                            modifier = Modifier.size(28.dp)
                                                                        )
                                                                    }
                                                                    // Subtle depth scrim at bottom of artwork
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .fillMaxSize()
                                                                            .background(
                                                                                Brush.verticalGradient(
                                                                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.42f))
                                                                                )
                                                                            )
                                                                    )
                                                                    if (isPlayingThis) {
                                                                        Box(
                                                                            modifier = Modifier
                                                                                .align(Alignment.BottomEnd)
                                                                                .padding(5.dp)
                                                                                .size(22.dp)
                                                                                .clip(CircleShape)
                                                                                .background(dynamicAccent),
                                                                            contentAlignment = Alignment.Center
                                                                        ) {
                                                                            Icon(
                                                                                imageVector = Icons.Default.PlayArrow,
                                                                                contentDescription = null,
                                                                                tint = Color.Black,
                                                                                modifier = Modifier.size(14.dp)
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                                Spacer(modifier = Modifier.height(5.dp))
                                                                Text(
                                                                    text = shelfSong.title,
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = if (isPlayingThis) dynamicAccent else Color.White,
                                                                    maxLines = 1,
                                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                                )
                                                                Text(
                                                                    text = shelfSong.artist,
                                                                    fontSize = 10.sp,
                                                                    color = Color.White.copy(alpha = 0.6f),
                                                                    maxLines = 1,
                                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    itemsIndexed(filteredSongs, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { songIndex, song ->
                                        val isSelected = currentMedia?.id == song.id
                                        val isChecked = isSelectionMode && selectedSongIds.contains(song.id)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    if (isChecked) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                                    else Color.Transparent
                                                )
                                        ) {
                                            SongListItem(
                                                song = song,
                                                isSelected = isSelected,
                                                isFavorite = dnFavoritesRevision.let { favoritesManager.isFavorite(song.id) },
                                                isJudged = dnFavoritesRevision.let { favoritesManager.isJudged(song.id) },
                                                rowIndex = songIndex,
                                                lMode = dnLMode,
                                                shinigamiEyes = dnShinigamiEyes,
                                                isSelectionMode = isSelectionMode,
                                                isChecked = isChecked,
                                                isMysterious = isMysterious,
                                                highlightQuery = searchQuery,
                                                onClick = {
                                                    if (isSelectionMode) {
                                                        selectedSongIds = if (isChecked) {
                                                            selectedSongIds - song.id
                                                        } else {
                                                            selectedSongIds + song.id
                                                        }
                                                    } else {
                                                        if (searchQuery.isNotBlank()) searchHistoryManager.addQuery(searchQuery)
                                                        onSongClick(song)
                                                    }
                                                },
                                                onLongClick = { selectedSongForMenu = song },
                                                onOptionsClick = { selectedSongForMenu = song }
                                            )
                                        }
                                    }
                                }

                                // Velocity Flow: Holographic Multi-Select Floating Action Capsule
                                if (isSelectionMode && selectedSongIds.isNotEmpty()) {
                                    val selectedSongs = filteredSongs.filter { selectedSongIds.contains(it.id) }
                                    Surface(
                                        shape = RoundedCornerShape(28.dp),
                                        color = Color(0xFF0C1324).copy(alpha = 0.96f),
                                        border = androidx.compose.foundation.BorderStroke(
                                            width = 1.dp,
                                            brush = Brush.horizontalGradient(
                                                listOf(Color(0xFF38BDF8).copy(alpha = 0.6f), Color(0xFF8B5CF6).copy(alpha = 0.6f))
                                            )
                                        ),
                                        shadowElevation = 18.dp,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 20.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            // Selection Counter Badge
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(30.dp)
                                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                                        .background(
                                                            Brush.linearGradient(
                                                                listOf(Color(0xFF00F0FF), Color(0xFF8B5CF6))
                                                            )
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "${selectedSongIds.size}",
                                                        color = Color.White,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Black
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = if (selectedSongIds.size == 1) "canción" else "canciones",
                                                    color = Color.White.copy(alpha = 0.85f),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            // Action Buttons
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                // 1. Play All Selected
                                                IconButton(
                                                    onClick = {
                                                        AuraHaptic.click(view)
                                                        selectedSongs.firstOrNull()?.let { onSongClick(it) }
                                                        selectedSongs.drop(1).forEach { onAddToQueue(it) }
                                                        Toast.makeText(context, "Reproduciendo ${selectedSongs.size} canciones", Toast.LENGTH_SHORT).show()
                                                        isSelectionMode = false
                                                        selectedSongIds = emptySet()
                                                    },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.PlayArrow,
                                                        contentDescription = "Reproducir Todo",
                                                        tint = Color(0xFF10B981),
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }

                                                // 2. Add to Queue
                                                IconButton(
                                                    onClick = {
                                                        AuraHaptic.click(view)
                                                        selectedSongs.forEach { onAddToQueue(it) }
                                                        Toast.makeText(context, "${selectedSongs.size} añadidas a la cola", Toast.LENGTH_SHORT).show()
                                                        isSelectionMode = false
                                                        selectedSongIds = emptySet()
                                                    },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                                        contentDescription = "Añadir a la cola",
                                                        tint = Color(0xFF38BDF8),
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }

                                                // 3. Play Next
                                                IconButton(
                                                    onClick = {
                                                        AuraHaptic.click(view)
                                                        selectedSongs.reversed().forEach { onPlayNext(it) }
                                                        Toast.makeText(context, "${selectedSongs.size} se reproducirán a continuación", Toast.LENGTH_SHORT).show()
                                                        isSelectionMode = false
                                                        selectedSongIds = emptySet()
                                                    },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.SkipNext,
                                                        contentDescription = "Siguiente",
                                                        tint = Color(0xFFA855F7),
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }

                                                // 4. Toggle Favorite
                                                IconButton(
                                                    onClick = {
                                                        AuraHaptic.heavy(view)
                                                        selectedSongs.forEach { s ->
                                                            val nowFav = favoritesManager.toggleFavorite(s.id)
                                                            onFavoriteToggled(s, nowFav)
                                                        }
                                                        dnFavoritesRevision++
                                                        onFavoritesChanged()
                                                        Toast.makeText(context, "${selectedSongs.size} actualizadas en Favoritos", Toast.LENGTH_SHORT).show()
                                                        isSelectionMode = false
                                                        selectedSongIds = emptySet()
                                                    },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Favorite,
                                                        contentDescription = "Favoritos",
                                                        tint = Color(0xFFEC4899),
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }

                                                // 5. Clean Titles (1-Touch)
                                                IconButton(
                                                    onClick = {
                                                        if (isRestricted) {
                                                            Toast.makeText(context, "No disponible en modo restringido", Toast.LENGTH_SHORT).show()
                                                            return@IconButton
                                                        }
                                                        AuraHaptic.heavy(view)
                                                        var count = 0
                                                        selectedSongs.forEach { s ->
                                                            val cleaned = com.auraplayer.util.MediaTitleCleaner.clean(s.title, s.artist)
                                                            if (cleaned.wasCleaned) {
                                                                onSaveTags(s, cleaned.title, cleaned.artist ?: s.artist, s.album, "", "", null)
                                                                count++
                                                            }
                                                        }
                                                        Toast.makeText(context, "$count títulos limpiados con 1 toque", Toast.LENGTH_SHORT).show()
                                                        isSelectionMode = false
                                                        selectedSongIds = emptySet()
                                                    },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.AutoAwesome,
                                                        contentDescription = "Limpiar títulos 1-toque",
                                                        tint = Color(0xFF38BDF8),
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }

                                                // 6. Dismiss selection
                                                IconButton(
                                                    onClick = {
                                                        AuraHaptic.click(view)
                                                        isSelectionMode = false
                                                        selectedSongIds = emptySet()
                                                    },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = "Cancelar",
                                                        tint = Color(0xFF94A3B8),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (searchQuery.isBlank() && filteredSongs.size > 10) {
                                    // La barra A-Z solo aparece mientras se desplaza la lista para no tapar las tarjetas.
                                    if (songsListState.isScrollInProgress) {
                                    AlphabetFastScroller(
                                        onLetterSelected = { char ->
                                            if (selectedSortMode != 1 && selectedSortMode != 2) {
                                                selectedSortMode = 1
                                            }
                                            val currentList = if (selectedSortMode == 2) {
                                                filteredSongs
                                            } else {
                                                filteredSongs.sortedBy { it.title.lowercase() }
                                            }
                                            val targetIdx = currentList.indexOfFirst {
                                                val checkString = if (selectedSortMode == 2) it.artist else it.title
                                                if (char == '#') {
                                                    val firstChar = checkString.firstOrNull()
                                                    firstChar == null || !firstChar.isLetter()
                                                } else {
                                                    checkString.startsWith(char, ignoreCase = true)
                                                }
                                            }
                                            if (targetIdx >= 0) {
                                                scope.launch {
                                                    val headerOffset = if (isSelectionMode) 2 else 1
                                                    songsListState.scrollToItem(targetIdx + headerOffset)
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(end = 2.dp)
                                    )
                                    }
                                }
                            }
                        }
                    }
                1 -> { // Álbumes (3D Cover Flow Carousel & Detalle)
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
                                        onClick = { selectedAlbumForView = null },
                                        modifier = Modifier.size(36.dp)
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
                                            .size(34.dp)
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
                                            onLongClick = { selectedSongForMenu = song },
                                            onOptionsClick = { selectedSongForMenu = song }
                                        )
                                    }
                                }
                            }
                        }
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
                                selectedAlbumForView = album.name
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                2 -> { // Playlists (Smart Playlists & Custom)
                    if (selectedPlaylistForView != null) {
                        // Inside a specific playlist
                        val pl = selectedPlaylistForView!!
                        val plSongs = remember(pl, songs) {
                            val byId = songs.associateBy { it.id }
                            pl.songIds.mapNotNull { byId[it] }
                        }

                        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { selectedPlaylistForView = null }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás", tint = Color.White)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = pl.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text(text = "${plSongs.size} canciones", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { playlistForQrShare = pl.id to pl.name }) {
                                    Icon(Icons.Filled.QrCode2, contentDescription = "Compartir playlist con QR")
                                }
                                if (plSongs.isNotEmpty()) {
                                    IconButton(onClick = {
                                        exportPlaylistId = pl.id
                                        val name = pl.name.map { if (it.isLetterOrDigit() || it in " ._-") it else '_' }
                                            .joinToString("").trim().take(60).ifBlank {"Playlist" }
                                        exportM3u8.launch("$name.m3u8")
                                    }) {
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
                                        Text(androidx.compose.ui.res.stringResource(com.auraplayer.R.string.action_play), fontWeight = FontWeight.Bold)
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
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = themePrimary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                AuraHaptic.click(view)
                                                val portable = com.auraplayer.util.PlaylistPortability.fromMedia(pl.name, pl.songIds, songs)
                                                val text = com.auraplayer.util.PlaylistPortability.shareText(portable.name, portable.tracks)
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_SUBJECT, pl.name)
                                                    putExtra(Intent.EXTRA_TEXT, text)
                                                }
                                                context.startActivity(Intent.createChooser(shareIntent, "Compartir lista"))
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Exportar XSPF",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = themePrimary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                AuraHaptic.click(view)
                                                exportXspfPlaylistId = pl.id
                                                val name = pl.name.map { if (it.isLetterOrDigit() || it in " ._-") it else '_' }
                                                    .joinToString("").trim().take(60).ifBlank { "Playlist" }
                                                exportXspf.launch("$name.xspf")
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
                                EmptyListMessage(androidx.compose.ui.res.stringResource(com.auraplayer.R.string.empty_playlist))
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = 140.dp)
                                ) {
                                    itemsIndexed(plSongs, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { songIndex, song ->
                                        SongListItem(
                                            song = song,
                                            isSelected = currentMedia?.id == song.id,
                                            isFavorite = favoritesManager.isFavorite(song.id),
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
                                            onLongClick = { selectedSongForMenu = song },
                                            onOptionsClick = { selectedSongForMenu = song }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Playlists Hub
                        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                            // Sub-chips (Mis Playlists, Más Escuchadas, Historial)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = playlistSubCategory == 0,
                                    onClick = { playlistSubCategory = 0 },
                                    label = { Text("Mis Playlists") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = Color.White)
                                )
                                FilterChip(
                                    selected = playlistSubCategory == 1,
                                    onClick = { playlistSubCategory = 1 },
                                    label = { Text("Top") },
                                    leadingIcon = { Icon(Icons.Default.Whatshot, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = Color.White)
                                )
                                FilterChip(
                                    selected = playlistSubCategory == 2,
                                    onClick = { playlistSubCategory = 2 },
                                    label = { Text("Historial") },
                                    leadingIcon = { Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = Color.White)
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            when (playlistSubCategory) {
                                0 -> {
                                    // Cuaderno de Reglas (smart playlists Death Note)
                                    CuadernoReglasSection(
                                        input = cuadernoInput,
                                        remoteRules = remoteNotebookRules,
                                        currentMediaId = currentMedia?.id,
                                        lMode = dnLMode,
                                        isMysterious = isMysterious,
                                        onSongClick = onSongClick,
                                        onPlayQueue = onPlayQueue,
                                        onSongOptions = { selectedSongForMenu = it },
                                        isCreator = dnUserManager.currentUser?.isCreator == true,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )

                                    // Custom user playlists
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(text = "Colecciones Personalizadas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Button(
                                            onClick = { showCreatePlaylistDialog = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Nueva", fontSize = 13.sp)
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    val playlists = remember(playlistsRevision) { playlistManager.getPlaylists() }
                                    if (playlists.isEmpty()) {
                                        EmptyListMessage(androidx.compose.ui.res.stringResource(com.auraplayer.R.string.empty_playlists))
                                    } else {
                                        LazyColumn(
                                            modifier = Modifier.fillMaxSize(),
                                            contentPadding = PaddingValues(bottom = 140.dp)
                                        ) {
                                            items(playlists, key = { it.id }) { pl ->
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
                                                        .clickable { selectedPlaylistForView = pl }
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
                                                            val firstSong = remember(pl.songIds, songs) {
                                                                songs.firstOrNull { it.id in pl.songIds }
                                                            }
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(48.dp)
                                                                    .shadow(3.dp, RoundedCornerShape(12.dp))
                                                                    .clip(RoundedCornerShape(12.dp))
                                                                    .background(Color(0xFF1E2840)),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                if (firstSong?.artworkUri != null) {
                                                                    val imageRequest = remember(firstSong.artworkUri) {
                                                                        coil.request.ImageRequest.Builder(context)
                                                                            .data(firstSong.artworkUri)
                                                                            .crossfade(false)
                                                                            .build()
                                                                    }
                                                                    coil.compose.AsyncImage(
                                                                        model = imageRequest,
                                                                        contentDescription = null,
                                                                        contentScale = ContentScale.Crop,
                                                                        modifier = Modifier.fillMaxSize()
                                                                    )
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
                                                                } else {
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
                                                                }
                                                            }
                                                            Spacer(modifier = Modifier.width(14.dp))
                                                            Column {
                                                                Text(
                                                                    text = pl.name,
                                                                    style = MaterialTheme.typography.titleMedium,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = Color.White
                                                                )
                                                                Text(
                                                                    text = "${pl.songIds.size} canciones",
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = Color(0xFF94A3B8)
                                                                )
                                                            }
                                                        }

                                                        IconButton(onClick = { playlistManager.deletePlaylist(pl.id); playlistsRevision++; selectedPlaylistForView = null }) {
                                                            Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                1 -> {
                                    // Top Played (AIMP / Pulsar Smart Playlist)
                                    val topSongs = remember(songs, playlistManager) {
                                        songs.filter { playlistManager.getPlayCount(it.id) > 0 }
                                            .sortedByDescending { playlistManager.getPlayCount(it.id) }
                                    }

                                    if (topSongs.isEmpty()) {
                                        EmptyListMessage(androidx.compose.ui.res.stringResource(com.auraplayer.R.string.empty_history_plays))
                                    } else {
                                        LazyColumn(
                                            modifier = Modifier.fillMaxSize(),
                                            contentPadding = PaddingValues(bottom = 140.dp)
                                        ) {
                                            itemsIndexed(topSongs, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { songIndex, song ->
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
                                                    onLongClick = { selectedSongForMenu = song },
                                                    onOptionsClick = { selectedSongForMenu = song }
                                                )
                                            }
                                        }
                                    }
                                }
                                2 -> {
                                    // Recently Played History
                                    val recentIds = playlistManager.getRecentlyPlayedIds()
                                    val recentSongs = remember(recentIds, songs) {
                                        recentIds.mapNotNull { id -> songs.find { it.id == id } }
                                    }

                                    if (recentSongs.isEmpty()) {
                                        EmptyListMessage(androidx.compose.ui.res.stringResource(com.auraplayer.R.string.empty_history))
                                    } else {
                                        LazyColumn(
                                            modifier = Modifier.fillMaxSize(),
                                            contentPadding = PaddingValues(bottom = 140.dp)
                                        ) {
                                            itemsIndexed(recentSongs, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { songIndex, song ->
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
                                                    onLongClick = { selectedSongForMenu = song },
                                                    onOptionsClick = { selectedSongForMenu = song }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                3 -> { // Favoritos / Escritos (Juzgados)
                    val judgedExtraSongs = remember(songs, favoriteSongs) {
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
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.2.sp,
                                        color = dnAccent
                                    )
                                    Text(
                                        text = "✕ ${favoriteSongs.size + judgedExtraSongs.size}",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 9.5.sp,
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
                                    lMode = dnLMode,
                                    shinigamiEyes = dnShinigamiEyes,
                                    isMysterious = isMysterious,
                                    onClick = {
                                        com.auraplayer.util.PlaybackContextStore.clear(context)
                                        onContinueContext(favoriteSongs, songIndex, 0L)
                                    },
                                    onLongClick = { selectedSongForMenu = song },
                                    onOptionsClick = { selectedSongForMenu = song }
                                )
                            }
                            if (judgedExtraSongs.isNotEmpty()) {
                                item(key = "dn_judged_header") {
                                    Text(
                                        text = "JUZGADOS SIN FAVORITO",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 9.sp,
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
                                        isFavorite = favoritesManager.isFavorite(song.id),
                                        isJudged = true,
                                        rowIndex = favoriteSongs.size + songIndex,
                                        lMode = dnLMode,
                                        shinigamiEyes = dnShinigamiEyes,
                                        isMysterious = isMysterious,
                                        onClick = {
                                            com.auraplayer.util.PlaybackContextStore.clear(context)
                                            onContinueContext(judgedExtraSongs, songIndex, 0L)
                                        },
                                        onLongClick = { selectedSongForMenu = song },
                                        onOptionsClick = { selectedSongForMenu = song }
                                    )
                                }
                            }
                        }
                    }
                }
                4 -> { // Carpetas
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
                                        onClick = { selectedFolderForView = null },
                                        modifier = Modifier.size(36.dp)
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
                                            .size(34.dp)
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
                                            onLongClick = { selectedSongForMenu = song },
                                            onOptionsClick = { selectedSongForMenu = song }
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
                                            selectedFolderForView = folderName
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
                                                    color = Color(0xFF94A3B8)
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
                5 -> { // Artistas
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
                                                onClick = { selectedArtistForView = null },
                                                modifier = Modifier
                                                    .size(36.dp)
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
                                                    fontSize = 10.sp,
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
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.1.sp,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                        Text(
                                            text = "Más escuchadas",
                                            fontSize = 11.sp,
                                            color = Color(0xFF94A3B8)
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
                                            onLongClick = { selectedSongForMenu = song },
                                            onOptionsClick = { selectedSongForMenu = song }
                                        )
                                    }
                                }

                                // Álbumes del artista
                                if (artistAlbums.isNotEmpty()) {
                                    item(key = "artist_albums_header") {
                                        Text(
                                            text = "ÁLBUMES",
                                            fontSize = 11.sp,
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
                                                            selectedAlbumForView = albumName
                                                            selectedTab = 1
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
                                                        fontSize = 10.5.sp,
                                                        color = Color(0xFF94A3B8),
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
                                            fontSize = 11.sp,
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
                                                            selectedArtistForView = otherName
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
                                                            fontSize = 10.5.sp,
                                                            color = Color(0xFF94A3B8)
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
                                        fontSize = 11.sp,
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
                                        onLongClick = { selectedSongForMenu = song },
                                        onOptionsClick = { selectedSongForMenu = song }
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
                                            selectedArtistForView = artistName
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
                                                    color = Color(0xFF94A3B8)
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
            }
        }
    }
    } // Cierre del Column raíz
    } // Cierre del Box raíz: niebla espectral de la Suite Misteriosa

    // Create Playlist Dialog
    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("Nueva Playlist", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Nombre de la lista") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = newPlaylistName.trim()
                        if (clean.isNotEmpty()) {
                            playlistManager.createPlaylist(clean)
                            playlistsRevision++
                            newPlaylistName = ""
                            showCreatePlaylistDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Crear", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Cancelar")
                }
            },
            containerColor = Color(0xFF101422),
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Add to Playlist Selection Dialog
    if (songToAddToPlaylist != null) {
        val song = songToAddToPlaylist!!
        val playlists = playlistManager.getPlaylists()
        AlertDialog(
            onDismissRequest = { songToAddToPlaylist = null },
            title = { Text("Añadir a Playlist", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (playlists.isEmpty()) {
                        Text("No tienes playlists aún. Crea una primero.")
                    } else {
                        playlists.forEach { pl ->
                            TextButton(
                                onClick = {
                                    val added = playlistManager.addSongToPlaylist(pl.id, song.id)
                                    if (added) {
                                        playlistsRevision++
                                        Toast.makeText(context, "Añadida a '${pl.name}'", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "Ya estaba en '${pl.name}'", Toast.LENGTH_SHORT).show()
                                    }
                                    songToAddToPlaylist = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(text = "${pl.name} (${pl.songIds.size} pistas)", color = Color.White)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    songToAddToPlaylist = null
                    showCreatePlaylistDialog = true
                }) {
                    Text("+ Crear Nueva", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { songToAddToPlaylist = null }) {
                    Text("Cerrar")
                }
            },
            containerColor = Color(0xFF101422),
            shape = RoundedCornerShape(20.dp)
        )
    }

    // ID3 Tag Editor Dialog (Pulsar / Musicolet Style)
    if (selectedSongForTagEdit != null) {
        val tagOverride = remember(selectedSongForTagEdit!!.id) {
            playlistManager.getTagOverride(selectedSongForTagEdit!!.id)
        }
        TagEditorDialog(
            song = selectedSongForTagEdit!!,
            initialGenre = tagOverride?.genre.orEmpty(),
            initialYear = tagOverride?.year.orEmpty(),
            onDismiss = { selectedSongForTagEdit = null },
            onSave = { newTitle, newArtist, newAlbum, newGenre, newYear, newCoverUri ->
                onSaveTags(selectedSongForTagEdit!!, newTitle, newArtist, newAlbum, newGenre, newYear, newCoverUri)
                selectedSongForTagEdit = null
            }
        )
    }

    // Offline QR Share Dialog
    if (songForQrShare != null) {
        QrShareDialog(
            song = songForQrShare!!,
            onDismiss = { songForQrShare = null }
        )
    }
    if (playlistForQrShare != null) {
        com.auraplayer.ui.components.QrPlaylistShareDialog(
            playlistId = playlistForQrShare!!.first,
            playlistName = playlistForQrShare!!.second,
            onDismiss = { playlistForQrShare = null }
        )
    }

    // Song Options BottomSheet Modal
    if (selectedSongForMenu != null) {
        val song = selectedSongForMenu!!
        val isFav = favoritesManager.isFavorite(song.id)

        SongOptionsBottomSheet(
            song = song,
            isFavorite = isFav,
            onDismiss = { selectedSongForMenu = null },
            onPlayNext = { onPlayNext(song) },
            onAddToQueue = { onAddToQueue(song) },
            onAddToPlaylist = { songToAddToPlaylist = song },
            onToggleFavorite = {
                val nowFav = favoritesManager.toggleFavorite(song.id)
                dnFavoritesRevision++
                onFavoritesChanged()
                onFavoriteToggled(song, nowFav)
            },
            isJudged = dnFavoritesRevision.let { favoritesManager.isJudged(song.id) },
            onToggleJudged = {
                favoritesManager.toggleJudged(song.id)
                dnFavoritesRevision++
                onFavoritesChanged()
            },
            onShareKiraCard = {
                com.auraplayer.ui.components.KiraShareCardRenderer.shareKiraCard(
                    context = context,
                    song = song,
                    lMode = com.auraplayer.data.repository.SettingsManager.getInstance(context).lModeEnabled
                )
            },
            onEditTags = { if (!isRestricted) selectedSongForTagEdit = song },
            onFetchCover = { onFetchCover(song) },
            onCutAudio = { songToCut = song },
            onShowDetails = { songForDetails = song },
            onShareSong = {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "audio/*"
                    putExtra(Intent.EXTRA_STREAM, song.uri)
                    putExtra(Intent.EXTRA_TEXT, "Escuchando '${song.title}' de ${song.artist} en DaVE Player")
                }
                context.startActivity(Intent.createChooser(shareIntent, "Compartir audio"))
            },
            onShareQr = { songForQrShare = song },
            onSetAsRingtone = { setAsRingtone(context, song) },
            onDeleteSong = { if (!isRestricted) songToDelete = song },
            onCleanTitle = {
                if (!isRestricted) {
                    val cleaned = com.auraplayer.util.MediaTitleCleaner.clean(song.title, song.artist)
                    onSaveTags(song, cleaned.title, cleaned.artist ?: song.artist, song.album, "", "", null)
                    Toast.makeText(context, "Título limpiado: '${cleaned.title}'", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    // Delete Confirmation Dialog
    if (songToDelete != null) {
        val target = songToDelete!!
        AlertDialog(
            onDismissRequest = { songToDelete = null },
            title = {
                Text(
                    text = "¿Eliminar canción?",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                Text(
                    text = "Se eliminará permanentemente '${target.title}' del almacenamiento de tu teléfono.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val s = target
                        songToDelete = null
                        onDeleteSong(s)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Eliminar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { songToDelete = null }) {
                    Text("Cancelar")
                }
            },
            containerColor = Color(0xFF101422),
            shape = RoundedCornerShape(20.dp)
        )
    }

    // File Details Dialog
    if (songForDetails != null) {
        val details = songForDetails!!
        val file = File(details.path)
        val sizeMb = if (details.size > 0) String.format("%.2f MB", details.size / (1024.0 * 1024.0)) else "Desconocido"

        AlertDialog(
            onDismissRequest = { songForDetails = null },
            title = {
                Text(
                    text = "Detalles de la Pista",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailRow("Título", details.title)
                    DetailRow("Artista", details.artist)
                    DetailRow("Álbum", details.album)
                    DetailRow("Duración", details.formattedDuration)
                    DetailRow("Tamaño", sizeMb)
                    DetailRow("Formato", file.extension.uppercase().ifEmpty {"AUDIO" })
                    DetailRow("Ruta", details.path)
                }
            },
            confirmButton = {
                Button(onClick = { songForDetails = null }) {
                    Text("Cerrar")
                }
            },
            containerColor = Color(0xFF101422),
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Audio Cutter & Ringtone Maker Dialog
    if (songToCut != null) {
        AudioCutterDialog(
            song = songToCut!!,
            onDismiss = { songToCut = null }
        )
    }

    // Mysterious Themes & Colors Dialog
    if (showMysteriousThemeDialog) {
        MysteriousThemeDialog(
            currentAccent = currentAccent,
            onAccentChange = { newAccent ->
                playlistManager.setThemeAccent(newAccent)
                onAccentChange(newAccent)
            },
            onDismiss = { showMysteriousThemeDialog = false }
        )
    }

    // Relax Ambience Dialog
    if (showRelaxDialog) {
        RelaxAmbienceDialog(
            onDismiss = { showRelaxDialog = false }
        )
    }

    // DaVE Radar (Shazam & Humming) Dialog
    if (showRadarDialog) {
        DaveRadarDialog(
            onDismiss = { showRadarDialog = false },
            onSearchTrackInApp = { query ->
                searchQuery = query
                onSearchOnline(query)
            }
        )
    }

    // Viral Audio Studio (Slowed+Reverb, Sped Up, 8D, LoFi)
    if (showViralStudio) {
        ViralAudioStudioDialog(
            onApplyParams = { speed, pitch ->
                // Parameters apply via AudioEngine / PlaybackParameters
            },
            onDismiss = { showViralStudio = false }
        )
    }

    // TikTok Video / Audio Downloader Dialog
    if (showTikTokDownloader) {
        TikTokDownloaderDialog(
            initialUrl = "",
            onDismiss = { showTikTokDownloader = false },
            onDownloadCompleted = { _, isVideo ->
                if (!isVideo) onRefreshLibrary()
            }
        )
    }

    // Instagram Reels / Video Downloader Dialog
    if (showInstagramDownloader) {
        InstagramDownloaderDialog(
            initialUrl = "",
            onDismiss = { showInstagramDownloader = false },
            onDownloadCompleted = { _ ->
                onRefreshLibrary()
            }
        )
    }

    // Facebook Reels / Video Downloader Dialog
    if (showFacebookDownloader) {
        FacebookDownloaderDialog(
            initialUrl = "",
            onDismiss = { showFacebookDownloader = false },
            onDownloadCompleted = { _ ->
                onRefreshLibrary()
            }
        )
    }

    // WhatsApp Status Saver Dialog
    if (showWhatsAppStatusDialog) {
        WhatsAppStatusDialog(
            onDismiss = { showWhatsAppStatusDialog = false }
        )
    }

    // Live AI Stem Mixer (Vocal, Drums, Bass, Melodies)
    if (showStemMixer) {
        StemMixerDialog(
            isPlaying = currentMedia != null,
            stemManager = stemManager,
            onDismiss = { showStemMixer = false }
        )
    }

    // Ultra Black OLED Battery Saver
    if (showOledSaver) {
        OledSaverDialog(
            currentSong = currentMedia,
            isPlaying = currentMedia != null,
            onTogglePlay = { currentMedia?.let { onSongClick(it) } },
            onNext = { currentMedia?.let { onPlayNext(it) } },
            onPrevious = { currentMedia?.let { onPlayNext(it) } },
            onDismiss = { showOledSaver = false }
        )
    }

    // Story & Reel Maker (WhatsApp / Instagram Stories)
    val storySong = songForStoryMaker
    if (storySong != null) {
        StoryCardDialog(
            song = storySong,
            onDismiss = { songForStoryMaker = null }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(text = value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MenuOptionItem(
    icon: ImageVector,
    iconColor: Color,
    title: String,
    textColor: Color = MaterialTheme.colorScheme.onBackground,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 11.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Text(text = title, style = MaterialTheme.typography.bodyLarge, color = textColor, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun LiveEqualizerIndicator(
    modifier: Modifier = Modifier,
    barColor: Color = Color(0xFF38BDF8)
) {
    val infiniteTransition = rememberInfiniteTransition(label = "eq_bars")
    val h1 by infiniteTransition.animateFloat(
        initialValue = 0.2f, targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(380, easing = LinearEasing), RepeatMode.Reverse),
        label = "h1"
    )
    val h2 by infiniteTransition.animateFloat(
        initialValue = 0.85f, targetValue = 0.15f,
        animationSpec = infiniteRepeatable(tween(310, easing = LinearEasing), RepeatMode.Reverse),
        label = "h2"
    )
    val h3 by infiniteTransition.animateFloat(
        initialValue = 0.3f, targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(460, easing = LinearEasing), RepeatMode.Reverse),
        label = "h3"
    )
    val h4 by infiniteTransition.animateFloat(
        initialValue = 0.7f, targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(390, easing = LinearEasing), RepeatMode.Reverse),
        label = "h4"
    )

    Canvas(
        modifier = modifier.size(width = 16.dp, height = 14.dp)
    ) {
        val barWidth = 2.dp.toPx()
        val spacing = 2.dp.toPx()

        val b1 = (h1 * size.height).coerceAtLeast(2.dp.toPx())
        val b2 = (h2 * size.height).coerceAtLeast(2.dp.toPx())
        val b3 = (h3 * size.height).coerceAtLeast(2.dp.toPx())
        val b4 = (h4 * size.height).coerceAtLeast(2.dp.toPx())

        drawRect(com.auraplayer.ui.theme.CursedNotebookColors.Crimson, Offset(0f, size.height - b1), Size(barWidth, b1))
        drawRect(com.auraplayer.ui.theme.CursedNotebookColors.Bone, Offset(barWidth + spacing, size.height - b2), Size(barWidth, b2))
        drawRect(com.auraplayer.ui.theme.CursedNotebookColors.Crimson, Offset((barWidth + spacing) * 2f, size.height - b3), Size(barWidth, b3))
        drawRect(com.auraplayer.ui.theme.CursedNotebookColors.Bone, Offset((barWidth + spacing) * 3f, size.height - b4), Size(barWidth, b4))
    }
}

private fun normalizeSearchText(text: String): String {
    return java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
        .replace("\\p{InCombiningDiacriticalMarks}+".toRegex(),"")
        .lowercase()
}

@Composable
fun HighlightedText(
    text: String,
    query: String,
    style: TextStyle,
    color: Color,
    highlightColor: Color = com.auraplayer.ui.theme.CursedNotebookColors.Bone,
    highlightBg: Color = com.auraplayer.ui.theme.CursedNotebookColors.Crimson.copy(alpha = 0.42f),
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    modifier: Modifier = Modifier
) {
    if (query.isBlank()) {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
            modifier = modifier
        )
        return
    }

    val lowerText = text.lowercase()
    val lowerQuery = query.lowercase()
    val normText = normalizeSearchText(text)
    val normQuery = normalizeSearchText(query)

    val hasDirect = lowerText.contains(lowerQuery)
    val hasNorm = normText.contains(normQuery)

    if (!hasDirect && !hasNorm) {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
            modifier = modifier
        )
        return
    }

    val annotated = remember(text, query, color, highlightColor, highlightBg) {
        buildAnnotatedString {
            if (hasDirect && lowerQuery.isNotEmpty()) {
                var currentIndex = 0
                while (currentIndex < text.length) {
                    val matchIndex = lowerText.indexOf(lowerQuery, currentIndex)
                    if (matchIndex < 0) {
                        append(text.substring(currentIndex))
                        break
                    }
                    if (matchIndex > currentIndex) {
                        append(text.substring(currentIndex, matchIndex))
                    }
                    val matchEnd = (matchIndex + lowerQuery.length).coerceAtMost(text.length)
                    withStyle(
                        SpanStyle(
                            color = highlightColor,
                            background = highlightBg,
                            fontWeight = FontWeight.Bold
                        )
                    ) {
                        append(text.substring(matchIndex, matchEnd))
                    }
                    if (matchEnd <= currentIndex) {
                        append(text.substring(currentIndex))
                        break
                    }
                    currentIndex = matchEnd
                }
            } else {
                val matchIndex = normText.indexOf(normQuery)
                if (matchIndex >= 0 && matchIndex < text.length) {
                    val matchEnd = (matchIndex + query.length).coerceAtMost(text.length)
                    if (matchIndex > 0) {
                        append(text.substring(0, matchIndex))
                    }
                    withStyle(
                        SpanStyle(
                            color = highlightColor,
                            background = highlightBg,
                            fontWeight = FontWeight.Bold
                        )
                    ) {
                        append(text.substring(matchIndex, matchEnd))
                    }
                    if (matchEnd < text.length) {
                        append(text.substring(matchEnd))
                    }
                } else {
                    append(text)
                }
            }
        }
    }

    Text(
        text = annotated,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = overflow,
        modifier = modifier
    )
}

// Brushes pre-cacheados a nivel de archivo para cero asignaciones de memoria durante scroll
private val SongItemBgSelected = Brush.verticalGradient(listOf(Color(0xFF1E2942), Color(0xFF111726)))
private val SongItemBgUnselected = Brush.verticalGradient(listOf(Color(0xFF181F30), Color(0xFF0F1420)))
private val SongArtBgUnselected = Brush.verticalGradient(listOf(Color(0xFF263248), Color(0xFF151C2A)))

// Brushes misteriosos (Suite Misteriosa: Obsidian Amethyst & Void Abisal)
private val SongItemBgMystSelected = Brush.verticalGradient(listOf(Color(0xFF2A1550), Color(0xFF14082B)))
private val SongItemBgMystUnselected = Brush.verticalGradient(listOf(Color(0xFF130926).copy(alpha = 0.88f), Color(0xFF080312).copy(alpha = 0.96f)))
private val SongArtBgMystUnselected = Brush.verticalGradient(listOf(Color(0xFF200E3D), Color(0xFF0F051C)))

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongListItem(
    song: MediaModel,
    isSelected: Boolean,
    isFavorite: Boolean,
    highlightQuery: String = "",
    extraBadge: String? = null,
    isSelectionMode: Boolean = false,
    isChecked: Boolean = false,
    isMysterious: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOptionsClick: () -> Unit,
    onSwipePlayNext: (() -> Unit)? = null,
    onSwipeToggleFavorite: (() -> Unit)? = null,
    isJudged: Boolean = false,
    rowIndex: Int = -1,
    lMode: Boolean = false,
    shinigamiEyes: Boolean = false
) {
    val dnRowAccent = if (lMode) DeathNoteColors.ColdTeal else com.auraplayer.ui.theme.CursedNotebookColors.Crimson
    val dnRowDim = if (lMode) DeathNoteColors.ColdTeal else com.auraplayer.ui.theme.CursedNotebookColors.Ash
    val mystPrimary = MaterialTheme.colorScheme.primary
    val mystSecondary = MaterialTheme.colorScheme.secondary
    val mystSurface = MaterialTheme.colorScheme.surface
    val mystSurfaceVar = MaterialTheme.colorScheme.surfaceVariant
    val dynamicMystSelectedBrush = remember(mystPrimary, mystSurfaceVar, mystSurface) {
        Brush.verticalGradient(listOf(mystPrimary.copy(alpha = 0.24f), mystSurfaceVar.copy(alpha = 0.94f), mystSurface.copy(alpha = 0.96f)))
    }
    val dynamicMystUnselectedBrush = remember(mystSurfaceVar, mystSurface) {
        Brush.verticalGradient(listOf(mystSurfaceVar.copy(alpha = 0.52f), mystSurface.copy(alpha = 0.92f)))
    }

    // #5 Active track slow crimson pulse on 2dp left indicator (1.6s infinite ONLY while selected in foreground)
    val rowReducedMotion = com.auraplayer.ui.theme.rememberReducedMotion()
    val rowInForeground = com.auraplayer.ui.theme.rememberIsAppInForeground()
    val activePulseAlpha = if (isSelected && rowInForeground && !rowReducedMotion) {
        val pulseTransition = rememberInfiniteTransition(label = "active_row_pulse")
        val a by pulseTransition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "row_indicator_alpha"
        )
        a
    } else {
        1f
    }

    // #5 Ink stroke draws itself horizontally under active track title (500ms)
    val inkStrokeProgress = remember { Animatable(if (isSelected) 1f else 0f) }
    LaunchedEffect(isSelected, rowReducedMotion) {
        if (isSelected) {
            if (rowReducedMotion) inkStrokeProgress.snapTo(1f)
            else {
                inkStrokeProgress.snapTo(0f)
                inkStrokeProgress.animateTo(1f, tween(500, easing = com.auraplayer.ui.theme.InkSettleEasing))
            }
        } else {
            inkStrokeProgress.snapTo(0f)
        }
    }

    // #11 Subtle 100ms horizontal shake (±1dp) on click ("sealed" feedback)
    val clickShake = remember { Animatable(0f) }
    val rowScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = clickShake.value }
            .clip(ChamferShape(6.dp))
            .background(
                if (isSelected) com.auraplayer.ui.theme.CursedNotebookColors.Hover
                else com.auraplayer.ui.theme.CursedNotebookColors.Void.copy(alpha = 0.88f)
            )
            .border(
                width = if (isSelected) 1.dp else 0.dp,
                color = if (isSelected) dnRowAccent.copy(alpha = activePulseAlpha * 0.7f) else Color.Transparent,
                shape = ChamferShape(6.dp)
            )
            .combinedClickable(
                onClick = {
                    if (!rowReducedMotion) {
                        rowScope.launch {
                            clickShake.snapTo(-1.5f)
                            clickShake.animateTo(1.5f, tween(34))
                            clickShake.animateTo(-1f, tween(33))
                            clickShake.animateTo(0f, tween(33))
                        }
                    }
                    onClick()
                },
                onLongClick = onLongClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (isSelected) {
                        drawRect(
                            color = dnRowAccent.copy(alpha = activePulseAlpha),
                            topLeft = Offset.Zero,
                            size = Size(2.dp.toPx(), size.height)
                        )
                    }
                }
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Columna de código monospace (01, 02...) estilo Death Note
            if (rowIndex >= 0 && !isSelectionMode) {
                Text(
                    text = (rowIndex + 1).toString().padStart(2, '0'),
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.5.sp,
                    color = if (isSelected) dnRowAccent else DeathNoteColors.Muted.copy(alpha = 0.85f),
                    modifier = Modifier.width(22.dp)
                )
            }
            if (isSelectionMode) {
                Icon(
                    imageVector = if (isChecked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isChecked) com.auraplayer.ui.theme.CursedNotebookColors.Crimson else com.auraplayer.ui.theme.CursedNotebookColors.Ash,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(com.auraplayer.ui.theme.CursedCutShape)
                    .border(
                        width = 1.dp,
                        color = if (isSelected) dnRowAccent else com.auraplayer.ui.theme.CursedNotebookColors.InkStroke,
                        shape = com.auraplayer.ui.theme.CursedCutShape
                    )
                    .background(com.auraplayer.ui.theme.CursedNotebookColors.Panel),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = if (isSelected) dnRowAccent else com.auraplayer.ui.theme.CursedNotebookColors.Ash,
                    modifier = Modifier.size(20.dp)
                )
                if (song.artworkUri != null) {
                    val context = LocalContext.current
                    val imageRequest = remember(song.artworkUri) {
                        ImageRequest.Builder(context)
                            .data(song.artworkUri)
                            .size(128, 128)
                            .precision(coil.size.Precision.EXACT)
                            .allowHardware(true)
                            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
                            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = if (lMode) com.auraplayer.ui.deathnote.LModeGrayscaleFilter else com.auraplayer.ui.theme.GrayscaleHighContrastFilter,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.56f)),
                        contentAlignment = Alignment.Center
                    ) {
                        LiveEqualizerIndicator(barColor = dnRowAccent)
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HighlightedText(
                        text = song.title,
                        query = highlightQuery,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = com.auraplayer.ui.theme.CursedSerifFamily,
                            fontSize = 14.5.sp,
                            lineHeight = 19.sp,
                            letterSpacing = 0.25.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) dnRowAccent else com.auraplayer.ui.theme.CursedNotebookColors.Bone,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isFavorite) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Favorito",
                            tint = dnRowAccent,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                // #5 Horizontal ink stroke drawing itself under the active track title (0 -> 1, 500ms)
                if (inkStrokeProgress.value > 0.01f) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .height(1.dp)
                            .padding(vertical = 0.dp)
                    ) {
                        drawLine(
                            color = dnRowAccent.copy(alpha = 0.72f),
                            start = Offset.Zero,
                            end = Offset(size.width * inkStrokeProgress.value, 0f),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val badge = song.audioFormatBadge
                    if (badge.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(com.auraplayer.ui.theme.CursedCutShapeSmall)
                                .background(com.auraplayer.ui.theme.CursedNotebookColors.Panel)
                                .border(
                                    width = 0.6.dp,
                                    color = if (song.isLossless || badge == "320k") com.auraplayer.ui.theme.CursedNotebookColors.Crimson.copy(alpha = 0.7f)
                                    else com.auraplayer.ui.theme.CursedNotebookColors.InkStroke,
                                    shape = com.auraplayer.ui.theme.CursedCutShapeSmall
                                )
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = badge,
                                fontFamily = com.auraplayer.ui.theme.CursedCondensedFamily,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (song.isLossless || badge == "320k") com.auraplayer.ui.theme.CursedNotebookColors.Bone else com.auraplayer.ui.theme.CursedNotebookColors.Ash
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    HighlightedText(
                        text = song.artist,
                        query = highlightQuery,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = com.auraplayer.ui.theme.CursedCondensedFamily,
                            fontSize = 12.5.sp,
                            letterSpacing = 0.3.sp
                        ),
                        color = com.auraplayer.ui.theme.CursedNotebookColors.Ash,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = " • ${song.formattedDuration}",
                        fontFamily = com.auraplayer.ui.theme.CursedCondensedFamily,
                        fontSize = 12.sp,
                        color = com.auraplayer.ui.theme.CursedNotebookColors.Ash,
                        maxLines = 1
                    )
                }
                if (shinigamiEyes) {
                    val metadata = remember(song) { song.toTrackMetadata() }
                    val lines = remember(metadata) {
                        DeathNoteLogic.shinigamiMetadataLines(metadata, true)
                    }
                    Text(
                        text = lines.joinToString(" │") {"${it.first}=${it.second}" },
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 8.sp,
                        letterSpacing = 0.3.sp,
                        color = if (lMode) DeathNoteColors.ColdTeal.copy(alpha = 0.9f) else DeathNoteColors.BloodRed.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            IconButton(onClick = onOptionsClick) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Opciones",
                    tint = com.auraplayer.ui.theme.CursedNotebookColors.Ash
                )
            }
        }
        // Renglón horizontal de cuaderno separando cada pista
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.8.dp)
                .background(com.auraplayer.ui.theme.CursedNotebookColors.RuledLine)
        )
    }
}

@Composable
private fun EmptyListMessage(message: String, isMysterious: Boolean = false) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            if (isMysterious) {
                Text(
                    text = "ᛟ",
                    fontSize = 34.sp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            Text(
                text = if (isMysterious) "$message · el vacío primordial aguarda" else message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

private fun setAsRingtone(context: android.content.Context, song: MediaModel) {
    try {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            if (!android.provider.Settings.System.canWrite(context)) {
                val intent = android.content.Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = android.net.Uri.parse("package:" + context.packageName)
                    flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                android.widget.Toast.makeText(context, "Concede permiso para modificar tono de llamada", android.widget.Toast.LENGTH_LONG).show()
                return
            }
        }
        android.media.RingtoneManager.setActualDefaultRingtoneUri(
            context,
            android.media.RingtoneManager.TYPE_RINGTONE,
            song.uri
        )
        android.widget.Toast.makeText(context, "¡'${song.title}' es ahora tu tono de llamada!", android.widget.Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        android.widget.Toast.makeText(context, "No se pudo establecer como tono: ${e.localizedMessage}", android.widget.Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun ContinuePlaybackCard(
    songTitle: String,
    contextLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.40f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.PlayArrow,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Continuar escuchando",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "$songTitle · $contextLabel",
                fontSize = 13.sp,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Reanudar",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ArtistStatChip(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.28f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .padding(horizontal = 6.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            fontSize = 9.5.sp,
            color = Color(0xFFCBD5E1),
            maxLines = 1
        )
    }
}
