package com.auraplayer

import com.auraplayer.diagnostics.Diagnostics
import com.auraplayer.diagnostics.Event as TraceEvent
import android.Manifest
import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.LifecycleEventObserver
import android.os.Build
import android.os.Bundle
import android.os.Environment
import java.io.File
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.auraplayer.ui.components.bounceClick
import com.auraplayer.audio.AuraHaptic
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import android.net.Uri
import com.auraplayer.audio.ShakeDetector
import com.auraplayer.audio.SleepTimerManager
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.model.MediaIdentity
import com.auraplayer.data.model.stableMediaId
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.model.RepeatMode
import com.auraplayer.data.repository.CoverArtManager
import com.auraplayer.data.repository.CondenadoEntry
import com.auraplayer.data.repository.CondenadosStore
import com.auraplayer.data.repository.CuadernoReglasInput
import com.auraplayer.data.repository.ListeningHistoryItem
import com.auraplayer.data.repository.DownloadEngine
import com.auraplayer.data.repository.FavoritesManager
import com.auraplayer.data.repository.MediaRepository
import com.auraplayer.data.repository.OnlineMusicRepository
import com.auraplayer.data.repository.PlaylistManager
import com.auraplayer.data.repository.QueueStore
import com.auraplayer.data.repository.SavedQueueEntry
import com.auraplayer.data.repository.GlobalConfigLogic
import com.auraplayer.data.repository.GlobalConfigRepository
import com.auraplayer.data.repository.GlobalConfigStore
import com.auraplayer.data.repository.GlobalSearchService
import com.auraplayer.data.repository.SpotifyMetadataService
import com.auraplayer.data.repository.UpdateManager
import com.auraplayer.data.repository.UpdateInfo
import com.auraplayer.data.repository.SyncedLyricsManager
import com.auraplayer.ui.viewmodel.LyricsViewModel
import com.auraplayer.data.repository.VaultManager
import com.auraplayer.sensor.WaveGestureManager
import com.auraplayer.service.PlaybackService
import com.auraplayer.ui.components.DaveSplashIntro
import com.auraplayer.ui.components.DaveWrappedDialog
import com.auraplayer.ui.components.MiniPlayer
import com.auraplayer.ui.components.SleepTimerDialog
import com.auraplayer.data.repository.SettingsManager
import com.auraplayer.ui.screens.CarModeScreen
import com.auraplayer.ui.screens.StandByScreen
import com.auraplayer.ui.screens.DiscoverScreen
import com.auraplayer.ui.screens.EqualizerScreen
import com.auraplayer.ui.screens.MusicScreen
import com.auraplayer.ui.screens.PlayerScreen
import com.auraplayer.ui.screens.SettingsScreen
import com.auraplayer.ui.screens.VaultScreen
import com.auraplayer.ui.screens.VideoPlayerScreen
import com.auraplayer.ui.screens.VideoScreen
import com.auraplayer.ui.theme.AuraTheme
import com.auraplayer.ui.theme.notebookHardShadow
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.components.TikTokDownloaderDialog
import com.auraplayer.ui.components.InstagramDownloaderDialog
import com.auraplayer.ui.components.WhatsAppStatusDialog
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.auraplayer.util.AppLog

private const val TAG = "MainActivity"

class MainActivity : ComponentActivity() {

    companion object {
        var activeController: MediaController? by mutableStateOf(null)
        var onResumeCallback: (() -> Unit)? = null
        var pendingSharedUri by mutableStateOf<android.net.Uri?>(null)
        var pendingSharedTikTokUrl by mutableStateOf<String?>(null)
        var pendingSharedInstagramUrl by mutableStateOf<String?>(null)
        var pendingUpdateInfo by mutableStateOf<UpdateInfo?>(null)
        var pendingEmailVerificationCode by mutableStateOf<String?>(null)
        var pendingOpenNowPlaying by mutableStateOf(false)
        var pendingDeepLinkTrackId by mutableStateOf<Long?>(null)
        var pendingDeepLinkPlaylistId by mutableStateOf<String?>(null)
        var pendingShortcut by mutableStateOf<String?>(null)
    }

