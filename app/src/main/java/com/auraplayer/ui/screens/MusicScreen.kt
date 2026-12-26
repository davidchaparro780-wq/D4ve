package com.auraplayer.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalView
import com.auraplayer.audio.AuraHaptic
import com.auraplayer.audio.StemMixerManager
import com.auraplayer.audio.SmartSleepSensorManager
import com.auraplayer.ui.components.AlphabetFastScroller
import com.auraplayer.ui.components.HudActionButton
import com.auraplayer.ui.components.HudChip
import com.auraplayer.ui.components.HudEmptyState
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
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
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
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.LibraryMusic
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.util.LibraryFacetFilters
import com.auraplayer.util.SavedFilterViews
import com.auraplayer.util.LibrarySearchGroups
import com.auraplayer.ui.theme.rememberReducedMotion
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.filled.People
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.auraplayer.ui.motion.MotionGate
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import java.util.Locale

private fun toggleActivePlayback() {
    val controller = com.auraplayer.MainActivity.activeController
    if (controller != null) {
        runCatching {
            if (controller.isPlaying) controller.pause() else controller.play()
        }
    } else {
        val player = com.auraplayer.service.PlaybackService.activePlayer
        if (player != null) {
            runCatching {
                if (player.isPlaying) player.pause() else player.play()
            }
        }
    }
}

private fun skipActiveNext() {
    val controller = com.auraplayer.MainActivity.activeController
    if (controller != null) {
        runCatching { controller.seekToNextMediaItem() }
    } else {
        runCatching { com.auraplayer.service.PlaybackService.activePlayer?.seekToNextMediaItem() }
    }
}

private fun skipActivePrevious() {
    val controller = com.auraplayer.MainActivity.activeController
    if (controller != null) {
        runCatching { controller.seekToPreviousMediaItem() }
    } else {
        runCatching { com.auraplayer.service.PlaybackService.activePlayer?.seekToPreviousMediaItem() }
    }
}

