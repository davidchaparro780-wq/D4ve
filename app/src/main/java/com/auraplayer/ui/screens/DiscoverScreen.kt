package com.auraplayer.ui.screens

import com.auraplayer.diagnostics.Diagnostics
import com.auraplayer.diagnostics.Event as TraceEvent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import com.auraplayer.util.getSafeClipboardText
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import com.auraplayer.ui.motion.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.auraplayer.data.repository.FacebookDownloader
import com.auraplayer.data.repository.InstagramDownloader
import com.auraplayer.data.repository.TikTokDownloader
import com.auraplayer.ui.components.DaveRadarDialog
import com.auraplayer.ui.components.FacebookDownloaderDialog
import com.auraplayer.ui.components.InstagramDownloaderDialog
import com.auraplayer.ui.components.RytDownloadBottomSheet
import com.auraplayer.ui.components.TikTokDownloaderDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.auraplayer.R
import com.auraplayer.audio.AuraHaptic
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.repository.CuadernoRegla
import com.auraplayer.data.repository.DownloadEngine
import com.auraplayer.data.repository.DownloadStatus
import com.auraplayer.data.repository.GlobalSearchService
import com.auraplayer.data.repository.SourceChainConfig
import com.auraplayer.data.repository.SettingsManager
import com.auraplayer.data.repository.UserManager
import com.auraplayer.data.model.toTrackMetadata
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.deathnote.DeathNoteLogic
import com.auraplayer.ui.deathnote.ShinigamiEyesToggle
import com.auraplayer.ui.deathnote.deathNoteAccentColor
import com.auraplayer.ui.components.ShimmerCardPlaceholder
import com.auraplayer.ui.components.ShimmerSongRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    searchService: GlobalSearchService,
    downloadEngine: DownloadEngine,
    onOpenDownloads: () -> Unit = {},
    pendingSearchQuery: String? = null,
    onPendingSearchQueryConsumed: () -> Unit = {},
    onPreviewTrack: (OnlineTrack) -> Unit,
    onDownloadComplete: () -> Unit,
    currentPlayingTitle: String? = null,
    isPlaying: Boolean = false,
    currentAccent: String = "MYSTIC_OBSIDIAN",
    onAddToQueue: ((OnlineTrack) -> Unit)? = null,
    cuadernoInput: com.auraplayer.data.repository.CuadernoReglasInput = com.auraplayer.data.repository.CuadernoReglasInput(),
    remoteNotebookRules: List<String> = emptyList(),
    localSongs: List<com.auraplayer.data.model.MediaModel> = emptyList(),
    currentLocalMediaId: Long? = null,
    onPlayLocalSong: (com.auraplayer.data.model.MediaModel) -> Unit = {},
    onPlayLocalQueue: (List<com.auraplayer.data.model.MediaModel>, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    // Phase 3: Shinigami Eyes (creador ON por defecto; no creador toggle manual) y modo L
    val dnSettings = remember { SettingsManager.getInstance(context) }
    val userManager = remember { UserManager(context) }
    val isCreatorUser = userManager.currentUser?.isCreator == true
    val shinigamiEyesEnabled = dnSettings.isShinigamiEyesEnabled(isCreatorUser)
    val lMode = dnSettings.lModeEnabled

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedSource by rememberSaveable { mutableStateOf("Todas") } //"Todas","Jamendo","Deezer","Archive"
    var selectedGenre by rememberSaveable { mutableStateOf("Trending") }
    var trackList by remember { mutableStateOf<List<OnlineTrack>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var searchSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var searchFieldFocused by remember { mutableStateOf(false) }
    var activePlaylistTitle by remember { mutableStateOf<String?>(null) }
    var showMusicRecognizer by remember { mutableStateOf(false) }
    var trendingRequest by remember { mutableIntStateOf(0) }
    val curatedPlaylists = remember { searchService.getCuratedYouTubePlaylists() }

    // Estado real de pausa de YouTube: misma fuente de verdad que YouTubeMusicRepository.
    val sourceRevision by SourceChainConfig.revision.collectAsState()
    var cooldownNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val youtubeRemainingMs = SourceChainConfig.youtubeCooldownRemainingMs(cooldownNowMs)
    LaunchedEffect(sourceRevision, youtubeRemainingMs > 0L) {
        if (SourceChainConfig.youtubeCooldownRemainingMs() > 0L) {
            while (true) {
                cooldownNowMs = System.currentTimeMillis()
                if (SourceChainConfig.youtubeCooldownRemainingMs(cooldownNowMs) <= 0L) break
                delay(1000L)
            }
            cooldownNowMs = System.currentTimeMillis()
        }
    }

    // Batch download state
    var isDownloadingBatch by remember { mutableStateOf(false) }
    var batchTotal by remember { mutableIntStateOf(0) }
    var batchCompleted by remember { mutableIntStateOf(0) }
    var batchCurrentTitle by remember { mutableStateOf("") }
    var showBatchConfirmDialog by remember { mutableStateOf(false) }

    val appPrefs = remember { context.getSharedPreferences("dave_app_prefs", Context.MODE_PRIVATE) }
    var downloadQuality by remember { mutableStateOf(appPrefs.getString("download_quality","320") ?:"320") }
    var trackForDownloadChoice by remember { mutableStateOf<OnlineTrack?>(null) }
    var showTikTokDialog by remember { mutableStateOf(false) }
    var tiktokInitialUrl by remember { mutableStateOf("") }
    var showInstagramDialog by remember { mutableStateOf(false) }
    var instagramInitialUrl by remember { mutableStateOf("") }
    var showFacebookDialog by remember { mutableStateOf(false) }
    var facebookInitialUrl by remember { mutableStateOf("") }
    var showRadarDialog by remember { mutableStateOf(false) }
    var showSocialDownloaderSheet by remember { mutableStateOf(false) }
    var showSoulseekHub by remember { mutableStateOf(false) }
    var showSoulseekConfig by remember { mutableStateOf(false) }
    var showLiveRadio by remember { mutableStateOf(false) }

    // When searching or viewing specific genre, BackHandler resets to Trending
    BackHandler(enabled = searchQuery.isNotBlank() || selectedGenre != "Trending" || activePlaylistTitle != null) {
        searchQuery = ""
        searchSuggestions = emptyList()
        activePlaylistTitle = null
        selectedGenre = "Trending"
        trendingRequest++
    }

    val downloadStates by downloadEngine.downloadStates.collectAsState()
    val soulseekUnread by com.auraplayer.data.repository.SoulseekHub.unread.collectAsState()

    val sourceAllLabel = androidx.compose.ui.res.stringResource(com.auraplayer.R.string.discover_source_all)
    val sourceYouTubeLabel = androidx.compose.ui.res.stringResource(com.auraplayer.R.string.discover_source_youtube)
    val sourceJamendoLabel = androidx.compose.ui.res.stringResource(com.auraplayer.R.string.discover_source_jamendo)
    val sourceFilters = DiscoverHudLogic.SOURCE_KEYS.map { key ->
        key to when (key) {
            "Todas" -> sourceAllLabel
            "YouTube" -> sourceYouTubeLabel
            "Jamendo" -> sourceJamendoLabel
            "Soulseek" ->"Soulseek"
            "Local" ->"Local"
            else -> key
        }
    }
    val genres = DiscoverHudLogic.GENRE_LABELS

    var searchJob by remember { mutableStateOf<Job?>(null) }
    val searchHistory = remember { com.auraplayer.data.repository.SearchHistoryManager.getInstance(context) }

    fun runSearch() {
        if (selectedSource == "Local") {
            trackList = emptyList()
            searchError = null
            isLoading = false
            return
        }
        Diagnostics.trail.record(TraceEvent.SEARCH)
        activePlaylistTitle = null
        searchSuggestions = emptyList()
        searchJob?.cancel()
        searchJob = scope.launch {
            isLoading = true
            try {
                trackList = emptyList()
                trackList = searchService.searchOrExtract(searchQuery, selectedSource)
                searchError = null
            } catch (e: SocketTimeoutException) {
                searchError = "El servidor tardó demasiado. Comprueba tu internet y reintenta."
            } catch (e: UnknownHostException) {
                searchError = "No se pudo conectar. Comprueba tu internet y reintenta."
            } catch (e: IOException) {
                searchError = e.message?.takeIf { it.isNotBlank() } ?: "No se pudo conectar. Comprueba tu internet y reintenta."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                searchError = if (selectedSource == "Soulseek") e.message ?:"Error de Soulseek" else "Hubo un problema al procesar los resultados"
            } finally {
                if (coroutineContext[Job]?.isActive == true) isLoading = false
            }
        }
    }

    fun executeSearch() {
        if (searchQuery.isBlank()) return
        searchSuggestions = emptyList()
        focusManager.clearFocus()
        searchError = null
        if (TikTokDownloader.isTikTokUrl(searchQuery)) {
            tiktokInitialUrl = searchQuery.trim()
            showTikTokDialog = true
            return
        }
        if (InstagramDownloader.isInstagramUrl(searchQuery)) {
            instagramInitialUrl = searchQuery.trim()
            showInstagramDialog = true
            return
        }
        if (FacebookDownloader.isFacebookUrl(searchQuery)) {
            facebookInitialUrl = searchQuery.trim()
            showFacebookDialog = true
            return
        }
        searchHistory.addQuery(searchQuery)
        runSearch()
    }

    // Sugerencias de búsqueda de YouTube (autocompletado) con debounce mientras el campo está enfocado
    LaunchedEffect(searchQuery, searchFieldFocused) {
        val q = searchQuery.trim()
        if (!searchFieldFocused || q.length < 2) {
            searchSuggestions = emptyList()
            return@LaunchedEffect
        }
        delay(250L)
        val suggestions = searchService.getYouTubeSuggestions(q)
        if (searchFieldFocused && searchQuery.trim() == q) {
            searchSuggestions = suggestions
        }
    }

    LaunchedEffect(pendingSearchQuery) {
        val q = pendingSearchQuery
        if (!q.isNullOrBlank()) {
            searchQuery = q
            executeSearch()
            onPendingSearchQueryConsumed()
        }
    }

    if (showMusicRecognizer) {
        com.auraplayer.ui.components.MusicRecognizerDialog(
            token = dnSettings.auddToken,
            onDismiss = { showMusicRecognizer = false },
            onSearchOnline = { query ->
                showMusicRecognizer = false
                searchQuery = query
                executeSearch()
            }
        )
    }

    // Load initial trending tracks
    LaunchedEffect(selectedGenre, selectedSource, trendingRequest) {
        activePlaylistTitle = null
        if (selectedSource == "Local") {
            searchJob?.cancel()
            searchJob = null
            trackList = emptyList()
            searchError = null
            isLoading = false
            return@LaunchedEffect
        }
        if (searchQuery.isBlank()) {
            searchJob?.cancel()
            searchJob = null
            searchError = null
            isLoading = true
            try {
                trackList = searchService.getTrending(selectedGenre, selectedSource)
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    searchError = "No se pudieron cargar las tendencias. Revisa tu conexión."
                }
            } finally {
                isLoading = false
            }
        }
    }

    val isMysterious = com.auraplayer.ui.theme.isMysteriousAccent(currentAccent)
    val accent = deathNoteAccentColor(lMode)
    var notebookSummaryExpanded by rememberSaveable { mutableStateOf(false) }
    val dnHistoryManager = remember { com.auraplayer.data.repository.ListeningHistoryManager(context.applicationContext) }
    val dnChessHistory = remember(currentPlayingTitle, isPlaying) { dnHistoryManager.getHistory() }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = DeathNoteColors.Void
    ) {
        // Flujo vertical único: cabecera -> búsqueda -> fuentes -> contenido con weight(1f).
        // Nada se apila en un Box sobre la cabecera (causa del solapamiento en v7.4.1).
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DeathNoteColors.Void)
        ) {
            // -----------------------------------------------------------------
            // 1) Cabecera HUD compacta (título a la izquierda, acciones a la derecha)
            // -----------------------------------------------------------------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(ChamferShape(6.dp))
                            .background(DeathNoteColors.Panel)
                            .border(1.dp, DeathNoteColors.PanelBorder, ChamferShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(9.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.discover_title).uppercase(),
                            fontFamily = DeathNoteHudFamily,
                            fontWeight = FontWeight.Bold,
                            color = DeathNoteColors.Bone,
                            fontSize = 13.sp,
                            letterSpacing = 0.9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.discover_subtitle).uppercase(),
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 8.5.sp,
                            letterSpacing = 0.5.sp,
                            color = DeathNoteColors.Muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val radioShape = ChamferShape(6.dp)
                    Box(
                        modifier = Modifier
                            .clip(radioShape)
                            .background(DeathNoteColors.Panel)
                            .border(1.dp, DeathNoteColors.PanelBorder, radioShape)
                            .clickable(onClickLabel = "Abrir radio en vivo") {
                                AuraHaptic.click(view)
                                showLiveRadio = true
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "RADIO",
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp,
                            color = accent
                        )
                    }

                    val micShape = ChamferShape(6.dp)
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(micShape)
                            .background(DeathNoteColors.Panel)
                            .border(1.dp, DeathNoteColors.PanelBorder, micShape)
                            .clickable {
                                AuraHaptic.click(view)
                                showMusicRecognizer = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Reconocer música",
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    val redesShape = ChamferShape(6.dp)
                    Box(
                        modifier = Modifier
                            .clip(redesShape)
                            .background(DeathNoteColors.Panel)
                            .border(1.dp, DeathNoteColors.PanelBorder, redesShape)
                            .clickable {
                                AuraHaptic.click(view)
                                showSocialDownloaderSheet = true
                            }
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.discover_social).uppercase(),
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp,
                            color = DeathNoteColors.Bone
                        )
                    }

                    val is320 = downloadQuality == "320"
                    val qAccent = if (is320) accent else DeathNoteColors.Muted
                    val qShape = ChamferShape(6.dp)
                    Box(
                        modifier = Modifier
                            .clip(qShape)
                            .background(DeathNoteColors.Panel)
                            .border(1.dp, if (is320) accent.copy(alpha = 0.65f) else DeathNoteColors.PanelBorder, qShape)
                            .clickable {
                                AuraHaptic.tick(view)
                                val next = if (is320) "160" else "320"
                                downloadQuality = next
                                appPrefs.edit().putString("download_quality", next).apply()
                                Toast.makeText(
                                    context,
                                    if (next == "320")"Calidad: 320 kbps" else "Calidad: 160 kbps",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (is320) "320K" else "160K",
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                            color = qAccent
                        )
                    }
                }
            }

            // Aviso de pausa de YouTube (cooldown compartido con SourceChainConfig)
            if (youtubeRemainingMs > 0L) {
                val totalSec = (youtubeRemainingMs + 999L) / 1000L
                val timeText = String.format(java.util.Locale.US, "%02d:%02d", totalSec / 60L, totalSec % 60L)
                val bannerShape = ChamferShape(6.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .clip(bannerShape)
                        .background(DeathNoteColors.Panel)
                        .border(1.dp, DeathNoteColors.PanelBorder, bannerShape)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = DeathNoteColors.ColdTeal,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "YOUTUBE EN PAUSA // FUENTES ABIERTAS",
                            fontFamily = DeathNoteHudFamily,
                            color = DeathNoteColors.Bone,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Audius, Archive, Jamendo, ccMixter y Deezer · vuelve en $timeText",
                            fontFamily = DeathNoteBodyFamily,
                            color = DeathNoteColors.Muted,
                            fontSize = 9.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // -----------------------------------------------------------------
            // 2) Barra de búsqueda HUD (acción primaria cerca del inicio)
            // -----------------------------------------------------------------
            val searchShape = ChamferShape(8.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .height(46.dp)
                    .clip(searchShape)
                    .background(DeathNoteColors.Panel)
                    .border(1.dp, DeathNoteColors.PanelBorder, searchShape),
                contentAlignment = Alignment.CenterStart
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { searchFieldFocused = it.isFocused },
                    placeholder = {
                        Text(
                            stringResource(R.string.discover_search_hint),
                            color = DeathNoteColors.Muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        IconButton(onClick = {
                            AuraHaptic.click(view)
                            executeSearch()
                        }) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Buscar",
                                tint = accent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = {
                                    AuraHaptic.click(view)
                                    searchQuery = ""
                                    searchSuggestions = emptyList()
                                    activePlaylistTitle = null
                                    trendingRequest++
                                }) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Limpiar",
                                        tint = DeathNoteColors.Muted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                IconButton(onClick = {
                                    AuraHaptic.click(view)
                                    val clip = context.getSafeClipboardText()
                                    if (!clip.isNullOrBlank()) {
                                        searchQuery = clip
                                        executeSearch()
                                    } else {
                                        Toast.makeText(context, "Portapapeles vacío", Toast.LENGTH_SHORT).show()
                                    }
                                }) {
                                    Icon(
                                        imageVector = Icons.Default.ContentPaste,
                                        contentDescription = "Pegar enlace",
                                        tint = accent,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }

                            val activeDownloadCount = downloadStates.values.count { status ->
                                status !is DownloadStatus.Completed && status !is DownloadStatus.Idle
                            }
                            IconButton(onClick = {
                                AuraHaptic.click(view)
                                onOpenDownloads()
                            }) {
                                Box {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = "Descargas",
                                        tint = accent,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    if (activeDownloadCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .size(15.dp)
                                                .clip(CircleShape)
                                                .background(DeathNoteColors.BloodRed)
                                                .align(Alignment.TopEnd),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (activeDownloadCount > 9) "9+" else "$activeDownloadCount",
                                                color = DeathNoteColors.Bone,
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    singleLine = true,
                    shape = searchShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedTextColor = DeathNoteColors.Bone,
                        unfocusedTextColor = DeathNoteColors.Bone,
                        cursorColor = accent
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        AuraHaptic.click(view)
                        executeSearch()
                    })
                )
            }

            if (searchFieldFocused && searchSuggestions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(searchSuggestions) { suggestion ->
                        val suggestionShape = ChamferShape(5.dp)
                        Box(
                            modifier = Modifier
                                .clip(suggestionShape)
                                .background(DeathNoteColors.Panel)
                                .border(1.dp, accent.copy(alpha = 0.45f), suggestionShape)
                                .clickable {
                                    AuraHaptic.click(view)
                                    searchQuery = suggestion
                                    executeSearch()
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = suggestion,
                                fontFamily = DeathNoteBodyFamily,
                                fontSize = 10.5.sp,
                                color = DeathNoteColors.Bone.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // -----------------------------------------------------------------
            // 3) Chips de fuentes (LazyRow con padding simétrico, sin corte inicial)
            // -----------------------------------------------------------------
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(sourceFilters, key = { it.first }) { (sourceKey, sourceLabel) ->
                    val isSelected = selectedSource == sourceKey
                    val chipShape = ChamferShape(5.dp)
                    Box(
                        modifier = Modifier
                            .clip(chipShape)
                            .background(if (isSelected) accent.copy(alpha = 0.14f) else DeathNoteColors.Panel)
                            .border(
                                1.dp,
                                if (isSelected) accent.copy(alpha = 0.80f) else DeathNoteColors.PanelBorder,
                                chipShape
                            )
                            .clickable {
                                AuraHaptic.tick(view)
                                selectedSource = sourceKey
                                if (searchQuery.isNotBlank() && sourceKey != "Local") {
                                    executeSearch()
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = sourceLabel,
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.4.sp,
                            color = if (isSelected) DeathNoteColors.Bone else DeathNoteColors.Muted
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // -----------------------------------------------------------------
            // 4) Contenido principal: ocupa el espacio restante con weight(1f)
            // -----------------------------------------------------------------
            if (selectedSource == "Local") {
                val localQuery = searchQuery.trim()
                val localFiltered = if (localQuery.isBlank()) localSongs else localSongs.filter { song ->
                    song.title.contains(localQuery, ignoreCase = true) ||
                        song.artist.contains(localQuery, ignoreCase = true) ||
                        song.album.contains(localQuery, ignoreCase = true)
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp, top = 2.dp)
                ) {
                    item(key = "local_header") {
                        Text(
                            text = "MÚSICA LOCAL // ${localFiltered.size} PISTAS",
                            fontFamily = DeathNoteHudFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.9.sp,
                            color = accent
                        )
                    }
                    if (localFiltered.isEmpty()) {
                        item(key = "local_empty") {
                            Text(
                                text = if (localQuery.isBlank()) {
                                    "No hay pistas locales. Concede el permiso de audio o añade archivos mp3/flac/m4a/ogg/wav desde Ajustes → Añadir música local (SAF)."
                                } else {
                                    "Sin resultados locales para \"$localQuery\"."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = DeathNoteColors.Bone.copy(alpha = 0.72f)
                            )
                        }
                    }
                    items(localFiltered, key = { it.id }) { song ->
                        val rowShape = ChamferShape(6.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(rowShape)
                                .background(DeathNoteColors.Panel)
                                .border(1.dp, DeathNoteColors.PanelBorder, rowShape)
                                .clickable { onPlayLocalSong(song) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    color = DeathNoteColors.Bone,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${song.artist} · ${song.album}",
                                    color = DeathNoteColors.Muted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = song.audioFormatBadge.ifBlank { "LOCAL" }.uppercase(),
                                fontFamily = DeathNoteHudFamily,
                                color = accent,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else if (isLoading) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp, top = 6.dp)
                ) {
                    item {
                        Text(
                            text = "BUSCANDO EN CATÁLOGO GLOBAL...",
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 9.5.sp,
                            letterSpacing = 0.7.sp,
                            color = DeathNoteColors.Muted
                        )
                    }
                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 6.dp)
                        ) {
                            items(4) {
                                ShimmerCardPlaceholder()
                            }
                        }
                    }
                    items(3) {
                        ShimmerSongRow()
                    }
                }
            } else if (trackList.isEmpty() && searchError != null) {
                val errorMessage = searchError ?: ""
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .clip(ChamferShape(10.dp))
                            .background(DeathNoteColors.Panel)
                            .border(1.dp, DeathNoteColors.PanelBorder, ChamferShape(10.dp))
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = DeathNoteColors.BloodRed,
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = DeathNoteLogic.EMPTY_STATE_TEXT,
                            fontFamily = DeathNoteHudFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 0.8.sp,
                            color = DeathNoteColors.BloodRed,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = DeathNoteColors.Bone.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        com.auraplayer.ui.deathnote.DeathNoteChamferButton(
                            onClick = { runSearch() },
                            lMode = lMode
                        ) {
                            Text(
                                text = "REINTENTAR",
                                fontFamily = DeathNoteHudFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 1.sp,
                                color = accent
                            )
                        }
                    }
                }
            } else if (trackList.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Headphones,
                            contentDescription = null,
                            tint = accent.copy(alpha = 0.6f),
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = DeathNoteLogic.EMPTY_STATE_TEXT,
                            fontFamily = DeathNoteHudFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 0.8.sp,
                            color = accent,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            if (selectedSource == "Soulseek" && searchQuery.isBlank())
                                "Escribe un artista, álbum o canción para buscar en Soulseek."
                            else "No se encontraron canciones.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = DeathNoteColors.Bone.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Prueba con otro nombre, artista o pega un enlace de YouTube/Spotify arriba.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DeathNoteColors.Muted,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        com.auraplayer.ui.deathnote.DeathNoteChamferButton(
                            onClick = { runSearch() },
                            lMode = lMode
                        ) {
                            Text(
                                text = "REINTENTAR",
                                fontFamily = DeathNoteHudFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 1.sp,
                                color = accent
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 24.dp)
                ) {
                    if (searchQuery.isBlank() && searchHistory.historyList.isNotEmpty()) {
                        item(key = "search_history") {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(horizontal = 0.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items(searchHistory.historyList, key = { "hist_$it" }) { q ->
                                    val histShape = ChamferShape(5.dp)
                                    Box(
                                        modifier = Modifier
                                            .clip(histShape)
                                            .background(DeathNoteColors.Panel)
                                            .border(1.dp, DeathNoteColors.PanelBorder, histShape)
                                            .clickable {
                                                AuraHaptic.tick(view)
                                                searchQuery = q
                                                executeSearch()
                                            }
                                            .padding(horizontal = 9.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = q,
                                            fontFamily = DeathNoteBodyFamily,
                                            fontSize = 10.5.sp,
                                            color = DeathNoteColors.Bone.copy(alpha = 0.82f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                item(key = "clear_hist_btn") {
                                    val clearShape = ChamferShape(5.dp)
                                    Box(
                                        modifier = Modifier
                                            .clip(clearShape)
                                            .background(DeathNoteColors.Panel)
                                            .border(1.dp, DeathNoteColors.PanelBorder, clearShape)
                                            .clickable {
                                                AuraHaptic.click(view)
                                                searchHistory.clear()
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "×",
                                            fontSize = 10.sp,
                                            color = DeathNoteColors.Muted
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (searchQuery.isBlank()) {
                        item(key = "genre_filters") {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(horizontal = 0.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items(genres, key = { it.first }) { (key, label) ->
                                    val isSelected = selectedGenre == key
                                    val chipShape = ChamferShape(5.dp)
                                    Box(
                                        modifier = Modifier
                                            .clip(chipShape)
                                            .background(if (isSelected) accent.copy(alpha = 0.14f) else DeathNoteColors.Panel)
                                            .border(
                                                1.dp,
                                                if (isSelected) accent.copy(alpha = 0.80f) else DeathNoteColors.PanelBorder,
                                                chipShape
                                            )
                                            .clickable {
                                                AuraHaptic.tick(view)
                                                searchQuery = ""
                                                searchSuggestions = emptyList()
                                                activePlaylistTitle = null
                                                selectedGenre = key
                                                trendingRequest++
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontFamily = DeathNoteHudFamily,
                                            fontSize = 10.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            letterSpacing = 0.4.sp,
                                            color = if (isSelected) DeathNoteColors.Bone else DeathNoteColors.Muted
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "bento_categories_hub") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp)
                            ) {
                                Text(
                                    text = DiscoverHudLogic.CATEGORIES_TITLE,
                                    fontFamily = DeathNoteHudFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    letterSpacing = 1.1.sp,
                                    color = accent
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    BentoCard(
                                        title = "TOP TIKTOK",
                                        subtitle = "Audios virales",
                                        accent = accent,
                                        modifier = Modifier.weight(1.2f).height(58.dp),
                                        onClick = {
                                            AuraHaptic.click(view)
                                            searchQuery = ""
                                            searchSuggestions = emptyList()
                                            activePlaylistTitle = null
                                            selectedGenre = "TikTok"
                                            trendingRequest++
                                        }
                                    )
                                    BentoCard(
                                        title = "URBANO & FLOW",
                                        subtitle = "Trap & Reggaetón",
                                        accent = DeathNoteColors.BloodRed,
                                        modifier = Modifier.weight(1f).height(58.dp),
                                        onClick = {
                                            AuraHaptic.click(view)
                                            searchQuery = ""
                                            searchSuggestions = emptyList()
                                            activePlaylistTitle = null
                                            selectedGenre = "Reggaeton"
                                            trendingRequest++
                                        }
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    BentoCard(
                                        title = "LO-FI CHILL",
                                        subtitle = "Relax y concentración",
                                        accent = DeathNoteColors.ColdTeal,
                                        modifier = Modifier.weight(1f).height(58.dp),
                                        onClick = {
                                            AuraHaptic.click(view)
                                            searchQuery = ""
                                            searchSuggestions = emptyList()
                                            activePlaylistTitle = null
                                            selectedGenre = "Lofi"
                                            trendingRequest++
                                        }
                                    )
                                    BentoCard(
                                        title = "EDM & HI-FI",
                                        subtitle = "Electrónica 320 kbps",
                                        accent = accent,
                                        modifier = Modifier.weight(1f).height(58.dp),
                                        onClick = {
                                            AuraHaptic.click(view)
                                            searchQuery = ""
                                            searchSuggestions = emptyList()
                                            activePlaylistTitle = null
                                            selectedGenre = "Electronic"
                                            trendingRequest++
                                        }
                                    )
                                }
                            }
                        }

                        if (curatedPlaylists.isNotEmpty() &&
                            (selectedSource == "Todas" || selectedSource =="YouTube") &&
                            SourceChainConfig.isEnabled("YouTube")
                        ) {
                            item(key = "youtube_playlists_hub") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp)
                                ) {
                                    Text(
                                        text = DiscoverHudLogic.PLAYLISTS_TITLE,
                                        fontFamily = DeathNoteHudFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        letterSpacing = 1.1.sp,
                                        color = accent
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        contentPadding = PaddingValues(horizontal = 0.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        items(curatedPlaylists, key = { it.key }) { playlist ->
                                            val selected = activePlaylistTitle == playlist.title
                                            BentoCard(
                                                title = playlist.title,
                                                subtitle = playlist.subtitle,
                                                accent = if (selected) accent else DeathNoteColors.ColdTeal,
                                                highlighted = selected,
                                                modifier = Modifier.width(152.dp).height(58.dp),
                                                onClick = {
                                                    AuraHaptic.click(view)
                                                    focusManager.clearFocus()
                                                    searchQuery = ""
                                                    searchSuggestions = emptyList()
                                                    searchError = null
                                                    activePlaylistTitle = playlist.title
                                                    searchJob?.cancel()
                                                    searchJob = scope.launch {
                                                        isLoading = true
                                                        try {
                                                            trackList = emptyList()
                                                            trackList = searchService.loadCuratedYouTubePlaylist(playlist.playlistId)
                                                        } catch (e: CancellationException) {
                                                            throw e
                                                        } catch (e: Exception) {
                                                            trackList = emptyList()
                                                            searchError = "No se pudo cargar la playlist. Revisa tu conexión."
                                                        } finally {
                                                            if (coroutineContext[Job]?.isActive == true) isLoading = false
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "shinigami_row") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ShinigamiEyesToggle(
                                enabled = shinigamiEyesEnabled,
                                lMode = lMode,
                                onToggle = {
                                    AuraHaptic.click(view)
                                    dnSettings.setShinigamiEyes(!shinigamiEyesEnabled)
                                }
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            if (selectedSource == "Soulseek" || soulseekUnread > 0) {
                                val hubShape = ChamferShape(5.dp)
                                Box(
                                    modifier = Modifier
                                        .clip(hubShape)
                                        .background(DeathNoteColors.Panel)
                                        .border(1.dp, DeathNoteColors.ColdTeal.copy(alpha = 0.55f), hubShape)
                                        .clickable {
                                            AuraHaptic.click(view)
                                            showSoulseekHub = true
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (soulseekUnread > 0) "COLA ($soulseekUnread)" else "COLA",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp,
                                        color = DeathNoteColors.ColdTeal
                                    )
                                }
                                val cfgShape = ChamferShape(5.dp)
                                Box(
                                    modifier = Modifier
                                        .clip(cfgShape)
                                        .background(DeathNoteColors.Panel)
                                        .border(1.dp, DeathNoteColors.PanelBorder, cfgShape)
                                        .clickable {
                                            AuraHaptic.click(view)
                                            showSoulseekConfig = true
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = "CFG",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp,
                                        color = DeathNoteColors.Bone
                                    )
                                }
                            }
                        }
                    }

                    item(key = "results_header") {
                        val downloadableTracks = remember(trackList) { trackList.filter { it.effectiveDownloadable } }
                        val downloadableCount = downloadableTracks.size
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = DiscoverHudLogic.resultsTitle(
                                            isSearch = searchQuery.isNotBlank(),
                                            genre = selectedGenre,
                                            playlistTitle = activePlaylistTitle
                                        ),
                                        fontFamily = DeathNoteHudFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp,
                                        letterSpacing = 0.8.sp,
                                        color = DeathNoteColors.Bone,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    val countShape = ChamferShape(4.dp)
                                    Box(
                                        modifier = Modifier
                                            .clip(countShape)
                                            .background(DeathNoteColors.Panel)
                                            .border(1.dp, DeathNoteColors.PanelBorder, countShape)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "${trackList.size}",
                                            fontFamily = DeathNoteHudFamily,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = accent
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                if (!isDownloadingBatch) {
                                    val batchShape = ChamferShape(5.dp)
                                    Row(
                                        modifier = Modifier
                                            .clip(batchShape)
                                            .background(DeathNoteColors.Panel)
                                            .border(1.dp, accent.copy(alpha = 0.55f), batchShape)
                                            .clickable {
                                                AuraHaptic.click(view)
                                                if (downloadableCount > 0) {
                                                    showBatchConfirmDialog = true
                                                } else {
                                                    Toast.makeText(context, "No hay canciones descargables en esta lista", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CloudDownload,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = DiscoverHudLogic.downloadButtonLabel(),
                                            fontFamily = DeathNoteHudFamily,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.4.sp,
                                            color = DeathNoteColors.Bone,
                                            maxLines = 1
                                        )
                                    }
                                } else {
                                    val progressShape = ChamferShape(5.dp)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(progressShape)
                                            .background(DeathNoteColors.Panel)
                                            .border(1.dp, DeathNoteColors.PanelBorder, progressShape)
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(12.dp),
                                            strokeWidth = 2.dp,
                                            color = accent
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "$batchCompleted/$batchTotal",
                                            fontFamily = DeathNoteHudFamily,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = accent
                                        )
                                    }
                                }
                            }

                            if (isDownloadingBatch) {
                                Spacer(modifier = Modifier.height(4.dp))
                                val progress = if (batchTotal > 0) batchCompleted.toFloat() / batchTotal.toFloat() else 0f
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.dp)
                                        .clip(RoundedCornerShape(1.dp)),
                                    color = accent,
                                    trackColor = DeathNoteColors.PanelBorder
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "DESCARGANDO // ${batchCurrentTitle.ifBlank {"audio..." }}",
                                    fontFamily = DeathNoteBodyFamily,
                                    fontSize = 9.5.sp,
                                    color = DeathNoteColors.Muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (searchQuery.isBlank()) {
                        item(key = "notebook_summary") {
                            val summaryShape = ChamferShape(8.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(summaryShape)
                                    .background(DeathNoteColors.Panel.copy(alpha = 0.94f))
                                    .border(
                                        1.dp,
                                        if (notebookSummaryExpanded) accent.copy(alpha = 0.6f) else DeathNoteColors.PanelBorder,
                                        summaryShape
                                    )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            AuraHaptic.tick(view)
                                            notebookSummaryExpanded = !notebookSummaryExpanded
                                        }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = DiscoverHudLogic.SUMMARY_TITLE,
                                            fontFamily = DeathNoteHudFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.1.sp,
                                            color = accent
                                        )
                                        Text(
                                            text = DiscoverHudLogic.summarySubtitle(
                                                expanded = notebookSummaryExpanded,
                                                ruleCount = CuadernoRegla.values().size,
                                                hasChessHistory = dnChessHistory.isNotEmpty()
                                            ),
                                            fontFamily = DeathNoteHudFamily,
                                            fontSize = 8.5.sp,
                                            letterSpacing = 0.5.sp,
                                            color = DeathNoteColors.Muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = DiscoverHudLogic.summaryToggleLabel(notebookSummaryExpanded),
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp,
                                        color = accent
                                    )
                                }
                                if (notebookSummaryExpanded) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (dnChessHistory.isNotEmpty()) {
                                            com.auraplayer.ui.components.DeathNoteChessCard(
                                                history = dnChessHistory,
                                                modifier = Modifier.fillMaxWidth(),
                                                startExpanded = false
                                            )
                                        }
                                        CuadernoReglasSection(
                                            input = cuadernoInput,
                                            remoteRules = remoteNotebookRules,
                                            currentMediaId = currentLocalMediaId,
                                            lMode = lMode,
                                            isMysterious = isMysterious,
                                            isCreator = isCreatorUser,
                                            onSongClick = onPlayLocalSong,
                                            onPlayQueue = onPlayLocalQueue
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(trackList.distinctBy { it.id }, key = { it.id }, contentType = { "online_track" }) { track ->
                        val status = downloadStates[track.id] ?: DownloadStatus.Idle
                        val isPlayingThis = isPlaying && !currentPlayingTitle.isNullOrBlank() &&
                                (currentPlayingTitle.equals(track.title, ignoreCase = true) ||
                                 currentPlayingTitle.contains(track.title, ignoreCase = true) ||
                                 track.title.contains(currentPlayingTitle, ignoreCase = true))

                        OnlineTrackCard(
                            track = track,
                            status = status,
                            isPlayingThis = isPlayingThis,
                            shinigamiEyes = shinigamiEyesEnabled,
                            lMode = lMode,
                            onPreview = {
                                if (track.source == "Soulseek") {
                                    Toast.makeText(
                                        context,
                                        "Archivo ${track.format} de ${track.license}. Toca Descargar para guardarlo.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    onPreviewTrack(track)
                                }
                            },
                            onDownload = {
                                if (!track.effectiveDownloadable) {
                                    Toast.makeText(
                                        context,
                                        DiscoverHudLogic.downloadBlockedMessage(track.isPreview),
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else if (track.source == "Soulseek") {
                                    if (track.audioUrl.startsWith("slsk://")) showSoulseekHub = true
                                    Toast.makeText(context, "Descargando de Soulseek (${track.format})...", Toast.LENGTH_SHORT).show()
                                    scope.launch {
                                        downloadEngine.downloadTrack(
                                            track = track,
                                            onComplete = { onDownloadComplete() },
                                            onError = { msg -> Toast.makeText(context, "$msg", Toast.LENGTH_SHORT).show() }
                                        )
                                    }
                                } else {
                                    trackForDownloadChoice = track
                                }
                            },
                            onAddToQueue = {
                                onAddToQueue?.invoke(track) ?: run {
                                    Toast.makeText(context, "Añadida: ${track.title}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
    if (showBatchConfirmDialog) {
        val downloadableTracks = trackList.filter { it.effectiveDownloadable }
        AlertDialog(
            onDismissRequest = { showBatchConfirmDialog = false },
            title = {
                Text(
                    text = "DESCARGAR LISTA",
                    fontFamily = DeathNoteHudFamily,
                    fontWeight = FontWeight.Bold,
                    color = DeathNoteColors.Bone
                )
            },
            text = {
                Text(
                    text = "Se descargarán ${downloadableTracks.size} canciones completas con carátula y metadatos en segundo plano directamente a tu música local.\n\n¿Deseas continuar?",
                    color = DeathNoteColors.Bone.copy(alpha = 0.78f),
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                com.auraplayer.ui.deathnote.DeathNoteChamferButton(
                    onClick = {
                        showBatchConfirmDialog = false
                        isDownloadingBatch = true
                        batchTotal = downloadableTracks.size
                        batchCompleted = 0
                        batchCurrentTitle = ""
                        Toast.makeText(context, "Iniciando descarga por lotes (${downloadableTracks.size} canciones)...", Toast.LENGTH_SHORT).show()

                        scope.launch {
                            downloadEngine.downloadBatch(
                                tracks = downloadableTracks,
                                onProgress = { completed, total, currentTitle ->
                                    batchCompleted = completed
                                    batchTotal = total
                                    batchCurrentTitle = currentTitle
                                },
                                onAllCompleted = {
                                    isDownloadingBatch = false
                                    Toast.makeText(context, "Descarga completa: $batchTotal canciones guardadas en tu biblioteca.", Toast.LENGTH_LONG).show()
                                    onDownloadComplete()
                                }
                            )
                        }
                    },
                    lMode = lMode
                ) {
                    Text(
                        text = "DESCARGAR (${downloadableTracks.size})",
                        fontFamily = DeathNoteHudFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        color = accent
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchConfirmDialog = false }) {
                    Text("Cancelar", color = DeathNoteColors.Muted)
                }
            },
            containerColor = DeathNoteColors.Panel,
            shape = ChamferShape(10.dp)
        )
    }

    // Modal de Descarga Estilo RYT Music: Audio real (AAC ~128–160k / formato declarado) o Video (MP4 ≤720p)
    if (trackForDownloadChoice != null) {
        val targetTrack = trackForDownloadChoice!!
        RytDownloadBottomSheet(
            track = targetTrack,
            downloadEngine = downloadEngine,
            onDismiss = { trackForDownloadChoice = null },
            onDownloadCompleted = {
                onDownloadComplete()
            },
            onPlayTrackNow = { completedTrack ->
                onPreviewTrack(completedTrack)
            }
        )
    }

    if (showLiveRadio) {
        com.auraplayer.ui.components.LiveRadioSheet(
            initialTag = selectedGenre,
            lMode = lMode,
            onPlayTrack = { station ->
                showLiveRadio = false
                onPreviewTrack(station)
            },
            onDismiss = { showLiveRadio = false }
        )
    }
    if (showSoulseekHub) {
        com.auraplayer.ui.components.SoulseekPanel { showSoulseekHub = false }
    }
    if (showSoulseekConfig) {
        com.auraplayer.ui.components.SoulseekConfigDialog(
            onDismiss = { showSoulseekConfig = false }
        )
    }

    if (showSocialDownloaderSheet) {
        AlertDialog(
            onDismissRequest = { showSocialDownloaderSheet = false },
            title = {
                Text(
                    text = "REDES // DESCARGA",
                    fontFamily = DeathNoteHudFamily,
                    color = DeathNoteColors.Bone,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 0.8.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Selecciona una red para descargar videos o audio directamente:",
                        color = DeathNoteColors.Muted,
                        fontSize = 12.sp
                    )

                    val socialRowShape = ChamferShape(7.dp)
                    val socialRows = listOf(
                        Triple("TikTok","Sin marca de agua en MP4 o MP3", DeathNoteColors.BloodRed) to {
                            showSocialDownloaderSheet = false
                            tiktokInitialUrl = if (TikTokDownloader.isTikTokUrl(searchQuery)) searchQuery.trim() else ""
                            showTikTokDialog = true
                        },
                        Triple("Instagram","Reels, audios y publicaciones HD", DeathNoteColors.ColdTeal) to {
                            showSocialDownloaderSheet = false
                            instagramInitialUrl = if (InstagramDownloader.isInstagramUrl(searchQuery)) searchQuery.trim() else ""
                            showInstagramDialog = true
                        },
                        Triple("Facebook","Videos y reels públicos en HD", DeathNoteColors.PanelBorder) to {
                            showSocialDownloaderSheet = false
                            facebookInitialUrl = if (FacebookDownloader.isFacebookUrl(searchQuery)) searchQuery.trim() else ""
                            showFacebookDialog = true
                        },
                        Triple("DaVE Radar","Buscador global multi-plataforma", DeathNoteColors.ColdTeal) to {
                            showSocialDownloaderSheet = false
                            showRadarDialog = true
                        }
                    )
                    socialRows.forEach { (info, action) ->
                        val (title, subtitle, border) = info
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(socialRowShape)
                                .background(DeathNoteColors.PanelElevated)
                                .border(1.dp, border, socialRowShape)
                                .clickable {
                                    AuraHaptic.click(view)
                                    action()
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title.uppercase(),
                                    fontFamily = DeathNoteHudFamily,
                                    color = DeathNoteColors.Bone,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    letterSpacing = 0.5.sp
                                )
                                Text(
                                    text = subtitle,
                                    color = DeathNoteColors.Muted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSocialDownloaderSheet = false }) {
                    Text("Cerrar", color = accent)
                }
            },
            containerColor = DeathNoteColors.Panel,
            shape = ChamferShape(10.dp)
        )
    }

    if (showTikTokDialog) {
        TikTokDownloaderDialog(
            initialUrl = tiktokInitialUrl,
            onDismiss = { showTikTokDialog = false },
            onDownloadCompleted = { _, _ -> }
        )
    }

    if (showInstagramDialog) {
        InstagramDownloaderDialog(
            initialUrl = instagramInitialUrl,
            onDismiss = { showInstagramDialog = false },
            onDownloadCompleted = { _ -> }
        )
    }

    if (showFacebookDialog) {
        FacebookDownloaderDialog(
            initialUrl = facebookInitialUrl,
            onDismiss = { showFacebookDialog = false },
            onDownloadCompleted = { _ -> }
        )
    }

    if (showRadarDialog) {
        DaveRadarDialog(
            onDismiss = { showRadarDialog = false },
            onSearchTrackInApp = { query ->
                searchQuery = query
                executeSearch()
            }
        )
    }
}
@Composable
fun BentoCard(
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val shape = ChamferShape(8.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (highlighted) accent.copy(alpha = 0.12f) else DeathNoteColors.Panel)
            .border(
                1.dp,
                if (highlighted) accent.copy(alpha = 0.85f) else DeathNoteColors.PanelBorder,
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.BottomStart
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .width(16.dp)
                .height(2.dp)
                .background(accent.copy(alpha = 0.85f))
        )
        Column {
            Text(
                text = title,
                fontFamily = DeathNoteHudFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = DeathNoteColors.Bone,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = subtitle,
                fontFamily = DeathNoteBodyFamily,
                fontSize = 9.5.sp,
                color = DeathNoteColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AnimatedEqualizerBars(
    modifier: Modifier = Modifier,
    color: Color = DeathNoteColors.BloodRed,
    isPlaying: Boolean = true
) {
    val reducedMotion = com.auraplayer.ui.theme.rememberReducedMotion()
    val inForeground = com.auraplayer.ui.theme.rememberIsAppInForeground()
    val animate = isPlaying && inForeground && !reducedMotion
    val barStates = if (animate) {
        val infiniteTransition = rememberInfiniteTransition(label = "eq_bars")
        listOf(
            infiniteTransition.animateFloat(
                initialValue = 0.25f,
                targetValue = 0.95f,
                animationSpec = infiniteRepeatable(
                    animation = tween(420, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "b1"
            ),
            infiniteTransition.animateFloat(
                initialValue = 0.85f,
                targetValue = 0.20f,
                animationSpec = infiniteRepeatable(
                    animation = tween(310, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "b2"
            ),
            infiniteTransition.animateFloat(
                initialValue = 0.35f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(520, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "b3"
            )
        )
    } else null

    Canvas(modifier = modifier) {
        val gap = 2.dp.toPx()
        val barWidth = ((size.width - gap * 2f) / 3f).coerceAtLeast(1f)
        val heights = if (animate && barStates != null) {
            floatArrayOf(barStates[0].value, barStates[2].value, barStates[1].value)
        } else {
            floatArrayOf(0.25f, 0.35f, 0.55f)
        }
        val corner = CornerRadius(1.dp.toPx(), 1.dp.toPx())
        for (i in 0 until 3) {
            val h = (heights[i].coerceIn(0f, 1f) * size.height).coerceAtLeast(1.5.dp.toPx())
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (barWidth + gap), size.height - h),
                size = Size(barWidth, h),
                cornerRadius = corner
            )
        }
    }
}

@Composable
private fun HudTrackBadge(
    text: String,
    color: Color,
    background: Color,
    border: Color
) {
    val shape = ChamferShape(3.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(background)
            .border(1.dp, border, shape)
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Text(
            text = text,
            fontFamily = DeathNoteHudFamily,
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.3.sp,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun OnlineTrackCard(
    track: OnlineTrack,
    status: DownloadStatus,
    isPlayingThis: Boolean,
    onPreview: () -> Unit,
    onDownload: () -> Unit,
    onAddToQueue: () -> Unit,
    modifier: Modifier = Modifier,
    shinigamiEyes: Boolean = false,
    lMode: Boolean = false
) {
    val context = LocalContext.current
    val view = LocalView.current
    var showMenu by remember { mutableStateOf(false) }
    var coverFailed by remember(track.coverUrl) { mutableStateOf(false) }
    val accent = deathNoteAccentColor(lMode)
    val cardShape = ChamferShape(8.dp)
    val coverShape = ChamferShape(6.dp)
    val canDownload = track.effectiveDownloadable

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(if (isPlayingThis) accent.copy(alpha = 0.08f) else DeathNoteColors.Panel)
            .border(
                1.dp,
                if (isPlayingThis) accent.copy(alpha = 0.70f) else DeathNoteColors.PanelBorder,
                cardShape
            )
            .clickable {
                AuraHaptic.click(view)
                onPreview()
            }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Carátula compacta 46dp con placeholder HUD
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(coverShape)
                .background(DeathNoteColors.PanelElevated)
                .border(
                    1.dp,
                    if (isPlayingThis) accent.copy(alpha = 0.70f) else DeathNoteColors.PanelBorder,
                    coverShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = accent.copy(alpha = 0.50f),
                modifier = Modifier.size(19.dp)
            )
            if (track.coverUrl.isNotBlank() && !coverFailed) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(track.coverUrl)
                        .size(160, 160)
                        .crossfade(true)
                        .build(),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    colorFilter = if (lMode) com.auraplayer.ui.deathnote.LModeGrayscaleFilter else null,
                    onError = { coverFailed = true },
                    modifier = Modifier.fillMaxSize().clip(coverShape)
                )
            }

            if (isPlayingThis) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(DeathNoteColors.Void.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedEqualizerBars(
                        modifier = Modifier.size(16.dp),
                        color = accent,
                        isPlaying = isPlayingThis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(9.dp))

        // Información compacta: título, artista, badges y Shinigami Eyes en grid 2 columnas
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                fontFamily = DeathNoteHudFamily,
                fontWeight = FontWeight.Bold,
                color = if (isPlayingThis) accent else DeathNoteColors.Bone,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(1.dp))

            Text(
                text = if (track.source == "Soulseek") {
                    "${track.license} · ${track.artist} · ${track.durationFormatted}"
                } else "${track.artist} · ${track.durationFormatted}",
                fontFamily = DeathNoteBodyFamily,
                color = DeathNoteColors.Bone.copy(alpha = 0.62f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HudTrackBadge(
                    text = track.source.uppercase(),
                    color = accent,
                    background = accent.copy(alpha = 0.12f),
                    border = accent.copy(alpha = 0.32f)
                )
                HudTrackBadge(
                    text = when {
                        track.source == "Soulseek" && track.bitrateKbps > 0 ->
                            "${track.format} · ${track.bitrateKbps} kbps"
                        track.isPreview && !track.format.contains("preview", ignoreCase = true) ->
                            "${track.format} · 30S"
                        else -> track.format.uppercase()
                    },
                    color = if (track.isPreview) DeathNoteColors.Muted else DeathNoteColors.Bone.copy(alpha = 0.70f),
                    background = if (track.isPreview) DeathNoteColors.Void.copy(alpha = 0.60f) else DeathNoteColors.PanelElevated,
                    border = if (track.isPreview) DeathNoteColors.PanelBorderSoft else DeathNoteColors.PanelBorder
                )
                if (isPlayingThis) {
                    AnimatedEqualizerBars(modifier = Modifier.size(9.dp), color = accent, isPlaying = isPlayingThis)
                }
            }

            // Shinigami Eyes: grid compacto 2 columnas (3 filas), panel sutil, sin caja gigante
            if (shinigamiEyes) {
                val metadata = remember(track) { track.toTrackMetadata() }
                val lines = remember(metadata) {
                    DeathNoteLogic.shinigamiMetadataLines(metadata, true)
                }
                if (lines.isNotEmpty()) {
                    val rows = remember(lines) { DiscoverHudLogic.shinigamiGrid(lines) }
                    Spacer(modifier = Modifier.height(4.dp))
                    val metaShape = ChamferShape(3.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(metaShape)
                            .background(DeathNoteColors.Void.copy(alpha = 0.55f))
                            .border(1.dp, DeathNoteColors.PanelBorderSoft, metaShape)
                            .padding(horizontal = 5.dp, vertical = 3.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowItems.forEach { (key, value) ->
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = key,
                                            fontFamily = DeathNoteHudFamily,
                                            fontSize = 7.sp,
                                            letterSpacing = 0.2.sp,
                                            color = DeathNoteColors.Muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = value,
                                            fontFamily = DeathNoteHudFamily,
                                            fontSize = 8.sp,
                                            color = if (key == "RAW_TRACK_ID") {
                                                accent
                                            } else DeathNoteColors.Bone.copy(alpha = 0.86f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                if (rowItems.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(4.dp))

        // Acciones derecha compactas: descarga (bloqueada en previews) + menú
        Row(verticalAlignment = Alignment.CenterVertically) {
            when (status) {
                is DownloadStatus.Idle -> {
                    val btnShape = ChamferShape(5.dp)
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(btnShape)
                            .background(DeathNoteColors.PanelElevated)
                            .border(
                                1.dp,
                                if (canDownload) accent.copy(alpha = 0.60f) else DeathNoteColors.PanelBorderSoft,
                                btnShape
                            )
                            .clickable(enabled = canDownload) {
                                AuraHaptic.click(view)
                                onDownload()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (canDownload) Icons.Default.CloudDownload else Icons.Default.Lock,
                            contentDescription = if (canDownload) "Descargar canción completa" else "Preview 30s: descarga bloqueada",
                            tint = if (canDownload) accent else DeathNoteColors.Muted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                is DownloadStatus.Downloading -> {
                    val btnShape = ChamferShape(5.dp)
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(btnShape)
                            .background(DeathNoteColors.PanelElevated)
                            .border(1.dp, accent.copy(alpha = 0.65f), btnShape),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            progress = { status.progress / 100f },
                            color = accent,
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "${status.progress}%",
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 7.sp,
                            fontWeight = FontWeight.Bold,
                            color = DeathNoteColors.Bone
                        )
                    }
                }
                is DownloadStatus.Tagging -> {
                    val btnShape = ChamferShape(5.dp)
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(btnShape)
                            .background(DeathNoteColors.PanelElevated)
                            .border(1.dp, DeathNoteColors.ColdTeal.copy(alpha = 0.60f), btnShape),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = DeathNoteColors.ColdTeal,
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }
                is DownloadStatus.Completed -> {
                    val btnShape = ChamferShape(5.dp)
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(btnShape)
                            .background(DeathNoteColors.ColdTeal.copy(alpha = 0.14f))
                            .border(1.dp, DeathNoteColors.ColdTeal.copy(alpha = 0.65f), btnShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Descargado",
                            tint = DeathNoteColors.ColdTeal,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                is DownloadStatus.Error -> {
                    val btnShape = ChamferShape(5.dp)
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(btnShape)
                            .background(DeathNoteColors.PanelElevated)
                            .border(1.dp, DeathNoteColors.PanelBorder, btnShape)
                            .clickable(enabled = canDownload) {
                                AuraHaptic.click(view)
                                onDownload()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (canDownload) Icons.Default.ErrorOutline else Icons.Default.Lock,
                            contentDescription = if (canDownload) "Reintentar" else "Preview 30s: descarga bloqueada",
                            tint = if (canDownload) DeathNoteColors.BloodRed else DeathNoteColors.Muted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                is DownloadStatus.Paused -> {
                    val btnShape = ChamferShape(4.dp)
                    Box(
                        modifier = Modifier
                            .clip(btnShape)
                            .background(DeathNoteColors.PanelElevated)
                            .border(1.dp, DeathNoteColors.PanelBorder, btnShape)
                            .padding(horizontal = 5.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "PAUSA",
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 7.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = DeathNoteColors.Muted
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(2.dp))

            Box {
                IconButton(
                    onClick = {
                        AuraHaptic.tick(view)
                        showMenu = true
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Más opciones",
                        tint = DeathNoteColors.Muted,
                        modifier = Modifier.size(17.dp)
                    )
                }

                val menuShape = ChamferShape(6.dp)
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier
                        .clip(menuShape)
                        .background(DeathNoteColors.Panel)
                        .border(1.dp, DeathNoteColors.PanelBorder, menuShape)
                ) {
                    if (track.source != "Soulseek") DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.AutoMirrored.Filled.PlaylistAdd,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "Añadir a la cola",
                                    fontFamily = DeathNoteBodyFamily,
                                    color = DeathNoteColors.Bone,
                                    fontSize = 13.sp
                                )
                            }
                        },
                        onClick = {
                            showMenu = false
                            AuraHaptic.click(view)
                            onAddToQueue()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.ContentPaste,
                                    contentDescription = null,
                                    tint = DeathNoteColors.Muted,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "Copiar título",
                                    fontFamily = DeathNoteBodyFamily,
                                    color = DeathNoteColors.Bone,
                                    fontSize = 13.sp
                                )
                            }
                        },
                        onClick = {
                            showMenu = false
                            AuraHaptic.tick(view)
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clip = ClipData.newPlainText("song_title","${track.title} - ${track.artist}")
                            clipboard?.setPrimaryClip(clip)
                            Toast.makeText(context, "Copiado: ${track.title}", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
    }
}