    private fun handleIncomingIntent(inIntent: Intent?) {
        if (inIntent == null) return
        if (inIntent.getBooleanExtra("com.auraplayer.widget.EXTRA_OPEN_NOW_PLAYING", false)) {
            pendingOpenNowPlaying = true
        }
        inIntent.getStringExtra("shortcut")?.takeIf { it.isNotBlank() }?.let { sc ->
            AppLog.d(TAG, "Atajo del launcher recibido: $sc")
            pendingShortcut = sc
        }
        when (inIntent.action) {
            Intent.ACTION_SEND -> {
                val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    inIntent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    inIntent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (streamUri != null) {
                    pendingSharedUri = streamUri
                } else {
                    // Detectar enlaces de TikTok o Instagram compartidos directamente desde sus apps (texto plano)
                    val sharedText = inIntent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!sharedText.isNullOrBlank()) {
                        val tiktok = com.auraplayer.data.repository.TikTokDownloader.extractTikTokUrl(sharedText)
                        val instagram = com.auraplayer.data.repository.InstagramDownloader.extractInstagramUrl(sharedText)
                        if (tiktok != null) {
                            pendingSharedTikTokUrl = tiktok
                        } else if (instagram != null) {
                            pendingSharedInstagramUrl = instagram
                        }
                    }
                }
            }
            Intent.ACTION_VIEW -> {
                val dataUri = inIntent.data
                if (dataUri != null) {
                    val dataStr = dataUri.toString()
                    val verificationCode = com.auraplayer.util.extractEmailVerificationCode(dataStr)
                    val deepLink = com.auraplayer.data.repository.QrPayloads.parse(dataStr)
                    if (verificationCode != null) {
                        pendingEmailVerificationCode = verificationCode
                    } else if (deepLink is com.auraplayer.data.repository.QrDeepLink.Track) {
                        pendingDeepLinkTrackId = deepLink.trackId
                    } else if (deepLink is com.auraplayer.data.repository.QrDeepLink.Playlist) {
                        pendingDeepLinkPlaylistId = deepLink.playlistId
                    } else {
                        val tiktok = com.auraplayer.data.repository.TikTokDownloader.extractTikTokUrl(dataStr)
                        val instagram = com.auraplayer.data.repository.InstagramDownloader.extractInstagramUrl(dataStr)
                        if (tiktok != null) {
                            pendingSharedTikTokUrl = tiktok
                        } else if (instagram != null) {
                            pendingSharedInstagramUrl = instagram
                        } else {
                            pendingSharedUri = dataUri
                        }
                    }
                }
            }
            "ACTION_SHOW_UPDATE" -> {
                // Nunca se confía en extras de un Intent público: otra app podría falsificar
                // una URL de descarga. Solo se acepta la actualización guardada internamente
                // por UpdateNotificationHelper tras verificar los mirrors oficiales.
                val stored = com.auraplayer.notification.UpdateNotificationHelper
                    .consumePendingUpdate(this)
                if (stored != null) {
                    pendingUpdateInfo = stored
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        try {
            val screenFilter = android.content.IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            registerReceiver(screenStateReceiver, screenFilter)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo registrar screenStateReceiver", e)
        }

        // Maximize display refresh rate (90Hz / 120Hz) for silky smooth 90 FPS rendering
        try {
            val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            }
            val modes = currentDisplay?.supportedModes
            val maxMode = modes?.maxByOrNull { it.refreshRate }
            if (maxMode != null) {
                val params = window.attributes
                params.preferredDisplayModeId = maxMode.modeId
                window.attributes = params
            }
        } catch (e: Exception) { AppLog.w(TAG, "No se pudo forzar la frecuencia de refresco máxima", e) }

        setContent {
            val context = LocalContext.current
            val playlistManager = remember { PlaylistManager(context) }
            val settingsManager = remember { SettingsManager.getInstance(context) }
            var currentAccent by remember { mutableStateOf(playlistManager.getThemeAccent()) }
            val currentHour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
            val isNightHour = currentHour >= 20 || currentHour < 6
            val effectiveAccent = if (settingsManager.lModeEnabled) {
                // Modo L (Phase 3): paleta fría teal/cian con arte monocromo
                "L_MODE"
            } else if (
                settingsManager.nightSanctuaryAutoTheme &&
                isNightHour &&
                !com.auraplayer.ui.theme.isMysteriousAccent(currentAccent)
            ) {
                "VOID_ECLIPSE"
            } else {
                currentAccent
            }

            // v7.6.13: escala de texto Normal / Grande / Extra grande sobre el fontScale del sistema
            val baseDensity = androidx.compose.ui.platform.LocalDensity.current
            val textScale = settingsManager.textScale
            val effectiveDensity = remember(baseDensity, textScale) {
                val scaledFont = com.auraplayer.ui.theme.UiTextScaleLogic.effectiveFontScale(
                    baseDensity.fontScale,
                    textScale
                )
                if (scaledFont == baseDensity.fontScale) {
                    baseDensity
                } else {
                    androidx.compose.ui.unit.Density(baseDensity.density, scaledFont)
                }
            }
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides effectiveDensity
            ) {
                AuraTheme(accent = effectiveAccent, dynamicColor = settingsManager.isDynamicColorEnabled()) {
                    AuraApp(
                        playlistManager = playlistManager,
                        currentAccent = effectiveAccent,
                        onAccentChange = { newAccent ->
                            playlistManager.setThemeAccent(newAccent)
                            currentAccent = newAccent
                            settingsManager.setDynamicColorEnabled(false)
                        },
                        onAccentRestored = { restoredAccent -> currentAccent = restoredAccent }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private val screenStateReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> com.auraplayer.audio.RealtimeVisualizerManager.instance.setSuspended(true)
                Intent.ACTION_SCREEN_ON -> com.auraplayer.audio.RealtimeVisualizerManager.instance.setSuspended(false)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        com.auraplayer.audio.RealtimeVisualizerManager.instance.setSuspended(false)
    }

    override fun onResume() {
        super.onResume()
        onResumeCallback?.invoke()
        com.auraplayer.audio.RealtimeVisualizerManager.instance.setSuspended(false)
    }

    override fun onStop() {
        super.onStop()
        // Battery Saver: suspende el muestreo FFT en segundo plano
        com.auraplayer.audio.RealtimeVisualizerManager.instance.setSuspended(true)
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(screenStateReceiver)
        } catch (_: Exception) {}
    }

    var isPipMode by mutableStateOf(false)

    fun enterPip() {
        try {
            val builder = android.app.PictureInPictureParams.Builder()
                .setAspectRatio(android.util.Rational(16, 9))
            val sourceRect = android.graphics.Rect()
            if (window.decorView.getGlobalVisibleRect(sourceRect)) {
                builder.setSourceRectHint(sourceRect)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setAutoEnterEnabled(true)
            }
            enterPictureInPictureMode(builder.build())
        } catch (e: Exception) {
            AppLog.e(TAG, "Error entrando a Picture-in-Picture", e)
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isPipMode = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (activeController?.isPlaying == true) {
            enterPip()
        }
    }

    private var volumeLongPressed = false

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP ||
            keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN
        ) {
            if (SettingsManager.getInstance(this).volumeLongPressSkip && event?.repeatCount == 0) {
                volumeLongPressed = false
                event.startTracking()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyLongPress(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (SettingsManager.getInstance(this).volumeLongPressSkip) {
            val ctrl = activeController
            if (ctrl != null) {
                when (keyCode) {
                    android.view.KeyEvent.KEYCODE_VOLUME_UP -> {
                        volumeLongPressed = true
                        ctrl.seekToNextMediaItem()
                        AuraHaptic.heavy(window.decorView)
                        Toast.makeText(this, "⏭ Siguiente pista", Toast.LENGTH_SHORT).show()
                        return true
                    }
                    android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> {
                        volumeLongPressed = true
                        ctrl.seekToPreviousMediaItem()
                        AuraHaptic.heavy(window.decorView)
                        Toast.makeText(this, "⏮ Pista anterior", Toast.LENGTH_SHORT).show()
                        return true
                    }
                }
            }
        }
        return super.onKeyLongPress(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if ((keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP ||
             keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) &&
            SettingsManager.getInstance(this).volumeLongPressSkip
        ) {
            if (!volumeLongPressed && event?.isCanceled == false) {
                val audioMgr = getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
                val direction = if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP) {
                    android.media.AudioManager.ADJUST_RAISE
                } else {
                    android.media.AudioManager.ADJUST_LOWER
                }
                audioMgr?.adjustStreamVolume(
                    android.media.AudioManager.STREAM_MUSIC,
                    direction,
                    android.media.AudioManager.FLAG_SHOW_UI
                )
            }
            volumeLongPressed = false
            return true
        }
        return super.onKeyUp(keyCode, event)
    }
}

@OptIn(UnstableApi::class)
@Composable
fun AuraApp(
    playlistManager: PlaylistManager,
    currentAccent: String,
    onAccentChange: (String) -> Unit,
    onAccentRestored: (String) -> Unit = onAccentChange
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val scope = rememberCoroutineScope()
    val mediaRepository = remember { MediaRepository(context) }
    val queueStore = remember { QueueStore(context) }
    val outputPositionStore = remember { com.auraplayer.util.OutputPositionStore(context) }
    val appLockStore = remember { com.auraplayer.util.AppLockStore(context) }
    val initialLockConfig = remember { appLockStore.config() }
    var appLockConfig by remember { mutableStateOf(initialLockConfig) }
    var isAppLocked by remember {
        mutableStateOf(
            com.auraplayer.util.AppLockLogic.shouldLock(
                enabled = initialLockConfig.enabled,
                hasCredential = initialLockConfig.hasCredential,
                lastBackgroundAt = 0L,
                nowMs = System.currentTimeMillis(),
                timeoutSec = initialLockConfig.timeoutSec
            )
        )
    }
    val isRestrictedMode = appLockConfig.restrictedMode
    val favoritesManager = remember { FavoritesManager(context) }
    val sleepTimerManager = remember { SleepTimerManager.getInstance(context.applicationContext) }
    val syncedLyricsManager = remember { SyncedLyricsManager.getInstance(context) }
    val coverArtManager = remember { CoverArtManager(context) }
    val searchService = remember {
        GlobalSearchService(
            spotifyService = SpotifyMetadataService(
                clientId = "TU_CLIENT_ID_AQUI",       // ← pega tu Spotify Client ID aquí
                clientSecret = "TU_CLIENT_SECRET_AQUI" // ← pega tu Spotify Client Secret aquí
            )
        )
    }
    val downloadEngine = remember { DownloadEngine.getInstance(context.applicationContext) }
    LaunchedEffect(downloadEngine) {
        com.auraplayer.data.repository.SoulseekHub.attach(context, downloadEngine)
    }
    val condenadosStore = remember { CondenadosStore(context.applicationContext) }
    var condenadosEntries by remember { mutableStateOf(emptyList<CondenadoEntry>()) }
    LaunchedEffect(condenadosStore) {
        condenadosEntries = condenadosStore.getAll()
    }
    val offlineRecordsMap by downloadEngine.offlineRecords.collectAsStateWithLifecycle()

    val appPrefs = remember { context.getSharedPreferences("dave_app_prefs", Context.MODE_PRIVATE) }
    // Para explorar la biblioteca musical solo exigimos el permiso de audio; video,
    // imágenes y notificaciones se piden de forma contextual en sus propias pantallas.
    val audioLibraryPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }
    fun hasAudioLibraryPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, audioLibraryPermission) == PackageManager.PERMISSION_GRANTED

    var hasPermission by remember { mutableStateOf(hasAudioLibraryPermission()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasPermission = hasAudioLibraryPermission() || result[audioLibraryPermission] == true
        if (hasPermission) {
            // Limpia la marca antigua que concedía acceso permanente con cualquier permiso.
            appPrefs.edit().remove("media_permissions_granted").apply()
        }
    }

    val localMusicRepository = remember {
        com.auraplayer.data.repository.LocalMusicRepository(context.applicationContext)
    }
    var safRevision by remember { mutableIntStateOf(0) }
    var safOnlyMode by remember { mutableStateOf(localMusicRepository.hasSafUris()) }
    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            // Sin permiso persistente las URIs SAF dejan de ser legibles tras reiniciar.
            uris.forEach { uri ->
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (e: SecurityException) {
                    AppLog.w(TAG, "No se pudo conservar el permiso SAF para $uri", e)
                }
            }
            val added = localMusicRepository.addSafUris(uris.map { it.toString() })
            safOnlyMode = true
            safRevision++
            Toast.makeText(
                context,
                if (added > 0) "Añadidas $added pistas locales" else "Las pistas seleccionadas ya estaban añadidas",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
    val launchLocalSafPicker: () -> Unit = {
        try {
            safLauncher.launch(
                arrayOf(
                    "audio/mpeg", "audio/flac", "audio/mp4", "audio/m4a",
                    "audio/ogg", "audio/wav", "audio/x-wav", "audio/*"
                )
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo abrir el selector SAF de música local", e)
            Toast.makeText(context, "No hay selector de archivos disponible", Toast.LENGTH_SHORT).show()
        }
    }

    var songs by remember { mutableStateOf<List<MediaModel>>(emptyList()) }
    var videos by remember { mutableStateOf<List<MediaModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var libraryLoaded by remember { mutableStateOf(false) }

    var selectedNavTab by rememberSaveable { mutableIntStateOf(0) } // 0: Music, 1: Videos, 2: Equalizer
    LaunchedEffect(appLockConfig.restrictedMode, selectedNavTab) {
        if (!com.auraplayer.util.AppLockLogic.isTabAllowed(selectedNavTab, isRestrictedMode)) {
            selectedNavTab = 0
        }
    }
    var pendingDiscoverQuery by remember { mutableStateOf<String?>(null) }
    var currentMedia by remember { mutableStateOf<MediaModel?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    val positionState = remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isShuffle by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableStateOf(RepeatMode.OFF) }
    var playbackSpeed by remember {
        mutableFloatStateOf(
            runCatching { PlaybackService.activePlayer?.playbackParameters?.speed }.getOrNull() ?: 1.0f
        )
    }
    var playbackPitch by remember {
        mutableFloatStateOf(
            runCatching { PlaybackService.activePlayer?.playbackParameters?.pitch }.getOrNull() ?: 1.0f
        )
    }
    var favoritesTrigger by remember { mutableIntStateOf(0) }
    var queueVersion by remember { mutableIntStateOf(0) }

    val owner = androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current
    val playerViewModel = remember(owner) {
        owner?.let {
            androidx.lifecycle.ViewModelProvider(it)[com.auraplayer.ui.viewmodel.PlayerViewModel::class.java]
        }
    }
    val libraryViewModel = remember(owner) {
        owner?.let {
            androidx.lifecycle.ViewModelProvider(it)[com.auraplayer.ui.viewmodel.LibraryViewModel::class.java]
        }
    }
    val lyricsViewModel = remember(owner, syncedLyricsManager) {
        owner?.let {
            androidx.lifecycle.ViewModelProvider(
                it,
                LyricsViewModel.factory(syncedLyricsManager)
            )[LyricsViewModel::class.java]
        } ?: LyricsViewModel(syncedLyricsManager)
    }
    val lyricsUiState by lyricsViewModel.uiState.collectAsStateWithLifecycle()
    val emptyPlayerState = remember { com.auraplayer.ui.viewmodel.PlayerUiState() }
    val fallbackPlayerState = remember {
        kotlinx.coroutines.flow.MutableStateFlow(emptyPlayerState)
    }
    // La posición se actualiza 2,5 veces por segundo en positionState; el estado de UI
    // que consume la raíz se filtra para no recomponer MainActivity en cada tick.
    val playerUiFlow: kotlinx.coroutines.flow.Flow<com.auraplayer.ui.viewmodel.PlayerUiState> =
        remember(playerViewModel) {
            (playerViewModel?.uiState ?: fallbackPlayerState)
                .map { state ->
                    state.copy(
                        positionMs = 0L,
                        bufferedMs = 0L,
                        trackArtRevealFraction = 0f,
                        cooldownRemainingMs = 0L,
                        sleepTimerRemainingMs = 0L
                    )
                }
                .distinctUntilChanged()
        }
    val playerState by playerUiFlow.collectAsStateWithLifecycle(
        initialValue = emptyPlayerState.copy(
            positionMs = 0L,
            bufferedMs = 0L,
            trackArtRevealFraction = 0f,
            cooldownRemainingMs = 0L,
            sleepTimerRemainingMs = 0L
        )
    )
    // Fracción de revelado de carátula como State independiente: se lee en draw,
    // no recompone la raíz ni la pantalla del reproductor.
    val revealFractionState = remember(playerViewModel) {
        (playerViewModel?.uiState ?: fallbackPlayerState)
            .map { it.effectiveTrackArtRevealFraction }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(
        initialValue = emptyPlayerState.effectiveTrackArtRevealFraction
    )
    val cuadernoPlayerMarkFlow = remember(playerViewModel) {
        (playerViewModel?.uiState ?: fallbackPlayerState)
            .map { state -> state.fortySecondMarkReached to state.currentMedia?.id }
            .distinctUntilChanged()
    }
    val cuadernoPlayerMark by cuadernoPlayerMarkFlow.collectAsStateWithLifecycle(
        initialValue = emptyPlayerState.let { it.fortySecondMarkReached to it.currentMedia?.id }
    )
    LaunchedEffect(sleepTimerManager, playerViewModel) {
        sleepTimerManager.state.collect { timerState ->
            playerViewModel?.updateSleepTimer(timerState)
        }
    }
    var lastSkipEvent by remember { mutableStateOf<com.auraplayer.ui.viewmodel.PlayerEvent.SkipBeforeFortySeconds?>(null) }
    val latestMediaForSkip by rememberUpdatedState(currentMedia)
    LaunchedEffect(playerViewModel) {
        playerViewModel?.skipBeforeFortySeconds?.collect { event ->
            lastSkipEvent = event
            val media = latestMediaForSkip
            val artist = if (media != null && (
                    media.title == event.title ||
                        media.rawTrackId == event.trackId ||
                        media.id.toString() == event.trackId
                    )
            ) media.artist else ""
            condenadosEntries = condenadosStore.recordSkip(event, artist = artist)
        }
    }
    LaunchedEffect(songs) {
        libraryViewModel?.setSongs(songs)
    }
    LaunchedEffect(currentMedia, durationMs) {
        playerViewModel?.updateMedia(currentMedia, durationMs)
    }
    LaunchedEffect(isPlaying, playerViewModel) {
        val vm = playerViewModel ?: return@LaunchedEffect
        snapshotFlow { positionState.longValue }
            .collect { position ->
                vm.updatePlaybackState(
                    isPlaying = isPlaying,
                    positionMs = position
                )
            }
    }
    LaunchedEffect(playbackSpeed, playbackPitch) {
        playerViewModel?.updateAudioFx(playbackSpeed, playbackPitch)
    }
    LaunchedEffect(isShuffle, repeatMode) {
        playerViewModel?.updateModes(isShuffle, repeatMode)
    }

    var showPlayerScreen by remember { mutableStateOf(false) }
    var openQueueOnNextPlayer by remember { mutableStateOf(false) }
    val pendingOpenPlayer = MainActivity.pendingOpenNowPlaying
    LaunchedEffect(pendingOpenPlayer) {
        if (pendingOpenPlayer) {
            showPlayerScreen = true
            MainActivity.pendingOpenNowPlaying = false
        }
    }
    val pendingDeepPlaylist = MainActivity.pendingDeepLinkPlaylistId
    LaunchedEffect(pendingDeepPlaylist) {
        if (pendingDeepPlaylist == null) return@LaunchedEffect
        MainActivity.pendingDeepLinkPlaylistId = null
        selectedNavTab = 0
        val playlist = playlistManager.getPlaylists().firstOrNull { it.id == pendingDeepPlaylist }
        Toast.makeText(
            context,
            if (playlist != null) "Playlist compartida: ${playlist.name}" else "Playlist compartida no encontrada en este dispositivo",
            Toast.LENGTH_LONG
        ).show()
    }
    var showCarModeScreen by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showWrappedDialog by remember { mutableStateOf(false) }
    var showRouletteDialog by remember { mutableStateOf(false) }
    var showDiagnosticDialog by remember { mutableStateOf(false) }
    var showAlarmDialog by remember { mutableStateOf(false) }
    var showOracleCard by remember { mutableStateOf(false) }
    var showTournamentDialog by remember { mutableStateOf(false) }
    var showJukeboxScreen by remember { mutableStateOf(false) }
    var showWifiServerDialog by remember { mutableStateOf(false) }
    var showQuizDialog by remember { mutableStateOf(false) }
    var showAchievementsDialog by remember { mutableStateOf(false) }
    var showBpmDialog by remember { mutableStateOf(false) }
    var showBinauralDialog by remember { mutableStateOf(false) }
    var showTimeCapsuleDialog by remember { mutableStateOf(false) }
    var showBatchCleanerDialog by remember { mutableStateOf(false) }
    var showHeadphonesDialog by remember { mutableStateOf(false) }
    val userManager = remember { com.auraplayer.data.repository.UserManager(context) }
    val globalConfigRepository = remember { GlobalConfigRepository(context.applicationContext) }
    val globalConfig by GlobalConfigStore.config.collectAsStateWithLifecycle()
    var globalConfigRefreshTick by remember { mutableIntStateOf(0) }
    var dismissedBannerSig by remember {
        mutableStateOf(appPrefs.getString("dismissed_global_banner", null))
    }
    val isVerifiedCreator = GlobalConfigLogic.isVerifiedCreator(
        userManager.currentUser?.email,
        userManager.currentUser?.isEmailVerified == true
    )
    LaunchedEffect(globalConfigRefreshTick) {
        withContext(Dispatchers.IO) { globalConfigRepository.refresh() }
    }
    val accountDirectory = remember { com.auraplayer.data.repository.AccountDirectoryRepository() }
    val accountLockStore = remember {
        com.auraplayer.data.repository.AccountLockStore(context.applicationContext)
    }
    var accountCheckTick by remember { mutableIntStateOf(0) }
    var lockedAccount by remember {
        mutableStateOf<com.auraplayer.data.repository.LockedAccount?>(accountLockStore.lockedAccount())
    }
    var accountGateInFlight by remember { mutableStateOf(false) }
    var accountGateSettledUid by remember { mutableStateOf<String?>(null) }
    var accountGateNotice by remember { mutableStateOf<String?>(null) }
    var showCreatorUnlockDialog by remember { mutableStateOf(false) }
    val sourceChainRevision by com.auraplayer.data.repository.SourceChainConfig.revision
        .collectAsStateWithLifecycle()
    LaunchedEffect(sourceChainRevision) {
        playerViewModel?.refreshSourceState()
    }
    LaunchedEffect(userManager.currentUser) {
        val profile = userManager.currentUser
        playerViewModel?.updateCreator(profile?.name, profile?.isCreator == true)
    }
    LaunchedEffect(playerViewModel) {
        val vm = playerViewModel ?: return@LaunchedEffect
        vm.uiState.map { it.isYouTubeOnCooldown }.distinctUntilChanged().collect { inCooldown ->
            if (inCooldown) {
                while (isActive) {
                    vm.refreshSourceState()
                    if (vm.uiState.value.isYouTubeOnCooldown != true) break
                    delay(1000L)
                }
            }
        }
    }
    // Hooks Phase 3: mantener el flujo de eventos del ViewModel activo para futuros consumidores.
    var showAuthDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showCreatorPanel by remember { mutableStateOf(false) }
    var hasPromptedStartupAuth by remember { mutableStateOf(false) }

    var showStandByScreen by remember { mutableStateOf(false) }
    var showAiPlaylistDialog by remember { mutableStateOf(false) }
    var showDuplicateCleanerDialog by remember { mutableStateOf(false) }
    var showBackupRestoreDialog by remember { mutableStateOf(false) }

    val crossfadeManager = remember { com.auraplayer.audio.CrossfadeManager.getInstance(context) }
    val tubeAmpManager = remember { com.auraplayer.audio.TubeAmpManager.getInstance(context) }

    var showFolderShieldDialog by remember { mutableStateOf(false) }
    var showInsightsDialog by remember { mutableStateOf(false) }
    var showBatchCoversDialog by remember { mutableStateOf(false) }
    var showKaraokeDjDialog by remember { mutableStateOf(false) }

    val gaplessManager = remember { com.auraplayer.audio.GaplessManager.getInstance(context) }
    val folderShieldManager = remember { com.auraplayer.data.repository.FolderShieldManager.getInstance(context) }
    val statsManager = remember { com.auraplayer.data.repository.PlaybackStatsManager.getInstance(context) }
    val headphoneProfileManager = remember { com.auraplayer.audio.HeadphoneProfileManager.getInstance(context) }

    var showDaveDriveScreen by remember { mutableStateOf(false) }
    var showZapDialog by remember { mutableStateOf(false) }
    var showMoodWheelDialog by remember { mutableStateOf(false) }
    var showVideoExtractorDialog by remember { mutableStateOf(false) }
    var showDownloadsScreen by remember { mutableStateOf(false) }
    var showPartyLinkDialog by remember { mutableStateOf(false) }

    val loudnessManager = remember { com.auraplayer.audio.LoudnessNormalizerManager.getInstance(context) }
    val crossfeedManager = remember { com.auraplayer.audio.CrossfeedManager.getInstance(context) }
    val silenceTrimmerManager = remember { com.auraplayer.audio.SilenceTrimmerManager.getInstance(context) }
    val zapManager = remember { com.auraplayer.audio.ZapPreviewManager.getInstance(context) }
    val partyLinkManager = remember { com.auraplayer.audio.PartyLinkManager.getInstance(context) }

    var controller by remember { mutableStateOf<MediaController?>(null) }

    LaunchedEffect(controller) {
        MainActivity.activeController = controller
    }

    // Deep links QR: dave://track/<id> abre y reproduce la pista local.
    val pendingDeepTrack = MainActivity.pendingDeepLinkTrackId
    LaunchedEffect(pendingDeepTrack, songs, controller, libraryLoaded) {
        if (pendingDeepTrack == null) return@LaunchedEffect
        val ctrl = controller ?: return@LaunchedEffect
        // En arranque en frío la biblioteca todavía se está cargando en IO.
        if (!libraryLoaded) return@LaunchedEffect
        val song = songs.firstOrNull { it.id == pendingDeepTrack }
        MainActivity.pendingDeepLinkTrackId = null
        if (song != null) {
            currentMedia = song
            val songIndex = songs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
            val mediaItemList = songs.map { s ->
                MediaItem.Builder()
                    .setUri(s.uri)
                    .setMediaId(s.id.toString())
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(s.title)
                            .setArtist(s.artist)
                            .setAlbumTitle(s.album)
                            .setArtworkUri(s.artworkUri)
                            .build()
                    )
                    .build()
            }
            ctrl.setMediaItems(mediaItemList, songIndex, 0L)
            ctrl.prepare()
            ctrl.play()
            showPlayerScreen = true
        } else {
            Toast.makeText(context, "La pista del enlace QR no está en tu biblioteca local", Toast.LENGTH_LONG).show()
        }
    }

    DisposableEffect(sleepTimerManager, controller) {
        val ctrl = controller
        if (ctrl != null) {
            sleepTimerManager.setFinishHandler { ctrl.pause() }
        } else {
            sleepTimerManager.setFinishHandler(null)
        }
        onDispose {
            sleepTimerManager.setFinishHandler(null)
        }
    }

    DisposableEffect(controller, playerViewModel) {
        val vm = playerViewModel
        val ctrl = controller
        val adapter = if (vm != null && ctrl != null) {
            object : com.auraplayer.ui.viewmodel.PlayerTransport {
                override fun play() { ctrl.play() }
                override fun pause() { ctrl.pause() }
                override fun seekTo(positionMs: Long) { ctrl.seekTo(positionMs) }
                override fun skipNext() { ctrl.seekToNextMediaItem() }
                override fun skipPrevious() { ctrl.seekToPreviousMediaItem() }
                override fun selectTrack(track: MediaModel, index: Int) {
                    var targetIdx = -1
                    for (i in 0 until ctrl.mediaItemCount) {
                        if (ctrl.getMediaItemAt(i).mediaId == track.id.toString()) {
                            targetIdx = i
                            break
                        }
                    }
                    if (targetIdx != -1) {
                        ctrl.seekToDefaultPosition(targetIdx)
                    } else if (index in 0 until ctrl.mediaItemCount) {
                        ctrl.seekToDefaultPosition(index)
                    }
                    ctrl.play()
                }
                override fun setShuffle(enabled: Boolean) {
                    ctrl.shuffleModeEnabled = enabled
                }
                override fun setRepeatMode(mode: RepeatMode) {
                    ctrl.repeatMode = when (mode) {
                        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
                        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
                    }
                }
                override fun setAudioFx(speed: Float, pitch: Float) {
                    ctrl.playbackParameters = PlaybackParameters(speed, pitch)
                }
            }
        } else null
        if (vm != null && adapter != null) vm.bindTransport(adapter)
        onDispose {
            if (vm != null && adapter != null) vm.unbindTransport(adapter)
        }
    }

    LaunchedEffect(currentMedia, isPlaying, favoritesTrigger) {
        val isFav = currentMedia?.let { favoritesManager.isFavorite(it.id) } == true
        com.auraplayer.widget.DaVEAppWidgetProvider.updateAllWidgets(context, currentMedia, isPlaying, isFav)
    }


    // Restore the playback queue saved from the previous session
    LaunchedEffect(controller) {
        val ctrl = controller ?: return@LaunchedEffect
        if (ctrl.mediaItemCount > 0) return@LaunchedEffect
        val saved = queueStore.load() ?: return@LaunchedEffect
        try {
            val items = saved.entries.map { entry ->
                val known = if (entry.id > 0L) songs.find { it.id == entry.id } else null
                val extras = android.os.Bundle().apply {
                    putLong("duration_ms", known?.duration ?: entry.durationMs)
                    if (entry.id != 0L && entry.id < 0L) putLong("online_id", entry.id)
                }
                val restoredId = known?.id ?: entry.id
                val restoredMediaId = if (restoredId != 0L) {
                    MediaIdentity.mediaItemId(restoredId)
                } else {
                    "queue_${entry.uri.hashCode()}"
                }
                MediaItem.Builder()
                    .setUri(known?.uri ?: Uri.parse(entry.uri))
                    .setMediaId(restoredMediaId)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(known?.title ?: entry.title)
                            .setArtist(known?.artist ?: entry.artist)
                            .setAlbumTitle(known?.album ?: entry.album)
                            .setArtworkUri(
                                if (known != null) known.artworkUri
                                else if (!entry.artworkUri.isNullOrBlank()) Uri.parse(entry.artworkUri) else null
                            )
                            .setExtras(extras)
                            .build()
                    )
                    .build()
            }
            // v7.5.0: continuidad total de sesión (posición por dispositivo de salida + modos)
            val savedEntry = saved.entries.getOrNull(saved.currentIndex.coerceIn(0, (saved.entries.size - 1).coerceAtLeast(0)))
            val savedEntryId = savedEntry?.id ?: 0L
            val outputKey = com.auraplayer.util.PlaybackExtras.currentOutputKey(context)
            val startPositionMs = com.auraplayer.util.PlaybackExtras.resolveStartPosition(
                savedPositionMs = saved.positionMs,
                savedEntryId = savedEntryId,
                savedCurrentId = savedEntryId,
                outputPositionMs = outputPositionStore.load(outputKey, savedEntryId)
            )
            ctrl.setMediaItems(items, saved.currentIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)), startPositionMs)
            ctrl.shuffleModeEnabled = saved.shuffleEnabled
            ctrl.repeatMode = when (saved.repeatMode) {
                1 -> Player.REPEAT_MODE_ALL
                2 -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            isShuffle = saved.shuffleEnabled
            repeatMode = when (saved.repeatMode) {
                1 -> RepeatMode.ALL
                2 -> RepeatMode.ONE
                else -> RepeatMode.OFF
            }
            ctrl.pause()
        } catch (e: Exception) {
            AppLog.e(TAG, "No se pudo restaurar la cola guardada", e)
        }
    }

    // Persist the playback queue whenever tracks or playback state change
    LaunchedEffect(queueVersion, isPlaying, currentMedia, isShuffle, repeatMode) {
        val ctrl = controller ?: return@LaunchedEffect
        if (ctrl.mediaItemCount == 0) return@LaunchedEffect
        val entries = (0 until ctrl.mediaItemCount).map { i ->
            val item = ctrl.getMediaItemAt(i)
            val songId = MediaIdentity.parseId(item.mediaId)
            val onlineId = item.mediaMetadata.extras
                ?.takeIf { it.containsKey("online_id") }
                ?.getLong("online_id")
                ?.takeIf { it < 0L }
            val known = if (songId != null && songId > 0L) songs.find { it.id == songId } else null
            val meta = item.mediaMetadata
            SavedQueueEntry(
                id = known?.id ?: songId ?: onlineId ?: 0L,
                uri = (known?.uri ?: item.localConfiguration?.uri ?: Uri.EMPTY).toString(),
                title = known?.title ?: meta.title?.toString() ?: "Canción",
                artist = known?.artist ?: meta.artist?.toString() ?: "Artista",
                album = known?.album ?: meta.albumTitle?.toString() ?: "",
                artworkUri = if (known != null) known.artworkUri?.toString() else meta.artworkUri?.toString(),
                durationMs = known?.duration ?: meta.extras?.getLong("duration_ms", 0L) ?: 0L
            )
        }
        queueStore.save(
            entries = entries,
            currentIndex = ctrl.currentMediaItemIndex,
            positionMs = ctrl.currentPosition,
            isPlaying = ctrl.isPlaying,
            shuffleEnabled = isShuffle,
            repeatMode = when (repeatMode) {
                RepeatMode.ALL -> 1
                RepeatMode.ONE -> 2
                else -> 0
            }
        )
    }

    // v7.5.0: guardado periódico de posición por dispositivo de salida (continuidad total)
    LaunchedEffect(isPlaying, currentMedia?.id) {
        if (!isPlaying) return@LaunchedEffect
        while (isActive) {
            delay(5000L)
            val ctrl = MainActivity.activeController ?: controller ?: continue
            val curr = currentMedia ?: continue
            val posMs = ctrl.currentPosition.coerceAtLeast(positionState.longValue.coerceAtLeast(0L))
            if (curr.id > 0L && posMs > 0L) {
                outputPositionStore.save(
                    com.auraplayer.util.PlaybackExtras.currentOutputKey(context),
                    curr.id,
                    posMs
                )
            }
        }
    }


    // Smart Resume State ("Continuar donde lo dejaste")
    val savedResumeSongId = remember { appPrefs.getLong("smart_resume_song_id", -1L) }
    val savedResumePosMs = remember { appPrefs.getLong("smart_resume_pos_ms", 0L) }
    val savedResumeTitle = remember { appPrefs.getString("smart_resume_title", "") ?: "" }
    val savedResumeArtist = remember { appPrefs.getString("smart_resume_artist", "") ?: "" }
    val savedResumeCleaned = remember(savedResumeTitle, savedResumeArtist) {
        com.auraplayer.util.MediaTitleCleaner.cleanTrack(savedResumeTitle, savedResumeArtist)
    }
    val savedResumeArtwork = remember { appPrefs.getString("smart_resume_artwork", "") ?: "" }
    var showSmartResumeBanner by remember {
        mutableStateOf(savedResumeSongId > 0L && !com.auraplayer.util.IncognitoMode.isEnabled(context))
    }

    // Persist playback position & song info for Smart Resume (throttled, off the composition hot path)
    val saveResumePosition: () -> Unit = {
        val curr = currentMedia
        if (!com.auraplayer.util.IncognitoMode.isEnabled(context) && curr != null && curr.id > 0L && positionState.longValue > 2000L) {
            appPrefs.edit()
                .putLong("smart_resume_song_id", curr.id)
                .putLong("smart_resume_pos_ms", positionState.longValue)
                .putString("smart_resume_title", curr.title)
                .putString("smart_resume_artist", curr.artist)
                .putString("smart_resume_artwork", curr.artworkUri?.toString() ?: "")
                .apply()
            com.auraplayer.util.PlaybackContextStore.saveResume(context, curr.id, positionState.longValue)
        }
    }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) saveResumePosition()
    }

    val headphoneManager = remember { com.auraplayer.audio.HeadphoneManager(context) }
    DisposableEffect(Unit) {
        headphoneManager.startListening()
        onDispose {
            headphoneManager.stopListening()
        }
    }

    val achievementManager = remember { com.auraplayer.audio.AchievementManager(context) }
    val virtualDjManager = remember { com.auraplayer.audio.VirtualDjManager(context) }
    val flashlightManager = remember { com.auraplayer.audio.FlashlightBeatManager(context) }
    val airGestureManager = remember {
        com.auraplayer.audio.AirGestureManager(
            context,
            onNext = { controller?.seekToNextMediaItem() },
            onPlayPause = {
                val c = controller
                if (c != null) {
                    if (c.isPlaying) c.pause() else c.play()
                }
            }
        )
    }

    var isBubbleActive by remember { mutableStateOf(false) }
    var isAirGesturesActive by remember { mutableStateOf(false) }
    var isFlashlightActive by remember { mutableStateOf(false) }
    var isVirtualDjActive by remember { mutableStateOf(false) }

    val alarmManager = remember { com.auraplayer.audio.MusicAlarmManager(context) }
    val wifiServer = remember { com.auraplayer.service.LocalMusicServer() }
    var isWifiServerRunning by remember { mutableStateOf(false) }
    val hapticBassManager = remember { com.auraplayer.audio.HapticBassManager.getInstance(context) }
    var isHapticBass by remember { mutableStateOf(hapticBassManager.isEnabled) }
    var vibeMode by remember { mutableStateOf(com.auraplayer.audio.VibeModeManager.currentVibe) }

    LaunchedEffect(Unit) {
        try {
            com.auraplayer.audio.BassHapticManager.instance.init(context)
        } catch (_: Throwable) {}
    }

    var activeVideo by remember { mutableStateOf<MediaModel?>(null) }
    // Al bloquear la cuenta se detiene cualquier reproducción activa y se descartan
    // contenidos compartidos pendientes para que no se reproduzcan al desbloquear.
    LaunchedEffect(lockedAccount) {
        if (lockedAccount != null) {
            controller?.pause()
            MainActivity.activeController?.pause()
            context.stopService(
                android.content.Intent(context, com.auraplayer.service.PlaybackService::class.java)
            )
            activeVideo = null
            MainActivity.pendingSharedUri = null
            MainActivity.pendingSharedTikTokUrl = null
            MainActivity.pendingSharedInstagramUrl = null
            MainActivity.pendingUpdateInfo = null
        }
    }
    var showVaultScreen by remember { mutableStateOf(false) }
    val vaultManager = remember { VaultManager(context) }
    val settingsManager = remember { SettingsManager.getInstance(context) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var showCommandPalette by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }

    // v7: historial de escucha por pista + sincronización Firestore offline-first (invitado = solo local)
    LaunchedEffect(Unit) {
        runCatching { com.auraplayer.audio.EqualizerManager.instance.initPrefs(context.applicationContext) }
    }
    val historyManager = remember {
        com.auraplayer.data.repository.ListeningHistoryManager(context.applicationContext)
    }
    val cloudLocalStore = remember {
        com.auraplayer.data.repository.LocalCloudSyncStore(
            favoritesManager = favoritesManager,
            playlistManager = playlistManager,
            settingsManager = settingsManager,
            equalizerManager = com.auraplayer.audio.EqualizerManager.instance,
            historyManager = historyManager,
            trackMetaProvider = { id ->
                songs.firstOrNull { it.id == id }?.let { s ->
                    com.auraplayer.data.repository.SyncTrackMeta(
                        id = s.id,
                        title = s.title,
                        artist = s.artist,
                        album = s.album,
                        durationMs = s.duration,
                        source = s.realSourceName.ifBlank { s.source }.ifBlank {
                            if (com.auraplayer.data.repository.LocalMusicMapper.isLocalTrack(s)) "local" else ""
                        }
                    )
                }
            }
        )
    }

    // Historial reactivo (StateFlow) para las smart playlists del Cuaderno de Reglas.
    // Antes se sondeaba cada 2 s; ahora solo se observa mientras la UI está iniciada.
    val historySnapshot by historyManager.history.collectAsStateWithLifecycle()
    val cuadernoInput = remember(
        songs,
        favoritesTrigger,
        historySnapshot,
        offlineRecordsMap,
        condenadosEntries,
        cuadernoPlayerMark.first,
        cuadernoPlayerMark.second,
        currentMedia?.id
    ) {
        val reachedKeys = buildSet {
            historySnapshot.forEach { item ->
                if (item.listenedMs >= 40_000L && item.trackId.isNotBlank()) add(item.trackId)
            }
            val active = currentMedia ?: playerState.currentMedia
            if (cuadernoPlayerMark.first && active != null) {
                add(active.rawTrackId.ifBlank { active.id.toString() })
            }
        }
        CuadernoReglasInput(
            songs = songs,
            favoriteIds = favoritesManager.getFavoriteIds(),
            judgedIds = favoritesManager.getJudgedIds(),
            history = historySnapshot,
            reachedFortyTrackIds = reachedKeys,
            condenados = condenadosEntries,
            offlineRecords = offlineRecordsMap.values.toList(),
            playCountProvider = { id -> playlistManager.getPlayCount(id) }
        )
    }
    val cloudCoordinator = remember {
        com.auraplayer.data.repository.CloudSyncCoordinator(
            remote = com.auraplayer.data.repository.FirestoreCloudSyncRemote(),
            local = cloudLocalStore
        )
    }
    val accountVault = remember {
        com.auraplayer.data.repository.LocalAccountDataVault(context.applicationContext, cloudLocalStore)
    }
    var cloudTick by remember { mutableIntStateOf(0) }
    var cloudSyncRequest by remember { mutableIntStateOf(0) }
    val cloudLocalChanges = remember {
        kotlinx.coroutines.flow.MutableSharedFlow<Unit>(
            extraBufferCapacity = 1,
            onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
        )
    }
    LaunchedEffect(cloudLocalChanges) {
        cloudLocalChanges.collectLatest {
            kotlinx.coroutines.delay(com.auraplayer.data.repository.CloudSyncEvents.LOCAL_CHANGE_DEBOUNCE_MS)
            cloudTick++
        }
    }
    var lastHistoryKey by remember { mutableStateOf<String?>(null) }
    var readyScope by remember { mutableStateOf<String?>(null) }
    val observedProfile = userManager.currentUser
    val isAppInForeground = rememberIsAppInForeground()
    val deviceBrand = remember { android.os.Build.MANUFACTURER.orEmpty().trim() }
    val deviceModel = remember { android.os.Build.MODEL.orEmpty().trim() }

    fun applyAccountGate(
        profile: com.auraplayer.data.repository.UserProfile,
        gate: com.auraplayer.data.repository.AccountGateResult,
        fromCache: Boolean = false
    ) {
        if (userManager.currentUser?.uid != profile.uid) return
        val accountProfile = com.auraplayer.data.repository.AccountProfile(
            uid = profile.uid,
            email = profile.email,
            displayName = profile.name,
            emailVerified = profile.isEmailVerified,
            isCreator = profile.isCreator,
            isGuest = profile.isGuest,
            deviceBrand = deviceBrand,
            deviceModel = deviceModel
        )
        val previous = lockedAccount
        val next = com.auraplayer.data.repository.resolveAccountLock(previous, accountProfile, gate, fromCache)
        if (next == null && previous != null) {
            accountLockStore.clear()
        } else if (next != null && previous?.uid != next.uid) {
            accountLockStore.lock(next.uid, next.email)
        }
        lockedAccount = next
        when {
            gate == com.auraplayer.data.repository.AccountGateResult.DISABLED -> {
                accountGateNotice = if (previous?.uid == profile.uid) "La cuenta sigue inhabilitada." else null
                showAuthDialog = false
                showProfileDialog = false
                showCreatorPanel = false
            }
            gate == com.auraplayer.data.repository.AccountGateResult.ALLOWED && !fromCache -> {
                accountGateNotice = null
                accountGateSettledUid = profile.uid
            }
            gate == com.auraplayer.data.repository.AccountGateResult.UNAVAILABLE -> {
                accountGateNotice = "No se pudo comprobar el estado de la cuenta. Revisa tu conexión e inténtalo de nuevo."
            }
        }
    }

    // Registro en el directorio de usuarios (Firestore) y bloqueo persistente si el
    // Creador Oficial inhabilitó la cuenta. No se cierra la sesión: se conserva solo
    // para poder comprobar en Firestore si la cuenta fue habilitada de nuevo.
    LaunchedEffect(
        observedProfile?.uid,
        observedProfile?.isGuest,
        observedProfile?.isEmailVerified,
        accountCheckTick
    ) {
        val profile = observedProfile
        val activeLock = lockedAccount
        if (profile == null || profile.uid.isBlank()) {
            accountGateInFlight = false
            if (activeLock != null) {
                accountGateNotice = "Inicia sesión con la cuenta inhabilitada para comprobar si ya fue habilitada."
            }
            return@LaunchedEffect
        }
        if (profile.isCreator) {
            if (activeLock != null) {
                accountLockStore.clear()
                lockedAccount = null
            }
            accountGateInFlight = false
            accountGateNotice = null
            accountGateSettledUid = profile.uid
            return@LaunchedEffect
        }
        if (activeLock != null && activeLock.uid != profile.uid) {
            accountGateInFlight = false
            accountGateNotice = "La sesión actual no coincide con la cuenta inhabilitada. " +
                "Vuelve a iniciar sesión con esa cuenta para comprobar su estado."
            return@LaunchedEffect
        }

        accountGateInFlight = true
        val gate = try {
            withContext(Dispatchers.IO) {
                accountDirectory.checkAndRegister(
                    com.auraplayer.data.repository.AccountProfile(
                        uid = profile.uid,
                        email = profile.email,
                        displayName = profile.name,
                        emailVerified = profile.isEmailVerified,
                        isCreator = profile.isCreator,
                        isGuest = profile.isGuest,
                        deviceBrand = deviceBrand,
                        deviceModel = deviceModel
                    )
                )
            }
        } finally {
            accountGateInFlight = false
        }
        if (userManager.currentUser?.uid != profile.uid) return@LaunchedEffect
        applyAccountGate(profile, gate)
        // Fail-closed: no se asienta la sesión salvo ALLOWED confirmado por servidor
        // (o cuenta bloqueada, que se gestiona en su propia pantalla).
    }

    // Escucha en tiempo real users/{uid}: si el Creador inhabilita la cuenta con la
    // app abierta, el bloqueo se aplica de inmediato; si la vuelve a habilitar, la
    // pantalla de bloqueo se libera automáticamente al recibir confirmación del servidor.
    LaunchedEffect(observedProfile?.uid, observedProfile?.isGuest, observedProfile?.isCreator) {
        val profile = observedProfile ?: return@LaunchedEffect
        if (profile.isCreator || profile.uid.isBlank()) return@LaunchedEffect
        accountDirectory.observeStatus(profile.uid).collect { event ->
            applyAccountGate(profile, event.result, event.fromCache)
        }
    }

    // Latido de presencia mientras la app está abierta y en primer plano: el Panel del
    // Creador muestra "En línea ahora" y una última conexión reciente.
    LaunchedEffect(
        observedProfile?.uid,
        observedProfile?.isGuest,
        observedProfile?.isEmailVerified,
        lockedAccount?.uid,
        isAppInForeground
    ) {
        val profile = observedProfile
        if (profile == null || profile.uid.isBlank() ||
            lockedAccount != null || !isAppInForeground
        ) {
            return@LaunchedEffect
        }
        while (isActive) {
            accountDirectory.touchPresence(profile.uid, deviceBrand, deviceModel)
            delay(60_000L)
        }
    }
    val currentScope = com.auraplayer.data.repository.LocalAccountDataVault.scopeKey(
        uid = observedProfile?.uid.orEmpty(),
        isGuest = observedProfile?.isGuest ?: true
    )
    DisposableEffect(Unit) {
        com.auraplayer.data.repository.CloudSyncEvents.onLocalChange = {
            cloudLocalChanges.tryEmit(Unit)
        }
        onDispose {
            com.auraplayer.data.repository.CloudSyncEvents.onLocalChange = null
        }
    }
    // Cambio de ámbito local por cuenta: guarda el snapshot anterior y restaura el nuevo
    // antes de permitir cualquier sincronización con Firestore.
    LaunchedEffect(currentScope) {
        withContext(Dispatchers.IO) { accountVault.switchTo(currentScope) }
        onAccentRestored(playlistManager.getThemeAccent())
        readyScope = currentScope
        val profile = userManager.currentUser
        val profileScope = com.auraplayer.data.repository.LocalAccountDataVault.scopeKey(
            uid = profile?.uid.orEmpty(),
            isGuest = profile?.isGuest ?: true
        )
        if (profile != null && !profile.isGuest && profile.uid.isNotBlank() && profileScope == currentScope) {
            cloudSyncRequest++
        }
    }
    LaunchedEffect(cloudTick, cloudSyncRequest, readyScope, currentScope, lockedAccount?.uid) {
        if (lockedAccount != null) return@LaunchedEffect
        val profile = userManager.currentUser ?: return@LaunchedEffect
        // Invitado anónimo: nunca toca Firestore, todo queda local.
        if (profile.isGuest || profile.uid.isBlank()) return@LaunchedEffect
        val profileScope = com.auraplayer.data.repository.LocalAccountDataVault.scopeKey(profile.uid, profile.isGuest)
        if (readyScope != profileScope || currentScope != profileScope) return@LaunchedEffect
        val result = withContext(Dispatchers.IO) {
            cloudCoordinator.sync(profile.uid, isGuest = false)
        }
        if (currentScope != profileScope) return@LaunchedEffect
        when (result) {
            is com.auraplayer.data.repository.CloudSyncResult.Synced -> {
                com.auraplayer.data.repository.PendingSyncTracker.markSynced()
                userManager.recordCloudSyncTime()
                result.snapshot.settings?.theme?.takeIf {
                    it.isNotBlank() && it != currentAccent
                }?.let { mergedTheme -> onAccentRestored(mergedTheme) }
            }
            is com.auraplayer.data.repository.CloudSyncResult.OfflineFallback -> {
                AppLog.w(TAG, "Sincronización cloud no disponible; usando datos locales")
                com.auraplayer.worker.CloudSyncWorker.enqueue(context)
            }
            is com.auraplayer.data.repository.CloudSyncResult.GuestLocalOnly -> Unit
        }
    }

    // Biblioteca web (reproductor de PC): publica la lista de la música local del teléfono en
    // users/{uid}.webLibrary para que el reproductor web ya tenga las canciones al iniciar sesión.
    val webLibraryUploader = remember { com.auraplayer.data.repository.FirestoreWebLibraryUploader() }
    val webLibrarySongsKey = remember(songs) { songs.size to songs.hashCode() }
    LaunchedEffect(webLibrarySongsKey, cloudSyncRequest, readyScope, currentScope, lockedAccount?.uid) {
        if (lockedAccount != null) return@LaunchedEffect
        val profile = userManager.currentUser ?: return@LaunchedEffect
        if (profile.isGuest || profile.uid.isBlank()) return@LaunchedEffect
        val profileScope = com.auraplayer.data.repository.LocalAccountDataVault.scopeKey(profile.uid, profile.isGuest)
        if (readyScope != profileScope || currentScope != profileScope) return@LaunchedEffect
        val songsSnapshot = songs
        if (songsSnapshot.isEmpty()) return@LaunchedEffect
        delay(1200)
        val uploaded =
            withContext(Dispatchers.IO) {
                webLibraryUploader.syncLocalLibrary(profile.uid, songsSnapshot, localMusicRepository)
            }
        if (uploaded) {
            AppLog.d(TAG, "Biblioteca web actualizada en la cuenta (${songsSnapshot.size} pistas locales)")
        }
    }

    // Historial por pista (fuente, playedAt, listenedMs) para Firestore y la partida Kira vs L.
    LaunchedEffect(currentMedia, isPlaying) {
        if (lockedAccount != null) return@LaunchedEffect
        val media = currentMedia ?: return@LaunchedEffect
        if (!isPlaying) return@LaunchedEffect
        val trackId = media.rawTrackId.ifBlank {
            media.id.toString().ifBlank { media.path }
        }
        if (trackId.isBlank()) return@LaunchedEffect
        val historyKey = "$trackId|${media.title}"
        if (lastHistoryKey != historyKey) {
            historyManager.recordPlayStart(
                trackId = trackId,
                title = media.title,
                artist = media.artist,
                source = media.source.ifBlank { media.realSourceName }.ifBlank { "Local" }
            )
            lastHistoryKey = historyKey
        }
        var lastTick = android.os.SystemClock.elapsedRealtime()
        try {
            while (true) {
                kotlinx.coroutines.delay(1000)
                val now = android.os.SystemClock.elapsedRealtime()
                val delta = (now - lastTick).coerceIn(0L, 10_000L)
                lastTick = now
                if (delta > 0L) historyManager.addListened(trackId, delta)
            }
        } finally {
            val tail = (android.os.SystemClock.elapsedRealtime() - lastTick).coerceIn(0L, 10_000L)
            if (tail > 0L) historyManager.addListened(trackId, tail, forceNotify = true)
        }
    }

    val clipRequests = remember { mutableSetOf<Long>() }
    com.auraplayer.diagnostics.CrashPanel()
    val screen = when {
        showSettingsScreen -> TraceEvent.SETTINGS
        activeVideo != null -> TraceEvent.PLAY
        showVaultScreen || showDownloadsScreen -> TraceEvent.OTHER
        showPlayerScreen -> TraceEvent.PLAYER
        selectedNavTab == 0 -> TraceEvent.LIBRARY
        selectedNavTab == 1 -> TraceEvent.DISCOVER
        selectedNavTab == 2 -> TraceEvent.VIDEOS
        else -> TraceEvent.EQ
    }
    LaunchedEffect(screen) {
        Diagnostics.trail.screen = screen
        Diagnostics.trail.record(screen)
    }

    // In-App Auto Updater (DaVE Updater)
    val updateManager = remember { UpdateManager(context) }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    // El actualizador se comprueba antes del return de la pantalla de bloqueo para que
    // una cuenta inhabilitada también pueda recibir e instalar actualizaciones.
    LaunchedEffect(Unit) {
        globalConfigRefreshTick++
        val info = withContext(Dispatchers.IO) { updateManager.checkForUpdate() }
        if (info != null) {
            updateInfo = info
            showUpdateDialog = true
        }
    }

    DisposableEffect(downloadEngine, updateManager) {
        val updateListener: () -> Unit = {
            scope.launch {
                val info = updateManager.checkForUpdate()
                if (info != null) {
                    updateInfo = info.copy(
                        changelog = "YouTube actualizó su reproductor. Esta nueva versión de DaVE corrige la descarga:\n" + info.changelog
                    )
                    showUpdateDialog = true
                }
            }
        }
        downloadEngine.onUpdateNeeded = updateListener
        onDispose {
            if (downloadEngine.onUpdateNeeded === updateListener) {
                downloadEngine.onUpdateNeeded = null
            }
        }
    }

    // Toque en la notificación de actualización (también con la cuenta bloqueada).
    val pendingUpdate = MainActivity.pendingUpdateInfo
    LaunchedEffect(pendingUpdate) {
        if (pendingUpdate != null) {
            updateInfo = pendingUpdate
            showUpdateDialog = true
            MainActivity.pendingUpdateInfo = null
        }
    }

    // Radar Mágico de Enlaces (Smart Clipboard Sniffer: TikTok & Instagram)
    var detectedClipboardUrl by remember { mutableStateOf<String?>(null) }
    var dismissedClipboardUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var isClipboardTikTok by remember { mutableStateOf(false) }
    var isClipboardInstagram by remember { mutableStateOf(false) }

    val checkClipboardForMediaLinks = remember {
        {
            try {
                val clipManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                if (clipManager?.hasPrimaryClip() == true) {
                    val clip = clipManager.primaryClip
                    if (clip != null && clip.itemCount > 0) {
                        val rawText = clip.getItemAt(0)?.text?.toString()?.trim() ?: ""
                        if (rawText.isNotBlank() && rawText != dismissedClipboardUrl) {
                            val lower = rawText.lowercase()
                            val isTk = lower.contains("tiktok.com") || lower.contains("douyin.com")
                            val isIg = lower.contains("instagram.com") || lower.contains("instagr.am")
                            if (isTk || isIg) {
                                detectedClipboardUrl = rawText
                                isClipboardTikTok = isTk
                                isClipboardInstagram = isIg
                            }
                        }
                    }
                }
            } catch (_: Throwable) {}
        }
    }

    LaunchedEffect(Unit) {
        delay(600)
        checkClipboardForMediaLinks()
    }

    DisposableEffect(context) {
        val componentActivity = context as? ComponentActivity
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = hasAudioLibraryPermission()
                checkClipboardForMediaLinks()
                accountCheckTick++
                globalConfigRefreshTick++
                // v7.5.0: refrescar configuración de bloqueo y decidir si hay que pedir desbloqueo
                val latestLockConfig = appLockStore.config()
                appLockConfig = latestLockConfig
                if (com.auraplayer.util.AppLockLogic.shouldLock(
                        enabled = latestLockConfig.enabled,
                        hasCredential = latestLockConfig.hasCredential,
                        lastBackgroundAt = appLockStore.lastBackgroundAt(),
                        nowMs = System.currentTimeMillis(),
                        timeoutSec = latestLockConfig.timeoutSec
                    )
                ) {
                    isAppLocked = true
                }
                // Al volver del correo/browser, refresca el estado de verificación solo.
                val current = userManager.currentUser
                if (current != null && !current.isGuest && !current.isEmailVerified) {
                    scope.launch {
                        val result = userManager.refreshUser()
                        val verified = result.getOrNull()?.isEmailVerified == true
                        if (verified && !showAuthDialog) {
                            Toast.makeText(
                                context,
                                "Correo verificado correctamente.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            } else if (event == Lifecycle.Event.ON_STOP) {
                // Recordar el momento de salida para el tiempo de espera del bloqueo
                appLockStore.markBackground()
                val curr = currentMedia
                if (curr != null && curr.id > 0L && positionState.longValue > 0L) {
                    outputPositionStore.save(
                        com.auraplayer.util.PlaybackExtras.currentOutputKey(context),
                        curr.id,
                        positionState.longValue
                    )
                }
            }
        }
        componentActivity?.lifecycle?.addObserver(observer)
        onDispose {
            componentActivity?.lifecycle?.removeObserver(observer)
        }
    }

    // Enlace del correo de verificación abierto directamente en la app (App Links):
    // aplica el oobCode con Firebase y actualiza la sesión sin pasos manuales.
    val pendingVerificationCode = MainActivity.pendingEmailVerificationCode
    LaunchedEffect(pendingVerificationCode) {
        val code = pendingVerificationCode ?: return@LaunchedEffect
        MainActivity.pendingEmailVerificationCode = null
        val result = userManager.applyEmailVerificationCode(code)
        result.onSuccess { profile ->
            val message = if (profile != null && profile.isEmailVerified) {
                "Correo verificado correctamente."
            } else {
                "Correo verificado. Inicia sesión para continuar."
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }.onFailure { error ->
            Toast.makeText(
                context,
                error.localizedMessage ?: "No se pudo verificar el correo.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // Cuenta inhabilitada: pantalla de bloqueo no descartable que sustituye toda la
    // interfaz. Solo se libera cuando Firestore confirma que fue habilitada de nuevo.
    val activeLock = lockedAccount
    if (activeLock != null) {
        com.auraplayer.ui.components.AccountLockedScreen(
            accountEmail = activeLock.email.ifBlank { userManager.currentUser?.email.orEmpty() },
            checking = accountGateInFlight,
            notice = accountGateNotice,
            onRetry = {
                if (!accountGateInFlight) {
                    accountGateNotice = null
                    accountGateInFlight = true
                    accountCheckTick++
                }
            },
            onCreatorLogin = { showCreatorUnlockDialog = true }
        )
        if (showCreatorUnlockDialog) {
            com.auraplayer.ui.components.AuthDialog(
                userManager = userManager,
                creatorOnly = true,
                onSuccess = { showCreatorUnlockDialog = false },
                onDismiss = { showCreatorUnlockDialog = false }
            )
        }
        if (showUpdateDialog) {
            updateInfo?.let { info ->
                com.auraplayer.ui.components.UpdateAvailableDialog(
                    updateManager = updateManager,
                    updateInfo = info,
                    onDismiss = { showUpdateDialog = false }
                )
            }
        }
        return
    }

    // Primera comprobación de la sesión: evita mostrar la app antes de saber si la
    // cuenta fue inhabilitada. Si el diálogo de autenticación está abierto se respeta
    // su flujo (verificación de correo) y el bloqueo se aplica en cuanto se cierra.
    val activeProfile = observedProfile
    val verifyingAccount = activeProfile != null &&
        !activeProfile.isGuest &&
        !activeProfile.isCreator &&
        activeProfile.uid.isNotBlank() &&
        !showAuthDialog &&
        accountGateSettledUid != activeProfile.uid
    if (verifyingAccount) {
        com.auraplayer.ui.components.AccountVerifyingScreen(
            notice = accountGateNotice,
            checking = accountGateInFlight,
            onRetry = {
                if (!accountGateInFlight) {
                    accountGateNotice = null
                    accountGateInFlight = true
                    accountCheckTick++
                }
            }
        )
        return
    }

    // Play audio/video files shared or opened from other apps
    val sharedUri = MainActivity.pendingSharedUri
    LaunchedEffect(controller, sharedUri) {
        if (sharedUri == null) return@LaunchedEffect
        val ctrl = controller ?: return@LaunchedEffect
        MainActivity.pendingSharedUri = null
        try {
            val displayName = context.contentResolver.query(sharedUri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            } ?: (sharedUri.lastPathSegment ?: "Archivo compartido")

            val isVideoFile = displayName.endsWith(".mp4", true) ||
                displayName.endsWith(".mkv", true) ||
                displayName.endsWith(".webm", true) ||
                displayName.endsWith(".avi", true) ||
                displayName.endsWith(".3gp", true) ||
                displayName.endsWith(".mov", true) ||
                (context.contentResolver.getType(sharedUri)?.startsWith("video/") == true)

            if (isVideoFile) {
                ctrl.pause()
                activeVideo = MediaModel(
                    id = System.currentTimeMillis(),
                    title = displayName.substringBeforeLast('.'),
                    artist = "Video",
                    album = "Externo",
                    duration = 0L,
                    uri = sharedUri,
                    path = sharedUri.path ?: "",
                    isVideo = true
                )
            } else {
                val sharedItem = MediaItem.Builder()
                    .setUri(sharedUri)
                    .setMediaId("shared_${System.currentTimeMillis()}")
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(displayName.substringBeforeLast('.'))
                            .setArtist("Compartido a DaVE")
                            .build()
                    )
                    .build()
                ctrl.setMediaItem(sharedItem)
                ctrl.prepare()
                ctrl.play()
                selectedNavTab = 0
            }
        } catch (e: Exception) {
            AppLog.e(TAG, "No se pudo reproducir el archivo compartido", e)
            Toast.makeText(context, "No se pudo abrir el archivo compartido", Toast.LENGTH_LONG).show()
        }
    }

    val applyTagOverride: (MediaModel) -> MediaModel = { s ->
        val override = playlistManager.getTagOverride(s.id)
        if (override != null) {
            val customCover = if (override.customCoverPath.isNotBlank()) {
                val f = File(Uri.parse(override.customCoverPath).path ?: "")
                if (f.exists() && f.length() > 0) Uri.parse(override.customCoverPath) else s.artworkUri
            } else s.artworkUri
            s.copy(
                title = override.title.ifBlank { s.title },
                artist = override.artist.ifBlank { s.artist },
                album = override.album.ifBlank { s.album },
                artworkUri = customCover
            )
        } else {
            // Solo buscar carátula persistente si la pista NO tiene ya carátula válida de MediaStore
            if (s.artworkUri == null) {
                val persistentCover = mediaRepository.coverArtManager.getLocalCoverUri(s.id, s.artist, s.title, s.path)
                if (persistentCover != null) {
                    s.copy(artworkUri = persistentCover)
                } else s
            } else s
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            com.auraplayer.worker.UpdateWorker.enqueuePeriodicWork(context)
            scope.launch {
                updateManager.checkForUpdate()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        com.auraplayer.worker.UpdateWorker.enqueuePeriodicWork(context)
    }

    DisposableEffect(downloadEngine) {
        val listener: (OnlineTrack) -> Unit = {
            scope.launch(Dispatchers.IO) {
                try {
                    mediaRepository.rescanDownloadDirectories()
                    val reloadedSongs = mediaRepository.loadAudioFiles().map(applyTagOverride)
                    withContext(Dispatchers.Main) { songs = reloadedSongs }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Diagnostics.trail.record(TraceEvent.FAILED)
                    AppLog.w(TAG, "No se pudo actualizar la biblioteca", e)
                }
            }
        }
        downloadEngine.onDownloadCompleted = listener
        onDispose {
            if (downloadEngine.onDownloadCompleted === listener) {
                downloadEngine.onDownloadCompleted = null
            }
        }
    }

    LaunchedEffect(showPlayerScreen, settingsManager.keepScreenOnInPlayer) {
        val window = (context as? Activity)?.window
        if (showPlayerScreen && settingsManager.keepScreenOnInPlayer) {
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var showAppIntro by remember { mutableStateOf(!com.auraplayer.ui.components.CursedIntroSession.hasPlayed) }
    var showOnboardingTour by remember {
        mutableStateOf(!appPrefs.getBoolean("onboarding_tour_done", false))
    }
    var showWhatsNew by remember { mutableStateOf(false) }
    var whatsNewChecked by remember { mutableStateOf(false) }
    LaunchedEffect(showAppIntro, showOnboardingTour) {
        if (!showAppIntro && !showOnboardingTour && !whatsNewChecked) {
            whatsNewChecked = true
            if (com.auraplayer.util.WhatsNew.shouldShow(
                    com.auraplayer.util.WhatsNew.lastSeen(context),
                    BuildConfig.VERSION_CODE
                )
            ) {
                showWhatsNew = true
            }
        }
    }
    var lastBackPressTime by remember { mutableLongStateOf(0L) }
    // Phase 3: bienvenida de creador (primera sesión del día, solo isCreator == true)
    var showCreatorWelcome by remember { mutableStateOf(false) }
    LaunchedEffect(showAppIntro, userManager.currentUser?.isCreator, userManager.currentUser?.email) {
        val isCreator = userManager.currentUser?.isCreator == true
        if (isCreator && !showAppIntro) {
            val dnPrefs = context.getSharedPreferences("dave_deathnote_session", Context.MODE_PRIVATE)
            val todayKey = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            if (com.auraplayer.ui.deathnote.DeathNoteLogic.shouldShowCreatorWelcome(
                    isCreator = true,
                    lastWelcomeDay = dnPrefs.getString("creator_welcome_day", null),
                    todayKey = todayKey
                )
            ) {
                dnPrefs.edit().putString("creator_welcome_day", todayKey).apply()
                showCreatorWelcome = true
            }
        }
    }

    LaunchedEffect(showAppIntro) {
        if (!showAppIntro && !userManager.isLoggedIn && !hasPromptedStartupAuth) {
            hasPromptedStartupAuth = true
            showAuthDialog = true
        }
    }

    // Global Back Navigation Handler (Cascade return to Main screen / prevent accidental exit)
    BackHandler(enabled = true) {
        when {
            showAppIntro -> {
                showAppIntro = false
                if (!userManager.isLoggedIn && !hasPromptedStartupAuth) {
                    hasPromptedStartupAuth = true
                    showAuthDialog = true
                }
            }
            showPlayerScreen -> {
                showPlayerScreen = false
            }
            showSettingsScreen -> {
                showSettingsScreen = false
            }
            showCreatorPanel -> {
                showCreatorPanel = false
            }
            showCarModeScreen -> {
                showCarModeScreen = false
            }
            showStandByScreen -> {
                showStandByScreen = false
            }
            showAiPlaylistDialog -> {
                showAiPlaylistDialog = false
            }
            showDuplicateCleanerDialog -> {
                showDuplicateCleanerDialog = false
            }
            showBackupRestoreDialog -> {
                showBackupRestoreDialog = false
            }
            showFolderShieldDialog -> {
                showFolderShieldDialog = false
            }
            showInsightsDialog -> {
                showInsightsDialog = false
            }
            showBatchCoversDialog -> {
                showBatchCoversDialog = false
            }
            showKaraokeDjDialog -> {
                showKaraokeDjDialog = false
            }
            showDaveDriveScreen -> {
                showDaveDriveScreen = false
            }
            showZapDialog -> {
                showZapDialog = false
            }
            showMoodWheelDialog -> {
                showMoodWheelDialog = false
            }
            showVideoExtractorDialog -> {
                showVideoExtractorDialog = false
            }
            showPartyLinkDialog -> {
                showPartyLinkDialog = false
            }
            showSleepTimerDialog -> {
                showSleepTimerDialog = false
            }
            showWrappedDialog -> {
                showWrappedDialog = false
            }
            showJukeboxScreen -> {
                showJukeboxScreen = false
            }
            showTournamentDialog -> {
                showTournamentDialog = false
            }
            showRouletteDialog -> {
                showRouletteDialog = false
            }
            showDiagnosticDialog -> {
                showDiagnosticDialog = false
            }
            showAlarmDialog -> {
                showAlarmDialog = false
            }
            showWifiServerDialog -> {
                showWifiServerDialog = false
            }
            showQuizDialog -> {
                showQuizDialog = false
            }
            showAchievementsDialog -> {
                showAchievementsDialog = false
            }
            showBpmDialog -> {
                showBpmDialog = false
            }
            showBinauralDialog -> {
                showBinauralDialog = false
            }
            showTimeCapsuleDialog -> {
                showTimeCapsuleDialog = false
            }
            showBatchCleanerDialog -> {
                showBatchCleanerDialog = false
            }
            showHeadphonesDialog -> {
                showHeadphonesDialog = false
            }
            showAuthDialog -> {
                showAuthDialog = false
            }
            showProfileDialog -> {
                showProfileDialog = false
            }
            showOracleCard -> {
                showOracleCard = false
            }
            activeVideo != null -> {
                activeVideo = null
            }
            showVaultScreen -> {
                showVaultScreen = false
                scope.launch {
                    videos = mediaRepository.loadVideoFiles()
                }
            }
            showUpdateDialog -> {
                showUpdateDialog = false
            }
            selectedNavTab != 0 -> {
                // If in Explorar (1), Videos (2), or Ecualizador (3), return directly to Música (0)
                selectedNavTab = 0
            }
            else -> {
                // Already on the main screen (Tab 0: Música)
                val now = System.currentTimeMillis()
                if (now - lastBackPressTime < 2000L) {
                    (context as? Activity)?.moveTaskToBack(true)
                } else {
                    lastBackPressTime = now
                    Toast.makeText(context, "Presiona de nuevo para salir", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Clave estable de pista: las canciones online ya tienen un id negativo
    // determinista y propio (MediaIdentity), no el antiguo -1 compartido.
    val lyricsTrackKey = remember(
        currentMedia?.id,
        currentMedia?.rawTrackId,
        currentMedia?.title,
        currentMedia?.artist,
        currentMedia?.duration
    ) {
        currentMedia?.let { MediaIdentity.trackKey(it) }.orEmpty()
    }

    // Shake to Skip state & detector
    var isShakeEnabled by remember { mutableStateOf(false) }
    val vibrator = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    val shakeDetector = remember {
        ShakeDetector(context) {
            controller?.seekToNextMediaItem()
            try {
                vibrator?.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
            } catch (e: Exception) {
                AppLog.d(TAG, "No se pudo vibrar al saltar canción por agitado", e)
            }
        }
    }

    DisposableEffect(isShakeEnabled) {
        shakeDetector.isEnabled = isShakeEnabled
        onDispose {
            shakeDetector.stop()
        }
    }

    // Wave Gesture Control (Hand wave over proximity sensor to skip song)
    val waveGestureManager = remember {
        WaveGestureManager(context) {
            controller?.seekToNextMediaItem()
            try {
                vibrator?.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE))
            } catch (e: Exception) {
                AppLog.d(TAG, "No se pudo vibrar al saltar canción por gesto de mano", e)
            }
        }
    }
    var isWaveEnabled by remember { mutableStateOf(waveGestureManager.isEnabled) }

    DisposableEffect(isWaveEnabled) {
        waveGestureManager.isEnabled = isWaveEnabled
        onDispose {
            waveGestureManager.stop()
        }
    }

    // Flip to Pause Gesture (Placing phone face down on surface pauses playback)
    val flipToPauseManager = remember {
        com.auraplayer.audio.FlipToPauseManager(context) {
            val ctrl = controller
            if (ctrl?.isPlaying == true) {
                com.auraplayer.audio.CrossfadeManager.getInstance(context).smoothPause(ctrl)
                try {
                    vibrator?.vibrate(VibrationEffect.createOneShot(70, VibrationEffect.DEFAULT_AMPLITUDE))
                } catch (_: Exception) {}
                Toast.makeText(context, "Pausado al colocar boca abajo", Toast.LENGTH_SHORT).show()
            }
        }
    }

    DisposableEffect(settingsManager.flipToPause) {
        flipToPauseManager.isEnabled = settingsManager.flipToPause
        onDispose {
            flipToPauseManager.stop()
        }
    }

    // Hooks de DJ/logros una sola vez por pista.
    LaunchedEffect(lyricsTrackKey) {
        val song = currentMedia ?: return@LaunchedEffect
        virtualDjManager.announceSong(song)
        achievementManager.recordSongPlayed(song.path.endsWith(".flac", true))
    }

    // El ViewModel único de letras decide si hay que cargar o reutilizar la pista actual.
    LaunchedEffect(lyricsTrackKey, lyricsViewModel) {
        lyricsViewModel.loadSong(currentMedia)
    }

    // Scoped Storage Delete Activity Result Launcher
    var pendingSongToDelete by remember { mutableStateOf<MediaModel?>(null) }

    val deleteMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            pendingSongToDelete?.let { song ->
                scope.launch(Dispatchers.IO) {
                    mediaRepository.cleanupSongCache(song)
                    withContext(Dispatchers.Main) {
                        songs = songs.filter { it.id != song.id }
                        if (currentMedia?.id == song.id) {
                            if (songs.isNotEmpty()) {
                                controller?.seekToNextMediaItem()
                            } else {
                                controller?.stop()
                                currentMedia = null
                            }
                        }
                        controller?.let { ctrl ->
                            for (i in 0 until ctrl.mediaItemCount) {
                                if (ctrl.getMediaItemAt(i).mediaId == song.id.toString()) {
                                    ctrl.removeMediaItem(i)
                                    break
                                }
                            }
                        }
                        Toast.makeText(context, "Canción eliminada del teléfono", Toast.LENGTH_SHORT).show()
                        pendingSongToDelete = null
                    }
                }
            }
        } else {
            Toast.makeText(context, "Eliminación cancelada", Toast.LENGTH_SHORT).show()
            pendingSongToDelete = null
        }
    }

    var pendingVaultVideoToHide by rememberSaveable { mutableStateOf<Pair<String, java.io.File>?>(null) }
    val hideVideoDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pending = pendingVaultVideoToHide
        pendingVaultVideoToHide = null
        if (result.resultCode == Activity.RESULT_OK) {
            Toast.makeText(context, "Video ocultado de la galería y protegido en Bóveda", Toast.LENGTH_SHORT).show()
            scope.launch {
                pending?.let { (path, _) ->
                    try {
                        android.media.MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
                    } catch (e: Exception) { AppLog.d(TAG, "No se pudo reescanear la galería tras ocultar el video", e) }
                }
                videos = mediaRepository.loadVideoFiles()
            }
        } else {
            pending?.first?.let { path ->
                vaultManager.unmarkPathAsHidden(path)
            }
            scope.launch {
                vaultManager.cleanVaultFile(pending?.second)
                videos = mediaRepository.loadVideoFiles()
            }
            Toast.makeText(context, "Cancelado: el video permanece en tu galería", Toast.LENGTH_SHORT).show()
        }
    }

    val handleDeleteSong: (MediaModel) -> Unit = { song ->
        val removeSongFromPlayer = {
            if (currentMedia?.id == song.id) {
                val remainingCount = songs.count { it.id != song.id }
                if (remainingCount > 0) {
                    controller?.seekToNextMediaItem()
                } else {
                    controller?.stop()
                    currentMedia = null
                }
            }
            controller?.let { ctrl ->
                for (i in 0 until ctrl.mediaItemCount) {
                    if (ctrl.getMediaItemAt(i).mediaId == song.id.toString()) {
                        ctrl.removeMediaItem(i)
                        break
                    }
                }
            }
        }
        scope.launch {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (Environment.isExternalStorageManager()) {
                    // Full access granted: direct file deletion
                    val success = mediaRepository.deleteAudioFile(song)
                    if (success) {
                        songs = songs.filter { it.id != song.id }
                        removeSongFromPlayer()
                        Toast.makeText(context, "Canción eliminada del teléfono", Toast.LENGTH_SHORT).show()
                    } else {
                        // Fallback to Scoped Storage system dialog
                        try {
                            pendingSongToDelete = song
                            val pendingIntent = MediaStore.createDeleteRequest(
                                context.contentResolver,
                                listOf(song.uri)
                            )
                            deleteMediaLauncher.launch(
                                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                            )
                        } catch (e: Exception) {
                            Toast.makeText(context, "No se pudo eliminar el archivo", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    // Standard Scoped Storage delete request dialog
                    try {
                        pendingSongToDelete = song
                        val pendingIntent = MediaStore.createDeleteRequest(
                            context.contentResolver,
                            listOf(song.uri)
                        )
                        deleteMediaLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        )
                    } catch (e: Exception) {
                        AppLog.w(TAG, "No se pudo abrir el diálogo del sistema para borrar, usando borrado directo", e)
                        val success = mediaRepository.deleteAudioFile(song)
                        if (success) {
                            songs = songs.filter { it.id != song.id }
                            removeSongFromPlayer()
                            Toast.makeText(context, "Canción eliminada del teléfono", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Error al eliminar: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
                try {
                    val rows = context.contentResolver.delete(song.uri, null, null)
                    if (rows > 0) {
                        mediaRepository.cleanupSongCache(song)
                        songs = songs.filter { it.id != song.id }
                        removeSongFromPlayer()
                        Toast.makeText(context, "Canción eliminada del teléfono", Toast.LENGTH_SHORT).show()
                    }
                } catch (securityEx: SecurityException) {
                    if (securityEx is RecoverableSecurityException) {
                        pendingSongToDelete = song
                        deleteMediaLauncher.launch(
                            IntentSenderRequest.Builder(securityEx.userAction.actionIntent.intentSender).build()
                        )
                    }
                }
            } else {
                val success = mediaRepository.deleteAudioFile(song)
                if (success) {
                    songs = songs.filter { it.id != song.id }
                    removeSongFromPlayer()
                    Toast.makeText(context, "Canción eliminada del teléfono", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "No se pudo eliminar el archivo", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Connect to Media3 PlaybackService
    DisposableEffect(Unit) {
        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        var controllerDisposed = false

        controllerFuture.addListener({
            if (controllerDisposed) {
                runCatching { controllerFuture.get().release() }
                return@addListener
            }
            val mediaCtrl = controllerFuture.get()
            controller = mediaCtrl
            // Sincroniza la UI con la velocidad real del reproductor (evita mostrar 1.0x
            // cuando un efecto o el servicio ya cambiaron los PlaybackParameters).
            runCatching { mediaCtrl.playbackParameters }.getOrNull()?.let { params ->
                playbackSpeed = params.speed
                playbackPitch = params.pitch
            }

            mediaCtrl.addListener(object : Player.Listener {
                override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                    playbackSpeed = playbackParameters.speed
                    playbackPitch = playbackParameters.pitch
                }

                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                    if (!playing && sleepTimerManager.state.value.sleepTimerEndOfTrack) {
                        val dur = mediaCtrl.duration
                        val pos = mediaCtrl.currentPosition
                        if (dur > 0L && pos >= dur - 600L) {
                            sleepTimerManager.onTrackEnded()
                        }
                    }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) {
                        sleepTimerManager.onTrackEnded()
                    } else if (playbackState == Player.STATE_READY &&
                        sleepTimerManager.state.value.sleepTimerEndOfTrack &&
                        !mediaCtrl.isPlaying
                    ) {
                        val endDur = mediaCtrl.duration
                        val endPos = mediaCtrl.currentPosition
                        if (endDur > 0L && endPos >= endDur - 600L) {
                            sleepTimerManager.onTrackEnded()
                        }
                    }
                    val d = mediaCtrl.duration
                    if (d > 0L) {
                        durationMs = d
                    } else {
                        currentMedia?.duration?.let { if (it > 0L) durationMs = it }
                    }
                }

                override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                        sleepTimerManager.onTrackEnded()
                    }
                    val mediaId = MediaIdentity.parseId(item?.mediaId)
                    if (mediaId != null && mediaId > 0L) {
                        val found = songs.find { it.id == mediaId }
                        if (found != null) {
                            currentMedia = found
                            durationMs = found.duration
                        }
                    } else if (item != null) {
                        val meta = item.mediaMetadata
                        val extras = meta.extras
                        val extraDuration = extras?.getLong("duration_ms", 0L) ?: 0L
                        val fallbackDuration = if (extraDuration > 0L) extraDuration else (currentMedia?.takeIf { it.id < 0L }?.duration ?: 0L)
                        val mediaUriStr = item.localConfiguration?.uri?.toString() ?: ""
                        val title = meta.title?.toString() ?: "Canción"
                        val artist = meta.artist?.toString() ?: "Artista"
                        val rawTrackId = extras?.getString("raw_track_id") ?: ""
                        val source = extras?.getString("source") ?: ""
                        val realSourceName = extras?.getString("real_source_name") ?: ""
                        val streamUrl = extras?.getString("stream_url") ?: mediaUriStr
                        val existingOnlineId = extras
                            ?.takeIf { it.containsKey("online_id") }
                            ?.getLong("online_id")
                            ?.takeIf { it < 0L }
                        val resolvedId = existingOnlineId
                            ?: mediaId?.takeIf { it < 0L }
                            ?: MediaIdentity.onlineId(
                                source = source,
                                realSourceName = realSourceName,
                                rawTrackId = rawTrackId,
                                streamUrl = streamUrl,
                                title = title,
                                artist = artist,
                                durationMs = fallbackDuration
                            )
                        currentMedia = MediaModel(
                            id = resolvedId,
                            title = title,
                            artist = artist,
                            album = meta.albumTitle?.toString() ?: "Online",
                            duration = fallbackDuration,
                            uri = item.localConfiguration?.uri ?: Uri.EMPTY,
                            path = mediaUriStr,
                            artworkUri = meta.artworkUri,
                            source = source,
                            realSourceName = realSourceName,
                            bitrateKbps = extras?.getInt("bitrate_kbps", 0) ?: 0,
                            audioFormat = extras?.getString("audio_format") ?: "",
                            isPreview = extras?.getBoolean("is_preview", false) ?: false,
                            isDownloadable = extras?.getBoolean("is_downloadable", true) ?: true,
                            rawTrackId = rawTrackId,
                            streamUrl = streamUrl
                        )
                        if (fallbackDuration > 0L) {
                            durationMs = fallbackDuration
                        }
                    }
                    currentMedia?.let { cm ->
                        tubeAmpManager.detectAndApplyAutoEq(cm.title, cm.artist, cm.album)
                    }
                }

                override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                    queueVersion++
                }

                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    AppLog.e(TAG, "Error de reproducción de la pista actual", error)
                    val media = currentMedia
                    if (media != null && media.id < 0L) {
                        // Attempt automatic stream self-healing before failing
                        scope.launch(Dispatchers.IO) {
                            val candidateTrack = com.auraplayer.data.model.OnlineTrack(
                                id = media.path,
                                title = media.title,
                                artist = media.artist,
                                album = media.album,
                                durationSec = (media.duration / 1000).toInt(),
                                audioUrl = media.path,
                                coverUrl = media.artworkUri?.toString() ?: "",
                                source = "Online"
                            )
                            val resolvedUrl = searchService.resolveValidAudioUrl(candidateTrack)
                            val freshUrl = if (resolvedUrl.isNotBlank() && resolvedUrl != media.path) {
                                resolvedUrl
                            } else {
                                searchService.fetchFreshDeezerPreview(media.artist, media.title)
                            }
                            if (!freshUrl.isNullOrBlank() && freshUrl != media.path) {
                                withContext(Dispatchers.Main) {
                                    currentMedia = media.copy(uri = Uri.parse(freshUrl), path = freshUrl)
                                    val retryExtras = android.os.Bundle().apply {
                                        putLong("duration_ms", media.duration)
                                        putString("source", media.source)
                                        putString("real_source_name", media.realSourceName)
                                        putInt("bitrate_kbps", media.bitrateKbps)
                                        putString("audio_format", media.audioFormat)
                                        putBoolean("is_preview", media.isPreview)
                                        putBoolean("is_downloadable", media.isDownloadable)
                                        putString("raw_track_id", media.rawTrackId)
                                        putString("stream_url", freshUrl)
                                        putLong("online_id", media.id)
                                    }
                                    val retryItem = MediaItem.Builder()
                                        .setUri(freshUrl)
                                        .setMediaId(MediaIdentity.mediaItemId(media.id))
                                        .setMediaMetadata(
                                            MediaMetadata.Builder()
                                                .setTitle(media.title)
                                                .setArtist(media.artist)
                                                .setAlbumTitle(media.album)
                                                .setArtworkUri(media.artworkUri)
                                                .setExtras(retryExtras)
                                                .build()
                                        )
                                        .build()
                                    controller?.run {
                                        val idx = currentMediaItemIndex
                                        if (idx in 0 until mediaItemCount) {
                                            replaceMediaItem(idx, retryItem)
                                        } else {
                                            setMediaItem(retryItem)
                                        }
                                        prepare()
                                        play()
                                    }
                                }
                                return@launch
                            }
                            withContext(Dispatchers.Main) {
                                com.auraplayer.ui.deathnote.RyukFailureSignal.trigger()
                                Toast.makeText(context, "No se pudo reproducir este audio. Intenta con otra canción.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } else {
                        if (controller?.hasNextMediaItem() == true) {
                            controller?.seekToNextMediaItem()
                            controller?.prepare()
                            controller?.play()
                        } else {
                            com.auraplayer.ui.deathnote.RyukFailureSignal.trigger()
                            Toast.makeText(context, "Error al reproducir audio o archivo no disponible.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            })
        }, MoreExecutors.directExecutor())

        onDispose {
            controllerDisposed = true
            if (MainActivity.activeController == controller) {
                MainActivity.activeController = null
            }
            val ctrl = controller
            controller = null
            runCatching { ctrl?.release() }
            if (!controllerFuture.isDone) {
                runCatching { controllerFuture.cancel(true) }
            }
        }
    }

    // Position update loop
    LaunchedEffect(isPlaying, currentMedia) {
        var lastStatsTime = System.currentTimeMillis()
        var lastResumeSaveMs = 0L
        var pendingStatsSeconds = 0
        val statsArtist = currentMedia?.artist ?: "Desconocido"
        try {
            while (isActive && isPlaying) {
                controller?.let {
                    positionState.longValue = it.currentPosition
                    val d = it.duration
                    if (d > 0L) {
                        durationMs = d
                    } else if (durationMs <= 0L) {
                        currentMedia?.duration?.let { if (it > 0L) durationMs = it }
                    }
                    sleepTimerManager.onPlaybackProgress(positionState.longValue, durationMs)
                    if (positionState.longValue < 800L && durationMs > 20_000L && silenceTrimmerManager.isEnabled) {
                        val trimStart = silenceTrimmerManager.getTrimmedStartPositionMs(durationMs)
                        if (trimStart > 0L) {
                            it.seekTo(trimStart)
                        }
                    }
                }
                val now = System.currentTimeMillis()
                if (now - lastResumeSaveMs >= 5000L) {
                    lastResumeSaveMs = now
                    saveResumePosition()
                }
                if (now - lastStatsTime >= 1000L) {
                    val elapsedSecs = ((now - lastStatsTime) / 1000L).toInt()
                    lastStatsTime += elapsedSecs * 1000L
                    pendingStatsSeconds += elapsedSecs
                    if (com.auraplayer.audio.PlaybackPerformanceLogic.shouldFlushStats(pendingStatsSeconds)) {
                        statsManager.recordListeningTime(statsArtist, pendingStatsSeconds)
                        pendingStatsSeconds = 0
                    }
                }
                delay(400)
            }
        } finally {
            if (pendingStatsSeconds > 0) {
                statsManager.recordListeningTime(statsArtist, pendingStatsSeconds)
            }
        }
    }

    // Load media files once permission is granted (or SAF tracks exist) and auto-fetch cover art
    LaunchedEffect(hasPermission, safOnlyMode, safRevision) {
        val canLoadLibrary = hasPermission || safOnlyMode || localMusicRepository.hasSafUris()
        if (!canLoadLibrary) {
            // Sin permiso ni SAF no hay carga pendiente: no dejar atajos/enlaces en espera infinita.
            libraryLoaded = true
            return@LaunchedEffect
        }
        isLoading = true
        val (mappedSongs, mappedVideos) = withContext(Dispatchers.IO) {
            val rawSongs = mediaRepository.loadAudioFiles()
            val processedSongs = rawSongs.map(applyTagOverride)
            val rawVideos = mediaRepository.loadVideoFiles()
            processedSongs to rawVideos
        }
        songs = mappedSongs
        videos = mappedVideos
        isLoading = false
        libraryLoaded = true

        // Sincronización proactiva y extracción de carátulas en segundo plano (diferida para proteger fluidez de arranque)
        scope.launch(Dispatchers.IO) {
            try {
                delay(3500)
                val missing = songs.filter { it.artworkUri == null }
                if (missing.isNotEmpty()) {
                    var anySaved = false
                    missing.take(10).forEach { song ->
                        try {
                            val saved = mediaRepository.coverArtManager.autoFetchAndSaveCover(song)
                            if (saved != null) anySaved = true
                        } catch (_: Throwable) {}
                    }
                    if (anySaved) {
                        val reloaded = mediaRepository.loadAudioFiles()
                        val reloadedSongs = reloaded.map(applyTagOverride)
                        withContext(Dispatchers.Main) {
                            songs = reloadedSongs
                        }
                    }
                }
            } catch (t: Throwable) {
                AppLog.e(TAG, "Error seguro en sincronización de carátulas", t)
            }
        }
    }

    // Auto-rescan download folders when app returns to foreground (e.g. after downloading songs with Snaptube or browser)
    DisposableEffect(hasPermission, safOnlyMode, safRevision) {
        MainActivity.onResumeCallback = {
            if (hasPermission || safOnlyMode || localMusicRepository.hasSafUris()) {
                scope.launch(Dispatchers.IO) {
                    mediaRepository.rescanDownloadDirectories()
                    val freshSongs = mediaRepository.loadAudioFiles()
                    if (freshSongs.size != songs.size || (freshSongs.isNotEmpty() && songs.isNotEmpty() && freshSongs.first().id != songs.first().id)) {
                        val mapped = freshSongs.map(applyTagOverride)
                        withContext(Dispatchers.Main) {
                            songs = mapped
                        }
                    }
                }
            }
        }
        onDispose {
            MainActivity.onResumeCallback = null
        }
    }

    val handleRefreshLibrary: () -> Unit = {
        scope.launch {
            isLoading = true
            val (freshMapped, count) = withContext(Dispatchers.IO) {
                mediaRepository.rescanDownloadDirectories()
                kotlinx.coroutines.delay(200)
                val fresh = mediaRepository.loadAudioFiles()
                fresh.map(applyTagOverride) to fresh.size
            }
            songs = freshMapped
            isLoading = false
            Toast.makeText(context, "Biblioteca actualizada: $count canciones", Toast.LENGTH_SHORT).show()
        }
    }

    val handleShuffleAll: (List<com.auraplayer.data.model.MediaModel>) -> Unit = { listToShuffle ->
        if (listToShuffle.isNotEmpty()) {
            com.auraplayer.util.PlaybackContextStore.clear(context)
            val shuffled = listToShuffle.shuffled()
            currentMedia = shuffled.first()
            controller?.run {
                val mediaItemList = shuffled.map { s ->
                    androidx.media3.common.MediaItem.Builder()
                        .setUri(s.uri)
                        .setMediaId(s.id.toString())
                        .setMediaMetadata(
                            androidx.media3.common.MediaMetadata.Builder()
                                .setTitle(s.title)
                                .setArtist(s.artist)
                                .setAlbumTitle(s.album)
                                .setArtworkUri(s.artworkUri)
                                .build()
                        )
                        .build()
                }
                setMediaItems(mediaItemList, 0, 0L)
                prepare()
                play()
            }
            Toast.makeText(context, "Mezclando ${shuffled.size} canciones", Toast.LENGTH_SHORT).show()
        }
    }

    val handlePlayQueue: (List<MediaModel>, Boolean) -> Unit = { listToPlay, shuffle ->
        if (listToPlay.isNotEmpty()) {
            com.auraplayer.util.PlaybackContextStore.clear(context)
            val ordered = if (shuffle) listToPlay.shuffled() else listToPlay
            currentMedia = ordered.first()
            controller?.run {
                val mediaItemList = ordered.map { s ->
                    MediaItem.Builder()
                        .setUri(s.uri)
                        .setMediaId(s.id.toString())
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(s.title)
                                .setArtist(s.artist)
                                .setAlbumTitle(s.album)
                                .setArtworkUri(s.artworkUri)
                                .build()
                        )
                        .build()
                }
                setMediaItems(mediaItemList, 0, 0L)
                prepare()
                play()
            }
            val msg = if (shuffle) "Mezclando ${ordered.size} canciones" else "▶ ${ordered.size} canciones en cola"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    // v7.5.0: auto-descarga de favoritos (si la pista procede de una fuente online conocida)
    val maybeAutoDownloadFavorite: (MediaModel, Boolean) -> Unit = { model, isNowFavorite ->
        val smart = SettingsManager.getInstance(context)
        if (smart.autoDownloadFavorites && isNowFavorite) {
            val registryTrack = downloadEngine.trackRegistry.value[model.rawTrackId]
                ?: downloadEngine.trackRegistry.value[model.id.toString()]
            val localPathExists = model.path.isNotBlank() && java.io.File(model.path).exists()
            val alreadyDownloaded = registryTrack?.let {
                !downloadEngine.resolveLocalUri(it).isNullOrBlank()
            } ?: model.isDownloadable.not() || localPathExists
            if (registryTrack != null && com.auraplayer.util.DownloadSmartRules.shouldAutoDownloadFavorite(
                    enabled = smart.autoDownloadFavorites,
                    isFavorite = isNowFavorite,
                    alreadyDownloaded = alreadyDownloaded,
                    isLocalFile = localPathExists
                )
            ) {
                scope.launch(Dispatchers.IO) {
                    val queued = downloadEngine.enqueueDownload(registryTrack)
                    if (queued) {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(
                                context,
                                "Favorito añadido a descargas: ${registryTrack.title}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }
        }
    }

    // Atajos del launcher (mantener pulsado el icono de la app)
    var searchFocusRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(MainActivity.pendingShortcut, libraryLoaded, songs) {
        val sc = MainActivity.pendingShortcut ?: return@LaunchedEffect
        // En arranque en frío "shuffle" debe esperar a que termine la carga de la biblioteca.
        if (sc == "shuffle" && !libraryLoaded) return@LaunchedEffect
        AppLog.d(TAG, "Procesando atajo del launcher: $sc")
        MainActivity.pendingShortcut = null
        when (sc) {
            "shuffle" -> {
                selectedNavTab = 0
                if (songs.isNotEmpty()) {
                    handleShuffleAll(songs)
                } else {
                    Toast.makeText(context, "Tu biblioteca aún está vacía", Toast.LENGTH_SHORT).show()
                }
            }
            "search" -> {
                selectedNavTab = 0
                searchFocusRequest++
            }
            "downloads" -> showDownloadsScreen = true
            "vault" -> showVaultScreen = true
        }
    }

    // "Continuar escuchando" en playlists y álbumes: retoma lista + posición guardadas.
    val handleContinueContext: (List<MediaModel>, Int, Long) -> Unit = { list, startIndex, posMs ->
        if (list.isNotEmpty()) {
            val idx = startIndex.coerceIn(0, list.lastIndex)
            val song = list[idx]
            currentMedia = song
            controller?.run {
                val mediaItemList = list.map { s ->
                    MediaItem.Builder()
                        .setUri(s.uri)
                        .setMediaId(s.id.toString())
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(s.title)
                                .setArtist(s.artist)
                                .setAlbumTitle(s.album)
                                .setArtworkUri(s.artworkUri)
                                .build()
                        )
                        .build()
                }
                setMediaItems(mediaItemList, idx, posMs.coerceAtLeast(0L))
                prepare()
                play()
            }
        }
    }

    val releasesUrl = "https://github.com/davidchaparro780-wq/D4ve/releases/latest"
    val openReleasesPage: () -> Unit = {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(releasesUrl)))
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo abrir la página de releases", e)
        }
    }
    val runUpdateFromGate: () -> Unit = {
        scope.launch {
            val info = withContext(Dispatchers.IO) { updateManager.checkForUpdate() }
            if (info != null) {
                updateInfo = info
                showUpdateDialog = true
            } else {
                openReleasesPage()
            }
        }
    }

    val versionGateBlocked = GlobalConfigLogic.isVersionBlocked(globalConfig, BuildConfig.VERSION_CODE)
    val maintenanceBlocked = GlobalConfigLogic.isMaintenanceBlocked(globalConfig, isVerifiedCreator)
    if (versionGateBlocked) {
        com.auraplayer.ui.components.GlobalVersionGateDialog(
            config = globalConfig,
            currentVersionCode = BuildConfig.VERSION_CODE,
            onUpdateNow = runUpdateFromGate,
            onOpenReleases = openReleasesPage
        )
    } else if (maintenanceBlocked) {
        com.auraplayer.ui.components.GlobalMaintenanceDialog(
            config = globalConfig,
            onRetry = { globalConfigRefreshTick++ }
        )
    }

    val localLibraryAvailable = hasPermission || safOnlyMode || localMusicRepository.hasSafUris()
    if (!localLibraryAvailable) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.layout.Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Text(
                    text = "DaVE necesita permiso para explorar tu música local.",
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = "El permiso de audio solo se usa para leer título, artista, álbum, duración y carátula de tus archivos mp3, flac, m4a, ogg y wav. Si prefieres no concederlo, puedes seleccionar archivos concretos con el selector del sistema (SAF).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 18.dp)
                )
                Button(
                    onClick = {
                        permissionLauncher.launch(arrayOf(audioLibraryPermission))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Conceder Acceso", color = Color.White)
                }
                androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { launchLocalSafPicker() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) {
                    Text("Añadir archivos locales (SAF)", color = Color.White)
                }
            }
        }
        return
    }

    LaunchedEffect(activeVideo) {
        if (activeVideo != null) {
            controller?.pause()
        }
    }

    // Sleep Timer Dialog
    if (showSleepTimerDialog) {
        SleepTimerDialog(
            sleepTimerManager = sleepTimerManager,
            onDismiss = { showSleepTimerDialog = false },
            onFinish = {
                controller?.pause()
            },
            isMysterious = com.auraplayer.ui.theme.isMysteriousAccent(currentAccent)
        )
    }

    // DaVE Wrapped Dialog (Personal Music Stats)
    if (showWrappedDialog) {
        DaveWrappedDialog(
            playlistManager = playlistManager,
            allSongs = songs,
            onDismiss = { showWrappedDialog = false }
        )
    }

    // Music Roulette Dialog
    if (showRouletteDialog) {
        com.auraplayer.ui.components.MusicRouletteDialog(
            songs = songs,
            onSongSelected = { song ->
                controller?.let { c ->
                    val idx = songs.indexOfFirst { it.id == song.id }
                    if (idx >= 0) {
                        c.seekTo(idx, 0L)
                        c.play()
                    }
                }
            },
            onDismiss = { showRouletteDialog = false }
        )
    }

    // Library Diagnostic Dialog
    if (showDiagnosticDialog) {
        com.auraplayer.ui.components.LibraryDiagnosticDialog(
            songs = songs,
            onDeleteFiles = { toDelete ->
                toDelete.forEach { handleDeleteSong(it) }
                Toast.makeText(context, "${toDelete.size} archivos limpiados", Toast.LENGTH_SHORT).show()
            },
            onCleanTitles = { dirtyList ->
                val cleanedMap = mutableMapOf<Long, Pair<String, String>>()
                dirtyList.forEach { (song, cleaned) ->
                    val newArtist = cleaned.artist ?: song.artist
                    playlistManager.saveTagOverride(
                        songId = song.id,
                        title = cleaned.title,
                        artist = newArtist,
                        album = song.album,
                        customCoverPath = song.artworkUri?.toString() ?: ""
                    )
                    cleanedMap[song.id] = Pair(cleaned.title, newArtist)
                }
                songs = songs.map { s ->
                    val upd = cleanedMap[s.id]
                    if (upd != null) s.copy(title = upd.first, artist = upd.second) else s
                }
                Toast.makeText(context, "${dirtyList.size} títulos limpiados con 1 toque", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showDiagnosticDialog = false }
        )
    }

    // Gentle Music Alarm Dialog
    if (showAlarmDialog) {
        com.auraplayer.ui.components.AlarmSetupDialog(
            alarmManager = alarmManager,
            onDismiss = { showAlarmDialog = false }
        )
    }

    // WiFi Remote Control Dialog
    if (showWifiServerDialog) {
        com.auraplayer.ui.components.WifiServerDialog(
            wifiServer = wifiServer,
            onStopServer = {
                wifiServer.stop()
                isWifiServerRunning = false
                showWifiServerDialog = false
                Toast.makeText(context, "Servidor WiFi apagado", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showWifiServerDialog = false }
        )
    }

    // DaVE Music Quiz Dialog
    if (showQuizDialog) {
        com.auraplayer.ui.components.MusicQuizDialog(
            songs = songs,
            achievementManager = achievementManager,
            onPlaySnippet = { song, startMs ->
                controller?.let { c ->
                    val idx = songs.indexOfFirst { it.id == song.id }
                    if (idx >= 0) {
                        c.seekTo(idx, startMs)
                        c.play()
                    }
                }
            },
            onStopSnippet = { controller?.pause() },
            onDismiss = { showQuizDialog = false }
        )
    }

    // Achievements & Listener Level Dialog
    if (showAchievementsDialog) {
        com.auraplayer.ui.components.AchievementsDialog(
            achievementManager = achievementManager,
            onDismiss = { showAchievementsDialog = false }
        )
    }

    // BPM Workout Playlists Dialog
    if (showBpmDialog) {
        com.auraplayer.ui.components.BpmWorkoutDialog(
            songs = songs,
            onPlayPlaylist = { workoutSongs ->
                controller?.let { c ->
                    val first = workoutSongs.firstOrNull() ?: return@let
                    val idx = songs.indexOfFirst { it.id == first.id }
                    if (idx >= 0) {
                        c.seekTo(idx, 0L)
                        c.play()
                    }
                }
            },
            onDismiss = { showBpmDialog = false }
        )
    }

    // Binaural Beats & Sleep Synthesizer Dialog
    if (showBinauralDialog) {
        com.auraplayer.ui.components.BinauralNoiseDialog(
            onDismiss = { showBinauralDialog = false }
        )
    }

    // Music Time Capsule Dialog
    if (showTimeCapsuleDialog) {
        com.auraplayer.ui.components.TimeCapsuleDialog(
            songs = songs,
            onDismiss = { showTimeCapsuleDialog = false }
        )
    }

    // Smart Batch Metadata Cleaner Dialog
    if (showBatchCleanerDialog) {
        com.auraplayer.ui.components.BatchMetadataDialog(
            songs = songs,
            onDismiss = { showBatchCleanerDialog = false }
        )
    }

    // DaVE AI Playlists Dialog
    if (showAiPlaylistDialog) {
        com.auraplayer.ui.components.AiPlaylistDialog(
            allSongs = songs,
            onDismiss = { showAiPlaylistDialog = false },
            onPlaylistCreated = { name, selectedSongs ->
                val newPl = playlistManager.createPlaylist(name)
                selectedSongs.forEach { song ->
                    playlistManager.addSongToPlaylist(newPl.id, song.id)
                }
                Toast.makeText(context, "Playlist '${name}' creada con ${selectedSongs.size} canciones", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Duplicate Audio Cleaner Dialog
    if (showDuplicateCleanerDialog) {
        com.auraplayer.ui.components.DuplicateCleanerDialog(
            allSongs = songs,
            onDismiss = { showDuplicateCleanerDialog = false },
            onDeleteDuplicates = { duplicates ->
                duplicates.forEach { song ->
                    handleDeleteSong(song)
                }
                Toast.makeText(context, "Se limpiaron ${duplicates.size} archivos duplicados", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Full Backup & Restore Dialog (.davebackup JSON)
    if (showBackupRestoreDialog) {
        com.auraplayer.ui.components.BackupRestoreDialog(
            playlistManager = playlistManager,
            onDismiss = { showBackupRestoreDialog = false },
            onRestored = {
                Toast.makeText(context, "Copia restaurada exitosamente", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Mis Audífonos & Audio Hub Dialog
    if (showHeadphonesDialog) {
        com.auraplayer.ui.components.HeadphonesDialog(
            headphoneManager = headphoneManager,
            onDismiss = { showHeadphonesDialog = false }
        )
    }

    // Iniciar Sesión / Crear Cuenta con Correo Dialog
    if (showAuthDialog) {
        com.auraplayer.ui.components.AuthDialog(
            userManager = userManager,
            onSuccess = { showAuthDialog = false },
            onDismiss = { showAuthDialog = false }
        )
    }

    // Perfil de Usuario DaVE VIP Dialog
    if (showProfileDialog) {
        com.auraplayer.ui.components.UserProfileDialog(
            userManager = userManager,
            favoritesManager = favoritesManager,
            playlistManager = playlistManager,
            totalPlaysCount = achievementManager.songsPlayed,
            onOpenCreatorPanel = if (userManager.currentUser?.isCreator == true) {
                { showCreatorPanel = true }
            } else null,
            onSyncNow = {
                val profile = userManager.currentUser
                if (profile == null || profile.isGuest || profile.uid.isBlank()) {
                    com.auraplayer.data.repository.CloudSyncResult.GuestLocalOnly(cloudLocalStore.readLocal())
                } else {
                    val profileScope = com.auraplayer.data.repository.LocalAccountDataVault.scopeKey(profile.uid, profile.isGuest)
                    if (readyScope != profileScope || currentScope != profileScope) {
                        com.auraplayer.data.repository.CloudSyncResult.OfflineFallback(
                            snapshot = cloudLocalStore.readLocal(),
                            message = "Cambiando de cuenta. Intenta de nuevo en un momento."
                        )
                    } else {
                        val result = withContext(Dispatchers.IO) {
                            cloudCoordinator.sync(profile.uid, isGuest = false)
                        }
                        when (result) {
                            is com.auraplayer.data.repository.CloudSyncResult.Synced -> {
                                com.auraplayer.data.repository.PendingSyncTracker.markSynced()
                                userManager.recordCloudSyncTime()
                                result.snapshot.settings?.theme?.takeIf {
                                    it.isNotBlank() && it != currentAccent
                                }?.let { mergedTheme -> onAccentRestored(mergedTheme) }
                            }
                            is com.auraplayer.data.repository.CloudSyncResult.OfflineFallback -> {
                                com.auraplayer.worker.CloudSyncWorker.enqueue(context)
                            }
                            is com.auraplayer.data.repository.CloudSyncResult.GuestLocalOnly -> Unit
                        }
                        result
                    }
                }
            },
            onDeleteAccount = { password ->
                val profile = userManager.currentUser
                if (profile == null) {
                    Result.failure(IllegalStateException("No hay sesión activa"))
                } else {
                    val deletedScope = com.auraplayer.data.repository.LocalAccountDataVault.scopeKey(
                        profile.uid,
                        profile.isGuest
                    )
                    val result = userManager.deleteAccount(password)
                    if (result.isSuccess) {
                        runCatching { accountVault.deleteScope(deletedScope) }
                    }
                    result
                }
            },
            onDismiss = { showProfileDialog = false }
        )
    }

    // Panel del Creador: visible exclusivamente para la cuenta verificada del creador.
    if (showCreatorPanel && userManager.currentUser?.isCreator == true) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showCreatorPanel = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            com.auraplayer.ui.screens.CreatorPanelScreen(
                userManager = userManager,
                accountDirectory = accountDirectory,
                onDismiss = { showCreatorPanel = false },
                onToggleSource = { source, enabled ->
                    if (playerViewModel != null) playerViewModel.setSourceEnabled(source, enabled)
                    else com.auraplayer.data.repository.SourceChainConfig.setEnabled(source, enabled)
                },
                onClearYouTubeCooldown = {
                    if (playerViewModel != null) playerViewModel.clearCooldown()
                    else com.auraplayer.data.repository.SourceChainConfig.clearYouTubeCooldowns()
                },
                onClearAllCooldowns = {
                    if (playerViewModel != null) playerViewModel.clearAllCooldowns()
                    else com.auraplayer.data.repository.SourceChainConfig.clearAllCooldowns()
                },
                onCooldownTick = {
                    playerViewModel?.refreshSourceState()
                }
            )
        }
    }

    // Folder Shield & Filtro de Mensajería Dialog
    if (showFolderShieldDialog) {
        val filteredList = remember(songs, folderShieldManager.isShortTracksFilterEnabled, folderShieldManager.minTrackDurationSeconds, folderShieldManager.isWhatsAppFilterEnabled, folderShieldManager.isTelegramFilterEnabled, folderShieldManager.isRingtonesFilterEnabled) {
            folderShieldManager.filterSongs(songs)
        }
        com.auraplayer.ui.components.FolderShieldDialog(
            folderShieldManager = folderShieldManager,
            totalSongsCount = songs.size,
            filteredSongsCount = filteredList.size,
            onDismiss = { showFolderShieldDialog = false },
            onApply = {
                showFolderShieldDialog = false
                songs = songs.toList()
                Toast.makeText(context, "Filtros de carpeta aplicados", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // DaVE Insights & Métricas Dialog
    if (showInsightsDialog) {
        com.auraplayer.ui.components.DaveInsightsDialog(
            statsManager = statsManager,
            onDismiss = { showInsightsDialog = false }
        )
    }

    // Batch Cover Art Fetcher Dialog
    if (showBatchCoversDialog) {
        val songsWithoutArt = remember(songs) {
            songs.filter { !mediaRepository.coverArtManager.hasLocalCover(it.id, it.artist, it.title, it.path) }
        }
        com.auraplayer.ui.components.BatchCoverFetcherDialog(
            songsWithoutCover = songsWithoutArt,
            onFetchSingleCover = { song ->
                val savedCover = mediaRepository.coverArtManager.autoFetchAndSaveCover(song)
                if (savedCover != null) {
                    songs = songs.map { s ->
                        if (s.id == song.id) s.copy(artworkUri = savedCover) else s
                    }
                }
            },
            onFinished = {
                Toast.makeText(context, "Búsqueda masiva de carátulas finalizada", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showBatchCoversDialog = false }
        )
    }

    // Karaoke & Audio Studio Dialog
    if (showKaraokeDjDialog) {
        com.auraplayer.ui.components.KaraokeDjDialog(
            gaplessManager = gaplessManager,
            headphoneManager = headphoneProfileManager,
            onDismiss = { showKaraokeDjDialog = false }
        )
    }

    // Modo Coche / DaVE Drive (Conducción Segura)
    if (showDaveDriveScreen) {
        com.auraplayer.ui.components.DaveDriveScreen(
            song = currentMedia,
            isPlaying = isPlaying,
            isFavorite = currentMedia?.let { favoritesManager.isFavorite(it.id) } ?: false,
            onTogglePlay = {
                controller?.let { if (it.isPlaying) it.pause() else it.play() }
            },
            onNext = { controller?.seekToNextMediaItem() },
            onPrevious = { controller?.seekToPreviousMediaItem() },
            onToggleFavorite = {
                currentMedia?.let { favoritesManager.toggleFavorite(it.id) }
            },
            onDismiss = { showDaveDriveScreen = false }
        )
    }

    // Modo ZAP (DJ Escucha Rápida de Coros)
    if (showZapDialog) {
        com.auraplayer.ui.components.ZapDialog(
            zapManager = zapManager,
            isCurrentlyActive = zapManager.isZapActive,
            onStartZap = { durationSec ->
                zapManager.startZap(controller, scope)
                showZapDialog = false
                Toast.makeText(context, "Modo ZAP activado (${durationSec}s por coro)", Toast.LENGTH_SHORT).show()
            },
            onStopZap = {
                zapManager.stopZap()
                showZapDialog = false
                Toast.makeText(context, "Modo ZAP detenido", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showZapDialog = false }
        )
    }

    // Rueda de Estados de Ánimo (Mood Wheel)
    if (showMoodWheelDialog) {
        com.auraplayer.ui.components.MoodWheelDialog(
            allSongs = songs,
            onMoodSelected = { mood, moodSongs ->
                showMoodWheelDialog = false
                if (moodSongs.isNotEmpty()) {
                    controller?.let { c ->
                        c.stop()
                        c.clearMediaItems()
                        val items = moodSongs.map { s ->
                            androidx.media3.common.MediaItem.Builder()
                                .setUri(s.uri)
                                .setMediaId(s.id.toString())
                                .setMediaMetadata(
                                    androidx.media3.common.MediaMetadata.Builder()
                                        .setTitle(s.title)
                                        .setArtist(s.artist)
                                        .setAlbumTitle(s.album)
                                        .setArtworkUri(s.artworkUri)
                                        .build()
                                )
                                .build()
                        }
                        c.setMediaItems(items)
                        c.prepare()
                        c.play()
                    }
                    Toast.makeText(context, "Vibra ${mood.title} cargada (${moodSongs.size} pistas)", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showMoodWheelDialog = false }
        )
    }

    // Extractor de Video a Audio (MP3/M4A)
    if (showVideoExtractorDialog) {
        com.auraplayer.ui.components.VideoExtractorDialog(
            videos = videos,
            onAudioExtracted = {
                scope.launch {
                    val raw = mediaRepository.loadAudioFiles()
                    songs = raw
                }
            },
            onDismiss = { showVideoExtractorDialog = false }
        )
    }

    // Silent Disco / Party Link (Sincronización Wi-Fi)
    if (showPartyLinkDialog) {
        com.auraplayer.ui.components.PartyLinkDialog(
            partyManager = partyLinkManager,
            currentMedia = currentMedia,
            currentPosMs = positionState,
            isPlaying = isPlaying,
            onSyncPlay = { title, posMs, playing ->
                val matchIdx = songs.indexOfFirst { it.title.equals(title, ignoreCase = true) }
                if (matchIdx >= 0) {
                    controller?.let { c ->
                        c.seekTo(matchIdx, posMs)
                        if (playing) c.play() else c.pause()
                    }
                }
            },
            onDismiss = { showPartyLinkDialog = false }
        )
    }

    // Oracle Daily Card
    if (showOracleCard) {
        val prediction = com.auraplayer.ui.components.predictDailySong(songs, context.getSharedPreferences("dave_oracle", Context.MODE_PRIVATE))
        if (prediction != null) {
            com.auraplayer.ui.components.OracleCard(
                predictedSong = prediction.first,
                confidencePercent = prediction.second,
                onPlay = {
                    controller?.let { c ->
                        val idx = songs.indexOfFirst { it.id == prediction.first.id }
                        if (idx >= 0) {
                            c.seekTo(idx, 0L)
                            c.play()
                        }
                    }
                },
                onDismiss = { showOracleCard = false }
            )
        } else {
            showOracleCard = false
            Toast.makeText(context, "El Oráculo necesita canciones en tu biblioteca", Toast.LENGTH_SHORT).show()
        }
    }

    // Song Tournament Bracket Dialog
    if (showTournamentDialog) {
        com.auraplayer.ui.components.SongTournamentDialog(
            songs = songs,
            onPlaySong = { song ->
                controller?.let { c ->
                    val idx = songs.indexOfFirst { it.id == song.id }
                    if (idx >= 0) {
                        c.seekTo(idx, 0L)
                        c.play()
                    }
                }
            },
            onDismiss = { showTournamentDialog = false }
        )
    }

    val mainActivity = context as? MainActivity
    if (mainActivity?.isPipMode == true) {
        com.auraplayer.ui.components.PictureInPictureMiniPlayer(
            song = currentMedia,
            isPlaying = isPlaying,
            onTogglePlay = {
                controller?.let { c ->
                    if (c.isPlaying) c.pause() else c.play()
                }
            },
            onNext = { controller?.seekToNextMediaItem() },
            onPrev = { controller?.seekToPreviousMediaItem() }
        )
        return
    }

    // v7.5.0: diseño adaptativo tablet / landscape ancho
    val isWideLayout = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 700
    val showWideNowPlayingPane = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 880

    // Main Container with Animated Fullscreen Player & Update Dialog
    Box(modifier = Modifier.fillMaxSize()) {
        val activeBanner = GlobalConfigLogic.activeBannerText(globalConfig, dismissedBannerSig)
        if (activeBanner != null && !showAppIntro) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                com.auraplayer.ui.components.GlobalBannerHud(
                    text = activeBanner,
                    severity = globalConfig.bannerSeverity,
                    dismissible = GlobalConfigLogic.isBannerDismissible(globalConfig),
                    onDismiss = {
                        val signature = GlobalConfigLogic.bannerSignature(globalConfig)
                        dismissedBannerSig = signature
                        appPrefs.edit().putString("dismissed_global_banner", signature).apply()
                    }
                )
                if (globalConfig.maintenanceMode && isVerifiedCreator) {
                    com.auraplayer.ui.components.CreatorMaintenanceBypassHud()
                }
            }
        } else if (globalConfig.maintenanceMode && isVerifiedCreator && !showAppIntro) {
            Box(modifier = Modifier.align(Alignment.TopCenter)) {
                com.auraplayer.ui.components.CreatorMaintenanceBypassHud()
            }
        }
        Scaffold(
        bottomBar = {
            androidx.compose.foundation.layout.Column {
                // Smart Resume ("Continuar donde lo dejaste") Banner
                AnimatedVisibility(
                    visible = currentMedia == null && showSmartResumeBanner && savedResumeSongId > 0L,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Artwork
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .shadow(4.dp, RoundedCornerShape(12.dp))
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surface),
                                contentAlignment = Alignment.Center
                            ) {
                                if (savedResumeArtwork.isNotBlank()) {
                                    AsyncImage(
                                        model = savedResumeArtwork,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            // Text details
                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "REANUDAR",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        letterSpacing = 1.sp
                                    )
                                    if (savedResumePosMs > 0L) {
                                        val min = (savedResumePosMs / 1000) / 60
                                        val sec = (savedResumePosMs / 1000) % 60
                                        Text(
                                            text = " • " + String.format(java.util.Locale.ROOT, "%02d:%02d", min, sec),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = savedResumeCleaned.title,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = savedResumeCleaned.artist,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            // Play Resume Button
                            IconButton(
                                onClick = {
                                    val target = songs.find { it.id == savedResumeSongId }
                                    if (target != null) {
                                        currentMedia = target
                                        controller?.run {
                                            val songIndex = songs.indexOfFirst { it.id == target.id }.coerceAtLeast(0)
                                            val mediaItemList = songs.map { s ->
                                                MediaItem.Builder()
                                                    .setUri(s.uri)
                                                    .setMediaId(s.id.toString())
                                                    .setMediaMetadata(
                                                        MediaMetadata.Builder()
                                                            .setTitle(s.title)
                                                            .setArtist(s.artist)
                                                            .setAlbumTitle(s.album)
                                                            .setArtworkUri(s.artworkUri)
                                                            .build()
                                                    )
                                                    .build()
                                            }
                                            setMediaItems(mediaItemList, songIndex, savedResumePosMs)
                                            prepare()
                                            play()
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .bounceClick()
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = "Continuar",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            // Dismiss button
                            IconButton(
                                onClick = { showSmartResumeBanner = false },
                                modifier = Modifier
                                    .size(48.dp)
                                    .bounceClick()
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Ocultar",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Smart Clipboard Radar Banner (TikTok / Instagram Link Sniffer)
                AnimatedVisibility(
                    visible = detectedClipboardUrl != null && !showPlayerScreen,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                ) {
                    val detectedUrl = detectedClipboardUrl ?: ""
                    val isTk = isClipboardTikTok
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .shadow(
                                elevation = 16.dp,
                                shape = RoundedCornerShape(20.dp),
                                spotColor = if (isTk) Color(0xFF00F0FF).copy(alpha = 0.45f) else Color(0xFFE1306C).copy(alpha = 0.45f),
                                ambientColor = Color.Black.copy(alpha = 0.4f)
                            )
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF1F293F),
                                        Color(0xFF101524)
                                    )
                                )
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Service Icon
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .shadow(4.dp, RoundedCornerShape(12.dp), spotColor = Color.Black.copy(alpha = 0.4f))
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            if (isTk) listOf(Color(0xFF00F0FF).copy(alpha = 0.35f), Color(0xFF008080).copy(alpha = 0.35f))
                                            else listOf(Color(0xFF833AB4).copy(alpha = 0.35f), Color(0xFFFD1D1D).copy(alpha = 0.35f))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isTk) Icons.Default.MusicNote else Icons.Default.VideoLibrary,
                                    contentDescription = null,
                                    tint = if (isTk) Color(0xFF00F0FF) else Color(0xFFFF5252),
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            // Details
                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (isTk) "TikTok detectado" else "Instagram detectado",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isTk) Color(0xFF00F0FF) else Color(0xFFFF7043)
                                )
                                Text(
                                    text = detectedUrl,
                                    fontSize = 12.sp,
                                    color = Color(0xFFC5D2E0),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            // Action Download
                            Button(
                                onClick = {
                                    if (isTk) {
                                        MainActivity.pendingSharedTikTokUrl = detectedUrl
                                    } else {
                                        MainActivity.pendingSharedInstagramUrl = detectedUrl
                                    }
                                    dismissedClipboardUrl = detectedUrl
                                    detectedClipboardUrl = null
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isTk) Color(0xFF00F0FF) else Color(0xFFE1306C)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(44.dp)
                            ) {
                                Text(
                                    text = "Descargar",
                                    color = if (isTk) Color.Black else Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp
                                )
                            }

                            Spacer(modifier = Modifier.width(4.dp))

                            // Dismiss
                            IconButton(
                                onClick = {
                                    dismissedClipboardUrl = detectedUrl
                                    detectedClipboardUrl = null
                                },
                                modifier = Modifier.size(48.dp).bounceClick()
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Descartar",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Mini Player (Composición Aislada para 0 recomposiciones en la barra de navegación)
                MiniPlayerScaffoldHost(
                    currentMedia = currentMedia,
                    isPlaying = isPlaying,
                    positionState = positionState,
                    durationMs = durationMs,
                    isMysterious = com.auraplayer.ui.theme.isMysteriousAccent(currentAccent),
                    onPlayPauseClick = {
                        controller?.let {
                            if (it.isPlaying) it.pause() else it.play()
                        }
                    },
                    onNextClick = {
                        controller?.seekToNextMediaItem()
                    },
                    onPreviousClick = {
                        controller?.seekToPreviousMediaItem()
                    },
                    onQueueClick = {
                        openQueueOnNextPlayer = true
                        showPlayerScreen = true
                    },
                    isFavorite = currentMedia?.let { favoritesManager.isFavorite(it.id) } == true,
                    onToggleFavorite = {
                        currentMedia?.let { miniMedia ->
                            val nowFavorite = favoritesManager.toggleFavorite(miniMedia.id)
                            favoritesTrigger++
                            maybeAutoDownloadFavorite(miniMedia, nowFavorite)
                        }
                    },
                    onClick = {
                        openQueueOnNextPlayer = false
                        showPlayerScreen = true
                    }
                )

                // Cursed Notebook Ink Navigation Dock (flat #101010, hard black shadow, 2dp cut)
                val tab0Scale by animateFloatAsState(targetValue = if (selectedNavTab == 0) 1.04f else 1.0f, animationSpec = tween(140, easing = FastOutSlowInEasing), label = "tab0")
                val tab1Scale by animateFloatAsState(targetValue = if (selectedNavTab == 1) 1.04f else 1.0f, animationSpec = tween(140, easing = FastOutSlowInEasing), label = "tab1")
                val tab2Scale by animateFloatAsState(targetValue = if (selectedNavTab == 2) 1.04f else 1.0f, animationSpec = tween(140, easing = FastOutSlowInEasing), label = "tab2")
                val tab3Scale by animateFloatAsState(targetValue = if (selectedNavTab == 3) 1.04f else 1.0f, animationSpec = tween(140, easing = FastOutSlowInEasing), label = "tab3")

                if (!isWideLayout) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp, top = 2.dp)
                ) {
                    NavigationBar(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp)
                            .notebookHardShadow(offsetX = 6.dp, offsetY = 6.dp, cornerRadius = 2.dp)
                            .clip(com.auraplayer.ui.theme.CursedCutShape)
                            .border(
                                width = 1.dp,
                                color = com.auraplayer.ui.theme.CursedNotebookColors.InkStroke,
                                shape = com.auraplayer.ui.theme.CursedCutShape
                            )
                            .background(com.auraplayer.ui.theme.CursedNotebookColors.Panel),
                        containerColor = Color.Transparent,
                        tonalElevation = 0.dp
                    ) {
                        val navUnselected = com.auraplayer.ui.theme.CursedNotebookColors.Ash
                        val navSelected = com.auraplayer.ui.theme.CursedNotebookColors.Crimson
                        NavigationBarItem(
                            selected = selectedNavTab == 0,
                            onClick = {
                                if (selectedNavTab != 0) {
                                    AuraHaptic.click(view)
                                    selectedNavTab = 0
                                }
                            },
                            icon = { Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(21.dp).graphicsLayer { scaleX = tab0Scale; scaleY = tab0Scale }) },
                            label = { Text(androidx.compose.ui.res.stringResource(com.auraplayer.R.string.nav_biblioteca).uppercase(), fontFamily = com.auraplayer.ui.theme.CursedCondensedFamily, fontWeight = if (selectedNavTab == 0) FontWeight.Bold else FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.6.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = navSelected,
                                selectedTextColor = com.auraplayer.ui.theme.CursedNotebookColors.Bone,
                                unselectedIconColor = navUnselected,
                                unselectedTextColor = navUnselected,
                                indicatorColor = navSelected.copy(alpha = 0.16f)
                            )
                        )
                        NavigationBarItem(
                            selected = selectedNavTab == 1,
                            onClick = {
                                if (selectedNavTab != 1) {
                                    AuraHaptic.click(view)
                                    selectedNavTab = 1
                                }
                            },
                            icon = { Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(21.dp).graphicsLayer { scaleX = tab1Scale; scaleY = tab1Scale }) },
                            label = { Text(androidx.compose.ui.res.stringResource(com.auraplayer.R.string.nav_explorar).uppercase(), fontFamily = com.auraplayer.ui.theme.CursedCondensedFamily, fontWeight = if (selectedNavTab == 1) FontWeight.Bold else FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.6.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = navSelected,
                                selectedTextColor = com.auraplayer.ui.theme.CursedNotebookColors.Bone,
                                unselectedIconColor = navUnselected,
                                unselectedTextColor = navUnselected,
                                indicatorColor = navSelected.copy(alpha = 0.16f)
                            )
                        )
                        NavigationBarItem(
                            selected = selectedNavTab == 2,
                            onClick = {
                                if (selectedNavTab != 2) {
                                    AuraHaptic.click(view)
                                    selectedNavTab = 2
                                }
                            },
                            icon = { Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(21.dp).graphicsLayer { scaleX = tab2Scale; scaleY = tab2Scale }) },
                            label = { Text(androidx.compose.ui.res.stringResource(com.auraplayer.R.string.nav_videos).uppercase(), fontFamily = com.auraplayer.ui.theme.CursedCondensedFamily, fontWeight = if (selectedNavTab == 2) FontWeight.Bold else FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.6.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = navSelected,
                                selectedTextColor = com.auraplayer.ui.theme.CursedNotebookColors.Bone,
                                unselectedIconColor = navUnselected,
                                unselectedTextColor = navUnselected,
                                indicatorColor = navSelected.copy(alpha = 0.16f)
                            )
                        )
                        NavigationBarItem(
                            selected = selectedNavTab == 3,
                            onClick = {
                                if (selectedNavTab != 3) {
                                    AuraHaptic.click(view)
                                    selectedNavTab = 3
                                }
                            },
                            icon = { Icon(Icons.Default.Equalizer, contentDescription = null, modifier = Modifier.size(21.dp).graphicsLayer { scaleX = tab3Scale; scaleY = tab3Scale }) },
                            label = { Text(androidx.compose.ui.res.stringResource(com.auraplayer.R.string.nav_equalizer).uppercase(), fontFamily = com.auraplayer.ui.theme.CursedCondensedFamily, fontWeight = if (selectedNavTab == 3) FontWeight.Bold else FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.6.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = navSelected,
                                selectedTextColor = com.auraplayer.ui.theme.CursedNotebookColors.Bone,
                                unselectedIconColor = navUnselected,
                                unselectedTextColor = navUnselected,
                                indicatorColor = navSelected.copy(alpha = 0.16f)
                            )
                        )
                    }
                }
                }
            }
        }
    ) { innerPadding ->
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.padding(innerPadding).fillMaxSize()
        ) {
            if (isWideLayout) {
                com.auraplayer.ui.components.AdaptiveNavRail(
                    selectedTab = selectedNavTab,
                    restricted = isRestrictedMode,
                    onSelectTab = { tab ->
                        if (com.auraplayer.util.AppLockLogic.isTabAllowed(tab, isRestrictedMode)) {
                            selectedNavTab = tab
                        }
                    },
                    modifier = Modifier.width(84.dp)
                )
            }
        AnimatedContent(
            targetState = selectedNavTab,
            transitionSpec = {
                if (com.auraplayer.ui.theme.isMysteriousAccent(currentAccent)) {
                    // Transición seca y contenida como tinta secándose (150ms)
                    fadeIn(animationSpec = tween(150, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(animationSpec = tween(120, easing = FastOutSlowInEasing))
                } else if (targetState > initialState) {
                    (slideInHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> fullWidth / 3 }
                    ) + fadeIn(animationSpec = tween(200))) togetherWith (
                        slideOutHorizontally(
                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                            targetOffsetX = { fullWidth -> -fullWidth / 3 }
                        ) + fadeOut(animationSpec = tween(180))
                    )
                } else {
                    (slideInHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> -fullWidth / 3 }
                    ) + fadeIn(animationSpec = tween(200))) togetherWith (
                        slideOutHorizontally(
                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                            targetOffsetX = { fullWidth -> fullWidth / 3 }
                        ) + fadeOut(animationSpec = tween(180))
                    )
                }
            },
            label = "MainTabNavTransition",
            modifier = Modifier.weight(1f).fillMaxSize()
        ) { targetTab ->
            when (targetTab) {
            0 -> {
                // Trigger recomposition when favorites change
                favoritesTrigger.let { }
                MusicScreen(
                    songs = songs,
                    isLoading = isLoading,
                    currentMedia = currentMedia,
                    isPlaying = isPlaying,
                    favoritesManager = favoritesManager,
                    playlistManager = playlistManager,
                    onSongClick = { song ->
                        com.auraplayer.util.PlaybackContextStore.clear(context)
                        currentMedia = song
                        controller?.run {
                            val songIndex = songs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                            val mediaItemList = songs.map { s ->
                                MediaItem.Builder()
                                    .setUri(s.uri)
                                    .setMediaId(s.id.toString())
                                    .setMediaMetadata(
                                        MediaMetadata.Builder()
                                            .setTitle(s.title)
                                            .setArtist(s.artist)
                                            .setAlbumTitle(s.album)
                                            .setArtworkUri(s.artworkUri)
                                            .build()
                                    )
                                    .build()
                            }
                            setMediaItems(mediaItemList, songIndex, 0L)
                            prepare()
                            play()
                        }
                    },
                    onPlayNext = { song ->
                        controller?.let { ctrl ->
                            val item = MediaItem.Builder()
                                .setUri(song.uri)
                                .setMediaId(song.id.toString())
                                .setMediaMetadata(
                                    MediaMetadata.Builder()
                                        .setTitle(song.title)
                                        .setArtist(song.artist)
                                        .setAlbumTitle(song.album)
                                        .setArtworkUri(song.artworkUri)
                                        .build()
                                )
                                .build()
                            val nextIndex = (ctrl.currentMediaItemIndex + 1).coerceAtMost(ctrl.mediaItemCount)
                            ctrl.addMediaItem(nextIndex, item)
                            Toast.makeText(context, "'${song.title}' se reproducirá a continuación", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onAddToQueue = { song ->
                        controller?.let { ctrl ->
                            val item = MediaItem.Builder()
                                .setUri(song.uri)
                                .setMediaId(song.id.toString())
                                .setMediaMetadata(
                                    MediaMetadata.Builder()
                                        .setTitle(song.title)
                                        .setArtist(song.artist)
                                        .setAlbumTitle(song.album)
                                        .setArtworkUri(song.artworkUri)
                                        .build()
                                )
                                .build()
                            ctrl.addMediaItem(item)
                            Toast.makeText(context, "'${song.title}' añadida a la cola", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onSaveTags = { song, newTitle, newArtist, newAlbum, newGenre, newYear, newCoverUri ->
                        if (isRestrictedMode) {
                            Toast.makeText(context, "No disponible en modo restringido", Toast.LENGTH_SHORT).show()
                        } else {
                        var finalCoverUri = song.artworkUri
                        if (newCoverUri == Uri.EMPTY) {
                            // Usuario solicitó explícitamente quitar la carátula personalizada
                            mediaRepository.coverArtManager.removeCover(song.id, song.artist, song.title, song.path)
                            playlistManager.removeCustomCover(song.id)
                            finalCoverUri = null
                        } else if (newCoverUri != null) {
                            val savedUri = mediaRepository.coverArtManager.saveCustomCoverFromUri(
                                id = song.id,
                                sourceUri = newCoverUri,
                                title = newTitle,
                                artist = newArtist,
                                path = song.path
                            )
                            if (savedUri != null) {
                                finalCoverUri = savedUri
                            }
                        }
                        playlistManager.saveTagOverride(
                            songId = song.id,
                            title = newTitle,
                            artist = newArtist,
                            album = newAlbum,
                            genre = newGenre,
                            year = newYear,
                            customCoverPath = finalCoverUri?.toString() ?: ""
                        )
                        // Escribir también físicamente en el archivo MP3 / MediaStore en segundo plano
                        scope.launch(Dispatchers.IO) {
                            com.auraplayer.util.AudioTagWriter.writeTagsToFile(
                                context = context,
                                songId = song.id,
                                filePath = song.path,
                                title = newTitle,
                                artist = newArtist,
                                album = newAlbum,
                                coverUri = finalCoverUri,
                                genre = newGenre,
                                year = newYear
                            )
                        }
                        songs = songs.map {
                            if (it.id == song.id) it.copy(title = newTitle, artist = newArtist, album = newAlbum, artworkUri = finalCoverUri)
                            else it
                        }
                        if (currentMedia?.id == song.id) {
                            currentMedia = currentMedia?.copy(title = newTitle, artist = newArtist, album = newAlbum, artworkUri = finalCoverUri)
                            // Live update notification and lockscreen MediaMetadata
                            controller?.let { ctrl ->
                                val currentItem = ctrl.currentMediaItem
                                if (currentItem != null) {
                                    val updatedMeta = currentItem.mediaMetadata.buildUpon()
                                        .setTitle(newTitle)
                                        .setArtist(newArtist)
                                        .setAlbumTitle(newAlbum)
                                        .setArtworkUri(finalCoverUri)
                                        .build()
                                    val updatedItem = currentItem.buildUpon()
                                        .setMediaMetadata(updatedMeta)
                                        .build()
                                    val currentIndex = ctrl.currentMediaItemIndex
                                    val wasPlaying = ctrl.isPlaying
                                    ctrl.replaceMediaItem(currentIndex, updatedItem)
                                    if (wasPlaying) ctrl.play()
                                }
                            }
                        }
                        Toast.makeText(context, "Etiquetas y carátula actualizadas", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onDeleteSong = { song ->
                        if (isRestrictedMode) {
                            Toast.makeText(context, "No disponible en modo restringido", Toast.LENGTH_SHORT).show()
                        } else {
                            handleDeleteSong(song)
                        }
                    },
                    onFetchCover = { song ->
                        scope.launch(Dispatchers.IO) {
                            val saved = mediaRepository.coverArtManager.autoFetchAndSaveCover(song)
                            if (saved != null) {
                                val currentOverride = playlistManager.getTagOverride(song.id)
                                playlistManager.saveTagOverride(
                                    songId = song.id,
                                    title = currentOverride?.title ?: song.title,
                                    artist = currentOverride?.artist ?: song.artist,
                                    album = currentOverride?.album ?: song.album,
                                    customCoverPath = saved.toString()
                                )
                            }
                            val reloaded = mediaRepository.loadAudioFiles()
                            val updatedSongs = reloaded.map(applyTagOverride)
                            withContext(Dispatchers.Main) {
                                songs = updatedSongs
                                if (currentMedia?.id == song.id) {
                                    currentMedia = updatedSongs.find { it.id == song.id }
                                }
                            }
                        }
                    },
                    onOpenSleepTimer = {
                        showSleepTimerDialog = true
                    },
                    onCheckUpdates = {
                        scope.launch {
                            Toast.makeText(context, "Buscando actualizaciones...", Toast.LENGTH_SHORT).show()
                            val info = updateManager.checkForUpdate()
                            if (info != null) {
                                updateInfo = info
                                showUpdateDialog = true
                            } else {
                                Toast.makeText(context, "¡DaVE está al día! Tienes la última versión (${updateManager.currentVersionName})", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    onOpenRoulette = { showRouletteDialog = true },
                    onOpenDiagnostic = { showDiagnosticDialog = true },
                    onOpenTournament = { showTournamentDialog = true },
                    onOpenJukebox = { showJukeboxScreen = true },
                    onOpenOracle = { showOracleCard = true },
                    onOpenAlarm = { showAlarmDialog = true },
                    onToggleWifiServer = {
                        if (isWifiServerRunning) {
                            wifiServer.updateSongList(songs)
                            showWifiServerDialog = true
                        } else {
                            val serverCtrl = com.auraplayer.service.ServerController(
                                getCurrentSong = { currentMedia },
                                isPlaying = { isPlaying },
                                onPlayPause = {
                                    controller?.let { if (it.isPlaying) it.pause() else it.play() }
                                },
                                onNext = { controller?.seekToNextMediaItem() },
                                onPrev = { controller?.seekToPreviousMediaItem() },
                                onPlaySongById = { id ->
                                    val idx = songs.indexOfFirst { s -> s.id == id }
                                    if (idx >= 0) {
                                        controller?.seekTo(idx, 0L)
                                        controller?.play()
                                    }
                                }
                            )
                            wifiServer.start(songs, serverCtrl, context)
                            isWifiServerRunning = true
                            showWifiServerDialog = true
                        }
                    },
                    isWifiServerRunning = isWifiServerRunning,
                    onOpenQuiz = { showQuizDialog = true },
                    onOpenAchievements = { showAchievementsDialog = true },
                    onOpenBpmWorkout = { showBpmDialog = true },
                    onOpenBinaural = { showBinauralDialog = true },
                    onOpenTimeCapsule = { showTimeCapsuleDialog = true },
                    onOpenBatchCleaner = { showBatchCleanerDialog = true },
                    onToggleBubble = {
                        if (!android.provider.Settings.canDrawOverlays(context)) {
                            val intent = android.content.Intent(
                                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                android.net.Uri.parse("package:${context.packageName}")
                            )
                            context.startActivity(intent)
                            Toast.makeText(context, "Concede el permiso de superposición para la burbuja", Toast.LENGTH_LONG).show()
                        } else {
                            val intent = android.content.Intent(context, com.auraplayer.service.FloatingBubbleService::class.java)
                            if (isBubbleActive) {
                                context.stopService(intent)
                                isBubbleActive = false
                                Toast.makeText(context, "Burbuja flotante desactivada", Toast.LENGTH_SHORT).show()
                            } else {
                                androidx.core.content.ContextCompat.startForegroundService(context, intent)
                                isBubbleActive = true
                                Toast.makeText(context, "Burbuja flotante activada", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    isBubbleActive = isBubbleActive,
                    onToggleAirGestures = {
                        isAirGesturesActive = !isAirGesturesActive
                        if (isAirGesturesActive) {
                            airGestureManager.start()
                            Toast.makeText(context, "Gestos en el Aire ACTIVADOS (Pasa la mano para pasar canción)", Toast.LENGTH_LONG).show()
                        } else {
                            airGestureManager.stop()
                            Toast.makeText(context, "Gestos en el Aire DESACTIVADOS", Toast.LENGTH_SHORT).show()
                        }
                    },
                    isAirGesturesActive = isAirGesturesActive,
                    onToggleShake = {
                        isShakeEnabled = !isShakeEnabled
                        val msg = if (isShakeEnabled) "Agitar para cambiar pista ACTIVADO" else "Agitar para cambiar pista DESACTIVADO"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    },
                    isShakeActive = isShakeEnabled,
                    onToggleFlashlight = {
                        isFlashlightActive = flashlightManager.toggle()
                        Toast.makeText(context, if (isFlashlightActive) "Linterna Rítmica ACTIVADA" else "Linterna Rítmica DESACTIVADA", Toast.LENGTH_SHORT).show()
                    },
                    isFlashlightActive = isFlashlightActive,
                    onToggleVirtualDj = {
                        isVirtualDjActive = !isVirtualDjActive
                        virtualDjManager.setDjEnabled(isVirtualDjActive)
                        Toast.makeText(context, if (isVirtualDjActive) "Locutor DJ DaVE ACTIVADO" else "Locutor DJ DaVE DESACTIVADO", Toast.LENGTH_SHORT).show()
                    },
                    isVirtualDjActive = isVirtualDjActive,
                    onOpenHeadphones = { showHeadphonesDialog = true },
                    onOpenSettings = { showSettingsScreen = true },
                    onOpenAiPlaylist = { showAiPlaylistDialog = true },
                    onOpenDuplicateCleaner = { showDuplicateCleanerDialog = true },
                    onOpenBackupRestore = { showBackupRestoreDialog = true },
                    onOpenFolderShield = { showFolderShieldDialog = true },
                    onOpenInsights = { showInsightsDialog = true },
                    onOpenBatchCovers = { showBatchCoversDialog = true },
                    onOpenKaraokeDj = { showKaraokeDjDialog = true },
                    onOpenCarMode = { showDaveDriveScreen = true },
                    onOpenZap = { showZapDialog = true },
                    onOpenMoodWheel = { showMoodWheelDialog = true },
                    onOpenVideoExtractor = { showVideoExtractorDialog = true },
                    onOpenPartyLink = { showPartyLinkDialog = true },
                    userManager = userManager,
                    onOpenAuth = { showAuthDialog = true },
                    onOpenProfile = { showProfileDialog = true },
                    onRefreshLibrary = handleRefreshLibrary,
                    onImportLocalMusic = { launchLocalSafPicker() },
                    onShuffleAll = handleShuffleAll,
                    onSearchOnline = { query ->
                        pendingDiscoverQuery = query
                        selectedNavTab = 1
                    },
                    cuadernoInput = cuadernoInput,
                    remoteNotebookRules = globalConfig.notebookRules,
                    onPlayQueue = handlePlayQueue,
                    onFavoritesChanged = { favoritesTrigger++ },
                    onFavoriteToggled = { model, nowFav -> maybeAutoDownloadFavorite(model, nowFav) },
                    currentAccent = currentAccent,
                    onAccentChange = onAccentChange,
                    onContinueContext = handleContinueContext,
                    searchFocusRequest = searchFocusRequest,
                    isRestricted = isRestrictedMode,
                    onPlayPauseClick = {
                        if (playerViewModel != null) {
                            playerViewModel.togglePlayPause()
                        } else {
                            controller?.let { if (it.isPlaying) it.pause() else it.play() }
                        }
                    },
                    onNextClick = {
                        if (playerViewModel != null) playerViewModel.skipNext() else controller?.seekToNextMediaItem()
                    },
                    onPreviousClick = {
                        if (playerViewModel != null) playerViewModel.skipPrevious() else controller?.seekToPreviousMediaItem()
                    },
                    onAudioFxChange = { speed, pitch ->
                        playbackSpeed = speed
                        playbackPitch = pitch
                        playerViewModel?.updateAudioFx(speed, pitch)
                        controller?.playbackParameters = PlaybackParameters(speed, pitch)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            1 -> DiscoverScreen(
                searchService = searchService,
                downloadEngine = downloadEngine,
                pendingSearchQuery = pendingDiscoverQuery,
                onPendingSearchQueryConsumed = { pendingDiscoverQuery = null },
                currentPlayingTitle = currentMedia?.title,
                isPlaying = isPlaying,
                currentAccent = currentAccent,
                onOpenDownloads = { showDownloadsScreen = true },
                cuadernoInput = cuadernoInput,
                remoteNotebookRules = globalConfig.notebookRules,
                localSongs = songs,
                currentLocalMediaId = currentMedia?.id,
                onPlayLocalSong = { song -> handlePlayQueue(listOf(song), false) },
                onPlayLocalQueue = handlePlayQueue,
                onPreviewTrack = { onlineTrack ->
                    scope.launch {
                        val offlineRecord = downloadEngine.getOfflineRecord(onlineTrack.id, onlineTrack.rawTrackId)
                        val localUri = downloadEngine.resolveLocalUri(onlineTrack)
                        val effectiveTrack = offlineRecord?.toOnlineTrack() ?: onlineTrack
                        val validUrl: String = localUri ?: try {
                            val resolved = if (effectiveTrack.source == "Radio" || effectiveTrack.id.startsWith("radio_")) {
                                effectiveTrack.audioUrl.ifBlank { effectiveTrack.streamUrl }
                            } else {
                                searchService.resolveValidAudioUrl(effectiveTrack)
                            }
                            if (resolved.isBlank()) {
                                throw IllegalStateException("URL vacía")
                            }
                            resolved
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            val fallbackLocal = downloadEngine.resolveLocalUri(onlineTrack)
                            if (!fallbackLocal.isNullOrBlank()) {
                                fallbackLocal
                            } else {
                                com.auraplayer.util.AppLog.w(TAG, "Ninguna fuente respondió para la pista online")
                                com.auraplayer.ui.deathnote.RyukFailureSignal.trigger()
                                Toast.makeText(context, "// RYUK SE RÍE — NINGUNA FUENTE RESPONDIÓ", Toast.LENGTH_SHORT).show()
                                return@launch
                            }
                        }
                        val trackDurationMs = effectiveTrack.durationSec * 1000L
                        val resolvedStreamUrl = if (localUri != null) {
                            effectiveTrack.streamUrl.ifBlank { effectiveTrack.audioUrl }.ifBlank { validUrl }
                        } else validUrl
                        val stableId = effectiveTrack.stableMediaId(resolvedStreamUrl, trackDurationMs)
                        val bundle = android.os.Bundle().apply {
                            putLong("duration_ms", trackDurationMs)
                            putString("source", effectiveTrack.source)
                            putString("real_source_name", effectiveTrack.realSourceName)
                            putInt("bitrate_kbps", effectiveTrack.bitrateKbps)
                            putString("audio_format", effectiveTrack.audioFormat)
                            putBoolean("is_preview", effectiveTrack.isPreview)
                            putBoolean("is_downloadable", effectiveTrack.effectiveDownloadable)
                            putString("raw_track_id", effectiveTrack.rawTrackId)
                            putString("stream_url", resolvedStreamUrl)
                            putLong("online_id", stableId)
                        }
                        val previewItem = MediaItem.Builder()
                            .setUri(validUrl)
                            .setMediaId(MediaIdentity.mediaItemId(stableId))
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle(effectiveTrack.title)
                                    .setArtist(effectiveTrack.artist)
                                    .setAlbumTitle(effectiveTrack.album)
                                    .setArtworkUri(if (effectiveTrack.coverUrl.isNotBlank()) Uri.parse(effectiveTrack.coverUrl) else null)
                                    .setExtras(bundle)
                                    .build()
                            )
                            .build()
                        currentMedia = MediaModel(
                            id = stableId,
                            title = effectiveTrack.title,
                            artist = effectiveTrack.artist,
                            album = effectiveTrack.album,
                            duration = trackDurationMs,
                            uri = Uri.parse(validUrl),
                            path = validUrl,
                            artworkUri = if (effectiveTrack.coverUrl.isNotBlank()) Uri.parse(effectiveTrack.coverUrl) else null,
                            source = effectiveTrack.source,
                            realSourceName = effectiveTrack.realSourceName,
                            bitrateKbps = effectiveTrack.bitrateKbps,
                            audioFormat = effectiveTrack.audioFormat,
                            isPreview = effectiveTrack.isPreview,
                            isDownloadable = effectiveTrack.effectiveDownloadable,
                            rawTrackId = effectiveTrack.rawTrackId,
                            streamUrl = resolvedStreamUrl
                        )
                        durationMs = trackDurationMs
                        controller?.run {
                            setMediaItem(previewItem)
                            prepare()
                            play()
                        }
                    }
                },
                onAddToQueue = { onlineTrack ->
                    scope.launch {
                        val offlineRecord = downloadEngine.getOfflineRecord(onlineTrack.id, onlineTrack.rawTrackId)
                        val localUri = downloadEngine.resolveLocalUri(onlineTrack)
                        val effectiveTrack = offlineRecord?.toOnlineTrack() ?: onlineTrack
                        val validUrl: String = localUri ?: try {
                            val resolved = searchService.resolveValidAudioUrl(effectiveTrack)
                            if (resolved.isBlank()) throw IllegalStateException("URL vacía")
                            resolved
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            val fallbackLocal = downloadEngine.resolveLocalUri(onlineTrack)
                            if (!fallbackLocal.isNullOrBlank()) {
                                fallbackLocal
                            } else {
                                com.auraplayer.ui.deathnote.RyukFailureSignal.trigger()
                                Toast.makeText(context, "// RYUK SE RÍE — NINGUNA FUENTE RESPONDIÓ", Toast.LENGTH_SHORT).show()
                                return@launch
                            }
                        }
                        val trackDurationMs = effectiveTrack.durationSec * 1000L
                        val resolvedQueueUrl = if (localUri != null) {
                            effectiveTrack.streamUrl.ifBlank { effectiveTrack.audioUrl }.ifBlank { validUrl }
                        } else validUrl
                        val stableQueueId = effectiveTrack.stableMediaId(resolvedQueueUrl, trackDurationMs)
                        val bundle = android.os.Bundle().apply {
                            putLong("duration_ms", trackDurationMs)
                            putString("source", effectiveTrack.source)
                            putString("real_source_name", effectiveTrack.realSourceName)
                            putInt("bitrate_kbps", effectiveTrack.bitrateKbps)
                            putString("audio_format", effectiveTrack.audioFormat)
                            putBoolean("is_preview", effectiveTrack.isPreview)
                            putBoolean("is_downloadable", effectiveTrack.effectiveDownloadable)
                            putString("raw_track_id", effectiveTrack.rawTrackId)
                            putString("stream_url", resolvedQueueUrl)
                            putLong("online_id", stableQueueId)
                        }
                        val queueItem = MediaItem.Builder()
                            .setUri(validUrl)
                            .setMediaId(MediaIdentity.mediaItemId(stableQueueId))
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle(effectiveTrack.title)
                                    .setArtist(effectiveTrack.artist)
                                    .setAlbumTitle(effectiveTrack.album)
                                    .setArtworkUri(if (effectiveTrack.coverUrl.isNotBlank()) Uri.parse(effectiveTrack.coverUrl) else null)
                                    .setExtras(bundle)
                                    .build()
                            )
                            .build()
                        controller?.let { ctrl ->
                            ctrl.addMediaItem(queueItem)
                            Toast.makeText(context, "✓ '${effectiveTrack.title}' añadida a la cola", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onDownloadComplete = {
                    scope.launch(Dispatchers.IO) {
                        kotlinx.coroutines.delay(400)
                        val reloaded = mediaRepository.loadAudioFiles()
                        val updatedSongs = reloaded.map(applyTagOverride)
                        val reloadedVideos = mediaRepository.loadVideoFiles()
                        withContext(Dispatchers.Main) {
                            songs = updatedSongs
                            videos = reloadedVideos
                        }

                        // Secondary refresh after MediaScanner finishes background indexing
                        kotlinx.coroutines.delay(1200)
                        val secondReload = mediaRepository.loadAudioFiles().map(applyTagOverride)
                        val secondVideos = mediaRepository.loadVideoFiles()
                        withContext(Dispatchers.Main) {
                            songs = secondReload
                            videos = secondVideos
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            2 -> VideoScreen(
                videos = videos,
                isLoading = isLoading,
                onVideoClick = { video ->
                    controller?.pause()
                    activeVideo = video
                },
                onOpenVault = {
                    showVaultScreen = true
                },
                onRefreshVideos = {
                    scope.launch {
                        videos = mediaRepository.loadVideoFiles()
                    }
                },
                onPlayDownloadedUri = { uri ->
                    controller?.pause()
                    activeVideo = MediaModel(
                        id = System.currentTimeMillis(),
                        title = "TikTok Video",
                        artist = "TikTok",
                        album = "TikTok",
                        duration = 0L,
                        path = uri.path ?: "",
                        uri = uri,
                        isVideo = true
                    )
                },
                onHideVideo = { videoToHide ->
                    // Instantly remove from UI and mark in VaultManager so it vanishes immediately
                    vaultManager.markPathAsHidden(videoToHide.path)
                    videos = videos.filter { it.id != videoToHide.id && it.path != videoToHide.path }

                    scope.launch {
                        val vaultFile = vaultManager.copyMediaToVault(
                            sourcePath = videoToHide.path,
                            sourceUri = videoToHide.uri,
                            isVideo = true
                        )
                        if (vaultFile == null) {
                            vaultManager.unmarkPathAsHidden(videoToHide.path)
                            videos = mediaRepository.loadVideoFiles()
                            Toast.makeText(context, "Error al copiar video a la Bóveda", Toast.LENGTH_SHORT).show()
                            return@launch
                        }

                        val deleted = vaultManager.deleteOriginalMedia(
                            context,
                            filePath = videoToHide.path,
                            uri = videoToHide.uri,
                            isVideo = true
                        )
                        if (deleted) {
                            Toast.makeText(context, "Video ocultado de la galería y protegido en Bóveda", Toast.LENGTH_SHORT).show()
                            try {
                                android.media.MediaScannerConnection.scanFile(context, arrayOf(videoToHide.path), null, null)
                            } catch (e: Exception) { AppLog.d(TAG, "No se pudo reescanear la galería tras borrar el original", e) }
                            videos = mediaRepository.loadVideoFiles()
                        } else {
                            val pendingIntent = vaultManager.getDeleteRequestPendingIntent(
                                context,
                                uri = videoToHide.uri,
                                filePath = videoToHide.path,
                                isVideo = true
                            )
                            if (pendingIntent != null) {
                                pendingVaultVideoToHide = Pair(videoToHide.path, vaultFile)
                                hideVideoDeleteLauncher.launch(
                                    androidx.activity.result.IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                                )
                            } else {
                                if (!vaultManager.hasAllFilesAccess()) {
                                    Toast.makeText(context, "Para borrar de tu galería, activa el permiso de archivos", Toast.LENGTH_LONG).show()
                                    vaultManager.openAllFilesAccessSettings(context)
                                } else {
                                    Toast.makeText(context, "Video protegido en la Bóveda", Toast.LENGTH_SHORT).show()
                                }
                                videos = mediaRepository.loadVideoFiles()
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            3 -> EqualizerScreen(
                playlistManager = playlistManager,
                currentAccent = currentAccent,
                onAccentChange = onAccentChange,
                modifier = Modifier.fillMaxSize(),
                isPlaying = isPlaying
            )
        }
    }
        if (showWideNowPlayingPane) {
            com.auraplayer.ui.components.WideNowPlayingPane(
                currentMedia = currentMedia,
                isPlaying = isPlaying,
                positionMs = positionState.longValue,
                durationMs = durationMs,
                isFavorite = currentMedia?.let { favoritesManager.isFavorite(it.id) } == true,
                onPlayPause = {
                    controller?.let { ctrl ->
                        if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
                    }
                },
                onNext = { controller?.seekToNextMediaItem() },
                onPrevious = { controller?.seekToPreviousMediaItem() },
                onToggleFavorite = {
                    currentMedia?.let { miniMedia ->
                        val nowFavorite = favoritesManager.toggleFavorite(miniMedia.id)
                        favoritesTrigger++
                        maybeAutoDownloadFavorite(miniMedia, nowFavorite)
                    }
                },
                onOpenQueue = {
                    openQueueOnNextPlayer = true
                    showPlayerScreen = true
                },
                onOpenPlayer = {
                    openQueueOnNextPlayer = false
                    showPlayerScreen = true
                }
            )
        }
        }
    }

    // Animated Fullscreen Audio Player Screen (Smooth 120Hz spring expansion + slide)
    AnimatedVisibility(
        visible = showPlayerScreen && currentMedia != null,
        enter = slideInVertically(
            initialOffsetY = { it / 2 },
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMediumLow
            )
        ) + scaleIn(
            initialScale = 0.94f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
        ) + fadeIn(animationSpec = tween(220)),
        exit = slideOutVertically(
            targetOffsetY = { it / 2 },
            animationSpec = tween(220)
        ) + scaleOut(targetScale = 0.96f, animationSpec = tween(200)) + fadeOut(animationSpec = tween(180))
    ) {
        currentMedia?.let { media ->
            val isFav = favoritesTrigger.let { favoritesManager.isFavorite(media.id) }
            val controllerQueue = remember(queueVersion, songs, currentMedia, controller) {
                val ctrl = controller
                if (ctrl != null && ctrl.mediaItemCount > 0) {
                    (0 until ctrl.mediaItemCount).map { i ->
                        val item = ctrl.getMediaItemAt(i)
                        val songId = MediaIdentity.parseId(item.mediaId)
                        songs.find { it.id == songId } ?: run {
                            val meta = item.mediaMetadata
                            val extras = meta.extras
                            val extraDuration = extras?.getLong("duration_ms", 0L) ?: 0L
                            val uriStr = item.localConfiguration?.uri?.toString() ?: ""
                            val rawTrackId = extras?.getString("raw_track_id") ?: ""
                            val source = extras?.getString("source") ?: ""
                            val realSourceName = extras?.getString("real_source_name") ?: ""
                            val streamUrl = extras?.getString("stream_url") ?: uriStr
                            val extraOnlineId = extras
                                ?.takeIf { it.containsKey("online_id") }
                                ?.getLong("online_id")
                                ?.takeIf { it < 0L }
                            val resolvedId = when {
                                songId != null -> songId
                                extraOnlineId != null -> extraOnlineId
                                else -> MediaIdentity.onlineId(
                                    source = source,
                                    realSourceName = realSourceName,
                                    rawTrackId = rawTrackId,
                                    streamUrl = streamUrl,
                                    title = meta.title?.toString() ?: "Canción",
                                    artist = meta.artist?.toString() ?: "Artista",
                                    durationMs = extraDuration
                                )
                            }
                            MediaModel(
                                id = resolvedId,
                                title = meta.title?.toString() ?: "Canción",
                                artist = meta.artist?.toString() ?: "Artista",
                                album = meta.albumTitle?.toString() ?: "Online",
                                duration = extraDuration,
                                uri = item.localConfiguration?.uri ?: Uri.EMPTY,
                                path = uriStr,
                                artworkUri = meta.artworkUri,
                                source = source,
                                realSourceName = realSourceName,
                                bitrateKbps = extras?.getInt("bitrate_kbps", 0) ?: 0,
                                audioFormat = extras?.getString("audio_format") ?: "",
                                isPreview = extras?.getBoolean("is_preview", false) ?: false,
                                isDownloadable = extras?.getBoolean("is_downloadable", true) ?: true,
                                rawTrackId = rawTrackId,
                                streamUrl = streamUrl
                            )
                        }
                    }
                } else {
                    emptyList()
                }
            }
            LaunchedEffect(queueVersion, controllerQueue, controller) {
                playerViewModel?.updateQueue(
                    queue = controllerQueue,
                    currentIndex = controller?.currentMediaItemIndex
                        ?: playerViewModel?.uiState?.value?.queue?.currentIndex
                        ?: 0
                )
            }
            val displayMedia = playerState.currentMedia ?: media
            val displayIsPlaying = playerState.isPlaying
            val displayDurationMs = when {
                playerState.durationMs > 0L -> playerState.durationMs
                durationMs > 0L -> durationMs
                else -> media.duration
            }
            val displayShuffle = playerState.isShuffle
            val displayRepeatMode = playerState.repeatMode
            PlayerScreen(
                uiState = playerState.copy(
                    currentMedia = displayMedia,
                    isPlaying = displayIsPlaying,
                    durationMs = displayDurationMs
                ),
                positionState = positionState,
                revealFractionState = revealFractionState,
                isFavorite = isFav,
                isJudged = favoritesTrigger.let { favoritesManager.isJudged(media.id) },
                lastSkipEvent = lastSkipEvent,
                isShakeEnabled = isShakeEnabled,
                showQueueInitially = openQueueOnNextPlayer,
                lyrics = lyricsUiState.songLyrics,
                isLoadingLyrics = lyricsUiState.isLoading,
                lyricsViewModel = lyricsViewModel,
                queueSongs = controllerQueue,
                librarySongs = songs,
                onPlayHistorySong = { song ->
                    val historyIdx = songs.indexOfFirst { it.id == song.id }
                    if (historyIdx >= 0) {
                        handleContinueContext(songs, historyIdx, 0L)
                    } else {
                        handlePlayQueue(listOf(song), false)
                    }
                },
                onQueueSongClick = { song, index ->
                    currentMedia = song
                    if (playerViewModel != null) {
                        playerViewModel.selectTrack(song, queue = controllerQueue, index = index)
                    } else {
                        controller?.let { ctrl ->
                            var targetIdx = -1
                            for (i in 0 until ctrl.mediaItemCount) {
                                if (ctrl.getMediaItemAt(i).mediaId == song.id.toString()) {
                                    targetIdx = i
                                    break
                                }
                            }
                            if (targetIdx != -1) {
                                ctrl.seekToDefaultPosition(targetIdx)
                            } else if (index in 0 until ctrl.mediaItemCount) {
                                ctrl.seekToDefaultPosition(index)
                            }
                            ctrl.play()
                        }
                    }
                },
                onPlayPauseClick = {
                    if (playerViewModel != null) {
                        playerViewModel.togglePlayPause()
                    } else {
                        controller?.let {
                            if (it.isPlaying) it.pause() else it.play()
                        }
                    }
                },
                onNextClick = {
                    if (playerViewModel != null) {
                        playerViewModel.skipNext()
                    } else {
                        controller?.seekToNextMediaItem()
                    }
                },
                onPreviousClick = {
                    if (playerViewModel != null) {
                        playerViewModel.skipPrevious()
                    } else {
                        controller?.seekToPreviousMediaItem()
                    }
                },
                onSeek = { targetMs ->
                    if (playerViewModel != null) {
                        playerViewModel.seekTo(targetMs)
                    } else {
                        controller?.seekTo(targetMs)
                    }
                    positionState.longValue = targetMs
                },
                onSeekRelative = { deltaMs ->
                    val basePos = controller?.currentPosition ?: positionState.longValue
                    val target = (basePos + deltaMs).coerceIn(0L, displayDurationMs)
                    if (playerViewModel != null) {
                        playerViewModel.seekTo(target)
                    } else {
                        controller?.seekTo(target)
                    }
                    positionState.longValue = target
                },
                onShuffleToggle = {
                    val next = !displayShuffle
                    if (playerViewModel != null) {
                        playerViewModel.setShuffle(next)
                    } else {
                        controller?.shuffleModeEnabled = next
                    }
                    isShuffle = next
                },
                onRepeatToggle = {
                    val next = when (displayRepeatMode) {
                        RepeatMode.OFF -> RepeatMode.ALL
                        RepeatMode.ALL -> RepeatMode.ONE
                        RepeatMode.ONE -> RepeatMode.OFF
                    }
                    if (playerViewModel != null) {
                        playerViewModel.setRepeatMode(next)
                    } else {
                        controller?.repeatMode = when (next) {
                            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
                            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
                        }
                    }
                    repeatMode = next
                },
                onToggleFavorite = {
                    val nowFavorite = favoritesManager.toggleFavorite(media.id)
                    favoritesTrigger++
                    maybeAutoDownloadFavorite(media, nowFavorite)
                },
                onToggleShake = {
                    isShakeEnabled = !isShakeEnabled
                    val msg = if (isShakeEnabled) "Agitar para saltar canción: ACTIVADO" else "Agitar para saltar canción: DESACTIVADO"
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                },
                isWaveEnabled = isWaveEnabled,
                onToggleWave = {
                    isWaveEnabled = !isWaveEnabled
                    val msg = if (isWaveEnabled) "Control por gestos (Wave Control): ACTIVADO" else "Control por gestos (Wave Control): DESACTIVADO"
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                },
                onOpenWrapped = {
                    showWrappedDialog = true
                },
                vibeMode = vibeMode,
                onCycleVibe = {
                    val next = com.auraplayer.audio.VibeModeManager.cycleNext(controller ?: PlaybackService.activePlayer)
                    vibeMode = next
                    playbackSpeed = next.speed
                    playbackPitch = next.pitch
                    playerViewModel?.setAudioFx(next.speed, next.pitch)
                    next
                },
                isHapticBass = isHapticBass,
                onToggleHapticBass = {
                    try {
                        isHapticBass = !isHapticBass
                        hapticBassManager.isEnabled = isHapticBass
                        if (isHapticBass) hapticBassManager.triggerBassPulse()
                        val msg = if (isHapticBass) "Bajos Hápticos: ACTIVADO" else "Bajos Hápticos: DESACTIVADO"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    } catch (t: Throwable) {
                        com.auraplayer.util.AppLog.e("MainActivity", "Error toggling haptic bass", t)
                    }
                },
                isFlashlightActive = isFlashlightActive,
                onToggleFlashlight = {
                    isFlashlightActive = flashlightManager.toggle()
                    Toast.makeText(context, if (isFlashlightActive) "Linterna Rítmica ACTIVADA" else "Linterna Rítmica DESACTIVADA", Toast.LENGTH_SHORT).show()
                },
                onAudioFxChange = { speed, pitch ->
                    playbackSpeed = speed
                    playbackPitch = pitch
                    if (playerViewModel != null) {
                        playerViewModel.setAudioFx(speed, pitch)
                    } else {
                        controller?.playbackParameters = PlaybackParameters(speed, pitch)
                    }
                },
                onOpenSleepTimer = { showSleepTimerDialog = true },
                onOpenCarMode = { showDaveDriveScreen = true },
                onOpenStandBy = { showStandByScreen = true },
                onDeleteSong = { song ->
                    handleDeleteSong(song)
                },
                onOpenHeadphones = { showHeadphonesDialog = true },
                isHeadphonesConnected = headphoneManager.isHeadphonesConnected,
                onSearchOnline = { query ->
                    pendingDiscoverQuery = query
                    selectedNavTab = 1
                },
                onAccentChange = onAccentChange,
                onOpenFullScreenVideo = { video ->
                    activeVideo = video
                },
                onDownloadVideoForSong = { song ->
                    scope.launch {
                        if (!clipRequests.add(song.id)) {
                            Toast.makeText(context, "Ya se está buscando o descargando este vídeo", Toast.LENGTH_SHORT).show()
                            return@launch
                        }
                        try {
                            Diagnostics.trail.record(TraceEvent.CLIP)
                            Toast.makeText(context, "Buscando vídeo musical…", Toast.LENGTH_SHORT).show()
                            val query = "${song.title} ${song.artist}".trim()
                            val track = downloadEngine.youtubeRepo.searchYouTube(query)
                                .firstOrNull { it.id.startsWith("yt_") && it.id.length > 3 }
                            if (track == null) {
                                Toast.makeText(context, "Sin resultados. Comprueba la conexión e inténtalo de nuevo.", Toast.LENGTH_LONG).show()
                                return@launch
                            }
                            Diagnostics.trail.record(TraceEvent.DOWNLOAD)
                            Toast.makeText(context, "Descargando vídeo…", Toast.LENGTH_SHORT).show()
                            var completed = false
                            downloadEngine.downloadVideo(track, onComplete = { completed = true },
                                onError = {
                                    Diagnostics.trail.record(TraceEvent.FAILED)
                                    Toast.makeText(context, "No se pudo descargar el vídeo", Toast.LENGTH_LONG).show()
                                })
                            if (completed) {
                                Toast.makeText(context, "Vídeo guardado en la biblioteca", Toast.LENGTH_SHORT).show()
                                Diagnostics.trail.record(TraceEvent.REFRESH)
                                videos = mediaRepository.loadVideoFiles()
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Diagnostics.trail.record(TraceEvent.FAILED)
                            Toast.makeText(context, "No se pudo completar la operación de vídeo", Toast.LENGTH_LONG).show()
                        } finally {
                            clipRequests.remove(song.id)
                        }
                    }
                },
                onDismiss = {
                    showPlayerScreen = false
                    openQueueOnNextPlayer = false
                },
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            )
        }
    }

    // Animated Fullscreen Car Mode Screen (Spring slide up)
    AnimatedVisibility(
        visible = showCarModeScreen && currentMedia != null,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessLow
            )
        ) + fadeIn(animationSpec = tween(220)),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(220)
        ) + fadeOut(animationSpec = tween(180))
    ) {
        CarModeScreen(
            currentMedia = currentMedia,
            isPlaying = isPlaying,
            onPlayPause = {
                controller?.let {
                    if (it.isPlaying) it.pause() else it.play()
                }
            },
            onNext = {
                controller?.seekToNextMediaItem()
            },
            onPrevious = {
                controller?.seekToPreviousMediaItem()
            },
            onClose = {
                showCarModeScreen = false
            }
        )
    }

    // Animated Fullscreen StandBy OLED Screen (AOD Nightstand Mode)
    AnimatedVisibility(
        visible = showStandByScreen,
        enter = fadeIn(animationSpec = tween(220)),
        exit = fadeOut(animationSpec = tween(180))
    ) {
        StandByScreen(
            currentMedia = currentMedia,
            isPlaying = isPlaying,
            currentPositionMs = positionState.longValue,
            durationMs = if (durationMs > 0L) durationMs else (currentMedia?.duration ?: 0L),
            onSeekTo = { targetMs ->
                controller?.seekTo(targetMs)
                positionState.longValue = targetMs
            },
            onPlayPause = {
                controller?.let {
                    if (it.isPlaying) crossfadeManager.smoothPause(it)
                    else crossfadeManager.smoothPlay(it)
                }
            },
            onNext = {
                controller?.seekToNextMediaItem()
            },
            onPrevious = {
                controller?.seekToPreviousMediaItem()
            },
            onClose = {
                showStandByScreen = false
            }
        )
    }

    // Animated Fullscreen Private Safe Vault Screen (Smooth Scale & Fade)
    AnimatedVisibility(
        visible = showVaultScreen,
        enter = scaleIn(initialScale = 0.93f, animationSpec = tween(220)) + fadeIn(animationSpec = tween(200)),
        exit = scaleOut(targetScale = 0.93f, animationSpec = tween(180)) + fadeOut(animationSpec = tween(160))
    ) {
        VaultScreen(
            vaultManager = vaultManager,
            onBack = {
                showVaultScreen = false
                scope.launch {
                    videos = mediaRepository.loadVideoFiles()
                }
            },
            onPlayHiddenVideo = { hiddenVideo ->
                controller?.pause()
                activeVideo = hiddenVideo
            },
            mediaRepository = mediaRepository,
            availableVideos = videos,
            onVideosChanged = { newVideos ->
                videos = newVideos
            }
        )
    }

    // Fullscreen Downloads Manager Screen
    AnimatedVisibility(
        visible = showDownloadsScreen,
        enter = fadeIn(animationSpec = tween(220)) + slideInVertically(animationSpec = tween(250)) { it / 6 },
        exit = fadeOut(animationSpec = tween(180)) + slideOutVertically(animationSpec = tween(220)) { it / 6 }
    ) {
        com.auraplayer.ui.screens.DownloadsScreen(
            downloadEngine = downloadEngine,
            onClose = { showDownloadsScreen = false },
            onPlayTrack = { onlineTrack ->
                scope.launch {
                    val record = downloadEngine.getOfflineRecord(onlineTrack.id, onlineTrack.rawTrackId)
                    val effectiveTrack = record?.toOnlineTrack() ?: onlineTrack
                    val localUri = record?.localUri?.takeIf { it.isNotBlank() } ?: downloadEngine.resolveLocalUri(onlineTrack)
                    val validUrl: String = localUri ?: try {
                        val resolved = searchService.resolveValidAudioUrl(effectiveTrack)
                        if (resolved.isBlank()) throw IllegalStateException("URL vacía")
                        resolved
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val fallbackLocal = downloadEngine.resolveLocalUri(onlineTrack)
                        if (!fallbackLocal.isNullOrBlank()) {
                            fallbackLocal
                        } else {
                            com.auraplayer.ui.deathnote.RyukFailureSignal.trigger()
                            Toast.makeText(context, "// RYUK SE RÍE — NINGUNA FUENTE RESPONDIÓ", Toast.LENGTH_SHORT).show()
                            return@launch
                        }
                    }
                    val trackDurationMs = if (effectiveTrack.durationSec > 0) {
                        effectiveTrack.durationSec * 1000L
                    } else {
                        songs.firstOrNull { it.title.contains(onlineTrack.title, ignoreCase = true) }?.duration ?: 0L
                    }
                    val restoredStreamUrl = if (localUri != null) {
                        effectiveTrack.streamUrl.ifBlank { effectiveTrack.audioUrl }.ifBlank { record?.streamUrl.orEmpty() }.ifBlank { validUrl }
                    } else validUrl
                    val stableRestoredId = effectiveTrack.stableMediaId(restoredStreamUrl, trackDurationMs)
                    val bundle = android.os.Bundle().apply {
                        putLong("duration_ms", trackDurationMs)
                        putString("source", effectiveTrack.source)
                        putString("real_source_name", effectiveTrack.realSourceName)
                        putInt("bitrate_kbps", effectiveTrack.bitrateKbps)
                        putString("audio_format", effectiveTrack.audioFormat)
                        putBoolean("is_preview", effectiveTrack.isPreview)
                        putBoolean("is_downloadable", effectiveTrack.effectiveDownloadable)
                        putString("raw_track_id", effectiveTrack.rawTrackId)
                        putString("stream_url", restoredStreamUrl)
                        putLong("online_id", stableRestoredId)
                    }
                    val item = MediaItem.Builder()
                        .setUri(validUrl)
                        .setMediaId(MediaIdentity.mediaItemId(stableRestoredId))
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(effectiveTrack.title)
                                .setArtist(effectiveTrack.artist)
                                .setAlbumTitle(effectiveTrack.album)
                                .setArtworkUri(if (effectiveTrack.coverUrl.isNotBlank()) Uri.parse(effectiveTrack.coverUrl) else null)
                                .setExtras(bundle)
                                .build()
                        )
                        .build()
                    currentMedia = MediaModel(
                        id = stableRestoredId,
                        title = effectiveTrack.title,
                        artist = effectiveTrack.artist,
                        album = effectiveTrack.album,
                        duration = trackDurationMs,
                        uri = Uri.parse(validUrl),
                        path = validUrl,
                        artworkUri = if (effectiveTrack.coverUrl.isNotBlank()) Uri.parse(effectiveTrack.coverUrl) else null,
                        source = effectiveTrack.source,
                        realSourceName = effectiveTrack.realSourceName,
                        bitrateKbps = effectiveTrack.bitrateKbps,
                        audioFormat = effectiveTrack.audioFormat,
                        isPreview = effectiveTrack.isPreview,
                        isDownloadable = effectiveTrack.effectiveDownloadable,
                        rawTrackId = effectiveTrack.rawTrackId,
                        streamUrl = restoredStreamUrl
                    )
                    durationMs = trackDurationMs
                    controller?.run {
                        setMediaItem(item)
                        prepare()
                        play()
                    }
                }
            },
            onPlayVideo = { onlineTrack ->
                controller?.pause()
                val cleanTitle = onlineTrack.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
                val localMatch = videos.firstOrNull { it.title.contains(cleanTitle, ignoreCase = true) || it.path.contains(cleanTitle, ignoreCase = true) }
                if (localMatch != null) {
                    activeVideo = localMatch
                } else {
                    val moviesDir = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES), "DaVEPlayer/$cleanTitle.mp4")
                    val uri = if (moviesDir.exists()) Uri.fromFile(moviesDir) else Uri.parse(onlineTrack.audioUrl)
                    activeVideo = MediaModel(
                        id = System.currentTimeMillis(),
                        title = onlineTrack.title,
                        artist = onlineTrack.artist,
                        album = "DaVE Descargas",
                        duration = onlineTrack.durationSec * 1000L,
                        path = moviesDir.absolutePath,
                        uri = uri,
                        isVideo = true
                    )
                }
            }
        )
    }

    // Animated Fullscreen Settings & Comfort Screen
    AnimatedVisibility(
        visible = showSettingsScreen,
        enter = slideInHorizontally(
            initialOffsetX = { it },
            animationSpec = tween(240, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(220)),
        exit = slideOutHorizontally(
            targetOffsetX = { it },
            animationSpec = tween(220, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(180))
    ) {
        SettingsScreen(
            appVersion = com.auraplayer.BuildConfig.VERSION_NAME,
            onDismiss = {
                showSettingsScreen = false
                appLockConfig = appLockStore.config()
            },
            onRescanLibrary = {
                scope.launch {
                    val reloaded = mediaRepository.loadAudioFiles().map(applyTagOverride)
                    songs = reloaded
                    Toast.makeText(context, "Biblioteca re-escaneada: ${reloaded.size} canciones encontradas", Toast.LENGTH_SHORT).show()
                }
            },
            onAddLocalMusic = { launchLocalSafPicker() },
            onCheckUpdate = {
                scope.launch {
                    isCheckingUpdate = true
                    val info = updateManager.checkForUpdate()
                    isCheckingUpdate = false
                    if (info != null) {
                        updateInfo = info
                        showUpdateDialog = true
                    } else {
                        Toast.makeText(context, "¡DaVE está al día! Tienes la última versión (${updateManager.currentVersionName})", Toast.LENGTH_LONG).show()
                    }
                }
            },
            isCheckingUpdate = isCheckingUpdate,
            isCreator = userManager.currentUser?.isCreator == true
        )
    }

    // Animated Fullscreen Retro Jukebox Screen
    AnimatedVisibility(
        visible = showJukeboxScreen,
        enter = scaleIn(initialScale = 0.93f, animationSpec = tween(220)) + fadeIn(animationSpec = tween(200)),
        exit = scaleOut(targetScale = 0.93f, animationSpec = tween(180)) + fadeOut(animationSpec = tween(160))
    ) {
        com.auraplayer.ui.screens.JukeboxScreen(
            songs = songs,
            currentSong = currentMedia,
            isPlaying = isPlaying,
            onSongClick = { song ->
                currentMedia = song
                controller?.run {
                    val songIndex = songs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                    val mediaItemList = songs.map { s ->
                        MediaItem.Builder()
                            .setUri(s.uri)
                            .setMediaId(s.id.toString())
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle(s.title)
                                    .setArtist(s.artist)
                                    .setAlbumTitle(s.album)
                                    .setArtworkUri(s.artworkUri)
                                    .build()
                            )
                            .build()
                    }
                    setMediaItems(mediaItemList, songIndex, 0L)
                    prepare()
                    play()
                }
            },
            onBack = { showJukeboxScreen = false }
        )
    }

    // Animated Fullscreen Video Player Screen (Smooth Scale & Fade)
    AnimatedVisibility(
        visible = activeVideo != null,
        enter = scaleIn(initialScale = 0.95f, animationSpec = tween(220)) + fadeIn(animationSpec = tween(200)),
        exit = scaleOut(targetScale = 0.95f, animationSpec = tween(180)) + fadeOut(animationSpec = tween(160))
    ) {
        activeVideo?.let { video ->
            VideoPlayerScreen(
                video = video,
                onBack = { activeVideo = null }
            )
        }
    }

    // Shared TikTok Auto Downloader Dialog (Instant Auto Download without Watermark)
    val sharedTikTokUrl = MainActivity.pendingSharedTikTokUrl
    if (!sharedTikTokUrl.isNullOrBlank()) {
        TikTokDownloaderDialog(
            initialUrl = sharedTikTokUrl,
            autoDownload = true,
            onDismiss = { MainActivity.pendingSharedTikTokUrl = null },
            onDownloadCompleted = { uri, isVideo ->
                MainActivity.pendingSharedTikTokUrl = null
                scope.launch {
                    delay(400)
                    videos = mediaRepository.loadVideoFiles()
                    songs = mediaRepository.loadAudioFiles().map(applyTagOverride)
                }
            },
            onPlayDownloadedVideo = { uri ->
                MainActivity.pendingSharedTikTokUrl = null
                scope.launch {
                    videos = mediaRepository.loadVideoFiles()
                }
                val model = MediaModel(
                    id = System.currentTimeMillis(),
                    title = "Video TikTok",
                    artist = "TikTok",
                    album = "TikTok",
                    duration = 0L,
                    uri = uri,
                    path = uri.path ?: "",
                    isVideo = true
                )
                controller?.pause()
                activeVideo = model
            }
        )
    }

    // Shared Instagram Auto Downloader Dialog (Instant Auto Download HD)
    val sharedInstagramUrl = MainActivity.pendingSharedInstagramUrl
    if (!sharedInstagramUrl.isNullOrBlank()) {
        InstagramDownloaderDialog(
            initialUrl = sharedInstagramUrl,
            autoDownload = true,
            onDismiss = { MainActivity.pendingSharedInstagramUrl = null },
            onDownloadCompleted = { uri ->
                MainActivity.pendingSharedInstagramUrl = null
                scope.launch {
                    delay(400)
                    videos = mediaRepository.loadVideoFiles()
                }
            },
            onPlayDownloadedVideo = { uri ->
                MainActivity.pendingSharedInstagramUrl = null
                scope.launch {
                    videos = mediaRepository.loadVideoFiles()
                }
                val model = MediaModel(
                    id = System.currentTimeMillis(),
                    title = "Reel de Instagram",
                    artist = "Instagram",
                    album = "Instagram",
                    duration = 0L,
                    uri = uri,
                    path = uri.path ?: "",
                    isVideo = true
                )
                controller?.pause()
                activeVideo = model
            }
        )
    }

    // In-App Auto Update Dialog (DaVE Updater)
    if (showUpdateDialog) {
        updateInfo?.let { info ->
            com.auraplayer.ui.components.UpdateAvailableDialog(
                updateManager = updateManager,
                updateInfo = info,
                onDismiss = { showUpdateDialog = false }
            )
        }
    }

    // Ryuk: overlay breve (~400ms) cuando TODAS las fuentes fallan (gated por reduced motion)
    com.auraplayer.ui.deathnote.RyukFeatherOverlayHost()

    // Opening cinematic splash and animated aura
    if (showAppIntro) {
        DaveSplashIntro(
            isCreator = userManager.currentUser?.isCreator == true,
            onFinish = {
                showAppIntro = false
                if (!userManager.isLoggedIn && !hasPromptedStartupAuth) {
                    hasPromptedStartupAuth = true
                    showAuthDialog = true
                }
            }
        )
    }

    // Phase 3: overlay de bienvenida de creador (primera sesión del día)
    if (showCreatorWelcome) {
        com.auraplayer.ui.deathnote.CreatorWelcomeOverlay(
            onFinished = { showCreatorWelcome = false }
        )
    }

    // Onboarding de 3 pantallas (solo la primera vez)
    if (!showAppIntro && showOnboardingTour) {
        com.auraplayer.ui.components.OnboardingTourDialog(
            onFinish = {
                appPrefs.edit().putBoolean("onboarding_tour_done", true).apply()
                showOnboardingTour = false
            }
        )
    }

    // Novedades de la versión (una vez tras actualizar)
    if (showWhatsNew) {
        com.auraplayer.ui.components.WhatsNewDialog(
            versionName = BuildConfig.VERSION_NAME,
            onDismiss = {
                com.auraplayer.util.WhatsNew.markSeen(context, BuildConfig.VERSION_CODE)
                showWhatsNew = false
            }
        )
    }

    // Botón flotante del buscador global HUD / command palette
    val canShowGlobalSearch = !showPlayerScreen && !showSettingsScreen
    val shouldShowGlobalSearch = canShowGlobalSearch && !showAppIntro && !isAppLocked
    if (shouldShowGlobalSearch) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = if (isWideLayout) 20.dp else 166.dp)
        ) {
            androidx.compose.material3.IconButton(
                onClick = {
                    AuraHaptic.click(view)
                    showCommandPalette = true
                },
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(com.auraplayer.ui.deathnote.DeathNoteColors.Panel)
                    .border(
                        1.dp,
                        com.auraplayer.ui.theme.CursedNotebookColors.Crimson.copy(alpha = 0.7f),
                        CircleShape
                    )
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Abrir búsqueda global",
                    tint = com.auraplayer.ui.deathnote.DeathNoteColors.Bone
                )
            }
        }
    }

    if (showCommandPalette) {
        com.auraplayer.ui.components.CommandPaletteDialog(
            songs = songs,
            onDismiss = { showCommandPalette = false },
            onCommand = { command ->
                showCommandPalette = false
                when {
                    command.tabIndex != null -> {
                        if (com.auraplayer.util.AppLockLogic.isTabAllowed(command.tabIndex, isRestrictedMode)) {
                            selectedNavTab = command.tabIndex
                        }
                    }
                    command.id == "open_settings" -> showSettingsScreen = true
                    command.id == "toggle_play" -> controller?.let { ctrl ->
                        if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
                    }
                    command.id == "next_track" -> controller?.seekToNextMediaItem()
                    command.id == "prev_track" -> controller?.seekToPreviousMediaItem()
                    command.id == "open_player" -> {
                        if (currentMedia != null) showPlayerScreen = true
                    }
                    command.kind == com.auraplayer.util.PaletteCommandKind.SONG -> {
                        val song = songs.firstOrNull { it.id == command.songId }
                        if (song != null) {
                            com.auraplayer.util.PlaybackContextStore.clear(context)
                            currentMedia = song
                            controller?.run {
                                val songIndex = songs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                                val mediaItemList = songs.map { s ->
                                    MediaItem.Builder()
                                        .setUri(s.uri)
                                        .setMediaId(s.id.toString())
                                        .setMediaMetadata(
                                            MediaMetadata.Builder()
                                                .setTitle(s.title)
                                                .setArtist(s.artist)
                                                .setAlbumTitle(s.album)
                                                .setArtworkUri(s.artworkUri)
                                                .build()
                                        )
                                        .build()
                                }
                                setMediaItems(mediaItemList, songIndex, 0L)
                                prepare()
                                play()
                            }
                        }
                    }
                }
            }
        )
    }

    // v7.5.0: bloqueo de la app con huella o PIN (cubre toda la interfaz)
    if (isAppLocked && appLockConfig.hasCredential) {
        com.auraplayer.ui.components.AppLockOverlay(
            pinHash = appLockConfig.pinHash,
            verifyPin = { pin -> appLockStore.verifyPin(pin) },
            biometricAvailable = com.auraplayer.util.BiometricHelper.isBiometricAvailable(context),
            onUnlocked = {
                isAppLocked = false
                appLockStore.clearBackground()
                appLockConfig = appLockStore.config()
            }
        )
    }
}
}