private fun applyActiveAudioFx(speed: Float, pitch: Float) {
    val params = androidx.media3.common.PlaybackParameters(speed, pitch)
    val controller = com.auraplayer.MainActivity.activeController
    if (controller != null) {
        runCatching { controller.playbackParameters = params }
    } else {
        runCatching { com.auraplayer.service.PlaybackService.activePlayer?.playbackParameters = params }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicScreen(
    songs: List<MediaModel>,
    isLoading: Boolean,
    currentMedia: MediaModel?,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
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
    onImportLocalMusic: () -> Unit = {},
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
    onPlayPauseClick: () -> Unit = { toggleActivePlayback() },
    onNextClick: () -> Unit = { skipActiveNext() },
    onPreviousClick: () -> Unit = { skipActivePrevious() },
    onAudioFxChange: (speed: Float, pitch: Float) -> Unit = { speed, pitch -> applyActiveAudioFx(speed, pitch) }
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val songsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    // Playlists reactivas: cualquier alta/baja/edición se refleja sin revisión manual.
    val playlists by playlistManager.playlistsFlow.collectAsStateWithLifecycle()
    // Estado global delegado a un host propio para no engordar MusicScreen.
    val statusSettings = remember(context) { com.auraplayer.data.repository.SettingsManager.getInstance(context) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchFocused by remember { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    // Pestañas principales de la biblioteca: solo las cuatro secciones HUD limpias.
    val tabs = listOf(
        stringResource(com.auraplayer.R.string.tab_songs),
        stringResource(com.auraplayer.R.string.tab_albums),
        stringResource(com.auraplayer.R.string.tab_playlists),
        stringResource(com.auraplayer.R.string.tab_favorites)
    )
    LaunchedEffect(tabs.size) {
        if (selectedTab !in tabs.indices) selectedTab = 0
    }

    // Filter & Sort States
    // 0: Todas, 1: Descargas, 2: Recientes, 3: Más Escuchadas, 4: HD/Lossless, 5: Favoritas, 6: Cortas, 7: Largas
    var selectedFilterIndex by rememberSaveable { mutableIntStateOf(0) }
    var selectedArtistFacet by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedAlbumFacet by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedSortMode by rememberSaveable { mutableIntStateOf(0) } // 0: Recién Descargadas, 1: Título, 2: Artista, 3: Duración, 4: Más Escuchadas
    var savedFilterViews by remember { mutableStateOf(SavedFilterViews.load(context)) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showFilterMenu by remember { mutableStateOf(false) }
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
    var isSelectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedSongIds by rememberSaveable(
        stateSaver = listSaver<Set<Long>, Long>(
            save = { it.toList() },
            restore = { it.toSet() }
        )
    ) { mutableStateOf(emptySet<Long>()) }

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
                        val list = playlistManager.getPlaylistById(id) ?: error("Playlist no encontrada")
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
                        val list = playlistManager.getPlaylistById(id) ?: error("Playlist no encontrada")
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
    var selectedPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedAlbumForView by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedFolderForView by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedArtistForView by rememberSaveable { mutableStateOf<String?>(null) }
    var libraryExploreSection by rememberSaveable { mutableStateOf<String?>(null) }
    val reducedMotion = rememberReducedMotion()
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var playlistSubCategory by rememberSaveable { mutableIntStateOf(0) } // 0: Mis Playlists, 1: Top Escuchadas, 2: Historial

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

    // BackHandler to handle selection mode, playlist view, album view, folder/artist explorer, facets, search query, or sub-tab navigation
    BackHandler(
        enabled = isSelectionMode || selectedPlaylistId != null || selectedAlbumForView != null ||
            libraryExploreSection != null || searchQuery.isNotBlank() ||
            selectedArtistFacet != null || selectedAlbumFacet != null || selectedTab != 0 || selectedFilterIndex != 0
    ) {
        if (isSelectionMode) {
            isSelectionMode = false
            selectedSongIds = emptySet()
        } else if (libraryExploreSection != null) {
            if (selectedFolderForView != null || selectedArtistForView != null) {
                selectedFolderForView = null
                selectedArtistForView = null
            } else {
                libraryExploreSection = null
            }
        } else if (selectedPlaylistId != null) {
            selectedPlaylistId = null
        } else if (selectedAlbumForView != null) {
            selectedAlbumForView = null
        } else if (searchQuery.isNotBlank()) {
            searchQuery = ""
        } else if (selectedArtistFacet != null || selectedAlbumFacet != null) {
            selectedArtistFacet = null
            selectedAlbumFacet = null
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

    // Folder Shield y normalización se calculan una vez por biblioteca, no en cada tecla.
    val artistFacetOptions = remember(songs) {
        LibraryFacetFilters.artistOptions(songs)
    }
    val albumFacetOptions = remember(songs) {
        LibraryFacetFilters.albumOptions(songs)
    }
    val facetSelection = LibraryFacetFilters.Selection(
        artist = selectedArtistFacet,
        album = selectedAlbumFacet
    )
    val shieldFilteredSongs = remember(
        songs,
        settings.hideShortAudioDurationSec,
        folderShield.isShortTracksFilterEnabled,
        folderShield.minTrackDurationSeconds,
        folderShield.isWhatsAppFilterEnabled,
        folderShield.isTelegramFilterEnabled,
        folderShield.isRingtonesFilterEnabled,
        folderShield.isVideoAudioFilterEnabled,
        folderShield.isCallRecordingsFilterEnabled
    ) {
        folderShield.filterSongs(songs)
    }
    val songSearchIndex = remember(songs) {
        com.auraplayer.util.LibrarySearchLogic.buildIndex(songs)
    }

    // Process Filter and Sort
    val filteredSongs = remember(
        shieldFilteredSongs,
        songSearchIndex,
        searchQuery,
        selectedFilterIndex,
        selectedArtistFacet,
        selectedAlbumFacet,
        selectedSortMode,
        favoritesManager
    ) {
        var list = com.auraplayer.util.LibrarySearchLogic.filter(
            songs = shieldFilteredSongs,
            query = searchQuery,
            index = songSearchIndex,
            lyricsMatch = { lyricsManager.hasCachedLyricsMatching(it, searchQuery) }
        )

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

        // Filtros combinables por artista y álbum
        list = LibraryFacetFilters.apply(list, facetSelection)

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

    val favoriteSongs = remember(songs, favoritesManager, dnFavoritesRevision) {
        val favIds = favoritesManager.getFavoriteIds()
        songs.filter { favIds.contains(it.id) }
    }

    val groupedSearchResults = remember(songs, playlists, searchQuery) {
        LibrarySearchGroups.search(songs, playlists, searchQuery)
    }
    val searchSuggestions = remember(songs, playlists, searchQuery) {
        LibrarySearchGroups.suggestions(songs, playlists, searchQuery)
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
    var arcaneDayOfYear by remember { mutableIntStateOf(java.time.LocalDate.now().dayOfYear) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = java.time.ZonedDateTime.now()
            val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
            val waitMs = java.time.Duration.between(now, nextMidnight).toMillis()
            delay(waitMs.coerceAtLeast(1_000L))
            arcaneDayOfYear = java.time.LocalDate.now().dayOfYear
        }
    }
    val dailyArcaneSong = remember(songs, arcaneDayOfYear) {
        if (songs.isEmpty()) null
        else songs[arcaneDayOfYear % songs.size]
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
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = themePrimary
                )
            }
        }

        // Necronomic Scroll: susurros esotéricos rotativos bajo la cabecera
        if (isMysterious) {
            com.auraplayer.ui.components.NecronomicScrollText(
                accentColor = themeSecondary,
                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
                isPlaying = isPlaying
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
                                color = Color(0xFFC5D2E0).copy(alpha = 0.7f),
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
                                .onFocusChanged { isSearchFocused = it.isFocused }
                        )
                    }

                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                searchQuery = ""
                                AuraHaptic.click(view)
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Limpiar",
                                tint = Color(0xFFC5D2E0),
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
                            modifier = Modifier.size(48.dp)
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

            // Compact HUD filter trigger: opens the filter sheet on demand (no chip rows under tabs).
            val activeFilterCount = (if (selectedFilterIndex != 0) 1 else 0) +
                (if (selectedArtistFacet != null) 1 else 0) +
                (if (selectedAlbumFacet != null) 1 else 0)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(ChamferShape(8.dp))
                    .background(if (activeFilterCount > 0) DeathNoteColors.PanelElevated else DeathNoteColors.Panel)
                    .border(
                        1.dp,
                        if (activeFilterCount > 0) DeathNoteColors.BloodRed else DeathNoteColors.PanelBorder,
                        ChamferShape(8.dp)
                    )
                    .clickable(role = Role.Button) {
                        AuraHaptic.click(view)
                        showFilterMenu = true
                    }
                    .semantics {
                        contentDescription = "Filtrar biblioteca"
                        stateDescription = if (activeFilterCount > 0) "$activeFilterCount filtros activos" else "Sin filtros activos"
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.FilterAlt,
                    contentDescription = null,
                    tint = if (activeFilterCount > 0) DeathNoteColors.BloodRed else DeathNoteColors.Bone,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Integrated Sort Button (HUD)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(ChamferShape(8.dp))
                    .background(if (selectedSortMode != 0) DeathNoteColors.PanelElevated else DeathNoteColors.Panel)
                    .border(
                        1.dp,
                        if (selectedSortMode != 0) DeathNoteColors.BloodRed else DeathNoteColors.PanelBorder,
                        ChamferShape(8.dp)
                    )
                    .clickable(role = Role.Button) {
                        AuraHaptic.click(view)
                        showSortMenu = true
                    }
                    .semantics {
                        contentDescription = "Ordenar biblioteca"
                        stateDescription = if (selectedSortMode != 0) "Orden personalizado activo" else "Orden predeterminado"
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Sort,
                    contentDescription = null,
                    tint = if (selectedSortMode != 0) DeathNoteColors.BloodRed else DeathNoteColors.Bone,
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

        if (showFilterMenu) {
            LibraryFilterSheet(
                selectedFilterIndex = selectedFilterIndex,
                onSelectFilter = { selectedFilterIndex = it },
                artistOptions = artistFacetOptions,
                albumOptions = albumFacetOptions,
                selectedArtist = selectedArtistFacet,
                selectedAlbum = selectedAlbumFacet,
                onToggleArtist = { value ->
                    selectedArtistFacet = if (selectedArtistFacet == value) null else value
                },
                onToggleAlbum = { value ->
                    selectedAlbumFacet = if (selectedAlbumFacet == value) null else value
                },
                onClear = {
                    selectedFilterIndex = 0
                    selectedArtistFacet = null
                    selectedAlbumFacet = null
                },
                savedViews = savedFilterViews,
                onSaveView = { name ->
                    val updated = SavedFilterViews.upsert(
                        savedFilterViews,
                        SavedFilterViews.SavedFilterView(
                            name = name,
                            filterIndex = selectedFilterIndex,
                            artist = selectedArtistFacet,
                            album = selectedAlbumFacet,
                            sortMode = selectedSortMode
                        )
                    )
                    savedFilterViews = updated
                    SavedFilterViews.save(context, updated)
                    Toast.makeText(context, "Vista guardada", Toast.LENGTH_SHORT).show()
                },
                onApplyView = { view ->
                    selectedFilterIndex = view.filterIndex
                    selectedArtistFacet = view.artist
                    selectedAlbumFacet = view.album
                    selectedSortMode = view.sortMode
                    showFilterMenu = false
                },
                onDeleteView = { name ->
                    val updated = SavedFilterViews.remove(savedFilterViews, name)
                    savedFilterViews = updated
                    SavedFilterViews.save(context, updated)
                },
                onOpenFolders = {
                    showFilterMenu = false
                    selectedTab = 0
                    selectedFolderForView = null
                    selectedArtistForView = null
                    libraryExploreSection = "folders"
                },
                onOpenArtists = {
                    showFilterMenu = false
                    selectedTab = 0
                    selectedFolderForView = null
                    selectedArtistForView = null
                    libraryExploreSection = "artists"
                },
                onDismiss = { showFilterMenu = false }
            )
        }

        // Historial de búsqueda HUD: acciones separadas de 48 dp para TalkBack.
        if (searchHistoryManager.historyList.isNotEmpty() && selectedTab == 0 && libraryExploreSection == null) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(searchHistoryManager.historyList, key = { it }) { historyItem ->
                    val isCurrent = searchQuery.equals(historyItem, ignoreCase = true)
                    val historyShape = ChamferShape(6.dp)
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(historyShape)
                            .background(if (isCurrent) DeathNoteColors.PanelElevated else DeathNoteColors.Panel)
                            .border(
                                1.dp,
                                if (isCurrent) DeathNoteColors.BloodRed else DeathNoteColors.PanelBorder,
                                historyShape
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button) {
                                    AuraHaptic.click(view)
                                    searchQuery = historyItem
                                }
                                .semantics {
                                    contentDescription = "Buscar $historyItem"
                                    stateDescription = if (isCurrent) "Búsqueda actual" else "Búsqueda reciente"
                                }
                                .padding(start = 12.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = if (isCurrent) DeathNoteColors.BloodRed else DeathNoteColors.Muted,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = historyItem,
                                fontFamily = DeathNoteBodyFamily,
                                fontSize = 13.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCurrent) DeathNoteColors.Bone else DeathNoteColors.HoloWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 150.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clickable(role = Role.Button) {
                                    AuraHaptic.tick(view)
                                    searchHistoryManager.removeQuery(historyItem)
                                }
                                .semantics {
                                    contentDescription = "Eliminar búsqueda $historyItem"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = null,
                                tint = DeathNoteColors.Muted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                item {
                    HudActionButton(
                        label = "Borrar historial",
                        icon = Icons.Default.Delete,
                        accent = DeathNoteColors.BloodRed,
                        onClick = {
                            AuraHaptic.click(view)
                            searchHistoryManager.clear()
                        },
                        modifier = Modifier.semantics {
                            contentDescription = "Borrar todo el historial de búsqueda"
                        }
                    )
                }
            }
        }

        val hasSearchInput = isSearchFocused || searchQuery.isNotBlank()
        val showSuggestions = hasSearchInput && searchSuggestions.isNotEmpty()
        val isLibraryRoot = selectedTab == 0 && libraryExploreSection == null
        if (showSuggestions && isLibraryRoot) {
            SearchSuggestionsRow(
                suggestions = searchSuggestions,
                query = searchQuery,
                onPick = { suggestion ->
                    AuraHaptic.click(view)
                    searchQuery = suggestion
                    searchHistoryManager.addQuery(suggestion)
                }
            )
        }

        // Pestañas HUD limpias: sin filas de chips secundarias debajo.
        LibraryTopTabs(
            tabs = tabs,
            selectedTab = selectedTab,
            onSelectTab = { index ->
                AuraHaptic.tick(view)
                selectedTab = index
                selectedPlaylistId = null
                selectedAlbumForView = null
                selectedFolderForView = null
                selectedArtistForView = null
                libraryExploreSection = null
            }
        )

        com.auraplayer.ui.components.GlobalStatusCardsHost(
            settings = statusSettings,
            userManager = userManager
        )

        if (isLoading && songs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                ShimmerListPlaceholder(count = 10)
            }
        } else if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (libraryExploreSection != null) {
            Column(modifier = Modifier.fillMaxSize()) {
                LibraryExploreHeader(
                    title = if (libraryExploreSection == "folders") "CARPETAS" else "ARTISTAS",
                    onBack = {
                        AuraHaptic.click(view)
                        if (selectedFolderForView != null || selectedArtistForView != null) {
                            selectedFolderForView = null
                            selectedArtistForView = null
                        } else {
                            libraryExploreSection = null
                        }
                    }
                )
                if (libraryExploreSection == "folders") {
                    FoldersTabContent(
                        songs = songs,
                        currentMedia = currentMedia,
                        favoritesManager = favoritesManager,
                        selectedFolderForView = selectedFolderForView,
                        onSelectFolder = { selectedFolderForView = it },
                        isMysterious = isMysterious,
                        onSongClick = onSongClick,
                        onShuffleAll = onShuffleAll,
                        onContinueContext = onContinueContext,
                        onSongOptions = { selectedSongForMenu = it }
                    )
                } else {
                    ArtistsTabContent(
                        songs = songs,
                        currentMedia = currentMedia,
                        favoritesManager = favoritesManager,
                        playlistManager = playlistManager,
                        selectedArtistForView = selectedArtistForView,
                        onSelectArtist = { selectedArtistForView = it },
                        isMysterious = isMysterious,
                        onPlayQueue = onPlayQueue,
                        onShuffleAll = onShuffleAll,
                        onContinueContext = onContinueContext,
                        onSongOptions = { selectedSongForMenu = it },
                        onOpenAlbum = { albumName ->
                            selectedArtistForView = null
                            libraryExploreSection = null
                            selectedTab = 1
                            selectedAlbumForView = albumName
                        }
                    )
                }
            }
        } else {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    if (reducedMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else if (targetState > initialState) {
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
                        val hasGroupedSearchHits = searchQuery.isNotBlank() && !groupedSearchResults.isEmpty
                        if (filteredSongs.isEmpty() && !hasGroupedSearchHits) {
                            val hasFacetFilter = facetSelection.isActive
                            val hasQuickFilter = selectedFilterIndex != 0
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    searchQuery.isNotBlank() -> HudEmptyState(
                                        title = "Sin resultados para \"$searchQuery\"",
                                        message = "Esta canción aún no está descargada en tu dispositivo",
                                        icon = Icons.Default.Search,
                                        accent = themePrimary,
                                        actionLabel = "Buscar y descargar en línea",
                                        onAction = { onSearchOnline(searchQuery) },
                                        secondaryLabel = "Limpiar búsqueda y filtros",
                                        onSecondaryAction = {
                                            searchQuery = ""
                                            selectedArtistFacet = null
                                            selectedAlbumFacet = null
                                            selectedFilterIndex = 0
                                        }
                                    )
                                    hasFacetFilter || hasQuickFilter -> HudEmptyState(
                                        title = "Sin canciones con estos filtros",
                                        message = if (hasFacetFilter) {
                                            "Ninguna pista coincide con el artista y el álbum seleccionados. Prueba otra combinación."
                                        } else {
                                            "Prueba con otro filtro rápido o vuelve a Todas para ver tu biblioteca completa."
                                        },
                                        icon = Icons.Default.FilterAlt,
                                        accent = themePrimary,
                                        actionLabel = "Limpiar filtros",
                                        onAction = {
                                            selectedArtistFacet = null
                                            selectedAlbumFacet = null
                                            selectedFilterIndex = 0
                                        },
                                        secondaryLabel = "Importar música",
                                        onSecondaryAction = { onImportLocalMusic() }
                                    )
                                    else -> HudEmptyState(
                                        title = "Tu biblioteca está vacía",
                                        message = "Importa música de tu dispositivo para escucharla en DaVE Player sin conexión.",
                                        icon = Icons.Default.LibraryMusic,
                                        accent = themePrimary,
                                        actionLabel = "Importar música",
                                        onAction = { onImportLocalMusic() },
                                        secondaryLabel = "Actualizar biblioteca",
                                        onSecondaryAction = { onRefreshLibrary() }
                                    )
                                }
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
                                                    modifier = Modifier.size(48.dp)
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
                                                    modifier = Modifier.size(48.dp)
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
                                                    fontSize = 12.sp,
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
                                                            fontSize = 12.sp,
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
                                                            fontSize = 12.sp,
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
                                            val quickShelfSongs = remember(songs, favoriteSongs, dnFavoritesRevision) {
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
                                                            fontSize = 12.sp,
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
                                                                    fontSize = 12.sp,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = if (isPlayingThis) dynamicAccent else Color.White,
                                                                    maxLines = 1,
                                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                                )
                                                                Text(
                                                                    text = shelfSong.artist,
                                                                    fontSize = 12.sp,
                                                                    color = Color.White.copy(alpha = 0.85f),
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
                                    if (searchQuery.isNotBlank() && filteredSongs.isNotEmpty()) {
                                        item(key = "search_group_songs_header") {
                                            SearchGroupHeader(
                                                title = "CANCIONES",
                                                count = filteredSongs.size,
                                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp)
                                            )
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
                                                isPlaying = isPlaying,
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
                                    if (searchQuery.isNotBlank()) {
                                        groupedSearchResultsSection(
                                            searchResults = groupedSearchResults,
                                            onOpenAlbum = { album ->
                                                AuraHaptic.click(view)
                                                searchHistoryManager.addQuery(searchQuery.trim())
                                                searchQuery = ""
                                                selectedAlbumForView = album
                                                selectedTab = 1
                                            },
                                            onOpenArtist = { artist ->
                                                AuraHaptic.click(view)
                                                searchHistoryManager.addQuery(searchQuery.trim())
                                                searchQuery = ""
                                                selectedFolderForView = null
                                                selectedArtistForView = artist
                                                libraryExploreSection = "artists"
                                                selectedTab = 0
                                            },
                                            onOpenPlaylist = { playlistId ->
                                                AuraHaptic.click(view)
                                                searchHistoryManager.addQuery(searchQuery.trim())
                                                searchQuery = ""
                                                selectedPlaylistId = playlistId
                                                selectedTab = 2
                                            }
                                        )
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
                                                    fontSize = 12.sp,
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
                                                    modifier = Modifier.size(48.dp)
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
                                                    modifier = Modifier.size(48.dp)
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
                                                    modifier = Modifier.size(48.dp)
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
                                                    modifier = Modifier.size(48.dp)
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
                                                    modifier = Modifier.size(48.dp)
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
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = "Cancelar",
                                                        tint = Color(0xFFC5D2E0),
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
                    AlbumsTabContent(
                        songs = songs,
                        currentMedia = currentMedia,
                        favoritesManager = favoritesManager,
                        selectedAlbumForView = selectedAlbumForView,
                        onSelectAlbum = { selectedAlbumForView = it },
                        isMysterious = isMysterious,
                        onPlayQueue = onPlayQueue,
                        onShuffleAll = onShuffleAll,
                        onContinueContext = onContinueContext,
                        onSongOptions = { selectedSongForMenu = it }
                    )
                }
                2 -> { // Playlists (Smart Playlists & Custom)
                    PlaylistsTabContent(
                        songs = songs,
                        currentMedia = currentMedia,
                        favoritesManager = favoritesManager,
                        playlistManager = playlistManager,
                        playlists = playlists,
                        cuadernoInput = cuadernoInput,
                        remoteNotebookRules = remoteNotebookRules,
                        isCreator = dnUserManager.currentUser?.isCreator == true,
                        lMode = dnLMode,
                        shinigamiEyes = dnShinigamiEyes,
                        dnAccent = dnAccent,
                        isMysterious = isMysterious,
                        selectedPlaylistId = selectedPlaylistId,
                        onSelectPlaylist = { selectedPlaylistId = it },
                        playlistSubCategory = playlistSubCategory,
                        onSubCategoryChange = { playlistSubCategory = it },
                        onCreatePlaylist = { showCreatePlaylistDialog = true },
                        onSharePlaylistQr = { id, name -> playlistForQrShare = id to name },
                        onExportM3u8 = { pl ->
                            exportPlaylistId = pl.id
                            val safeName = pl.name.map { if (it.isLetterOrDigit() || it in " ._-") it else '_' }
                                .joinToString("").trim().take(60).ifBlank { "Playlist" }
                            exportM3u8.launch("$safeName.m3u8")
                        },
                        onExportXspf = { pl ->
                            exportXspfPlaylistId = pl.id
                            val safeName = pl.name.map { if (it.isLetterOrDigit() || it in " ._-") it else '_' }
                                .joinToString("").trim().take(60).ifBlank { "Playlist" }
                            exportXspf.launch("$safeName.xspf")
                        },
                        onSongClick = onSongClick,
                        onPlayQueue = onPlayQueue,
                        onContinueContext = onContinueContext,
                        onSongOptions = { selectedSongForMenu = it }
                    )
                }
                3 -> { // Favoritos / Escritos (Juzgados)
                    FavoritesTabContent(
                        songs = songs,
                        favoriteSongs = favoriteSongs,
                        currentMedia = currentMedia,
                        favoritesManager = favoritesManager,
                        lMode = dnLMode,
                        shinigamiEyes = dnShinigamiEyes,
                        dnAccent = dnAccent,
                        isMysterious = isMysterious,
                        onContinueContext = onContinueContext,
                        onSongOptions = { selectedSongForMenu = it },
                        favoritesRevision = dnFavoritesRevision
                    )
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

    // Hoja HUD "Añadir a playlist" con búsqueda y creación rápida
    songToAddToPlaylist?.let { song ->
        com.auraplayer.ui.components.AddToPlaylistHost(
            song = song,
            playlists = playlists,
            playlistManager = playlistManager,
            onFinished = { songToAddToPlaylist = null }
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
        val sizeMb = if (details.size > 0) {
            String.format(Locale.getDefault(), "%.2f MB", details.size / (1024.0 * 1024.0))
        } else {
            "Desconocido"
        }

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
            onApplyParams = { speed, pitch -> onAudioFxChange(speed, pitch) },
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
            isPlaying = isPlaying,
            stemManager = stemManager,
            onDismiss = { showStemMixer = false }
        )
    }

    // Ultra Black OLED Battery Saver
    if (showOledSaver) {
        OledSaverDialog(
            currentSong = currentMedia,
            isPlaying = isPlaying,
            onTogglePlay = onPlayPauseClick,
            onNext = onNextClick,
            onPrevious = onPreviousClick,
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
    barColor: Color = Color(0xFF38BDF8),
    isPlaying: Boolean = true
) {
    val reducedMotion = com.auraplayer.ui.theme.rememberReducedMotion()
    val inForeground = com.auraplayer.ui.theme.rememberIsAppInForeground()
    val animate = isPlaying && inForeground && !reducedMotion
    val barStates = if (animate) {
        val infiniteTransition = rememberInfiniteTransition(label = "eq_bars")
        listOf(
            infiniteTransition.animateFloat(
                initialValue = 0.2f, targetValue = 1.0f,
                animationSpec = infiniteRepeatable(tween(380, easing = LinearEasing), RepeatMode.Reverse),
                label = "h1"
            ),
            infiniteTransition.animateFloat(
                initialValue = 0.85f, targetValue = 0.15f,
                animationSpec = infiniteRepeatable(tween(310, easing = LinearEasing), RepeatMode.Reverse),
                label = "h2"
            ),
            infiniteTransition.animateFloat(
                initialValue = 0.3f, targetValue = 0.95f,
                animationSpec = infiniteRepeatable(tween(460, easing = LinearEasing), RepeatMode.Reverse),
                label = "h3"
            ),
            infiniteTransition.animateFloat(
                initialValue = 0.7f, targetValue = 0.25f,
                animationSpec = infiniteRepeatable(tween(390, easing = LinearEasing), RepeatMode.Reverse),
                label = "h4"
            )
        )
    } else null

    Canvas(
        modifier = modifier.size(width = 16.dp, height = 14.dp)
    ) {
        val barWidth = 2.dp.toPx()
        val spacing = 2.dp.toPx()

        val b1 = ((barStates?.get(0)?.value ?: 0.2f) * size.height).coerceAtLeast(2.dp.toPx())
        val b2 = ((barStates?.get(1)?.value ?: 0.35f) * size.height).coerceAtLeast(2.dp.toPx())
        val b3 = ((barStates?.get(2)?.value ?: 0.3f) * size.height).coerceAtLeast(2.dp.toPx())
        val b4 = ((barStates?.get(3)?.value ?: 0.25f) * size.height).coerceAtLeast(2.dp.toPx())

        drawRect(com.auraplayer.ui.theme.CursedNotebookColors.Crimson, Offset(0f, size.height - b1), Size(barWidth, b1))
        drawRect(com.auraplayer.ui.theme.CursedNotebookColors.Bone, Offset(barWidth + spacing, size.height - b2), Size(barWidth, b2))
        drawRect(com.auraplayer.ui.theme.CursedNotebookColors.Crimson, Offset((barWidth + spacing) * 2f, size.height - b3), Size(barWidth, b3))
        drawRect(com.auraplayer.ui.theme.CursedNotebookColors.Bone, Offset((barWidth + spacing) * 3f, size.height - b4), Size(barWidth, b4))
    }
}

private fun normalizeSearchText(text: String): String =
    com.auraplayer.util.LibrarySearchLogic.normalize(text)

@Composable
fun HighlightedText(
    text: String,
    query: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    highlightColor: Color = com.auraplayer.ui.theme.CursedNotebookColors.Bone,
    highlightBg: Color = com.auraplayer.ui.theme.CursedNotebookColors.Crimson.copy(alpha = 0.42f),
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis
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
internal val SongItemBgMystUnselected = Brush.verticalGradient(listOf(Color(0xFF130926).copy(alpha = 0.88f), Color(0xFF080312).copy(alpha = 0.96f)))
private val SongArtBgMystUnselected = Brush.verticalGradient(listOf(Color(0xFF200E3D), Color(0xFF0F051C)))

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongListItem(
    song: MediaModel,
    isSelected: Boolean,
    isFavorite: Boolean,
    isPlaying: Boolean = true,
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
    val compactRow = com.auraplayer.ui.theme.LocalCompactDensity.current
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
    // El pulso se lee dentro de drawBehind: no recompone la fila a 60 fps.
    val activePulseState = if (isSelected && isPlaying && rowInForeground && !rowReducedMotion) {
        val pulseTransition = rememberInfiniteTransition(label = "active_row_pulse")
        pulseTransition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "row_indicator_alpha"
        )
    } else null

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
                color = if (isSelected) dnRowAccent.copy(alpha = 0.7f) else Color.Transparent,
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
                            color = dnRowAccent.copy(alpha = activePulseState?.value ?: 1f),
                            topLeft = Offset.Zero,
                            size = Size(2.dp.toPx(), size.height)
                        )
                    }
                }
                .padding(horizontal = 14.dp, vertical = if (compactRow) 4.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Columna de código monospace (01, 02...) estilo Death Note
            if (rowIndex >= 0 && !isSelectionMode) {
                Text(
                    text = (rowIndex + 1).toString().padStart(2, '0'),
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 12.sp,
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
                        LiveEqualizerIndicator(barColor = dnRowAccent, isPlaying = isPlaying)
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
                                fontSize = 12.sp,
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
                        fontSize = 12.sp,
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
internal fun EmptyListMessage(message: String, isMysterious: Boolean = false) {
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
        if (!android.provider.Settings.System.canWrite(context)) {
            val intent = android.content.Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = android.net.Uri.parse("package:" + context.packageName)
                flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            android.widget.Toast.makeText(context, "Concede permiso para modificar tono de llamada", android.widget.Toast.LENGTH_LONG).show()
            return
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
internal fun ContinuePlaybackCard(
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
                fontSize = 12.sp,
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
internal fun ArtistStatChip(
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
            fontSize = 12.sp,
            color = Color(0xFFCBD5E1),
            maxLines = 1
        )
    }
}

/**
 * Pestañas superiores de la biblioteca con estética Death Note HUD:
 * panel #050505/#0E0E10, texto hueso, indicador rojo sangre y esquinas chamferadas.
 * Las cuatro pestañas se reparten el ancho para que ninguna quede cortada.
 */
@Composable
internal fun LibraryTopTabs(
    tabs: List<String>,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val panelShape = ChamferShape(10.dp)
    val density = LocalDensity.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(panelShape)
            .background(DeathNoteColors.Void)
            .border(1.dp, DeathNoteColors.PanelBorder, panelShape)
            .padding(4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEachIndexed { index, title ->
            val selected = selectedTab == index
            val label = title.uppercase()
            val tabShape = ChamferShape(7.dp)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(tabShape)
                    .background(if (selected) DeathNoteColors.PanelElevated else DeathNoteColors.Panel)
                    .border(1.dp, if (selected) DeathNoteColors.BloodRed else DeathNoteColors.PanelBorderSoft, tabShape)
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        onClick = { onSelectTab(index) }
                    )
                    .semantics {
                        stateDescription = if (selected) "Pestaña seleccionada" else "Pestaña no seleccionada"
                    },
                contentAlignment = Alignment.Center
            ) {
                val fontScale = density.fontScale.coerceAtLeast(1f)
                val availableDp = (maxWidth.value - 8f).coerceAtLeast(24f)
                val fittedSp = (availableDp / (label.length.coerceAtLeast(1) * 0.56f * fontScale))
                    .coerceIn(7f, 12.5f)
                Text(
                    text = label,
                    fontFamily = DeathNoteBodyFamily,
                    fontSize = fittedSp.sp,
                    lineHeight = (fittedSp * 1.1f).sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    letterSpacing = 0.3.sp,
                    color = if (selected) DeathNoteColors.Bone else DeathNoteColors.Muted,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 4.dp)
                            .width(18.dp)
                            .height(2.dp)
                            .background(DeathNoteColors.BloodRed)
                    )
                }
            }
        }
    }
}

private data class LibraryQuickFilter(val index: Int, val label: String)

private val LIBRARY_QUICK_FILTERS = listOf(
    LibraryQuickFilter(0, "Todas"),
    LibraryQuickFilter(1, "Descargas"),
    LibraryQuickFilter(2, "Recientes"),
    LibraryQuickFilter(3, "Más escuchadas"),
    LibraryQuickFilter(4, "Lossless"),
    LibraryQuickFilter(5, "Olvidadas"),
    LibraryQuickFilter(6, "Cortas"),
    LibraryQuickFilter(7, "Largas"),
    LibraryQuickFilter(8, "Locales"),
    LibraryQuickFilter(com.auraplayer.util.SmartLibraryFilters.INDEX_NO_COVER, "Sin carátula"),
    LibraryQuickFilter(com.auraplayer.util.SmartLibraryFilters.INDEX_NO_ARTIST, "Sin artista"),
    LibraryQuickFilter(com.auraplayer.util.SmartLibraryFilters.INDEX_ADDED_THIS_MONTH, "Añadidas este mes")
)

@Composable
private fun LibraryExploreHeader(
    title: String,
    onBack: () -> Unit
) {
    val shape = ChamferShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(shape)
            .background(DeathNoteColors.Void)
            .border(1.dp, DeathNoteColors.PanelBorder, shape)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Volver a la biblioteca",
                tint = DeathNoteColors.Bone,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = "// $title",
            fontFamily = DeathNoteHudFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.1.sp,
            color = DeathNoteColors.BloodRed,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.weight(1f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryFilterSheetContent(
    selectedFilterIndex: Int,
    onSelectFilter: (Int) -> Unit,
    artistOptions: List<LibraryFacetFilters.FacetOption>,
    albumOptions: List<LibraryFacetFilters.FacetOption>,
    selectedArtist: String?,
    selectedAlbum: String?,
    onToggleArtist: (String) -> Unit,
    onToggleAlbum: (String) -> Unit,
    onClear: () -> Unit,
    onOpenFolders: () -> Unit,
    onOpenArtists: () -> Unit,
    modifier: Modifier = Modifier,
    savedViews: List<SavedFilterViews.SavedFilterView> = emptyList(),
    onSaveView: (String) -> Unit = {},
    onApplyView: (SavedFilterViews.SavedFilterView) -> Unit = {},
    onDeleteView: (String) -> Unit = {}
) {
    val hasActiveFilters = selectedFilterIndex != 0 || selectedArtist != null || selectedAlbum != null
    var savedViewName by rememberSaveable { mutableStateOf("") }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "FILTROS DE BIBLIOTECA",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    color = DeathNoteColors.Bone,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "Se aplican solo a la pestaña Canciones.",
                    fontFamily = DeathNoteBodyFamily,
                    fontSize = 13.sp,
                    color = DeathNoteColors.Muted
                )
            }
            if (hasActiveFilters) {
                TextButton(
                    onClick = onClear,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "LIMPIAR",
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = DeathNoteColors.Highlight
                    )
                }
            }
        }

        Text(
            text = "VISTAS GUARDADAS",
            fontFamily = DeathNoteHudFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = DeathNoteColors.Muted
        )
        if (savedViews.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                savedViews.forEach { savedView ->
                    val savedShape = ChamferShape(8.dp)
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(savedShape)
                            .background(DeathNoteColors.PanelElevated)
                            .border(1.dp, DeathNoteColors.PanelBorder, savedShape),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button) { onApplyView(savedView) }
                                .padding(start = 12.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.FilterList,
                                contentDescription = null,
                                tint = DeathNoteColors.Highlight,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = savedView.name,
                                fontFamily = DeathNoteBodyFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = DeathNoteColors.Bone,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 150.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clickable(role = Role.Button) { onDeleteView(savedView.name) }
                                .semantics { contentDescription = "Eliminar vista ${savedView.name}" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = null,
                                tint = DeathNoteColors.Muted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = savedViewName,
                onValueChange = { if (it.length <= 40) savedViewName = it },
                singleLine = true,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Nombre de la vista", fontSize = 13.sp) },
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                shape = ChamferShape(8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = DeathNoteColors.BloodRed,
                    unfocusedBorderColor = DeathNoteColors.PanelBorder,
                    focusedTextColor = DeathNoteColors.Bone,
                    unfocusedTextColor = DeathNoteColors.Bone,
                    cursorColor = DeathNoteColors.BloodRed
                )
            )
            HudActionButton(
                label = "GUARDAR",
                onClick = {
                    val name = savedViewName.trim()
                    if (name.isNotEmpty()) {
                        onSaveView(name)
                        savedViewName = ""
                    }
                },
                enabled = savedViewName.isNotBlank() && hasActiveFilters,
                accent = DeathNoteColors.Highlight,
                filled = true
            )
        }

        Text(
            text = "EXPLORAR",
            fontFamily = DeathNoteHudFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = DeathNoteColors.Muted
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HudActionButton(
                label = "Carpetas",
                icon = Icons.Default.Folder,
                onClick = onOpenFolders,
                accent = DeathNoteColors.Highlight,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Explorar carpetas" }
            )
            HudActionButton(
                label = "Artistas",
                icon = Icons.Default.People,
                onClick = onOpenArtists,
                accent = DeathNoteColors.Highlight,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Explorar artistas" }
            )
        }

        Text(
            text = "VISTA RÁPIDA",
            fontFamily = DeathNoteHudFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = DeathNoteColors.Muted
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LIBRARY_QUICK_FILTERS.forEach { filter ->
                HudChip(
                    label = filter.label,
                    selected = selectedFilterIndex == filter.index,
                    onClick = { onSelectFilter(filter.index) },
                    accent = DeathNoteColors.Highlight,
                    contentDescription = "Filtro ${filter.label}"
                )
            }
        }

        if (artistOptions.isNotEmpty()) {
            Text(
                text = "POR ARTISTA",
                fontFamily = DeathNoteHudFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = DeathNoteColors.Muted
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                artistOptions.forEach { option ->
                    HudChip(
                        label = "${option.label} (${option.count})",
                        selected = selectedArtist == option.value,
                        onClick = { onToggleArtist(option.value) },
                        accent = DeathNoteColors.Highlight,
                        contentDescription = "Artista ${option.label}, ${option.count} canciones"
                    )
                }
            }
        }

        if (albumOptions.isNotEmpty()) {
            Text(
                text = "POR ÁLBUM",
                fontFamily = DeathNoteHudFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = DeathNoteColors.Muted
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                albumOptions.forEach { option ->
                    HudChip(
                        label = "${option.label} (${option.count})",
                        selected = selectedAlbum == option.value,
                        onClick = { onToggleAlbum(option.value) },
                        accent = DeathNoteColors.Highlight,
                        contentDescription = "Álbum ${option.label}, ${option.count} canciones"
                    )
                }
            }
        }
    }
}

/**
 * Menú compacto de filtros de la biblioteca. Solo se abre desde el icono HUD de filtro;
 * nunca se renderiza como filas de chips fijas debajo de las pestañas.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun LibraryFilterSheet(
    selectedFilterIndex: Int,
    onSelectFilter: (Int) -> Unit,
    artistOptions: List<LibraryFacetFilters.FacetOption>,
    albumOptions: List<LibraryFacetFilters.FacetOption>,
    selectedArtist: String?,
    selectedAlbum: String?,
    onToggleArtist: (String) -> Unit,
    onToggleAlbum: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    onOpenFolders: () -> Unit = {},
    onOpenArtists: () -> Unit = {},
    savedViews: List<SavedFilterViews.SavedFilterView> = emptyList(),
    onSaveView: (String) -> Unit = {},
    onApplyView: (SavedFilterViews.SavedFilterView) -> Unit = {},
    onDeleteView: (String) -> Unit = {}
) {
    val reducedMotion = rememberReducedMotion()
    val animateSheet = MotionGate.isSheetAnimationEnabled(reducedMotion)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hasActiveFilters = selectedFilterIndex != 0 || selectedArtist != null || selectedAlbum != null


    if (animateSheet) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = DeathNoteColors.Panel,
            contentColor = DeathNoteColors.Bone,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(vertical = 10.dp)
                        .width(42.dp)
                        .height(4.dp)
                        .clip(ChamferShape(2.dp))
                        .background(DeathNoteColors.BloodRed.copy(alpha = 0.85f))
                )
            }
        ) {
            LibraryFilterSheetContent(
                    selectedFilterIndex = selectedFilterIndex,
                    onSelectFilter = onSelectFilter,
                    artistOptions = artistOptions,
                    albumOptions = albumOptions,
                    selectedArtist = selectedArtist,
                    selectedAlbum = selectedAlbum,
                    onToggleArtist = onToggleArtist,
                    onToggleAlbum = onToggleAlbum,
                    onClear = onClear,
                    onOpenFolders = onOpenFolders,
                    onOpenArtists = onOpenArtists,
                    savedViews = savedViews,
                    onSaveView = onSaveView,
                    onApplyView = onApplyView,
                    onDeleteView = onDeleteView
                )
        }
    } else {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = DeathNoteColors.Void
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(top = 20.dp)) {
                    LibraryFilterSheetContent(
                    selectedFilterIndex = selectedFilterIndex,
                    onSelectFilter = onSelectFilter,
                    artistOptions = artistOptions,
                    albumOptions = albumOptions,
                    selectedArtist = selectedArtist,
                    selectedAlbum = selectedAlbum,
                    onToggleArtist = onToggleArtist,
                    onToggleAlbum = onToggleAlbum,
                    onClear = onClear,
                    onOpenFolders = onOpenFolders,
                    onOpenArtists = onOpenArtists,
                    savedViews = savedViews,
                    onSaveView = onSaveView,
                    onApplyView = onApplyView,
                    onDeleteView = onDeleteView
                )
                }
            }
        }
    }
}
