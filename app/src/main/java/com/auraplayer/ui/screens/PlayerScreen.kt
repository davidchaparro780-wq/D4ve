package com.auraplayer.ui.screens

import com.auraplayer.diagnostics.Diagnostics
import com.auraplayer.diagnostics.Event as TraceEvent
import android.app.Activity
import android.content.Context
import android.content.Intent
import com.auraplayer.util.findActivity
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import com.auraplayer.MainActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import com.auraplayer.ui.motion.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.core.FastOutSlowInEasing
import com.auraplayer.ui.components.AuraRippleRings
import com.auraplayer.ui.components.PlayPauseMorphButton
import com.auraplayer.ui.components.NeonPlasmaCrown
import com.auraplayer.ui.components.SupernovaShockwave
import com.auraplayer.ui.components.StemMixerDialog
import com.auraplayer.ui.components.StealthCalculatorDialog
import com.auraplayer.ui.components.ClubPartyDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import com.auraplayer.ui.components.bounceClick
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGestures
import com.auraplayer.data.model.computeAudioFormatBadge
import androidx.compose.ui.platform.LocalView
import com.auraplayer.audio.AuraHaptic
import com.auraplayer.audio.DynamicPaletteManager
import com.auraplayer.audio.RelaxAmbienceManager
import com.auraplayer.ui.components.RelaxAmbienceDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.auraplayer.audio.SilenceTrimmerManager
import com.auraplayer.audio.LoudnessNormalizerManager
import com.auraplayer.audio.ZapPreviewManager
import com.auraplayer.audio.PartyLinkManager
import com.auraplayer.service.FloatingBubbleService
import com.auraplayer.ui.components.ZapDialog
import com.auraplayer.ui.components.PartyLinkDialog
import com.auraplayer.ui.components.SmartTvCastDialog
import com.auraplayer.audio.EqualizerManager
import com.auraplayer.ui.components.AudioCutterDialog
import com.auraplayer.ui.components.EdgeLighting
import com.auraplayer.ui.components.FluidAmbilightGlow
import com.auraplayer.ui.components.SoundboardDialog
import com.auraplayer.ui.components.StoryShareHelper
import com.auraplayer.audio.ViralAudioEffectsManager
import com.auraplayer.audio.ViralAudioMode
import com.auraplayer.ui.components.SyncedLyricsDialog
import com.auraplayer.ui.components.CarDriveModeDialog
import com.auraplayer.ui.components.SongHunterDialog
import com.auraplayer.ui.components.MoodWheelDialog
import com.auraplayer.ui.components.CassetteTapeSkin
import com.auraplayer.ui.components.IpodClassicSkin
import com.auraplayer.ui.components.SquareAlbumArtSkin
import com.auraplayer.ui.components.VinylTurntableSkin
import com.auraplayer.ui.components.RetroDiscmanSkin
import com.auraplayer.ui.components.RetroIpodSkin
import com.auraplayer.ui.components.AnalogVuMetersSkin
import com.auraplayer.ui.components.DynamicWaveformSeekbar
import com.auraplayer.ui.components.ExplosiveHeartBurst
import com.auraplayer.ui.components.CanvasLoopsOverlay
import com.auraplayer.ui.components.CanvasLoopTheme
import com.auraplayer.ui.components.AudioQualityDialog
import com.auraplayer.ui.components.WaveformVisualizer
import com.auraplayer.ui.theme.CursedCondensedFamily
import com.auraplayer.ui.theme.CursedCutShape
import com.auraplayer.ui.theme.CursedNotebookColors
import com.auraplayer.ui.theme.CursedSerifFamily
import com.auraplayer.ui.theme.FuturisticCutShape
import com.auraplayer.ui.theme.FuturisticHudColors
import com.auraplayer.ui.theme.hudCornerBrackets
import com.auraplayer.ui.theme.GrayscaleHighContrastFilter
import com.auraplayer.ui.theme.InkSettleEasing
import com.auraplayer.ui.theme.InkTimeLabel
import com.auraplayer.ui.theme.inkBleedPressGlow
import com.auraplayer.ui.theme.notebookHardShadow
import com.auraplayer.ui.theme.notebookReveal
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion
import com.auraplayer.data.repository.SettingsManager
import com.auraplayer.ui.deathnote.DeathNoteAtmosphereLayer
import com.auraplayer.ui.deathnote.CreatorAuraOverlay
import com.auraplayer.ui.deathnote.ClockTowerWatermark
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteCreatorBadge
import com.auraplayer.ui.deathnote.DeathNoteChamferButton
import com.auraplayer.ui.deathnote.DeathNoteDeathTimer
import com.auraplayer.ui.deathnote.DeathNoteHudRow
import com.auraplayer.ui.deathnote.DeathNoteTrackChangeOverlay
import com.auraplayer.ui.deathnote.DeathNoteModeSwitchOverlay
import com.auraplayer.ui.deathnote.DeathNoteLogic
import com.auraplayer.ui.deathnote.DeathNoteMetadataPanel
import com.auraplayer.ui.deathnote.DeathNoteProgressOverlay
import com.auraplayer.ui.deathnote.DeathNoteSeal
import com.auraplayer.ui.deathnote.HoloWaveform
import com.auraplayer.ui.deathnote.ShinigamiEyeCorner
import com.auraplayer.ui.deathnote.ShinigamiEyesToggle
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.deathNoteAccentColor
import com.auraplayer.ui.deathnote.deathNoteChamferPanel
import com.auraplayer.ui.deathnote.deathNoteGlitchPress
import com.auraplayer.ui.deathnote.deathNotePanelEntrance
import com.auraplayer.ui.viewmodel.PlayerEvent
import com.auraplayer.ui.viewmodel.LyricsViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.auraplayer.ui.components.MysteriousThemeDialog
import com.auraplayer.ui.components.ArcaneMonolithSkin
import com.auraplayer.ui.components.ArcaneFrequencyDialog
import com.auraplayer.ui.components.PhantomMistOverlay
import com.auraplayer.audio.LunarPhaseManager
import com.auraplayer.ui.components.StellarConstellationBanner
import com.auraplayer.ui.components.NecronomicScrollText
import com.auraplayer.ui.components.OracleCard
import com.auraplayer.ui.components.predictDailySong
import com.auraplayer.data.repository.PlaylistManager
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.auraplayer.service.PlaybackService
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.auraplayer.ui.components.HudEmptyState
import com.auraplayer.ui.components.HudScreenHeader
import com.auraplayer.ui.theme.HudReadability
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.model.RepeatMode
import com.auraplayer.data.repository.SongLyrics
import com.auraplayer.ui.components.AquaZenDialog
import com.auraplayer.ui.components.AuraSanctuaryDialog
import com.auraplayer.ui.components.HoloCockpitDialog
import com.auraplayer.ui.components.MinidiscRetroDialog
import com.auraplayer.ui.components.SupercarCockpitDialog
import com.auraplayer.ui.components.AuraGalaxyDialog
import com.auraplayer.ui.components.PixelArcadeDialog
import com.auraplayer.ui.components.SteampunkPhonographDialog
import com.auraplayer.ui.components.Boombox80sDialog
import com.auraplayer.ui.components.LofiCafeDialog
import com.auraplayer.ui.components.PlayerMoreOptionsSheet
import com.auraplayer.util.AppLog
import com.auraplayer.util.QueueHudLogic
import com.auraplayer.util.ArtworkPaletteExtractor
import com.auraplayer.util.DynamicArtworkTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import java.io.File
import kotlin.math.sin
import java.util.Locale

private const val QUEUE_SWIPE_MAX_PX = 420f
private const val QUEUE_SWIPE_DISMISS_PX = 140f

private const val TAG = "PlayerScreen"

private enum class PlayerCenterMode(val label: String) {
    ART("Portada"),
    LYRICS("Letras"),
    VISUALIZER("Visualizador")
}

private data class QueueUndoSnapshot(
    val entries: List<MediaModel>,
    val mediaItems: List<androidx.media3.common.MediaItem>,
    val currentIndex: Int,
    val positionMs: Long,
    val wasPlaying: Boolean
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@androidx.media3.common.util.UnstableApi
@Composable
fun PlayerScreen(
    uiState: com.auraplayer.ui.viewmodel.PlayerUiState,
    isFavorite: Boolean,
    isShakeEnabled: Boolean,
    modifier: Modifier = Modifier,
    isWaveEnabled: Boolean = false,
    lyrics: SongLyrics?,
    isLoadingLyrics: Boolean,
    lyricsViewModel: LyricsViewModel,
    queueSongs: List<MediaModel> = emptyList(),
    librarySongs: List<MediaModel> = emptyList(),
    onQueueSongClick: (MediaModel, Int) -> Unit = { _, _ -> },
    onPlayHistorySong: (MediaModel) -> Unit = {},
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekRelative: (Long) -> Unit,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShake: () -> Unit,
    onToggleWave: () -> Unit = {},
    onOpenSoundboard: () -> Unit = {},
    onOpenWrapped: () -> Unit = {},
    onAudioFxChange: (speed: Float, pitch: Float) -> Unit,
    onOpenSleepTimer: () -> Unit,
    sleepTimerManager: com.auraplayer.audio.SleepTimerManager? = null,
    onOpenCarMode: () -> Unit = {},
    onOpenStandBy: () -> Unit = {},
    onDeleteSong: (MediaModel) -> Unit,
    vibeMode: com.auraplayer.audio.AudioVibe = com.auraplayer.audio.AudioVibe.NORMAL,
    onCycleVibe: () -> com.auraplayer.audio.AudioVibe = { com.auraplayer.audio.AudioVibe.NORMAL },
    isHapticBass: Boolean = false,
    onToggleHapticBass: () -> Unit = {},
    isFlashlightActive: Boolean = false,
    onToggleFlashlight: () -> Unit = {},
    onOpenHeadphones: () -> Unit = {},
    isHeadphonesConnected: Boolean = false,
    onSearchOnline: (String) -> Unit = {},
    onAccentChange: (String) -> Unit = {},
    onOpenFullScreenVideo: (MediaModel) -> Unit = {},
    onDownloadVideoForSong: (MediaModel) -> Unit = {},
    onDismiss: () -> Unit,
    isJudged: Boolean = false,
    showQueueInitially: Boolean = false,
    lastSkipEvent: com.auraplayer.ui.viewmodel.PlayerEvent.SkipBeforeFortySeconds? = null,
    positionState: State<Long>? = null,
    revealFractionState: State<Float>? = null
) {
    val lyricsUiState by lyricsViewModel.uiState.collectAsStateWithLifecycle()
    val currentMedia = uiState.currentMedia
    val isPlaying = uiState.isPlaying
    val currentPositionState: State<Long> =
        positionState ?: remember(uiState.positionMs) { mutableLongStateOf(uiState.positionMs) }
    val durationMs = uiState.durationMs
    val isShuffle = uiState.isShuffle
    val repeatMode = uiState.repeatMode
    val playbackSpeed = uiState.playbackSpeed
    val playbackPitch = uiState.playbackPitch
    if (currentMedia == null) return

    val effectiveDurationMs = remember(durationMs, currentMedia.duration) {
        if (durationMs > 0L) durationMs else currentMedia.duration
    }

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    // Phase 3 Death Note: preferencias reactivas (modo L y Shinigami Eyes)
    val deathNoteSettings = remember { SettingsManager.getInstance(context) }
    val lMode = deathNoteSettings.lModeEnabled
    val shinigamiEyesEnabled = deathNoteSettings.isShinigamiEyesEnabled(uiState.isCreator)
    val visualFlags = remember(lMode) { DeathNoteLogic.visualFlags(lMode) }
    val dnAccent = deathNoteAccentColor(lMode)
    // Presencia de Ryuk: manzana rota en el chip de fuente si hay cooldown o bloqueo.
    val sourceChainRevision by com.auraplayer.data.repository.SourceChainConfig.revision.collectAsState()
    var sourceClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val currentSourceName = uiState.currentTrack?.realSourceName?.takeIf { it.isNotBlank() }
        ?: currentMedia.source.ifBlank { currentMedia.realSourceName }
    val canonicalSource = remember(currentSourceName) {
        com.auraplayer.data.repository.SourceChainConfig.detectSourceForUrl(currentSourceName, currentSourceName)
    }
    val sourceCooldownMs = remember(sourceChainRevision, sourceClockMs, canonicalSource) {
        val cooldownMap = com.auraplayer.data.repository.SourceChainConfig.snapshotCooldowns(sourceClockMs)
        val matched = cooldownMap.entries.firstOrNull { (key, _) ->
            canonicalSource.isNotBlank() && (
                key.equals(canonicalSource, ignoreCase = true) ||
                    canonicalSource.contains(key, ignoreCase = true) ||
                    key.contains(canonicalSource, ignoreCase = true)
                )
        }
        matched?.value?.first?.times(1000L) ?: 0L
    }
    val sourceBlocked = remember(sourceChainRevision, canonicalSource) {
        canonicalSource in com.auraplayer.data.repository.SourceChainConfig.ORDERED_SOURCES &&
            !com.auraplayer.data.repository.SourceChainConfig.isEnabled(canonicalSource)
    }
    val sourceNeedsTick = sourceCooldownMs > 0L
    LaunchedEffect(sourceChainRevision, sourceNeedsTick, canonicalSource) {
        if (!sourceNeedsTick) return@LaunchedEffect
        while (true) {
            sourceClockMs = System.currentTimeMillis()
            kotlinx.coroutines.delay(1000L)
        }
    }

    val artworkPalette = DynamicArtworkTheme.current
    LaunchedEffect(currentMedia?.artworkUri) {
        val palette = ArtworkPaletteExtractor.extract(context, currentMedia?.artworkUri)
        DynamicArtworkTheme.update(palette)
    }

    val skinPrefs = remember { context.getSharedPreferences("aura_skin_prefs", Context.MODE_PRIVATE) }
    var centerVisualizerMode by rememberSaveable {
        mutableIntStateOf(skinPrefs.getInt("center_visualizer_mode", 0))
    }
    var lastVisualizerSkin by rememberSaveable {
        mutableIntStateOf(
            skinPrefs.getInt("center_visualizer_mode", 0).let { if (it in 1..7) it else 1 }
        )
    }
    var showLyricsView by remember { mutableStateOf(false) }
    val playerCenterMode = when {
        showLyricsView -> PlayerCenterMode.LYRICS
        centerVisualizerMode == 0 -> PlayerCenterMode.ART
        else -> PlayerCenterMode.VISUALIZER
    }
    fun setVisualizerSkin(mode: Int) {
        centerVisualizerMode = mode
        if (mode in 1..7) lastVisualizerSkin = mode
        skinPrefs.edit().putInt("center_visualizer_mode", mode).apply()
    }
    fun selectCenterMode(mode: PlayerCenterMode) {
        when (mode) {
            PlayerCenterMode.ART -> {
                showLyricsView = false
                if (centerVisualizerMode != 0) setVisualizerSkin(0)
            }
            PlayerCenterMode.LYRICS -> {
                if (centerVisualizerMode in 1..7) lastVisualizerSkin = centerVisualizerMode
                showLyricsView = true
            }
            PlayerCenterMode.VISUALIZER -> {
                showLyricsView = false
                val target = if (centerVisualizerMode in 1..7) centerVisualizerMode
                else lastVisualizerSkin.coerceIn(1, 7)
                setVisualizerSkin(target)
            }
        }
    }
    fun cycleVisualizerSkin() {
        val nextMode = (centerVisualizerMode + 1) % 8
        showLyricsView = false
        setVisualizerSkin(nextMode)
        val label = when (nextMode) {
            0 -> "Carátula Cuadrada Completa HD"
            1 -> "Vinilo Giratorio Hi-Fi"
            2 -> "Cassette Tape Retro"
            3 -> "CD Discman 2000s"
            4 -> "Espectro FFT en Vivo"
            5 -> "iPod Classic"
            6 -> "Vúmetros Analógicos Hi-Fi"
            else -> "Monolito Arcano"
        }
        Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
    }
    val reducedMotion = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    var isGyro3dEnabled by rememberSaveable { mutableStateOf(true) }
    val gyroTiltState = com.auraplayer.audio.rememberGyroscopeTilt(
        isEnabled = isGyro3dEnabled && isPlaying && inForeground && !reducedMotion
    )
    val realWaveform by com.auraplayer.audio.rememberAudioWaveform(currentMedia)
    var isVideoMode by rememberSaveable {
        mutableStateOf(currentMedia?.isVideo == true ||
            currentMedia?.path?.endsWith(".mp4", ignoreCase = true) == true ||
            currentMedia?.path?.endsWith(".mkv", ignoreCase = true) == true)
    }

    LaunchedEffect(currentMedia?.id) {
        isVideoMode = currentMedia?.isVideo == true ||
            currentMedia?.path?.endsWith(".mp4", ignoreCase = true) == true ||
            currentMedia?.path?.endsWith(".mkv", ignoreCase = true) == true
    }
    val boostPercent by com.auraplayer.audio.VolumeBoosterManager.instance.boostPercent.collectAsState()
    val hapticIntensity by com.auraplayer.audio.BassHapticManager.instance.intensity.collectAsState()
    val abPointA by com.auraplayer.audio.ABRepeatManager.instance.pointA.collectAsState()
    val abPointB by com.auraplayer.audio.ABRepeatManager.instance.pointB.collectAsState()
    val isAbActive by com.auraplayer.audio.ABRepeatManager.instance.isActive.collectAsState()
    val comfortPrefs = remember { context.getSharedPreferences("dave_ui_comfort_prefs", Context.MODE_PRIVATE) }
    var isComfortView by remember { mutableStateOf(comfortPrefs.getBoolean("is_comfort_view", true)) }
    var eyeComfortMode by remember { mutableIntStateOf(comfortPrefs.getInt("eye_comfort_mode", 0)) } // 0: Dinámico, 1: Cálido Nocturno, 2: OLED Negro Puro

    fun setComfortView(enabled: Boolean) {
        isComfortView = enabled
        comfortPrefs.edit().putBoolean("is_comfort_view", enabled).apply()
        val msg = if (enabled) "Vista Cómoda activada" else "Vista Pro Completa (Herramientas FX y VIP)"
        try {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {}
    }

    fun cycleEyeComfortMode() {
        val next = (eyeComfortMode + 1) % 3
        eyeComfortMode = next
        comfortPrefs.edit().putInt("eye_comfort_mode", next).apply()
        val msg = when (next) {
            0 -> "Visual: Dinámico Natural"
            1 -> "Visual: Luz Cálida Nocturna (Descanso Ocular)"
            else -> "Visual: OLED Negro Puro (0% Fatiga)"
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }
    val smartDjManager = remember { com.auraplayer.audio.SmartDjTransitionManager.getInstance(context) }
    val stemManager = remember { com.auraplayer.audio.StemMixerManager.getInstance(context) }
    val viralEffectsManager = remember { ViralAudioEffectsManager.getInstance(context) }

    val tubeAmpManager = remember { com.auraplayer.audio.TubeAmpManager.getInstance(context) }

    val playerPlaylistManager = remember { PlaylistManager(context) }
    var currentThemeAccentState by remember { mutableStateOf(playerPlaylistManager.getThemeAccent()) }
    val isMysteriousTheme = com.auraplayer.ui.theme.isMysteriousAccent(currentThemeAccentState)
    val isLModeActive = com.auraplayer.data.repository.SettingsManager.getInstance(context).lModeEnabled
    val lunarPhase = remember { LunarPhaseManager.getCurrentPhase() }

    // v7.5.0: retardo de letras sincronizadas (±0.5 s) persistido por canción
    val lyricsOffsetStore = remember { com.auraplayer.util.LyricsOffsetStore(context) }
    val lyricsSongKey = remember(
        currentMedia.id,
        currentMedia.rawTrackId,
        currentMedia.title,
        currentMedia.artist,
        currentMedia.duration
    ) {
        com.auraplayer.data.model.MediaIdentity.trackKey(currentMedia)
    }
    var lyricsOffsetMs by remember(lyricsSongKey) { mutableLongStateOf(lyricsOffsetStore.get(lyricsSongKey)) }
    val updateLyricsOffset: (Long) -> Unit = { rawOffset ->
        val clamped = rawOffset.coerceIn(
            -com.auraplayer.util.LyricsOffsetLogic.MAX_ABS_MS,
            com.auraplayer.util.LyricsOffsetLogic.MAX_ABS_MS
        )
        lyricsOffsetMs = clamped
        lyricsOffsetStore.set(lyricsSongKey, clamped)
    }

    // v7.6.19: tamaño de letra por pista (1,0x a 1,6x) persistido junto al retardo.
    var lyricsFontSize by remember(lyricsSongKey) { mutableFloatStateOf(lyricsOffsetStore.getFontSize(lyricsSongKey)) }
    val updateLyricsFontSize: (Float) -> Unit = { rawSize ->
        val clamped = com.auraplayer.util.LyricsOffsetLogic.normalizeFontSize(rawSize)
        lyricsFontSize = clamped
        lyricsOffsetStore.setFontSize(lyricsSongKey, clamped)
    }

    // v7.5.0: letra sincronizada en pantalla bloqueada / Wear OS.
    // Se observa la posición dentro de snapshotFlow para no recomponer la pantalla en cada tick.
    val lockLyricsLines = lyrics?.lines.orEmpty()
    val lockLyricsFallbackText = remember(lyrics) {
        if (lockLyricsLines.isEmpty()) {
            lyrics?.plainLyrics?.lines()?.firstOrNull { it.isNotBlank() }.orEmpty()
        } else ""
    }
    LaunchedEffect(deathNoteSettings.lyricsOnLockScreen, lyricsSongKey, lyricsOffsetMs, lyrics) {
        if (!deathNoteSettings.lyricsOnLockScreen) {
            com.auraplayer.util.LyricsLockScreenNotifier.cancel(context)
            return@LaunchedEffect
        }
        androidx.compose.runtime.snapshotFlow {
            if (lockLyricsLines.isNotEmpty()) {
                val pos = currentPositionState.value
                val idx = com.auraplayer.util.LyricsOffsetLogic.activeLineIndex(lockLyricsLines, pos, lyricsOffsetMs)
                val current = lockLyricsLines.getOrNull(idx)?.text.orEmpty()
                val next = lockLyricsLines.getOrNull(idx + 1)?.text
                current to next
            } else {
                lockLyricsFallbackText to null
            }
        }.distinctUntilChanged().collect { (activeText, nextText) ->
            if (activeText.isNotBlank()) {
                com.auraplayer.util.LyricsLockScreenNotifier.show(
                    context = context,
                    songTitle = currentMedia.title,
                    artist = currentMedia.artist,
                    currentLine = activeText,
                    nextLine = nextText,
                    isSynced = lyrics?.isSynced == true
                )
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { com.auraplayer.util.LyricsLockScreenNotifier.cancel(context) }
    }
    // Traducción compartida con la Página del Cuaderno a través del ViewModel único.
    val isPlayerTranslationEnabled = lyricsUiState.translationEnabled
    val playerLyricsTranslations = lyricsUiState.translations
    val isPlayerTranslating = lyricsUiState.isTranslating

    var seekBadgeText by remember { mutableStateOf("") }
    var showSeekBadge by remember { mutableStateOf(false) }
    var seekBadgeIsForward by remember { mutableStateOf(true) }
    var showHeartBurst by remember { mutableStateOf(false) }

    // Reset A-B looper whenever track changes so new song starts fresh
    LaunchedEffect(currentMedia?.id) {
        com.auraplayer.audio.ABRepeatManager.instance.clear()
    }

    LaunchedEffect(showSeekBadge) {
        if (showSeekBadge) {
            delay(850)
            showSeekBadge = false
        }
    }

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(950)
            showHeartBurst = false
        }
    }

    fun triggerPiP() {
        try {
            val act = context.findActivity()
            val params = android.app.PictureInPictureParams.Builder()
                .setAspectRatio(android.util.Rational(16, 9))
                .build()
            act?.enterPictureInPictureMode(params)
        } catch (e: Exception) {
            Toast.makeText(context, "Ventana flotante: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareSong() {
        try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/*"
                putExtra(Intent.EXTRA_STREAM, currentMedia.uri)
                putExtra(Intent.EXTRA_TEXT, "Escuchando '${currentMedia.title}' de ${currentMedia.artist} en DaVE Player")
            }
            context.startActivity(Intent.createChooser(shareIntent, "Compartir música"))
        } catch (e: Exception) {
            Toast.makeText(context, "No se pudo compartir: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    val view = LocalView.current
    val silenceTrimmerMgr = remember { SilenceTrimmerManager.getInstance(context) }
    val loudnessNormMgr = remember { LoudnessNormalizerManager.getInstance(context) }
    val zapManager = remember { ZapPreviewManager.getInstance(context) }
    val partyLinkManager = remember { PartyLinkManager.getInstance(context) }
    val playerActionScope = rememberCoroutineScope()

    var qualityInfo by remember(currentMedia.id, currentMedia.path) { mutableStateOf<com.auraplayer.data.repository.AudioQualityInfo?>(null) }
    LaunchedEffect(currentMedia.id, currentMedia.path) {
        qualityInfo = com.auraplayer.data.repository.AudioQualityAnalyzer.analyze(currentMedia, context)
    }

    val videoCoverManager = remember { com.auraplayer.data.repository.VideoCoverManager.getInstance(context) }
    var resolvedVideoCover by remember(currentMedia.id) { mutableStateOf<com.auraplayer.data.repository.ResolvedVideoCover?>(null) }
    var isResolvingVideo by remember(currentMedia.id) { mutableStateOf(false) }

    val localUi = remember {
        PlayerScreenLocalState(
            initialSpatial8D = EqualizerManager.instance.isSpatial8DEnabled,
            initialSmartDj = smartDjManager.isSmartDjEnabled,
            initialViralMode = viralEffectsManager.currentMode,
            initialNightDrc = tubeAmpManager.isNightDrcEnabled,
            initialQueueSheet = showQueueInitially,
            initialKaraokeActive = EqualizerManager.instance.isKaraokeMode,
            initialSilenceTrimmer = silenceTrimmerMgr.isEnabled,
            initialLoudnessNormalizer = loudnessNormMgr.isEnabled,
            initialBubbleActive = FloatingBubbleService.isRunning,
            initialVideoCoverEnabled = videoCoverManager.isVideoCoverEnabled
        )
    }

    val videoPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
            videoCoverManager.setCustomVideoCover(currentMedia.id, uri)
            localUi.isVideoCoverEnabled = true
            videoCoverManager.isVideoCoverEnabled = true
            resolvedVideoCover = com.auraplayer.data.repository.ResolvedVideoCover(uri, "Video Elegido")
            Toast.makeText(context, "Video asignado a la carátula", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(currentMedia.id, localUi.isVideoCoverEnabled, centerVisualizerMode, isVideoMode) {
        if (localUi.isVideoCoverEnabled && centerVisualizerMode == 0 && !isVideoMode) {
            isResolvingVideo = true
            Diagnostics.trail.record(TraceEvent.COVER)
            try {
                resolvedVideoCover = videoCoverManager.resolveVideoForSong(currentMedia)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Diagnostics.trail.record(TraceEvent.FAILED)
                resolvedVideoCover = null
            } finally {
                isResolvingVideo = false
            }
        } else {
            resolvedVideoCover = null
            isResolvingVideo = false
        }
    }

    LaunchedEffect(currentMedia.artworkUri, currentMedia.id) {
        val uri = currentMedia.artworkUri
        if (uri != null) {
            withContext(Dispatchers.IO) {
                try {
                    val loader = coil.Coil.imageLoader(context)
                    val req = coil.request.ImageRequest.Builder(context)
                        .data(uri)
                        .allowHardware(false)
                        .build()
                    val result = (loader.execute(req) as? coil.request.SuccessResult)?.drawable
                    val bmp = (result as? android.graphics.drawable.BitmapDrawable)?.bitmap
                        ?: com.auraplayer.util.AudioArtworkResolver.resolveBitmap(context, uri, targetSize = 256)
                    if (bmp != null) {
                        val color = DynamicPaletteManager.extractAccentColor(bmp)
                        withContext(Dispatchers.Main) {
                            localUi.dynamicArtworkColor = color
                        }
                    }
                } catch (e: Throwable) {
                    AppLog.d(TAG, "No se pudo extraer el color de acento de la carátula", e)
                }
            }
        } else {
            localUi.dynamicArtworkColor = null
        }
    }

    BackHandler {
        if (localUi.showPartyLinkDialog) {
            localUi.showPartyLinkDialog = false
        } else if (localUi.showZapDialog) {
            localUi.showZapDialog = false
        } else if (localUi.showRelaxAmbienceDialog) {
            localUi.showRelaxAmbienceDialog = false
        } else if (localUi.showQuickEqDialog) {
            localUi.showQuickEqDialog = false
        } else if (localUi.showFullscreenVisualizer) {
            localUi.showFullscreenVisualizer = false
        } else if (localUi.showStoryCardDialog) {
            localUi.showStoryCardDialog = false
        } else if (localUi.showPitchSpeedDialog) {
            localUi.showPitchSpeedDialog = false
        } else if (localUi.showStickerDialog) {
            localUi.showStickerDialog = false
        } else if (localUi.showCutterDialog) {
            localUi.showCutterDialog = false
        } else if (localUi.showQueueSheet) {
            localUi.showQueueSheet = false
        } else if (localUi.showMoreToolsSheet) {
            localUi.showMoreToolsSheet = false
        } else if (localUi.showAudioSpecSheet) {
            localUi.showAudioSpecSheet = false
        } else if (showLyricsView) {
            showLyricsView = false
        } else if (localUi.showFxDialog) {
            localUi.showFxDialog = false
        } else if (localUi.showDeleteConfirmDialog) {
            localUi.showDeleteConfirmDialog = false
        } else {
            onDismiss()
        }
    }

    val activeAccent = when {
        lMode -> DeathNoteColors.ColdTeal
        isMysteriousTheme -> DeathNoteColors.BloodRed
        else -> localUi.dynamicArtworkColor ?: MaterialTheme.colorScheme.primary
    }

    val themePrimary = MaterialTheme.colorScheme.primary
    val themeSecondary = MaterialTheme.colorScheme.secondary

    // Dynamic Atmospheric Gradient Background (100% Opaque, zero bleed-through)
    val dynamicBg = remember(currentMedia.id, localUi.dynamicArtworkColor, themePrimary, themeSecondary) {
        val baseColor = localUi.dynamicArtworkColor
        if (baseColor != null) {
            val topColor = Color(
                red = (baseColor.red * 0.45f + 0.05f).coerceIn(0f, 1f),
                green = (baseColor.green * 0.45f + 0.06f).coerceIn(0f, 1f),
                blue = (baseColor.blue * 0.45f + 0.10f).coerceIn(0f, 1f),
                alpha = 1.0f
            )
            listOf(
                topColor,
                Color(0xFF101524),
                Color(0xFF070A12)
            )
        } else {
            val topColor = Color(
                red = (themePrimary.red * 0.35f + 0.04f).coerceIn(0f, 1f),
                green = (themePrimary.green * 0.35f + 0.05f).coerceIn(0f, 1f),
                blue = (themePrimary.blue * 0.35f + 0.08f).coerceIn(0f, 1f),
                alpha = 1.0f
            )
            val midColor = Color(
                red = (themeSecondary.red * 0.20f + 0.03f).coerceIn(0f, 1f),
                green = (themeSecondary.green * 0.20f + 0.04f).coerceIn(0f, 1f),
                blue = (themeSecondary.blue * 0.20f + 0.07f).coerceIn(0f, 1f),
                alpha = 1.0f
            )
            listOf(topColor, midColor, Color(0xFF070A12))
        }
    }

    val rootBackgroundBrush = remember(artworkPalette, dynamicBg) {
        val palette = artworkPalette
        if (palette != null) {
            Brush.verticalGradient(
                listOf(
                    palette.seed.copy(alpha = 0.35f),
                    Color(0xFF0B0E1A),
                    palette.accent.copy(alpha = 0.18f)
                )
            )
        } else {
            Brush.verticalGradient(dynamicBg)
        }
    }

    // 3D Parallax Tilt state on Center Artwork
    val animatedTiltX by animateFloatAsState(
        targetValue = localUi.tiltX,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "localUi.tiltX"
    )
    val animatedTiltY by animateFloatAsState(
        targetValue = localUi.tiltY,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "localUi.tiltY"
    )

    // On-Screen HUD for Gestures (Volume & Brightness)

    val coroutineScope = rememberCoroutineScope()
    val shuffleRotation = remember { Animatable(0f) }
    val repeatBounce = remember { Animatable(1f) }
    val swipeOffsetX = remember { Animatable(0f) }
    val prevNudge = remember { Animatable(0f) }
    val nextNudge = remember { Animatable(0f) }
    val artPlayingScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.93f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "artPlayingScale"
    )

    // Hardware-accelerated continuous vinyl rotation (RenderThread / GPU execution with zero Compose recomposition)
    val vinylRotation = remember { Animatable(0f) }

    LaunchedEffect(currentMedia.id, reducedMotion, inForeground) {
        localUi.supernovaTrigger = System.currentTimeMillis()
        if (reducedMotion) {
            vinylRotation.snapTo(0f)
            return@LaunchedEffect
        }
        if (!inForeground) return@LaunchedEffect
        launch {
            vinylRotation.animateTo(
                targetValue = vinylRotation.value + 720f,
                animationSpec = tween(700, easing = FastOutSlowInEasing)
            )
        }
    }

    LaunchedEffect(isPlaying, reducedMotion, inForeground) {
        if (reducedMotion) {
            vinylRotation.snapTo(0f)
            return@LaunchedEffect
        }
        if (isPlaying && inForeground) {
            while (isActive) {
                vinylRotation.animateTo(
                    targetValue = vinylRotation.value + 360f,
                    animationSpec = tween(12000, easing = LinearEasing)
                )
            }
        }
    }

    // Anti-Gravity Levitation Oscillation (RenderThread zero-recomposition animation)
    // Solo corre reproduciendo, en primer plano y sin reduced motion.
    val levitationModifier = if (isPlaying && inForeground && !reducedMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "player_infinite")
        val levitationPhase = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(3400, easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "levitationPhase"
        )
        Modifier.graphicsLayer {
            translationY = kotlin.math.sin(levitationPhase.value) * 6.dp.toPx()
        }
    } else {
        Modifier.graphicsLayer { translationY = 0f }
    }

    val audioBadgeText = remember(currentMedia.path) {
        val ext = File(currentMedia.path).extension.lowercase()
        when (ext) {
            "flac" ->"FLAC • 24-BIT / 96kHz LOSSLESS"
            "wav" ->"WAV • 1411 KBPS LOSSLESS"
            "ape" ->"APE • MONKEY'S AUDIO"
            "dsf","dff" ->"DSD • DIRECT STREAM DIGITAL"
            "m4a","alac" ->"ALAC / M4A • LOSSLESS"
            "aac" ->"AAC • 256 KBPS VBR"
            "ogg","opus" ->"OPUS • HI-RES STEREO"
            else -> "MP3 • 320 KBPS HQ AUDIO"
        }
    }

    LaunchedEffect(localUi.isHudVisible) {
        if (localUi.isHudVisible) {
            delay(1200)
            localUi.isHudVisible = false
        }
    }

    val playerGesturesEnabled = deathNoteSettings.playerGesturesEnabled
    val gestureVolumeEnabled = deathNoteSettings.gestureVolumeEnabled
    val gestureBrightnessEnabled = deathNoteSettings.gestureBrightnessEnabled
    val gestureDoubleTapEnabled = deathNoteSettings.gestureDoubleTapEnabled
    val gestureSwipeTrackEnabled = deathNoteSettings.gestureSwipeTrackEnabled
    val focusModeEnabled = deathNoteSettings.focusModeEnabled
    val focusHideArtwork = focusModeEnabled && deathNoteSettings.focusHideArtwork
    val focusHideLyrics = focusModeEnabled && deathNoteSettings.focusHideLyrics
    val focusHideSecondaryControls = focusModeEnabled && deathNoteSettings.focusHideSecondaryControls
    val gestureHelpPrefs = remember { context.getSharedPreferences("dave_player_gesture_help_prefs", Context.MODE_PRIVATE) }
    var showGestureHelp by remember {
        mutableStateOf(playerGesturesEnabled && !gestureHelpPrefs.getBoolean("seen", false))
    }
    val latestSpeedForGestures by androidx.compose.runtime.rememberUpdatedState(playbackSpeed)
    val latestPitchForGestures by androidx.compose.runtime.rememberUpdatedState(playbackPitch)

    Surface(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(localUi.isPocketLocked, playerGesturesEnabled) {
                if (localUi.isPocketLocked || !playerGesturesEnabled) return@pointerInput
                detectVerticalDragGestures(
                    onVerticalDrag = { change, dragAmount ->
                        if (localUi.isPocketLocked) return@detectVerticalDragGestures
                        val isLeftSide = change.position.x < size.width / 2f
                        if (isLeftSide) {
                            if (!deathNoteSettings.gestureBrightnessEnabled) return@detectVerticalDragGestures
                            // Brightness Gesture (Left side)
                            val activity = context.findActivity()
                            activity?.let { act ->
                                val window = act.window
                                val params = window.attributes
                                val currentBrightness = if (params.screenBrightness < 0) {
                                    Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f
                                } else params.screenBrightness

                                val delta = -dragAmount / 400f
                                val newBrightness = (currentBrightness + delta).coerceIn(0.05f, 1.0f)
                                params.screenBrightness = newBrightness
                                window.attributes = params

                                localUi.hudIcon = Icons.Default.Brightness6
                                localUi.hudPercent = newBrightness
                                localUi.hudText = "Brillo: ${(newBrightness * 100).toInt()}%"
                                AuraHaptic.tick(view)
                                localUi.isHudVisible = true
                            }
                        } else {
                            if (!deathNoteSettings.gestureVolumeEnabled) return@detectVerticalDragGestures
                            // Volume Gesture (Right side)
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                            val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            val delta = if (dragAmount < -12) 1 else if (dragAmount > 12) -1 else 0
                            if (delta != 0) {
                                val newVol = (currentVol + delta).coerceIn(0, maxVol)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0)
                                val pct = (newVol.toFloat() / maxVol.toFloat())
                                localUi.hudIcon = Icons.AutoMirrored.Filled.VolumeUp
                                localUi.hudPercent = pct
                                localUi.hudText = "Volumen: ${(pct * 100).toInt()}%"
                                AuraHaptic.tick(view)
                                localUi.isHudVisible = true
                            }
                        }
                    }
                )
            }
            // v7.5.0: gestos rápidos del reproductor
            // - Doble toque izquierda/derecha: ±10 s
            // - Pulsación larga: velocidad 2x temporal (se restaura al soltar)
            .pointerInput(localUi.isPocketLocked, playerGesturesEnabled) {
                if (localUi.isPocketLocked || !playerGesturesEnabled) return@pointerInput
                var boosted = false
                var preBoostSpeed = 1.0f
                var preBoostPitch = 1.0f
                detectTapGestures(
                    onDoubleTap = doubleTap@{ offset ->
                        if (!deathNoteSettings.gestureDoubleTapEnabled) return@doubleTap
                        val seekBack = offset.x < size.width / 2f
                        onSeekRelative(if (seekBack) -10000L else 10000L)
                        localUi.hudIcon = if (seekBack) Icons.Default.FastRewind else Icons.Default.FastForward
                        localUi.hudPercent = 0.5f
                        localUi.hudText = if (seekBack) "Retroceder 10 s" else "Avanzar 10 s"
                        localUi.isHudVisible = true
                        AuraHaptic.click(view)
                    },
                    onLongPress = {
                        // Captura la velocidad previa antes de cambiar a 2x: al soltar
                        // debe restaurarse esa velocidad, no el 2x recién aplicado.
                        if (!boosted) {
                            preBoostSpeed = latestSpeedForGestures
                            preBoostPitch = latestPitchForGestures
                        }
                        boosted = true
                        onAudioFxChange(2.0f, preBoostPitch)
                        localUi.hudIcon = Icons.Default.FastForward
                        localUi.hudPercent = 0.8f
                        localUi.hudText = "Velocidad 2x (mantén pulsado)"
                        localUi.isHudVisible = true
                        AuraHaptic.heavy(view)
                    },
                    onPress = {
                        try {
                            tryAwaitRelease()
                        } finally {
                            if (boosted) {
                                boosted = false
                                onAudioFxChange(preBoostSpeed, preBoostPitch)
                                localUi.hudText = "Velocidad ${"%.1f".format(preBoostSpeed)}x"
                                localUi.isHudVisible = true
                            }
                        }
                    }
                )
            }
            // - Deslizar horizontal: siguiente / anterior canción
            .pointerInput(localUi.isPocketLocked, playerGesturesEnabled) {
                if (localUi.isPocketLocked || !playerGesturesEnabled) return@pointerInput
                var totalDrag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        if (!deathNoteSettings.gestureSwipeTrackEnabled) return@detectHorizontalDragGestures
                        change.consume()
                        totalDrag += dragAmount
                    },
                    onDragEnd = {
                        if (!deathNoteSettings.gestureSwipeTrackEnabled) {
                            totalDrag = 0f
                            return@detectHorizontalDragGestures
                        }
                        if (kotlin.math.abs(totalDrag) > 140f) {
                            val nextTrack = totalDrag < 0f
                            if (nextTrack) onNextClick() else onPreviousClick()
                            localUi.hudIcon = if (nextTrack) Icons.Default.SkipNext else Icons.Default.SkipPrevious
                            localUi.hudPercent = 0.5f
                            localUi.hudText = if (nextTrack) "Siguiente canción" else "Canción anterior"
                            localUi.isHudVisible = true
                            AuraHaptic.heavy(view)
                        }
                        totalDrag = 0f
                    },
                    onDragCancel = { totalDrag = 0f }
                )
            },
        color = Color(0xFF070A12)
    ) {
        val comfortBackground = when (eyeComfortMode) {
            1 -> Brush.verticalGradient(listOf(Color(0xFF191108), Color(0xFF0D0804)))
            2 -> Brush.verticalGradient(listOf(Color(0xFF000000), Color(0xFF000000)))
            else -> if (isMysteriousTheme || centerVisualizerMode == 7) {
                if (lMode) {
                    Brush.verticalGradient(
                        colors = listOf(
                            DeathNoteColors.Void,
                            Color(0xFF07090A),
                            DeathNoteColors.Void
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            DeathNoteColors.Void,
                            DeathNoteColors.Void,
                            Color(0xFF09090B)
                        )
                    )
                }
            } else {
                rootBackgroundBrush
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(comfortBackground)
        ) {
            if (isMysteriousTheme && eyeComfortMode == 0) {
                com.auraplayer.ui.components.MysteriousAtmosphereLayer(
                    intensity = 1.0f,
                    isPlaying = isPlaying
                )
                // Marca de agua de torre del reloj + capa Death Note (scanlines/grid/hex)
                ClockTowerWatermark(
                    positionMs = 0L,
                    durationMs = effectiveDurationMs,
                    isPlaying = isPlaying,
                    trackKey = currentMedia.id,
                    lMode = lMode,
                    modifier = Modifier.fillMaxSize(),
                    positionState = currentPositionState
                )
                DeathNoteAtmosphereLayer(
                    modifier = Modifier.fillMaxSize(),
                    isPlaying = isPlaying,
                    lMode = lMode,
                    isCreator = uiState.isCreator
                )
            }
            if (eyeComfortMode == 0) {
                // Subtle grayscale background wash (never washes out the dark notebook ink)
                if (currentMedia.artworkUri != null && !isMysteriousTheme) {
                    val blurredBgRequest = remember(currentMedia.artworkUri) {
                        coil.request.ImageRequest.Builder(context)
                            .data(currentMedia.artworkUri)
                            .size(96, 96)
                            .precision(coil.size.Precision.EXACT)
                            .allowHardware(true)
                            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
                            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
                            .crossfade(false)
                            .build()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.06f
                                scaleY = 1.06f
                            }
                    ) {
                        AsyncImage(
                            model = blurredBgRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        Modifier.blur(20.dp)
                                    } else {
                                        Modifier
                                    }
                                )
                                .alpha(if (isComfortView) 0.38f else 0.55f)
                        )
                    }

                    // Gradient scrim for optimal contrast, readability, and glassmorphism depth
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.45f),
                                        Color.Black.copy(alpha = 0.60f),
                                        Color(0xFF060913).copy(alpha = 0.88f)
                                    )
                                )
                            )
                    )
                }

                // Active Visualizer Overlay (Single active engine to eliminate overdraw and battery drain)
                if (!isComfortView) {
                    if (isMysteriousTheme || centerVisualizerMode == 7) {
                        PhantomMistOverlay(
                            accentColor = activeAccent,
                            secondaryColor = MaterialTheme.colorScheme.secondary,
                            bassEnergy = com.auraplayer.audio.RealtimeVisualizerManager.instance.getBassEnergy(isPlaying),
                            isPlaying = isPlaying
                        )
                    } else {
                        FluidAmbilightGlow(
                            primaryColor = dynamicBg.firstOrNull() ?: MaterialTheme.colorScheme.primary,
                            secondaryColor = dynamicBg.getOrNull(1) ?: MaterialTheme.colorScheme.secondary,
                            isPlaying = isPlaying
                        )
                    }
                }
            } else if (eyeComfortMode == 1) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color(0x22F59E0B), Color(0x0C78350F), Color.Transparent),
                                radius = 1200f
                            )
                        )
                )
            }

            if (!isComfortView) {
                CanvasLoopsOverlay(theme = localUi.currentCanvasLoop, isPlaying = isPlaying)
                if (localUi.isEdgeLightingEnabled) {
                    EdgeLighting(isPlaying = isPlaying)
                }
            }
            val configuration = LocalConfiguration.current
            val screenWidth = configuration.screenWidthDp.dp
            val screenHeight = configuration.screenHeightDp.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Swipe-down dismiss handle
                Box(
                    modifier = Modifier
                        .padding(bottom = 6.dp)
                        .width(42.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.28f))
                )

                PlayerColumnSection {
                // Header bar (swipe down to dismiss)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(HudReadability.topScrimBrush(), RoundedCornerShape(14.dp))
                        .pointerInput(Unit) {
                            detectVerticalDragGestures { _, dragAmount ->
                                if (dragAmount > 20f) {
                                    AuraHaptic.click(view)
                                    onDismiss()
                                }
                            }
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Minimize & PiP
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp).bounceClick()) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Minimizar",
                                modifier = Modifier.size(28.dp),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = {
                            AuraHaptic.click(view)
                            triggerPiP()
                        }, modifier = Modifier.size(48.dp).bounceClick()) {
                            Icon(
                                imageVector = Icons.Default.PictureInPictureAlt,
                                contentDescription = "Modo PiP Cápsula Flotante",
                                modifier = Modifier.size(19.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // Center: DaVE PLAYER & Clean Core Pills
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .clickable { localUi.showAudioSpecSheet = true }
                                .bounceClick()
                        ) {
                            Text(
                                text = "DaVE PLAYER",
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = when (eyeComfortMode) {
                                    1 -> Color(0xFFF59E0B)
                                    2 -> Color(0xFFE2E8F0)
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                letterSpacing = 1.8.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (isPlaying && inForeground && !reducedMotion) {
                                Spacer(modifier = Modifier.width(5.dp))
                                val eqTransition = rememberInfiniteTransition(label = "player_eq_bars")
                                val bar1 by eqTransition.animateFloat(
                                    initialValue = 0.25f,
                                    targetValue = 0.95f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(420, easing = FastOutSlowInEasing),
                                        repeatMode = AnimRepeatMode.Reverse
                                    ),
                                    label = "eqBar1"
                                )
                                val bar2 by eqTransition.animateFloat(
                                    initialValue = 0.85f,
                                    targetValue = 0.30f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(310, easing = FastOutSlowInEasing),
                                        repeatMode = AnimRepeatMode.Reverse
                                    ),
                                    label = "eqBar2"
                                )
                                val bar3 by eqTransition.animateFloat(
                                    initialValue = 0.40f,
                                    targetValue = 1.0f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(520, easing = FastOutSlowInEasing),
                                        repeatMode = AnimRepeatMode.Reverse
                                    ),
                                    label = "eqBar3"
                                )
                                val eqColor = when {
                                    isMysteriousTheme || centerVisualizerMode == 7 -> Color(0xFF00E5FF)
                                    eyeComfortMode == 1 -> Color(0xFFF59E0B)
                                    eyeComfortMode == 2 -> Color(0xFFE2E8F0)
                                    else -> MaterialTheme.colorScheme.primary
                                }
                                Canvas(
                                    modifier = Modifier.size(width = 12.dp, height = 11.dp)
                                ) {
                                    val barW = 2.5.dp.toPx()
                                    val space = 2.dp.toPx()
                                    val r = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                                    val h1 = (bar1 * size.height).coerceAtLeast(2.dp.toPx())
                                    val h2 = (bar2 * size.height).coerceAtLeast(2.dp.toPx())
                                    val h3 = (bar3 * size.height).coerceAtLeast(2.dp.toPx())
                                    drawRoundRect(eqColor, Offset(0f, size.height - h1), Size(barW, h1), r)
                                    drawRoundRect(eqColor, Offset(barW + space, size.height - h2), Size(barW, h2), r)
                                    drawRoundRect(eqColor, Offset((barW + space) * 2f, size.height - h3), Size(barW, h3), r)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                        ) {
                            // Pill 1: Vista Cómoda vs Pro Switcher
                            Surface(
                                onClick = {
                                    AuraHaptic.click(view)
                                    setComfortView(!isComfortView)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isComfortView) Color(0xFF10B981).copy(alpha = 0.20f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, if (isComfortView) Color(0xFF10B981).copy(alpha = 0.60f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                modifier = Modifier.bounceClick()
                            ) {
                                Text(
                                    text = if (isComfortView) "Cómoda" else "Pro",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isComfortView) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }

                            // Pill 2: Selector de Skin (Carátula / Vinilo / Cassette / CD...)
                            val currentSkinLabel = when (centerVisualizerMode) {
                                0 -> "Carátula"
                                1 -> "Vinilo"
                                2 -> "Cassette"
                                3 -> "CD"
                                4 -> "Espectro"
                                5 -> "iPod"
                                6 -> "Vúmetros"
                                else -> "Monolito"
                            }
                            Surface(
                                onClick = {
                                    AuraHaptic.click(view)
                                    cycleVisualizerSkin()
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                                modifier = Modifier.bounceClick()
                            ) {
                                Text(
                                    text = currentSkinLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }

                            // Pill 3: Modo Arcano & Misterioso Enigma
                            Surface(
                                onClick = {
                                    AuraHaptic.click(view)
                                    localUi.showMysteriousThemeDialog = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isMysteriousTheme) Color(0xFF7C3AED).copy(alpha = 0.28f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isMysteriousTheme) Brush.horizontalGradient(listOf(Color(0xFFA855F7), Color(0xFF00E5FF)))
                                    else Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.40f), Color(0xFFA855F7).copy(alpha = 0.30f)))
                                ),
                                modifier = Modifier.bounceClick()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (isMysteriousTheme) "Arcano: ON" else "Enigma",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isMysteriousTheme) Color(0xFFE9D5FF) else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // Right: Unified Action Buttons (Modo Zen, Favorito, Letras, Cola, Cast, Más)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        // 0. Modo Zen (Limpia distracciones dejando solo carátula y controles)
                        IconButton(
                            onClick = {
                                AuraHaptic.click(view)
                                localUi.isZenMode = !localUi.isZenMode
                                Toast.makeText(
                                    context,
                                    if (localUi.isZenMode) "Modo Zen activado" else "Controles completos",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier.size(48.dp).bounceClick()
                        ) {
                            Icon(
                                imageVector = if (localUi.isZenMode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Modo Zen",
                                tint = if (localUi.isZenMode) activeAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        AnimatedVisibility(visible = !localUi.isZenMode && !focusHideSecondaryControls) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                // 1. Favorito
                                IconButton(onClick = {
                                    AuraHaptic.heavy(view)
                                    onToggleFavorite()
                                    showHeartBurst = true
                                }, modifier = Modifier.size(48.dp).deathNoteGlitchPress().bounceClick()) {
                                    com.auraplayer.ui.deathnote.RyukAppleIcon(
                                        isFavorite = isFavorite,
                                        size = 20.dp,
                                        activeColor = if (lMode) DeathNoteColors.ColdTeal else DeathNoteColors.BloodRed,
                                        inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                // 2. Letras / Portada Toggle
                                IconButton(
                                    onClick = {
                                        AuraHaptic.click(view)
                                        selectCenterMode(
                                            if (showLyricsView) PlayerCenterMode.ART else PlayerCenterMode.LYRICS
                                        )
                                    },
                                    modifier = Modifier.size(48.dp).bounceClick()
                                ) {
                                    Icon(
                                        imageVector = if (showLyricsView) Icons.Default.Album else Icons.Default.Mic,
                                        contentDescription = "Letras",
                                        tint = if (showLyricsView) Color(0xFFEC4899) else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                // 3. Cola de Reproducción
                                IconButton(onClick = { localUi.showQueueSheet = true }, modifier = Modifier.size(48.dp).bounceClick()) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                        contentDescription = "Cola de Reproducción",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                // 3.5 Transmitir a Smart TV (Wi-Fi DLNA / Cast)
                                IconButton(
                                    onClick = {
                                        AuraHaptic.click(view)
                                        localUi.showSmartTvCastDialog = true
                                    },
                                    modifier = Modifier.size(48.dp).bounceClick()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Cast,
                                        contentDescription = "Transmitir a Smart TV",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }

                        // 4. Más Herramientas (Audífonos, Temporizador, Confort Ocular, Aura, etc.)
                        IconButton(onClick = {
                            AuraHaptic.click(view)
                            localUi.showMoreToolsSheet = true
                        }, modifier = Modifier.size(48.dp).bounceClick()) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Más herramientas de reproducción",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                }
                PlayerColumnSection {
                // YouTube Music Style Switcher: [ Canción | Video ] (solo si la pista contiene video o está en modo video)
                val hasVideoContent = remember(currentMedia.id, currentMedia.path, isVideoMode) {
                    isVideoMode || currentMedia.isVideo ||
                        currentMedia.path.endsWith(".mp4", ignoreCase = true) ||
                        currentMedia.path.endsWith(".mkv", ignoreCase = true) ||
                        currentMedia.path.endsWith(".webm", ignoreCase = true)
                }
                if (hasVideoContent) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 1.dp, bottom = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                    Row(
                        modifier = Modifier
                            .shadow(4.dp, RoundedCornerShape(20.dp), spotColor = Color.Black.copy(alpha = 0.5f))
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF1E2840), Color(0xFF0F1424))
                                )
                            )
                            .padding(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Canción Tab
                        Box(
                            modifier = Modifier
                                .shadow(if (!isVideoMode) 3.dp else 0.dp, RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp))
                                .then(
                                    if (!isVideoMode) {
                                        Modifier.background(Brush.verticalGradient(listOf(activeAccent, activeAccent.copy(alpha = 0.7f))))
                                    } else {
                                        Modifier.background(Color.Transparent)
                                    }
                                )
                                .clickable {
                                    AuraHaptic.click(view)
                                    isVideoMode = false
                                }
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = if (!isVideoMode) Color.White else Color.Gray,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Canción",
                                    fontSize = 12.sp,
                                    fontWeight = if (!isVideoMode) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (!isVideoMode) Color.White else Color.Gray
                                )
                            }
                        }

                        // Video Tab
                        Box(
                            modifier = Modifier
                                .shadow(if (isVideoMode) 3.dp else 0.dp, RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp))
                                .then(
                                    if (isVideoMode) {
                                        Modifier.background(Brush.verticalGradient(listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9))))
                                    } else {
                                        Modifier.background(Color.Transparent)
                                    }
                                )
                                .clickable {
                                    AuraHaptic.click(view)
                                    isVideoMode = true
                                }
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Videocam,
                                    contentDescription = null,
                                    tint = if (isVideoMode) Color.White else Color.Gray,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Video",
                                    fontSize = 12.sp,
                                    fontWeight = if (isVideoMode) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (isVideoMode) Color.White else Color.Gray
                                )
                            }
                        }
                    }
                }
                }

                // v7.5.1: modos deslizables del reproductor (Portada / Letras / Visualizador)
                var modeSwipeAccum by remember { mutableFloatStateOf(0f) }
                if (!focusHideSecondaryControls) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 1.dp, bottom = 3.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0D1222).copy(alpha = 0.9f))
                            .border(1.dp, activeAccent.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
                            .pointerInput(localUi.isPocketLocked, playerCenterMode, playerGesturesEnabled) {
                                if (localUi.isPocketLocked || !playerGesturesEnabled) return@pointerInput
                                detectHorizontalDragGestures(
                                    onDragStart = { modeSwipeAccum = 0f },
                                    onHorizontalDrag = { change, dragAmount ->
                                        if (!deathNoteSettings.gestureSwipeTrackEnabled) return@detectHorizontalDragGestures
                                        change.consume()
                                        modeSwipeAccum += dragAmount
                                    },
                                    onDragEnd = {
                                        if (!deathNoteSettings.gestureSwipeTrackEnabled) {
                                            modeSwipeAccum = 0f
                                            return@detectHorizontalDragGestures
                                        }
                                        val modes = PlayerCenterMode.entries
                                        val currentIdx = modes.indexOf(playerCenterMode)
                                        if (modeSwipeAccum < -48f) {
                                            selectCenterMode(modes[(currentIdx + 1) % modes.size])
                                            AuraHaptic.tick(view)
                                        } else if (modeSwipeAccum > 48f) {
                                            selectCenterMode(modes[(currentIdx - 1 + modes.size) % modes.size])
                                            AuraHaptic.tick(view)
                                        }
                                        modeSwipeAccum = 0f
                                    },
                                    onDragCancel = { modeSwipeAccum = 0f }
                                )
                            }
                            .padding(3.dp)
                            .semantics {
                                contentDescription = "Vistas del reproductor. Desliza horizontalmente para cambiar entre Portada, Letras y Visualizador."
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerCenterMode.entries.forEach { mode ->
                            val isActiveMode = playerCenterMode == mode
                            val modeIcon = when (mode) {
                                PlayerCenterMode.ART -> Icons.Default.Album
                                PlayerCenterMode.LYRICS -> Icons.Default.Mic
                                PlayerCenterMode.VISUALIZER -> Icons.Default.GraphicEq
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(
                                        if (isActiveMode) activeAccent else Color.Transparent
                                    )
                                    .clickable {
                                        AuraHaptic.click(view)
                                        if (mode == PlayerCenterMode.VISUALIZER && isActiveMode) {
                                            cycleVisualizerSkin()
                                        } else {
                                            selectCenterMode(mode)
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .semantics {
                                        contentDescription = "${mode.label}${if (isActiveMode) ", activo" else ""}"
                                        selected = isActiveMode
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = modeIcon,
                                    contentDescription = null,
                                    tint = if (isActiveMode) Color.Black else Color(0xFFC5D2E0),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = mode.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isActiveMode) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (isActiveMode) Color.Black else Color(0xFFE2E8F0),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                }
                }

                // Center Display: Hero Album Art / Vinyl / CD / Retro Skin (Physics Deck Swipe)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 2.dp)
                        .graphicsLayer {
                            translationX = swipeOffsetX.value
                            rotationZ = (swipeOffsetX.value / 35f).coerceIn(-12f, 12f)
                            val factor = (kotlin.math.abs(swipeOffsetX.value) / 1000f).coerceAtMost(0.10f)
                            scaleX = (1f - factor) * artPlayingScale
                            scaleY = (1f - factor) * artPlayingScale
                        }
                        .pointerInput(localUi.isPocketLocked, playerGesturesEnabled) {
                            if (localUi.isPocketLocked || !playerGesturesEnabled) return@pointerInput
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (localUi.isPocketLocked || !deathNoteSettings.gestureSwipeTrackEnabled) {
                                        return@detectHorizontalDragGestures
                                    }
                                    val currentX = swipeOffsetX.value
                                    if (currentX < -80f) {
                                        AuraHaptic.heavy(view)
                                        coroutineScope.launch {
                                            swipeOffsetX.animateTo(-600f, tween(160, easing = LinearEasing))
                                            onNextClick()
                                            swipeOffsetX.snapTo(600f)
                                            swipeOffsetX.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
                                        }
                                    } else if (currentX > 80f) {
                                        AuraHaptic.heavy(view)
                                        coroutineScope.launch {
                                            swipeOffsetX.animateTo(600f, tween(160, easing = LinearEasing))
                                            onPreviousClick()
                                            swipeOffsetX.snapTo(-600f)
                                            swipeOffsetX.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
                                        }
                                    } else {
                                        coroutineScope.launch {
                                            swipeOffsetX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
                                        }
                                    }
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    if (localUi.isPocketLocked || !deathNoteSettings.gestureSwipeTrackEnabled) {
                                        return@detectHorizontalDragGestures
                                    }
                                    change.consume()
                                    coroutineScope.launch {
                                        swipeOffsetX.snapTo(swipeOffsetX.value + dragAmount)
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val artDimension = minOf(maxWidth * 0.85f, maxHeight * 0.95f)
                    val maxArtSize = artDimension.coerceAtLeast(100.dp)
                    // Ancho real de la carátula en píxeles: las zonas de doble toque (retroceso/favorito/avance)
                    // deben calcularse sobre el tamaño medido, no sobre valores fijos ni sobre Dp crudos.
                    val artWidthPx = with(LocalDensity.current) { maxArtSize.toPx() }
                    // Aura roja sutil en pista activa (oculta en modo L)
                    if (isPlaying && visualFlags.showRedAura && !isVideoMode) {
                        Box(
                            modifier = Modifier
                                .size(maxArtSize * 1.08f)
                                .graphicsLayer {
                                    val bass = com.auraplayer.audio.RealtimeVisualizerManager.instance.getBassEnergy(true)
                                    alpha = (0.55f + bass * 0.25f).coerceIn(0.35f, 0.9f)
                                }
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            DeathNoteColors.BloodRed.copy(alpha = 0.20f),
                                            DeathNoteColors.BloodRed.copy(alpha = 0.06f),
                                            Color.Transparent
                                        )
                                    ),
                                    shape = RoundedCornerShape(30.dp)
                                )
                        )
                    }
                    if (isVideoMode) {
                        // Video Player Screen
                        val activeExo = PlaybackService.activePlayer
                        val isVideoSource = currentMedia.isVideo ||
                            currentMedia.path.endsWith(".mp4", ignoreCase = true) ||
                            currentMedia.path.endsWith(".mkv", ignoreCase = true) ||
                            currentMedia.path.endsWith(".webm", ignoreCase = true)
                        val hasVideoTrack = activeExo != null && (isVideoSource || activeExo.currentTracks.groups.any { it.type == C.TRACK_TYPE_VIDEO })

                        Box(
                            modifier = Modifier
                                .size(maxArtSize)
                                .then(levitationModifier)
                                .shadow(16.dp, RoundedCornerShape(26.dp), spotColor = activeAccent.copy(alpha = 0.55f))
                                .clip(RoundedCornerShape(26.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            if (activeExo != null && hasVideoTrack) {
                                AndroidView(
                                    factory = { ctx ->
                                        PlayerView(ctx).apply {
                                            player = activeExo
                                            useController = false
                                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                            keepScreenOn = true
                                        }
                                    },
                                    update = { pv ->
                                        pv.player = activeExo
                                        pv.keepScreenOn = true
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(26.dp))
                                )

                                // Floating Fullscreen Expand Button
                                IconButton(
                                    onClick = {
                                        AuraHaptic.click(view)
                                        onOpenFullScreenVideo(currentMedia)
                                    },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp)
                                        .size(48.dp)
                                        .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Fullscreen,
                                        contentDescription = "Pantalla Completa",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Videocam,
                                        contentDescription = null,
                                        tint = activeAccent,
                                        modifier = Modifier.size(46.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Sin videoclip",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Button(
                                        onClick = {
                                            AuraHaptic.click(view)
                                            onDownloadVideoForSong(currentMedia)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = activeAccent),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.Download, null, modifier = Modifier.size(16.dp), tint = Color.Black)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Descargar Video MP4", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    } else if (!showLyricsView && !focusHideArtwork) {
                        AnimatedContent(
                            targetState = currentMedia.id,
                            transitionSpec = {
                                (slideInHorizontally(
                                    animationSpec = spring(dampingRatio = 0.76f, stiffness = 350f)
                                ) { width -> width / 10 } + fadeIn(tween(220)) + scaleIn(initialScale = 0.94f))
                                .togetherWith(
                                    slideOutHorizontally(
                                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 350f)
                                    ) { width -> -width / 10 } + fadeOut(tween(180)) + scaleOut(targetScale = 0.94f)
                                )
                            },
                            label = "visualizer_song_transition"
                        ) { targetId ->
                            // Audiophile Stage: Dynamic Ambient Bloom multi-layer halo
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isPlaying && inForeground && !reducedMotion) {
                                    val bloomTransition = rememberInfiniteTransition(label = "ambient_stage_bloom")
                                    val bloomPulse = bloomTransition.animateFloat(
                                        initialValue = 0.94f,
                                        targetValue = 1.06f,
                                        animationSpec = infiniteRepeatable(
                                            animation = tween(2600, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                                            repeatMode = AnimRepeatMode.Reverse
                                        ),
                                        label = "stage_bloom_pulse"
                                    )
                                    val outerBloomBrush = remember(activeAccent, targetId) {
                                        androidx.compose.ui.graphics.Brush.radialGradient(
                                            colors = listOf(
                                                activeAccent,
                                                Color(0xFF8B5CF6).copy(alpha = 0.25f),
                                                Color.Transparent
                                            )
                                        )
                                    }
                                    val coreBloomBrush = remember(activeAccent, targetId) {
                                        androidx.compose.ui.graphics.Brush.radialGradient(
                                            colors = listOf(
                                                activeAccent,
                                                Color(0xFF38BDF8).copy(alpha = 0.4f),
                                                Color.Transparent
                                            )
                                        )
                                    }

                                    // Outer atmospheric diffusion halo (120 FPS GPU RenderNode - zero recomposition)
                                    Box(
                                        modifier = Modifier
                                            .size(maxArtSize)
                                            .graphicsLayer {
                                                val liveBass = com.auraplayer.audio.RealtimeVisualizerManager.instance.getBassEnergy(true)
                                                val bloomScale = (0.95f + (liveBass * 0.22f)) * bloomPulse.value
                                                val bloomAlpha = (0.35f + (liveBass * 0.45f)).coerceIn(0.2f, 0.88f)
                                                scaleX = bloomScale * 1.15f
                                                scaleY = bloomScale * 1.15f
                                                alpha = (bloomAlpha * 0.45f).coerceIn(0f, 1f)
                                            }
                                            .clip(androidx.compose.foundation.shape.CircleShape)
                                            .background(outerBloomBrush)
                                    )
                                    // Core glowing aura (120 FPS GPU RenderNode - zero recomposition)
                                    Box(
                                        modifier = Modifier
                                            .size(maxArtSize)
                                            .graphicsLayer {
                                                val liveBass = com.auraplayer.audio.RealtimeVisualizerManager.instance.getBassEnergy(true)
                                                val bloomScale = (0.95f + (liveBass * 0.22f)) * bloomPulse.value
                                                val bloomAlpha = (0.35f + (liveBass * 0.45f)).coerceIn(0.2f, 0.88f)
                                                scaleX = bloomScale
                                                scaleY = bloomScale
                                                alpha = (bloomAlpha * 0.65f).coerceIn(0f, 1f)
                                            }
                                            .clip(androidx.compose.foundation.shape.CircleShape)
                                            .background(coreBloomBrush)
                                    )
                                }

                                if (isMysteriousTheme || centerVisualizerMode == 7) {
                                    // Corona de Plasma Líquido 360° reactiva a bandas FFT en tiempo real
                                    NeonPlasmaCrown(
                                        isPlaying = isPlaying,
                                        modifier = Modifier.size(maxArtSize * 1.14f),
                                        primaryColor = Color(0xFFB388FF),
                                        secondaryColor = Color(0xFF00E5FF)
                                    )
                                } else if (isPlaying) {
                                    // Anillos de pulso acústico en modo estándar
                                    AuraRippleRings(
                                        isPlaying = isPlaying,
                                        modifier = Modifier.size(maxArtSize * 1.12f),
                                        accentColor = activeAccent
                                    )
                                }

                                if (centerVisualizerMode == 0) {
                                    // Skin Carátula Cuadrada Completa (Full Square Album Art Hi-Fi)
                                    Box(
                                        modifier = Modifier
                                            .size(maxArtSize)
                                            .graphicsLayer {
                                                val (gPitch, gRoll) = if (isGyro3dEnabled) gyroTiltState.value else Pair(0f, 0f)
                                                rotationX = (animatedTiltX + gPitch).coerceIn(-18f, 18f)
                                                rotationY = (animatedTiltY + gRoll).coerceIn(-18f, 18f)
                                                cameraDistance = 14f * density
                                            }
                                            .pointerInput(Unit) {
                                                detectDragGestures(
                                                    onDragStart = {},
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        localUi.tiltX = (localUi.tiltX - dragAmount.y * 0.08f).coerceIn(-14f, 14f)
                                                        localUi.tiltY = (localUi.tiltY + dragAmount.x * 0.08f).coerceIn(-14f, 14f)
                                                    },
                                                    onDragEnd = {
                                                        localUi.tiltX = 0f
                                                        localUi.tiltY = 0f
                                                    },
                                                    onDragCancel = {
                                                        localUi.tiltX = 0f
                                                        localUi.tiltY = 0f
                                                    }
                                                )
                                            }
                                            .then(levitationModifier)
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        // Halo ambiental cuadrado (120 FPS GPU RenderNode - zero recomposition)
                                        Box(
                                            modifier = Modifier
                                                .size(maxArtSize * 1.06f)
                                                .graphicsLayer {
                                                    val liveBass = if (isPlaying) com.auraplayer.audio.RealtimeVisualizerManager.instance.getBassEnergy(true) else 0.05f
                                                    val glowAlpha = (0.35f + (liveBass * 0.55f)).coerceIn(0.2f, 0.95f)
                                                    alpha = glowAlpha * 0.70f
                                                }
                                                .background(
                                                    Brush.radialGradient(
                                                        listOf(
                                                            artworkPalette?.accent ?: activeAccent,
                                                            (artworkPalette?.seed ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.40f),
                                                            Color.Transparent
                                                        )
                                                    ),
                                                    shape = RoundedCornerShape(28.dp)
                                                )
                                        )

                                        SupernovaShockwave(
                                            trigger = localUi.supernovaTrigger,
                                            accentColor = activeAccent,
                                            secondaryColor = MaterialTheme.colorScheme.secondary
                                        )

                                        SquareAlbumArtSkin(
                                            song = currentMedia,
                                            isPlaying = isPlaying,
                                            accentColor = activeAccent,
                                            revealFraction = uiState.effectiveTrackArtRevealFraction,
                                            revealFractionState = revealFractionState,
                                            lMode = lMode,
                                            videoCoverUri = if (localUi.isVideoCoverEnabled) resolvedVideoCover?.uri else null,
                                            videoCoverUserAgent = if (localUi.isVideoCoverEnabled) resolvedVideoCover?.userAgent else null,
                                            currentPositionMs = 0L,
                                            positionState = currentPositionState,
                                            playbackSpeed = playbackSpeed,
                                            onVideoError = {
                                                videoCoverManager.invalidateCache(currentMedia.id)
                                                resolvedVideoCover = null
                                            },
                                            onTap = {
                                                AuraHaptic.click(view)
                                                cycleVisualizerSkin()
                                            },
                                            onLongPress = {
                                                Toast.makeText(context, "Carátula Cuadrada Completa HD", Toast.LENGTH_SHORT).show()
                                            },
                                            onSwipeNext = onNextClick,
                                            onSwipePrevious = onPreviousClick,
                                            onDoubleTap = { offset ->
                                                val w = artWidthPx
                                                if (offset.x < w * 0.35f) {
                                                    onSeekRelative(-10000L)
                                                    seekBadgeText = "-10s"
                                                    seekBadgeIsForward = false
                                                    showSeekBadge = true
                                                    AuraHaptic.click(view)
                                                } else if (offset.x > w * 0.65f) {
                                                    onSeekRelative(10000L)
                                                    seekBadgeText = "+10s"
                                                    seekBadgeIsForward = true
                                                    showSeekBadge = true
                                                    AuraHaptic.click(view)
                                                } else {
                                                    onToggleFavorite()
                                                    showHeartBurst = true
                                                    AuraHaptic.heavy(view)
                                                }
                                            },
                                            modifier = Modifier.fillMaxSize()
                                        )

                                        // Capa Holográfica Iridiscente reactiva al giro 3D del teléfono
                                        if (isGyro3dEnabled) {
                                            Canvas(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(26.dp))
                                                    .graphicsLayer { alpha = 0.35f }
                                            ) {
                                                val (gPitch, gRoll) = gyroTiltState.value
                                                val cx = size.width * (0.5f + ((animatedTiltY + gRoll) / 32f))
                                                val cy = size.height * (0.5f - ((animatedTiltX + gPitch) / 32f))
                                                drawCircle(
                                                    brush = Brush.radialGradient(
                                                        colors = listOf(
                                                            Color.White.copy(alpha = 0.38f),
                                                            Color(0xFF00F0FF).copy(alpha = 0.28f),
                                                            Color(0xFFEC4899).copy(alpha = 0.22f),
                                                            Color(0xFFFFD700).copy(alpha = 0.18f),
                                                            Color.Transparent
                                                        ),
                                                        center = Offset(cx, cy),
                                                        radius = size.width * 0.65f
                                                    ),
                                                    radius = size.width * 0.5f
                                                )
                                            }
                                        }

                                        // Bottom cinematic vignette scrim when video cover is active for crisp badge contrast
                                        if (localUi.isVideoCoverEnabled && resolvedVideoCover != null) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(64.dp)
                                                    .align(Alignment.BottomCenter)
                                                    .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                                                    .background(
                                                        Brush.verticalGradient(
                                                            listOf(Color.Transparent, Color(0xBA060913))
                                                        )
                                                    )
                                            )
                                        }

                                        // Floating Glassmorphic Video Cover Pill (Bottom-Right of Album Cover)
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            // Toggle Video / Foto pill (long-press clears custom video)
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(Color(0xC0090E1A))
                                                    .border(
                                                        width = 1.dp,
                                                        color = if (localUi.isVideoCoverEnabled && resolvedVideoCover != null) activeAccent.copy(alpha = 0.75f)
                                                        else Color.White.copy(alpha = 0.24f),
                                                        shape = RoundedCornerShape(14.dp)
                                                    )
                                                    .combinedClickable(
                                                        onClick = {
                                                            AuraHaptic.click(view)
                                                            val next = !localUi.isVideoCoverEnabled
                                                            localUi.isVideoCoverEnabled = next
                                                            videoCoverManager.isVideoCoverEnabled = next
                                                            val msg = if (next) "Video en Carátula activado" else "Carátula clásica activada"
                                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                        },
                                                        onLongClick = {
                                                            if (videoCoverManager.hasCustomVideoCover(currentMedia.id)) {
                                                                AuraHaptic.heavy(view)
                                                                videoCoverManager.clearCustomVideoCover(currentMedia.id)
                                                                resolvedVideoCover = null
                                                                Toast.makeText(context, "Video personalizado quitado", Toast.LENGTH_SHORT).show()
                                                            } else if (videoCoverManager.hasOfflineVideoCover(currentMedia.id)) {
                                                                AuraHaptic.heavy(view)
                                                                videoCoverManager.deleteOfflineVideoCover(currentMedia.id)
                                                                resolvedVideoCover = null
                                                                Toast.makeText(context, "Video offline eliminado", Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                    )
                                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (isResolvingVideo) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(11.dp),
                                                        strokeWidth = 1.6.dp,
                                                        color = activeAccent
                                                    )
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Text(
                                                        text = "Buscando...",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                } else {
                                                    val label = when {
                                                        !localUi.isVideoCoverEnabled -> "Foto"
                                                        resolvedVideoCover != null -> "${resolvedVideoCover!!.sourceLabel}"
                                                        else -> "Sin video"
                                                    }
                                                    Text(
                                                        text = label,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (localUi.isVideoCoverEnabled && resolvedVideoCover != null) activeAccent else Color.White.copy(alpha = 0.85f)
                                                    )
                                                }
                                            }

                                            // Save official video cover offline button
                                            if (localUi.isVideoCoverEnabled && resolvedVideoCover?.sourceLabel == "Video Oficial") {
                                                Box(
                                                    modifier = Modifier
                                                        .size(26.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xB3090E1A))
                                                        .border(1.dp, activeAccent.copy(alpha = 0.55f), CircleShape)
                                                        .clickable(enabled = !localUi.isSavingVideoOffline) {
                                                            AuraHaptic.click(view)
                                                            val currentCover = resolvedVideoCover ?: return@clickable
                                                            localUi.isSavingVideoOffline = true
                                                            playerActionScope.launch {
                                                                val saved = videoCoverManager.saveVideoCoverOffline(currentMedia, currentCover)
                                                                localUi.isSavingVideoOffline = false
                                                                if (saved != null) {
                                                                    resolvedVideoCover = saved
                                                                    Toast.makeText(context, "Video guardado para modo offline", Toast.LENGTH_SHORT).show()
                                                                } else {
                                                                    Toast.makeText(context, "No se pudo guardar el video offline", Toast.LENGTH_SHORT).show()
                                                                }
                                                            }
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (localUi.isSavingVideoOffline) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(11.dp),
                                                            strokeWidth = 1.5.dp,
                                                            color = activeAccent
                                                        )
                                                    } else {
                                                        Icon(
                                                            imageVector = Icons.Default.Download,
                                                            contentDescription = "Guardar video offline",
                                                            tint = activeAccent,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                    }
                                                }
                                            }

                                            // Pick custom local video button
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xB3090E1A))
                                                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                                    .clickable {
                                                        AuraHaptic.click(view)
                                                        videoPickerLauncher.launch("video/*")
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.VideoLibrary,
                                                    contentDescription = "Elegir video para carátula",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }
                                } else if (centerVisualizerMode == 1) {
                                    // Glowing Ambient Aura Disc with Vinyl Record Grooves (Dynamic Palette Glow)
                                     Box(
                                        modifier = Modifier
                                            .size(maxArtSize)
                                             .graphicsLayer {
                                                 val (gPitch, gRoll) = if (isGyro3dEnabled) gyroTiltState.value else Pair(0f, 0f)
                                                 rotationX = (animatedTiltX + gPitch).coerceIn(-18f, 18f)
                                                 rotationY = (animatedTiltY + gRoll).coerceIn(-18f, 18f)
                                                 cameraDistance = 14f * density
                                             }
                                             .pointerInput(Unit) {
                                                 detectDragGestures(
                                                     onDragStart = {},
                                                     onDrag = { change, dragAmount ->
                                                         change.consume()
                                                         localUi.tiltX = (localUi.tiltX - dragAmount.y * 0.08f).coerceIn(-14f, 14f)
                                                         localUi.tiltY = (localUi.tiltY + dragAmount.x * 0.08f).coerceIn(-14f, 14f)
                                                     },
                                                     onDragEnd = {
                                                         localUi.tiltX = 0f
                                                         localUi.tiltY = 0f
                                                     },
                                                     onDragCancel = {
                                                         localUi.tiltX = 0f
                                                         localUi.tiltY = 0f
                                                     }
                                                 )
                                             }
                                             .then(levitationModifier)
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        // Ambient dynamic aura glow (Optimizado a 120 FPS sin reasignacion de shaders)
                                        Box(
                                            modifier = Modifier
                                                .size(maxArtSize * 1.08f)
                                                .graphicsLayer {
                                                    val liveBass = if (isPlaying) com.auraplayer.audio.RealtimeVisualizerManager.instance.getBassEnergy(true) else 0.05f
                                                    val glowAlpha = (0.35f + (liveBass * 0.55f)).coerceIn(0.2f, 0.95f)
                                                    alpha = glowAlpha * 0.70f
                                                }
                                                .background(
                                                    Brush.radialGradient(
                                                        listOf(
                                                            artworkPalette?.accent ?: activeAccent,
                                                            (artworkPalette?.seed ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.40f),
                                                            Color.Transparent
                                                        )
                                                    ),
                                                    shape = CircleShape
                                                )
                                        )
                                        SupernovaShockwave(
                                            trigger = localUi.supernovaTrigger,
                                            accentColor = activeAccent,
                                            secondaryColor = MaterialTheme.colorScheme.secondary
                                        )

                                        VinylTurntableSkin(
                                        song = currentMedia,
                                        isPlaying = isPlaying,
                                        vinylRotationState = { vinylRotation.value },
                                        accentColor = activeAccent,
                                        onSeekRelative = onSeekRelative,
                                        onTap = {
                                            AuraHaptic.click(view)
                                            cycleVisualizerSkin()
                                        },
                                        onLongPress = {
                                            Toast.makeText(context, "Resonancia Arcana: Ecos del Vacío Estelar", Toast.LENGTH_SHORT).show()
                                            localUi.showMysteriousThemeDialog = true
                                        },
                                        onDoubleTap = { offset ->
                                            val w = artWidthPx
                                            if (offset.x < w * 0.35f) {
                                                onSeekRelative(-10000L)
                                                seekBadgeText = "-10s"
                                                seekBadgeIsForward = false
                                                showSeekBadge = true
                                                AuraHaptic.click(view)
                                            } else if (offset.x > w * 0.65f) {
                                                onSeekRelative(10000L)
                                                seekBadgeText = "+10s"
                                                seekBadgeIsForward = true
                                                showSeekBadge = true
                                                AuraHaptic.click(view)
                                            } else {
                                                onToggleFavorite()
                                                showHeartBurst = true
                                                AuraHaptic.heavy(view)
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )

                                    // Capa Holográfica Iridiscente reactiva al giro 3D del teléfono
                                    if (isGyro3dEnabled) {
                                        Canvas(
                                            modifier = Modifier
                                                .size(maxArtSize * 0.86f)
                                                .clip(CircleShape)
                                                .graphicsLayer { alpha = 0.40f }
                                        ) {
                                            val (gPitch, gRoll) = gyroTiltState.value
                                            val cx = size.width * (0.5f + ((animatedTiltY + gRoll) / 32f))
                                            val cy = size.height * (0.5f - ((animatedTiltX + gPitch) / 32f))
                                            drawCircle(
                                                brush = Brush.radialGradient(
                                                    colors = listOf(
                                                        Color.White.copy(alpha = 0.38f),
                                                        Color(0xFF00F0FF).copy(alpha = 0.28f),
                                                        Color(0xFFEC4899).copy(alpha = 0.22f),
                                                        Color(0xFFFFD700).copy(alpha = 0.18f),
                                                        Color.Transparent
                                                    ),
                                                    center = Offset(cx, cy),
                                                    radius = size.width * 0.65f
                                                ),
                                                radius = size.width * 0.5f
                                            )
                                        }
                                    }
                                }
                            } else if (centerVisualizerMode == 2) {
                                // Skin Retro Vintage: Cassette Tape Interactivo
                                CassetteTapeSkin(
                                    song = currentMedia,
                                    isPlaying = isPlaying,
                                    currentPositionMs = 0L,
                                    positionState = currentPositionState,
                                    durationMs = durationMs,
                                    onTogglePlay = onPlayPauseClick,
                                    modifier = Modifier
                                        .width(maxArtSize)
                                        .height(maxArtSize * 0.65f)
                                        .then(levitationModifier)
                                        .pointerInput(Unit) {
                                            detectTapGestures(
                                                onTap = {
                                                    AuraHaptic.click(view)
                                                    cycleVisualizerSkin()
                                                },
                                                onDoubleTap = { offset ->
                                                    val w = size.width
                                                    if (offset.x < w * 0.35f) {
                                                        onSeekRelative(-10000L)
                                                        seekBadgeText = "-10s"
                                                        seekBadgeIsForward = false
                                                        showSeekBadge = true
                                                        AuraHaptic.click(view)
                                                    } else if (offset.x > w * 0.65f) {
                                                        onSeekRelative(10000L)
                                                        seekBadgeText = "+10s"
                                                        seekBadgeIsForward = true
                                                        showSeekBadge = true
                                                        AuraHaptic.click(view)
                                                    } else {
                                                        onToggleFavorite()
                                                        showHeartBurst = true
                                                        AuraHaptic.heavy(view)
                                                    }
                                                }
                                            )
                                        }
                                )
                            } else if (centerVisualizerMode == 3) {
                                // Skin Retro 2000s: Discman CD Player con Holograma y LCD
                                RetroDiscmanSkin(
                                    song = currentMedia,
                                    isPlaying = isPlaying,
                                    currentPositionMs = 0L,
                                    positionState = currentPositionState,
                                    durationMs = durationMs,
                                    onTap = {
                                        AuraHaptic.click(view)
                                        cycleVisualizerSkin()
                                    },
                                    onDoubleTap = { offset ->
                                        val w = artWidthPx
                                        if (offset.x < w * 0.35f) {
                                            onSeekRelative(-10000L)
                                            seekBadgeText = "-10s"
                                            seekBadgeIsForward = false
                                            showSeekBadge = true
                                            AuraHaptic.click(view)
                                        } else if (offset.x > w * 0.65f) {
                                            onSeekRelative(10000L)
                                            seekBadgeText = "+10s"
                                            seekBadgeIsForward = true
                                            showSeekBadge = true
                                            AuraHaptic.click(view)
                                        } else {
                                            onToggleFavorite()
                                            showHeartBurst = true
                                            AuraHaptic.heavy(view)
                                        }
                                    },
                                    modifier = Modifier
                                        .size(maxArtSize)
                                        .then(levitationModifier)
                                )
                            } else if (centerVisualizerMode == 4) {
                                // Live Cyber Spectrum Waveform Visualizer (Real-time FFT audio engine)
                                Box(
                                    modifier = Modifier
                                        .size(maxArtSize)
                                        .then(levitationModifier)
                                        .shadow(16.dp, RoundedCornerShape(28.dp), spotColor = Color(0xFF00F0FF).copy(alpha = 0.5f))
                                        .clip(RoundedCornerShape(28.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color(0xFF131A2E), Color(0xFF090D18))
                                            )
                                        )
                                        .pointerInput(Unit) {
                                            detectTapGestures(
                                                onTap = {
                                                    AuraHaptic.click(view)
                                                    cycleVisualizerSkin()
                                                },
                                                onDoubleTap = { offset ->
                                                    val w = size.width
                                                    if (offset.x < w * 0.35f) {
                                                        onSeekRelative(-10000L)
                                                        seekBadgeText = "-10s"
                                                        seekBadgeIsForward = false
                                                        showSeekBadge = true
                                                        AuraHaptic.click(view)
                                                    } else if (offset.x > w * 0.65f) {
                                                        onSeekRelative(10000L)
                                                        seekBadgeText = "+10s"
                                                        seekBadgeIsForward = true
                                                        showSeekBadge = true
                                                        AuraHaptic.click(view)
                                                    } else {
                                                        onToggleFavorite()
                                                        showHeartBurst = true
                                                        AuraHaptic.heavy(view)
                                                    }
                                                }
                                            )
                                        }
                                        .padding(20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val numBars = 20
                                        val spacing = size.width / numBars
                                        val barWidth = spacing * 0.65f
                                        val maxHeight = size.height * 0.72f
                                        val midY = size.height / 2f

                                        for (i in 0 until numBars) {
                                            val wave = com.auraplayer.audio.RealtimeVisualizerManager.instance.getBand(i, numBars, isPlaying)
                                            val barHeight = (maxHeight * wave).coerceIn(6f, maxHeight)
                                            val x = i * spacing + (spacing - barWidth) / 2f
                                            val y = midY - (barHeight / 2f)

                                            drawRoundRect(
                                                brush = Brush.verticalGradient(
                                                    listOf(Color(0xFFFF0055), Color(0xFF8B5CF6), Color(0xFF00F0FF)),
                                                    startY = y,
                                                    endY = y + barHeight
                                                ),
                                                topLeft = Offset(x, y),
                                                size = androidx.compose.ui.geometry.Size(barWidth, barHeight),
                                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                            )
                                        }
                                    }

                                    Text(
                                        text = "ESPECTRO CYBER EN VIVO (Toca para iPod Classic)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF00F0FF).copy(alpha = 0.85f),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
                                    )
                                }
                            } else if (centerVisualizerMode == 5) {
                                // Skin Retro iPod Classic con Click Wheel Háptica
                                RetroIpodSkin(
                                    song = currentMedia,
                                    isPlaying = isPlaying,
                                    currentPositionMs = 0L,
                                    positionState = currentPositionState,
                                    durationMs = durationMs,
                                    onTap = {
                                        AuraHaptic.click(view)
                                        cycleVisualizerSkin()
                                    },
                                    onTogglePlay = onPlayPauseClick,
                                    onNext = onNextClick,
                                    onPrev = onPreviousClick,
                                    onSeekRelative = onSeekRelative,
                                    modifier = Modifier
                                        .size(maxArtSize)
                                        .then(levitationModifier)
                                )
                            } else if (centerVisualizerMode == 6) {
                                // Skin Vintage Hi-Fi: Vúmetros Analógicos de Aguja Mecánica (Canal L & R)
                                AnalogVuMetersSkin(
                                    song = currentMedia,
                                    isPlaying = isPlaying,
                                    bassEnergy = if (isPlaying) com.auraplayer.audio.RealtimeVisualizerManager.instance.getBassEnergy(true) else 0.05f,
                                    onTap = {
                                        AuraHaptic.click(view)
                                        cycleVisualizerSkin()
                                    },
                                    onDoubleTap = { offset ->
                                        val w = artWidthPx
                                        if (offset.x < w * 0.35f) {
                                            onSeekRelative(-10000L)
                                            seekBadgeText = "-10s"
                                            seekBadgeIsForward = false
                                            showSeekBadge = true
                                            AuraHaptic.click(view)
                                        } else if (offset.x > w * 0.65f) {
                                            onSeekRelative(10000L)
                                            seekBadgeText = "+10s"
                                            seekBadgeIsForward = true
                                            showSeekBadge = true
                                            AuraHaptic.click(view)
                                        } else {
                                            onToggleFavorite()
                                            showHeartBurst = true
                                            AuraHaptic.heavy(view)
                                        }
                                    },
                                    modifier = Modifier
                                        .size(maxArtSize)
                                        .then(levitationModifier)
                                )
                            } else {
                                // Skin Monolito Arcano: Obelisco de Obsidiana Cuántica & Runas
                                Box(
                                    modifier = Modifier
                                        .size(maxArtSize)
                                        .then(levitationModifier),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SupernovaShockwave(
                                        trigger = localUi.supernovaTrigger,
                                        accentColor = Color(0xFF00E5FF),
                                        secondaryColor = Color(0xFFA855F7),
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    ArcaneMonolithSkin(
                                        song = currentMedia,
                                        isPlaying = isPlaying,
                                        bassEnergy = if (isPlaying) com.auraplayer.audio.RealtimeVisualizerManager.instance.getBassEnergy(true) else 0.05f,
                                        accentColor = activeAccent,
                                        secondaryColor = MaterialTheme.colorScheme.secondary,
                                        onTap = {
                                            AuraHaptic.click(view)
                                            cycleVisualizerSkin()
                                        },
                                        onLongPress = {
                                            localUi.showArcaneFrequencyDialog = true
                                        },
                                        onDoubleTap = { offset ->
                                            val w = artWidthPx
                                            if (offset.x < w * 0.35f) {
                                                onSeekRelative(-10000L)
                                                seekBadgeText = "-10s"
                                                seekBadgeIsForward = false
                                                showSeekBadge = true
                                                AuraHaptic.click(view)
                                            } else if (offset.x > w * 0.65f) {
                                                onSeekRelative(10000L)
                                                seekBadgeText = "+10s"
                                                seekBadgeIsForward = true
                                                showSeekBadge = true
                                                AuraHaptic.click(view)
                                            } else {
                                                onToggleFavorite()
                                                showHeartBurst = true
                                                AuraHaptic.heavy(view)
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                } else if (showLyricsView && !focusHideLyrics) {
                        // Apple Music-Style Frosted Glass Synchronized & Plain Lyrics View
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .shadow(24.dp, RoundedCornerShape(28.dp), spotColor = activeAccent.copy(alpha = 0.45f))
                                .clip(RoundedCornerShape(28.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            HudReadability.ScrimBase.copy(alpha = HudReadability.LYRICS_TOP_ALPHA),
                                            HudReadability.ScrimBase.copy(alpha = HudReadability.LYRICS_BOTTOM_ALPHA)
                                        )
                                    )
                                )
                                .border(
                                    width = 1.2.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            activeAccent.copy(alpha = 0.50f),
                                            Color.White.copy(alpha = 0.12f),
                                            Color.Transparent
                                        )
                                    ),
                                    shape = RoundedCornerShape(28.dp)
                                )
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoadingLyrics) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = activeAccent, modifier = Modifier.size(36.dp))
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Buscando letras en vivo...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else if (lyrics == null || (lyrics.lines.isEmpty() && lyrics.plainLyrics.isNullOrBlank())) {
                                com.auraplayer.ui.components.HudNotice(
                                    title = "LETRAS NO DISPONIBLES",
                                    message = "No se encontraron letras en vivo para esta pista.",
                                    icon = Icons.Default.Mic,
                                    accent = activeAccent,
                                    actionLabel = "Reintentar búsqueda",
                                    onAction = {
                                        AuraHaptic.click(view)
                                        lyricsViewModel.reload()
                                    },
                                    secondaryLabel = "Buscar letra",
                                    onSecondaryAction = {
                                        AuraHaptic.click(view)
                                        localUi.showSyncedLyricsDialog = true
                                    }
                                )
                            } else {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    // Controls for lyrics
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = if (lyrics.lines.isNotEmpty()) "Sincronizado en Vivo" else "Texto Completo",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFEC4899),
                                            fontWeight = FontWeight.Bold
                                        )

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.End,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(
                                                onClick = { lyricsViewModel.setTranslationEnabled(!isPlayerTranslationEnabled) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .semantics {
                                                        contentDescription = "Traducción de letra"
                                                        stateDescription = if (isPlayerTranslationEnabled) "Activada" else "Desactivada"
                                                    }
                                            ) {
                                                Text(
                                                    text = if (isPlayerTranslationEnabled) "ES" else "TR",
                                                    color = if (isPlayerTranslationEnabled) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 12.sp
                                                )
                                            }
                                            IconButton(
                                                onClick = { updateLyricsFontSize(com.auraplayer.util.LyricsOffsetLogic.adjustFontSize(lyricsFontSize, -0.15f)) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .semantics {
                                                        contentDescription = "Menor tamaño de letra"
                                                        stateDescription = "${(lyricsFontSize * 100).toInt()} %"
                                                    }
                                            ) {
                                                Icon(Icons.Default.TextDecrease, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = { updateLyricsFontSize(com.auraplayer.util.LyricsOffsetLogic.adjustFontSize(lyricsFontSize, 0.15f)) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .semantics {
                                                        contentDescription = "Mayor tamaño de letra"
                                                        stateDescription = "${(lyricsFontSize * 100).toInt()} %"
                                                    }
                                            ) {
                                                Icon(Icons.Default.TextIncrease, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = {
                                                    val textToCopy = lyrics.plainLyrics ?: lyrics.lines.joinToString("\n") { it.text }
                                                    clipboardManager.setText(AnnotatedString(textToCopy))
                                                    Toast.makeText(context, "Letras copiadas al portapapeles", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = "Copiar", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = {
                                                    AuraHaptic.click(view)
                                                    val activeLineText = if (lyrics.lines.isNotEmpty()) {
                                                        val idx = com.auraplayer.util.LyricsOffsetLogic.activeLineIndex(
                                                            lyrics.lines,
                                                            currentPositionState.value,
                                                            lyricsOffsetMs
                                                        ).coerceAtLeast(0)
                                                        lyrics.lines.getOrNull(idx)?.text ?: ""
                                                    } else {
                                                        lyrics.plainLyrics?.lines()?.firstOrNull { it.isNotBlank() } ?: ""
                                                    }
                                                    localUi.storyCardInitialQuote = if (activeLineText.isNotBlank()) "“$activeLineText”" else ""
                                                    localUi.showStoryCardDialog = true
                                                },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.FormatQuote,
                                                    contentDescription = "Compartir verso en Story / Estado",
                                                    tint = Color(0xFFEC4899),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    AuraHaptic.click(view)
                                                    localUi.isZenMode = !localUi.isZenMode
                                                },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Fullscreen,
                                                    contentDescription = "Letras inmersivas",
                                                    tint = if (localUi.isZenMode) activeAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }

                                    if (lyrics.lines.isNotEmpty()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 6.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Ajuste de letra",
                                                fontSize = 12.sp,
                                                color = Color(0xFFC5D2E0),
                                                fontWeight = FontWeight.Medium
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "-0.5 s",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF38BDF8),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .semantics {
                                                        contentDescription = "Retrasar letra medio segundo"
                                                    }
                                                    .clickable(role = Role.Button) {
                                                        AuraHaptic.tick(view)
                                                        updateLyricsOffset(
                                                            com.auraplayer.util.LyricsOffsetLogic.adjust(lyricsOffsetMs, -500L)
                                                        )
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 12.dp)
                                            )
                                            Text(
                                                text = com.auraplayer.util.LyricsOffsetLogic.formatOffset(lyricsOffsetMs),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 4.dp)
                                            )
                                            Text(
                                                text = "+0.5 s",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF38BDF8),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .semantics {
                                                        contentDescription = "Adelantar letra medio segundo"
                                                    }
                                                    .clickable(role = Role.Button) {
                                                        AuraHaptic.tick(view)
                                                        updateLyricsOffset(
                                                            com.auraplayer.util.LyricsOffsetLogic.adjust(lyricsOffsetMs, 500L)
                                                        )
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 12.dp)
                                            )
                                        }
                                        val listState = rememberLazyListState()
                                        val activeIndex by remember(lyrics.lines, lyricsOffsetMs) {
                                            derivedStateOf {
                                                com.auraplayer.util.LyricsOffsetLogic.activeLineIndex(
                                                    lyrics.lines,
                                                    currentPositionState.value,
                                                    lyricsOffsetMs
                                                ).coerceAtLeast(0)
                                            }
                                        }

                                        LaunchedEffect(activeIndex, lyrics.lines) {
                                            if (activeIndex >= 0) {
                                                listState.animateScrollToItem(index = activeIndex)
                                                val layout = listState.layoutInfo
                                                val item = layout.visibleItemsInfo.firstOrNull { it.index == activeIndex }
                                                if (item != null) {
                                                    val viewportCenter = layout.viewportStartOffset + layout.viewportSize.height / 2
                                                    val itemCenter = item.offset + item.size / 2
                                                    val delta = (itemCenter - viewportCenter).toFloat()
                                                    if (kotlin.math.abs(delta) > 4f) {
                                                        listState.animateScrollBy(delta)
                                                    }
                                                }
                                            }
                                        }

                                        LazyColumn(
                                            state = listState,
                                            modifier = Modifier.fillMaxSize(),
                                            contentPadding = PaddingValues(top = 140.dp, bottom = 180.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            itemsIndexed(
                                                items = lyrics.lines,
                                                key = { index, line -> "${line.timeMs}_$index" },
                                                contentType = { _, _ -> "lyric_line" }
                                            ) { index, line ->
                                                val isActive = index == activeIndex
                                                val lyricScale by androidx.compose.animation.core.animateFloatAsState(
                                                    targetValue = if (isActive) 1.05f else 0.95f,
                                                    animationSpec = androidx.compose.animation.core.spring(
                                                        dampingRatio = 0.75f,
                                                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                                                    ),
                                                    label = "lyric_scale"
                                                )
                                                val lyricAlpha by androidx.compose.animation.core.animateFloatAsState(
                                                    targetValue = if (isActive) 1f else 0.38f,
                                                    animationSpec = androidx.compose.animation.core.tween(250),
                                                    label = "lyric_alpha"
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .then(
                                                            if (isActive) Modifier.shadow(
                                                                elevation = 12.dp,
                                                                shape = RoundedCornerShape(20.dp),
                                                                spotColor = activeAccent.copy(alpha = 0.55f),
                                                                ambientColor = Color.Black
                                                            ) else Modifier
                                                        )
                                                        .clip(RoundedCornerShape(20.dp))
                                                        .background(
                                                            if (isActive) Brush.verticalGradient(
                                                                listOf(
                                                                    activeAccent.copy(alpha = 0.32f),
                                                                    Color(0x338B5CF6)
                                                                )
                                                            ) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                                                        )
                                                        .border(
                                                            width = if (isActive) 1.2.dp else 0.dp,
                                                            brush = if (isActive) Brush.horizontalGradient(
                                                                listOf(
                                                                    activeAccent.copy(alpha = 0.65f),
                                                                    Color(0xFF8B5CF6).copy(alpha = 0.4f)
                                                                )
                                                            ) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
                                                            shape = RoundedCornerShape(20.dp)
                                                        )
                                                        .combinedClickable(
                                                            onClick = {
                                                                AuraHaptic.click(null)
                                                                onSeek(
                                                                    com.auraplayer.util.LyricsOffsetLogic.seekPositionForLine(
                                                                        line.timeMs,
                                                                        lyricsOffsetMs
                                                                    )
                                                                )
                                                            },
                                                            onLongClick = {
                                                                AuraHaptic.heavyClick(view)
                                                                localUi.storyCardInitialQuote = "“${line.text}”"
                                                                localUi.showStoryCardDialog = true
                                                            }
                                                        )
                                                        .padding(horizontal = 16.dp, vertical = if (isActive) 14.dp else 7.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        val nextLineTime = lyrics.lines.getOrNull(index + 1)?.timeMs ?: (line.timeMs + 4500L)
                                                        val lineDuration = (nextLineTime - line.timeMs).coerceIn(1200L, 12000L)
                                                        val effectivePos = com.auraplayer.util.LyricsOffsetLogic.effectivePosition(
                                                            currentPositionState.value,
                                                            lyricsOffsetMs
                                                        )
                                                        val lineElapsed = (effectivePos - line.timeMs).coerceIn(0L, lineDuration)
                                                        val lineProgress = (lineElapsed.toFloat() / lineDuration.toFloat()).coerceIn(0f, 1f)
                                                        val bassPulse = if (isPlaying) com.auraplayer.audio.RealtimeVisualizerManager.instance.getBassEnergy(true) else 0f

                                                        Text(
                                                            text = line.text,
                                                            fontSize = if (isActive) (24 * lyricsFontSize).sp else (15 * lyricsFontSize).sp,
                                                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                                                            textAlign = TextAlign.Center,
                                                            lineHeight = if (isActive) (32 * lyricsFontSize).sp else (22 * lyricsFontSize).sp,
                                                            style = androidx.compose.ui.text.TextStyle(
                                                                brush = if (isActive) {
                                                                    Brush.horizontalGradient(
                                                                        colorStops = arrayOf(
                                                                            0.0f to Color.White,
                                                                            (lineProgress - 0.08f).coerceAtLeast(0f) to Color.White,
                                                                            lineProgress to Color(0xFFFFD700),
                                                                            (lineProgress + 0.08f).coerceAtMost(1f) to Color.White.copy(alpha = 0.40f),
                                                                            1.0f to Color.White.copy(alpha = 0.40f)
                                                                        )
                                                                    )
                                                                } else {
                                                                    Brush.horizontalGradient(
                                                                        listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.38f))
                                                                    )
                                                                },
                                                                shadow = if (isActive) androidx.compose.ui.graphics.Shadow(
                                                                    color = activeAccent.copy(alpha = 0.90f),
                                                                    blurRadius = 22f + (bassPulse * 16f)
                                                                ) else null
                                                            ),
                                                            modifier = Modifier.graphicsLayer {
                                                                scaleX = lyricScale
                                                                scaleY = lyricScale
                                                                alpha = lyricAlpha
                                                            }
                                                        )
                                                        if (isPlayerTranslationEnabled) {
                                                            val trans = playerLyricsTranslations[line.text]
                                                            if (!trans.isNullOrBlank()) {
                                                                Text(
                                                                    text = trans,
                                                                    fontSize = if (isActive) (15 * lyricsFontSize).sp else (12 * lyricsFontSize).sp,
                                                                    fontWeight = FontWeight.Medium,
                                                                    color = if (isActive) Color(0xFF10B981) else Color(0xFFA9BEE3),
                                                                    textAlign = TextAlign.Center,
                                                                    lineHeight = (18 * lyricsFontSize).sp,
                                                                    modifier = Modifier.padding(top = 2.dp)
                                                                )
                                                            } else if (isPlayerTranslating) {
                                                                Text(
                                                                    text = "Traduciendo...",
                                                                    fontSize = 12.sp,
                                                                    color = Color(0xFFA9BEE3),
                                                                    textAlign = TextAlign.Center,
                                                                    modifier = Modifier.padding(top = 2.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                                            item {
                                                Text(
                                                    text = lyrics.plainLyrics ?: "",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontSize = (15 * lyricsFontSize).sp,
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .combinedClickable(
                                                            onClick = {},
                                                            onLongClick = {
                                                                AuraHaptic.heavyClick(view)
                                                                val firstLine = lyrics.plainLyrics?.lines()?.firstOrNull { it.isNotBlank() } ?: ""
                                                                localUi.storyCardInitialQuote = if (firstLine.isNotBlank()) "“$firstLine”" else ""
                                                                localUi.showStoryCardDialog = true
                                                            }
                                                        )
                                                        .padding(8.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        com.auraplayer.ui.components.FocusModeMinimalPanel(
                            title = currentMedia.title,
                            artist = currentMedia.artist,
                            accent = activeAccent,
                            modifier = Modifier.padding(24.dp),
                            onExitFocus = {
                                AuraHaptic.click(view)
                                deathNoteSettings.updateFocusModeEnabled(false)
                            }
                        )
                    }

                    // Animated Neon Seek Badge Overlay (+10s / -10s)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showSeekBadge,
                        enter = fadeIn() + scaleIn(initialScale = 0.65f),
                        exit = fadeOut() + scaleOut(targetScale = 1.35f),
                        modifier = Modifier
                            .align(if (seekBadgeIsForward) Alignment.CenterEnd else Alignment.CenterStart)
                            .padding(horizontal = 24.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Color(0xE6080C16),
                            border = BorderStroke(
                                1.5.dp,
                                Brush.horizontalGradient(
                                    if (seekBadgeIsForward) listOf(Color(0xFF00F0FF), Color(0xFF38BDF8))
                                    else listOf(Color(0xFFEC4899), Color(0xFF8B5CF6))
                                )
                            ),
                            shadowElevation = 16.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (seekBadgeIsForward) Icons.Default.FastForward else Icons.Default.FastRewind,
                                    contentDescription = null,
                                    tint = if (seekBadgeIsForward) Color(0xFF00F0FF) else Color(0xFFEC4899),
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = seekBadgeText,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 17.sp,
                                    color = Color.White,
                                    letterSpacing = 1.sp
                                )
                            }
                        }
                    }

                    // Animated Glowing Neon Heart Burst Overlay with Particles
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showHeartBurst,
                        enter = fadeIn() + scaleIn(initialScale = 0.35f),
                        exit = fadeOut() + scaleOut(targetScale = 1.6f),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        ExplosiveHeartBurst()
                    }
                }

                PlayerColumnSection {
                // #9 Quick "page turn" on track change: rotateY 0 -> -8deg -> 0 with alpha dip 0.7 (260ms)
                val playerReducedMotion = rememberReducedMotion()
                val pageTurnRotY = remember { Animatable(0f) }
                val pageTurnAlpha = remember { Animatable(1f) }
                LaunchedEffect(currentMedia.id) {
                    if (playerReducedMotion) {
                        pageTurnRotY.snapTo(0f)
                        pageTurnAlpha.snapTo(0.75f)
                        pageTurnAlpha.animateTo(1f, tween(160))
                    } else {
                        pageTurnRotY.snapTo(0f)
                        pageTurnAlpha.snapTo(1f)
                        launch {
                            pageTurnRotY.animateTo(-8f, tween(130, easing = FastOutSlowInEasing))
                            pageTurnRotY.animateTo(0f, tween(130, easing = InkSettleEasing))
                        }
                        pageTurnAlpha.animateTo(0.7f, tween(130, easing = FastOutSlowInEasing))
                        pageTurnAlpha.animateTo(1f, tween(130, easing = InkSettleEasing))
                    }
                }

                // Song Title & Artist (#1 staggered reveal + #9 page turn)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .notebookReveal(delayMillis = 120)
                        .deathNotePanelEntrance()
                        .graphicsLayer {
                            rotationY = pageTurnRotY.value
                            cameraDistance = 12f * density
                            alpha = pageTurnAlpha.value
                        }
                        .background(HudReadability.titleScrimBrush(), RoundedCornerShape(14.dp))
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AnimatedContent(
                        targetState = currentMedia.title,
                        transitionSpec = {
                            fadeIn(tween(150, easing = FastOutSlowInEasing))
                                .togetherWith(fadeOut(tween(120, easing = FastOutSlowInEasing)))
                        },
                        label = "titleAnim"
                    ) { t ->
                        Text(
                            text = t,
                            fontFamily = CursedSerifFamily,
                            fontSize = 20.sp,
                            lineHeight = 25.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                            color = CursedNotebookColors.Bone,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    AnimatedContent(
                        targetState = currentMedia.artist,
                        transitionSpec = {
                            fadeIn(tween(150, easing = FastOutSlowInEasing))
                                .togetherWith(fadeOut(tween(120, easing = FastOutSlowInEasing)))
                        },
                        label = "artistAnim"
                    ) { a ->
                        val artistDisplay = "$a • ${currentMedia.album.ifEmpty {"Archivo Local" }}".uppercase()
                        Text(
                            text = artistDisplay,
                            fontFamily = CursedCondensedFamily,
                            fontSize = 12.sp,
                            letterSpacing = 1.2.sp,
                            color = CursedNotebookColors.Ash,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                    // HUD técnico Death Note + controles Shinigami Eyes / Modo L
                    Spacer(modifier = Modifier.height(5.dp))
                    DeathNotePlayerControlCluster(
                        metadata = uiState.currentTrack,
                        fallbackSource = currentMedia.source.ifBlank { currentMedia.realSourceName },
                        fallbackBitrate = qualityInfo?.bitrateKbps ?: currentMedia.bitrateKbps,
                        isPlaying = isPlaying,
                        lMode = lMode,
                        shinigamiEyesEnabled = shinigamiEyesEnabled,
                        isCreator = uiState.isCreator,
                        sourceCooldownMs = sourceCooldownMs,
                        sourceBlocked = sourceBlocked,
                        onToggleShinigamiEyes = {
                            AuraHaptic.click(view)
                            deathNoteSettings.setShinigamiEyes(!shinigamiEyesEnabled)
                        },
                        onToggleLMode = {
                            AuraHaptic.click(view)
                            deathNoteSettings.setLMode(!lMode)
                        }
                    )
                    // Audiophile Hi-Fi Quality & Quick DSP Calibrated Acoustic Pills
                    val audioBadge = qualityInfo?.let { "${it.codec} • ${it.bitrateKbps} kbps • ${it.qualityLabel}" }
                        ?: computeAudioFormatBadge(currentMedia.path, currentMedia.size, currentMedia.duration).let { b ->
                            if (b.isNotBlank()) "$b • Hi-Fi Audio" else "Audio HD"
                        }
                    val badgeColor = qualityInfo?.let { Color(it.qualityColor) } ?: MaterialTheme.colorScheme.primary

                    val activePresetIdx = com.auraplayer.audio.EqualizerManager.instance.currentPresetIndex
                    val activeHeadphoneProfile = remember(activePresetIdx) {
                        when (activePresetIdx) {
                            13 -> "Beats Studio"
                            14 -> "Sennheiser HD"
                            15 -> "Party Speaker"
                            8 -> "AirPods Pro"
                            9 -> "Sony WH-1000"
                            10 -> "Galaxy Buds"
                            11 -> "JBL Pure Bass"
                            1 -> "Bass Boost"
                            7 -> "Vocal & Hi-Fi"
                            else -> "AutoEQ DSP"
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    AuraHaptic.click(view)
                                    localUi.showAudioQualityDialog = true
                                }
                                .bounceClick(),
                            color = badgeColor.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, badgeColor.copy(alpha = 0.50f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Diamond,
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = audioBadge,
                                    color = badgeColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                )
                            }
                        }

                        // Calibrated DSP Acoustic Profile Pill
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    AuraHaptic.click(view)
                                    localUi.showQuickDspDialog = true
                                }
                                .bounceClick(),
                            color = activeAccent.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                Brush.horizontalGradient(
                                    listOf(activeAccent.copy(alpha = 0.70f), activeAccent.copy(alpha = 0.25f))
                                )
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("◆", fontSize = 12.sp)
                                Text(
                                    text = activeHeadphoneProfile,
                                    color = activeAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text("▾", color = activeAccent, fontSize = 12.sp)
                            }
                        }

                        // Camelot Wheel DJ Harmonic Key Pill
                        val camelotKey = remember(currentMedia.id) {
                            com.auraplayer.audio.CamelotHarmonicDjEngine.detectCamelotKey(currentMedia)
                        }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    AuraHaptic.click(view)
                                    Toast.makeText(context, "Tonalidad Armónica DJ: ${camelotKey.code} (${camelotKey.musicalKey})", Toast.LENGTH_SHORT).show()
                                },
                            color = Color(0xFF8B5CF6).copy(alpha = 0.18f),
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF8B5CF6).copy(alpha = 0.70f), Color(0xFF00F0FF).copy(alpha = 0.30f))
                                )
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("◆", fontSize = 12.sp)
                                Text(
                                    text = "${camelotKey.code} • ${camelotKey.musicalKey.take(6)}",
                                    color = Color(0xFFC4B5FD),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                )
                            }
                        }

                        // Resonancia Arcana / Frecuencia Solfeggio Pill
                        if (isMysteriousTheme || centerVisualizerMode == 7 || localUi.currentArcaneHz != 440) {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        AuraHaptic.click(view)
                                        localUi.showArcaneFrequencyDialog = true
                                    }
                                    .bounceClick(),
                                color = Color(0xFF7C3AED).copy(alpha = 0.20f),
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFFA855F7).copy(alpha = 0.85f), Color(0xFF00E5FF).copy(alpha = 0.45f))
                                    )
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("◆", fontSize = 12.sp)
                                    Text(
                                        text = "${localUi.currentArcaneHz} Hz • Armonía Sagrada",
                                        color = Color(0xFFE9D5FF),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }

                }

                if (isMysteriousTheme || centerVisualizerMode == 7) {
                    Spacer(modifier = Modifier.height(2.dp))
                    NecronomicScrollText(
                        accentColor = activeAccent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                AuraHaptic.click(view)
                                localUi.showArcaneFrequencyDialog = true
                            },
                        isPlaying = isPlaying
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // #7 Visualizador Death Note: barras hueso/rojo + reflejo holográfico (alpha < 0.15, blur, gated)
                HoloWaveform(
                    isPlaying = isPlaying,
                    lMode = lMode,
                    modifier = Modifier
                        .notebookReveal(delayMillis = 190)
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                )
                }

                PlayerColumnSection {
                // Seek Bar & Timeline (#1 reveal + #4 ink wipe + #8 vertical slide time labels)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .notebookReveal(delayMillis = 260)
                ) {
                    // La posición se lee aquí dentro: solo este bloque se recompone al avanzar la pista.
                    PositionAware(currentPositionState) { pos ->
                        val sliderValue = if (effectiveDurationMs > 0L) (pos.toFloat() / effectiveDurationMs.toFloat()) else 0f

                        DynamicWaveformSeekbar(
                            modifier = Modifier.semantics {
                                contentDescription = "Barra de progreso de reproducción"
                                stateDescription = "${PlayerFormatTime(pos)} de ${PlayerFormatTime(effectiveDurationMs)}"
                            },
                            progress = sliderValue,
                            isPlaying = isPlaying,
                            onSeek = { percent ->
                                val targetMs = (percent * effectiveDurationMs).toLong()
                                onSeek(targetMs)
                            },
                            activeColor = if (lMode) DeathNoteColors.ColdTeal else CursedNotebookColors.Crimson,
                            secondaryColor = CursedNotebookColors.Bone,
                            durationMs = effectiveDurationMs,
                            waveform = realWaveform,
                            trackKey = currentMedia.id
                        )
                        // Barra fina hueso/rojo con tick de escaneo en movimiento
                        DeathNoteProgressOverlay(
                            progress = sliderValue,
                            isPlaying = isPlaying,
                            lMode = lMode,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InkTimeLabel(
                                text = PlayerFormatTime(pos),
                                color = CursedNotebookColors.Bone
                            )
                            val dispA = abPointA
                            val dispB = abPointB
                            if (isAbActive && dispA != null && dispB != null) {
                                Text(
                                    text = "A-B ${PlayerFormatTime(dispA)} → ${PlayerFormatTime(dispB)}",
                                    fontFamily = CursedCondensedFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CursedNotebookColors.Crimson
                                )
                            } else if (dispA != null) {
                                Text(
                                    text = "A ${PlayerFormatTime(dispA)} → [B?]",
                                    fontFamily = CursedCondensedFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CursedNotebookColors.Crimson
                                )
                            }
                            InkTimeLabel(
                                text = if (effectiveDurationMs > 0L) PlayerFormatTime(effectiveDurationMs) else "--:--",
                                color = CursedNotebookColors.Ash
                            )
                        }
                        // Regla de 40s: línea de muerte / pulso SkipBeforeFortySeconds / SELLADO
                        DeathNoteDeathTimer(
                            positionMs = pos,
                            durationMs = effectiveDurationMs,
                            fortySecondMarkReached = uiState.fortySecondMarkReached,
                            skipEvent = lastSkipEvent,
                            lMode = lMode,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }
                }

                AnimatedVisibility(
                    visible = !isComfortView && !localUi.isZenMode && !focusHideSecondaryControls,
                    enter = expandVertically(animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(250)),
                    exit = shrinkVertically(animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(200))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                    // FX Studio, A-B Looper & Audio Processing Controls Row
                    Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Audio FX Studio pill
                    val fxLabel = when {
                        playbackSpeed == 0.85f && playbackPitch == 0.85f -> "SLOWED"
                        playbackSpeed == 1.25f && playbackPitch == 1.25f -> "NIGHTCORE"
                        playbackSpeed == 0.75f && playbackPitch == 0.75f -> "VAPORWAVE"
                        playbackSpeed == 1.35f && playbackPitch == 1.0f -> "SPED UP"
                        playbackSpeed == 1.0f && playbackPitch == 1.0f -> "ORIGINAL"
                        else -> "${playbackSpeed}x"
                    }

                    Box(
                        modifier = Modifier
                            .shadow(3.dp, RoundedCornerShape(12.dp), spotColor = Color.Black.copy(alpha = 0.4f))
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.verticalGradient(
                                    if (isMysteriousTheme) listOf(Color(0xFF190E30), Color(0xFF0A0414)) else listOf(Color(0xFF222B42), Color(0xFF131826))
                                )
                            )
                            .clickable { localUi.showFxDialog = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "FX Studio",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = fxLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 12.sp
                            )
                        }
                    }

                    // A-B Looper Pill (misma fuente de verdad que PlaybackService)
                    val isAbLoopSet = isAbActive && abPointA != null && abPointB != null
                    val isASetOnly = abPointA != null && abPointB == null
                    Box(
                        modifier = Modifier
                            .shadow(if (isAbLoopSet || isASetOnly) 4.dp else 2.5.dp, RoundedCornerShape(12.dp), spotColor = Color.Black.copy(alpha = 0.4f))
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                when {
                                    isAbLoopSet -> Brush.verticalGradient(listOf(Color(0xFF10B981), Color(0xFF047857)))
                                    isASetOnly -> Brush.verticalGradient(listOf(Color(0xFFF59E0B), Color(0xFFB45309)))
                                    else -> Brush.verticalGradient(if (isMysteriousTheme) listOf(Color(0xFF190E30), Color(0xFF0A0414)) else listOf(Color(0xFF222B42), Color(0xFF131826)))
                                }
                            )
                            .clickable {
                                AuraHaptic.click(view)
                                val rep = com.auraplayer.audio.ABRepeatManager.instance
                                val currentA = rep.pointA.value
                                if (currentA == null) {
                                    rep.setPointA(currentPositionState.value)
                                    Toast.makeText(context, "Punto [A] marcado en ${PlayerFormatTime(currentPositionState.value)}. Toca de nuevo para marcar [B]", Toast.LENGTH_SHORT).show()
                                } else if (rep.pointB.value == null) {
                                    var targetB = currentPositionState.value
                                    if (targetB <= currentA + 1500L) {
                                        targetB = if (effectiveDurationMs > currentA + 1500L) {
                                            (currentA + 3000L).coerceAtMost(effectiveDurationMs)
                                        } else {
                                            currentA + 3000L
                                        }
                                    }
                                    rep.setPointB(targetB)
                                    Toast.makeText(context, "Bucle A-B activado: ${PlayerFormatTime(currentA)} ${PlayerFormatTime(targetB)}", Toast.LENGTH_SHORT).show()
                                } else {
                                    rep.clear()
                                    Toast.makeText(context, "Bucle A-B desactivado", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = when {
                                isAbLoopSet -> "A-B [${PlayerFormatTime(abPointA!!)}-${PlayerFormatTime(abPointB!!)}]"
                                isASetOnly -> "[${PlayerFormatTime(abPointA!!)}] [B?]"
                                else -> "BUCLE A-B"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isAbLoopSet || isASetOnly -> Color.White
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontSize = 12.sp
                        )
                    }

                    // Night DRC Compressor Pill
                    Box(
                        modifier = Modifier
                            .shadow(if (localUi.isNightDrcActive) 4.dp else 2.5.dp, RoundedCornerShape(12.dp), spotColor = Color.Black.copy(alpha = 0.4f))
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (localUi.isNightDrcActive) Brush.verticalGradient(listOf(Color(0xFF818CF8), Color(0xFF4338CA)))
                                else Brush.verticalGradient(if (isMysteriousTheme) listOf(Color(0xFF190E30), Color(0xFF0A0414)) else listOf(Color(0xFF222B42), Color(0xFF131826)))
                            )
                            .clickable {
                                localUi.isNightDrcActive = !localUi.isNightDrcActive
                                tubeAmpManager.isNightDrcEnabled = localUi.isNightDrcActive
                                EqualizerManager.instance.setReplayGainEnabled(localUi.isNightDrcActive)
                            }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (localUi.isNightDrcActive) "DRC NOCHE" else "DRC",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (localUi.isNightDrcActive) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }

                    // Karaoke Vocal Reducer Pill
                    Box(
                        modifier = Modifier
                            .shadow(if (localUi.isKaraokeActive) 4.dp else 2.5.dp, RoundedCornerShape(12.dp), spotColor = Color.Black.copy(alpha = 0.4f))
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (localUi.isKaraokeActive) Brush.verticalGradient(listOf(Color(0xFFE040FB), Color(0xFF8E24AA)))
                                else Brush.verticalGradient(if (isMysteriousTheme) listOf(Color(0xFF190E30), Color(0xFF0A0414)) else listOf(Color(0xFF222B42), Color(0xFF131826)))
                            )
                            .clickable {
                                AuraHaptic.click(null)
                                val newState = !localUi.isKaraokeActive
                                localUi.isKaraokeActive = com.auraplayer.audio.KaraokeVocalManager.instance
                                    .setKaraokeEnabled(newState, context)
                            }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (localUi.isKaraokeActive) "KARAOKE" else "VOCAL",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (localUi.isKaraokeActive) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }

                    // Viral Audio Mode Pill (Slowed+Reverb / Nightcore)
                    Box(
                        modifier = Modifier
                            .shadow(if (localUi.currentViralMode != ViralAudioMode.NORMAL) 4.dp else 2.5.dp, RoundedCornerShape(12.dp), spotColor = Color.Black.copy(alpha = 0.4f))
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (localUi.currentViralMode != ViralAudioMode.NORMAL) Brush.verticalGradient(listOf(Color(0xFF00F5FF), Color(0xFF008B8B)))
                                else Brush.verticalGradient(if (isMysteriousTheme) listOf(Color(0xFF190E30), Color(0xFF0A0414)) else listOf(Color(0xFF222B42), Color(0xFF131826)))
                            )
                            .clickable {
                                val nextMode = viralEffectsManager.cycleMode(null)
                                localUi.currentViralMode = nextMode
                                onAudioFxChange(nextMode.speed, nextMode.speed)
                                Toast.makeText(context, "Efecto: ${localUi.currentViralMode.displayName} (${localUi.currentViralMode.tag})", Toast.LENGTH_SHORT).show()
                            }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = when (localUi.currentViralMode) {
                                ViralAudioMode.NORMAL -> "VIRAL"
                                ViralAudioMode.SLOWED_REVERB -> "SLOWED"
                                ViralAudioMode.NIGHTCORE -> "NIGHTCORE"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (localUi.currentViralMode != ViralAudioMode.NORMAL) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }

                    // Página del Cuaderno: letras sincronizadas LRC (Death Note)
                    Box(
                        modifier = Modifier
                            .clip(com.auraplayer.ui.deathnote.ChamferShape(6.dp, cutTopStart = false, cutBottomEnd = true))
                            .background(DeathNoteColors.Panel.copy(alpha = 0.94f))
                            .border(
                                1.dp,
                                (if (isLModeActive) DeathNoteColors.ColdTeal else DeathNoteColors.BloodRed).copy(alpha = 0.6f),
                                com.auraplayer.ui.deathnote.ChamferShape(6.dp, cutTopStart = false, cutBottomEnd = true)
                            )
                            .clickable { localUi.showSyncedLyricsDialog = true }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "PÁGINA DEL CUADERNO",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = DeathNoteHudFamily,
                            fontWeight = FontWeight.Bold,
                            color = if (isLModeActive) DeathNoteColors.ColdTeal else DeathNoteColors.BloodRed,
                            fontSize = 12.sp,
                            letterSpacing = 0.8.sp
                        )
                    }

                    // Retro iPod Classic Skin Button
                    Box(
                        modifier = Modifier
                            .shadow(2.5.dp, RoundedCornerShape(12.dp), spotColor = Color.Black.copy(alpha = 0.4f))
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.verticalGradient(if (isMysteriousTheme) listOf(Color(0xFF190E30), Color(0xFF0A0414)) else listOf(Color(0xFF222B42), Color(0xFF131826))))
                            .clickable { localUi.showIpodClassicDialog = true }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "iPOD",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE2E8F0),
                            fontSize = 12.sp
                        )
                    }

                    // Canvas Loop Ambient Background Pill
                    Box(
                        modifier = Modifier
                            .shadow(if (localUi.currentCanvasLoop != CanvasLoopTheme.OFF) 4.dp else 2.5.dp, RoundedCornerShape(12.dp), spotColor = Color.Black.copy(alpha = 0.4f))
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (localUi.currentCanvasLoop != CanvasLoopTheme.OFF) Brush.verticalGradient(listOf(Color(0xFFE879F9), Color(0xFF9333EA)))
                                else Brush.verticalGradient(if (isMysteriousTheme) listOf(Color(0xFF190E30), Color(0xFF0A0414)) else listOf(Color(0xFF222B42), Color(0xFF131826)))
                            )
                            .clickable {
                                localUi.currentCanvasLoop = when (localUi.currentCanvasLoop) {
                                    CanvasLoopTheme.OFF -> CanvasLoopTheme.RAIN
                                    CanvasLoopTheme.RAIN -> CanvasLoopTheme.SYNTHWAVE
                                    CanvasLoopTheme.SYNTHWAVE -> CanvasLoopTheme.STARFIELD
                                    CanvasLoopTheme.STARFIELD -> CanvasLoopTheme.OFF
                                }
                                Toast.makeText(context, "Fondo: ${localUi.currentCanvasLoop.label}", Toast.LENGTH_SHORT).show()
                            }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (localUi.currentCanvasLoop != CanvasLoopTheme.OFF) "${localUi.currentCanvasLoop.name}" else "CANVAS",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (localUi.currentCanvasLoop != CanvasLoopTheme.OFF) Color(0xFFE879F9) else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }

                    // Ringtone Cutter Tool
                    IconButton(
                        onClick = { localUi.showCutterDialog = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCut,
                            contentDescription = "Cortar Audio / Ringtone",
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Floating Lyrics / PiP Mode
                    IconButton(
                        onClick = { triggerPiP() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureInPictureAlt,
                            contentDescription = "Letras Flotantes PiP",
                            tint = Color(0xFF06B6D4),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Native Share
                    IconButton(
                        onClick = { shareSong() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Compartir",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Rewind 10s
                    IconButton(
                        onClick = { onSeekRelative(-10000L) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FastRewind,
                            contentDescription = "Retroceder 10s",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Forward 10s
                    IconButton(
                        onClick = { onSeekRelative(10000L) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FastForward,
                            contentDescription = "Avanzar 10s",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // VIP Pro Suite Quick Action Chips Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Frecuencias Arcanas Solfeggio Chip (432Hz / 528Hz)
                    FilterChip(
                        selected = localUi.currentArcaneHz != 440,
                        onClick = {
                            AuraHaptic.click(view)
                            localUi.showArcaneFrequencyDialog = true
                        },
                        label = {
                            Text(
                                text = if (localUi.currentArcaneHz != 440) "${localUi.currentArcaneHz} Hz Solfeggio" else "Frecuencias 432Hz",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFA855F7).copy(alpha = 0.28f),
                            selectedLabelColor = Color(0xFFE9D5FF),
                            labelColor = Color(0xFFC084FC)
                        )
                    )

                    // Radio Inteligente de la Canción Actual
                    FilterChip(
                        selected = false,
                        onClick = {
                            AuraHaptic.click(view)
                            playerActionScope.launch {
                                val allLocal = withContext(Dispatchers.IO) {
                                    com.auraplayer.data.repository.MediaRepository(context).loadAudioFiles()
                                }
                                val radioSongs = allLocal
                                    .filter { it.id != currentMedia.id }
                                    .sortedByDescending { candidate ->
                                        var score = kotlin.random.Random.nextInt(0, 20)
                                        if (candidate.artist.equals(currentMedia.artist, ignoreCase = true)) score += 50
                                        if (candidate.album.equals(currentMedia.album, ignoreCase = true)) score += 30
                                        if (kotlin.math.abs(candidate.duration - currentMedia.duration) <= 35_000L) score += 15
                                        score
                                    }
                                    .take(25)
                                val ctrl = MainActivity.activeController
                                if (ctrl != null && radioSongs.isNotEmpty()) {
                                    val curIdx = ctrl.currentMediaItemIndex.coerceAtLeast(0)
                                    val items = radioSongs.map { song ->
                                        androidx.media3.common.MediaItem.Builder()
                                            .setMediaId(song.id.toString())
                                            .setUri(song.uri)
                                            .setMediaMetadata(
                                                androidx.media3.common.MediaMetadata.Builder()
                                                    .setTitle(song.title)
                                                    .setArtist(song.artist)
                                                    .setAlbumTitle(song.album)
                                                    .setArtworkUri(song.artworkUri)
                                                    .build()
                                            )
                                            .build()
                                    }
                                    if (curIdx + 1 <= ctrl.mediaItemCount) {
                                        ctrl.replaceMediaItems(curIdx + 1, ctrl.mediaItemCount, items)
                                    }
                                    Toast.makeText(context, "Radio de '${currentMedia.title}' activada (${radioSongs.size} pistas)", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "No hay suficientes pistas para generar radio", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        label = {
                            Text(
                                text = "Radio Mix",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = activeAccent
                        )
                    )

                    // Oráculo Arcano DaVE Chip
                    FilterChip(
                        selected = false,
                        onClick = {
                            AuraHaptic.click(view)
                            localUi.showOracleCard = true
                        },
                        label = {
                            Text(
                                text = "Oráculo Arcano",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color(0xFF00E5FF)
                        )
                    )

                    // Omitir Silencios Muertos Pro Chip
                    FilterChip(
                        selected = localUi.isSilenceTrimmerActive,
                        onClick = {
                            AuraHaptic.click(view)
                            localUi.isSilenceTrimmerActive = silenceTrimmerMgr.toggle()
                            val msg = if (localUi.isSilenceTrimmerActive) "Omitir Silencios ACTIVADO (transición continua)" else "Recorte de silencios desactivado"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        label = {
                            Text(
                                text = if (localUi.isSilenceTrimmerActive) "Sin Silencios: ON" else "Omitir Silencios",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF06B6D4).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFF06B6D4),
                            labelColor = Color(0xFF22D3EE)
                        )
                    )

                    // Normalizador de Volumen (-14 LUFS) Chip
                    FilterChip(
                        selected = localUi.isLoudnessNormalizerActive,
                        onClick = {
                            AuraHaptic.click(view)
                            localUi.isLoudnessNormalizerActive = loudnessNormMgr.toggle()
                            val msg = if (localUi.isLoudnessNormalizerActive) "Normalizador ACTIVADO (-14 LUFS uniforme)" else "Normalizador desactivado"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        label = {
                            Text(
                                text = if (localUi.isLoudnessNormalizerActive) "Normalizado (-14dB)" else "Normalizador",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFA855F7).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFFA855F7),
                            labelColor = Color(0xFFC084FC)
                        )
                    )

                    // Burbuja Flotante Multitarea Chip
                    FilterChip(
                        selected = localUi.isBubbleActive,
                        onClick = {
                            AuraHaptic.click(view)
                            if (!Settings.canDrawOverlays(context)) {
                                Toast.makeText(context, "Concede el permiso para mostrar la burbuja flotante", Toast.LENGTH_LONG).show()
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    android.net.Uri.parse("package:${context.packageName}")
                                )
                                context.startActivity(intent)
                            } else {
                                val bubbleIntent = Intent(context, FloatingBubbleService::class.java)
                                if (FloatingBubbleService.isRunning) {
                                    context.stopService(bubbleIntent)
                                    localUi.isBubbleActive = false
                                    Toast.makeText(context, "Burbuja flotante cerrada", Toast.LENGTH_SHORT).show()
                                } else {
                                    context.startForegroundService(bubbleIntent)
                                    localUi.isBubbleActive = true
                                    Toast.makeText(context, "Burbuja Flotante ACTIVA en pantalla", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        label = {
                            Text(
                                text = if (localUi.isBubbleActive) "Burbuja: ON" else "Burbuja Flotante",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF00F0FF).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFF00F0FF),
                            labelColor = Color(0xFF38BDF8)
                        )
                    )

                    // Modo ZAP Chip
                    FilterChip(
                        selected = zapManager.isZapActive,
                        onClick = {
                            AuraHaptic.click(view)
                            localUi.showZapDialog = true
                        },
                        label = {
                            Text(
                                text = if (zapManager.isZapActive) "ZAP Activo (${zapManager.previewDurationSeconds}s)" else "Modo ZAP (15s)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFEAB308).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFFEAB308),
                            labelColor = Color(0xFFFDE047)
                        )
                    )

                    // Silent Disco / Fiesta Wi-Fi Chip
                    FilterChip(
                        selected = false,
                        onClick = {
                            AuraHaptic.click(view)
                            localUi.showPartyLinkDialog = true
                        },
                        label = {
                            Text(
                                text = "Fiesta Wi-Fi",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFEC4899).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFFEC4899),
                            labelColor = Color(0xFFF472B6)
                        )
                    )

                    // Bucle A-B Pro Chip
                    FilterChip(
                        selected = isAbActive || abPointA != null,
                        onClick = {
                            val rep = com.auraplayer.audio.ABRepeatManager.instance
                            if (abPointA == null) {
                                rep.setPointA(currentPositionState.value)
                                Toast.makeText(context, "Punto A marcado en ${PlayerFormatTime(currentPositionState.value)}", Toast.LENGTH_SHORT).show()
                            } else if (abPointB == null) {
                                rep.setPointB(currentPositionState.value)
                                Toast.makeText(context, "Punto B marcado en ${PlayerFormatTime(currentPositionState.value)} (Bucle Activo)", Toast.LENGTH_SHORT).show()
                            } else {
                                rep.clear()
                                Toast.makeText(context, "Bucle A-B reiniciado", Toast.LENGTH_SHORT).show()
                            }
                        },
                        label = {
                            Text(
                                text = when {
                                    abPointA == null -> "Bucle A-B"
                                    abPointB == null -> "Marcar B (${PlayerFormatTime(abPointA!!)})"
                                    isAbActive -> "[${com.auraplayer.audio.ABRepeatManager.instance.formatTime(abPointA)} - ${com.auraplayer.audio.ABRepeatManager.instance.formatTime(abPointB)}]"
                                    else -> "A-B Pausado"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF10B981).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFF10B981),
                            labelColor = Color(0xFF34D399)
                        )
                    )

                    // Modo Conducción / Coche Chip
                    FilterChip(
                        selected = false,
                        onClick = { localUi.showCarDriveModeDialog = true },
                        label = { Text("Modo Auto", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color(0xFF38BDF8)
                        )
                    )

                    // Quitar Voz (Karaoke Vocal Attenuation) Chip
                    FilterChip(
                        selected = localUi.isKaraokeActive,
                        onClick = {
                            val newState = !localUi.isKaraokeActive
                            localUi.isKaraokeActive = com.auraplayer.audio.KaraokeVocalManager.instance
                                .setKaraokeEnabled(newState, context)
                        },
                        label = {
                            Text(
                                text = if (localUi.isKaraokeActive) "Voz: MUTE" else "Quitar Voz",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFEC4899).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFFEC4899),
                            labelColor = Color(0xFFEC4899)
                        )
                    )

                    // Cazador Musical (Song Hunter) Chip
                    FilterChip(
                        selected = false,
                        onClick = { localUi.showSongHunterDialog = true },
                        label = { Text("Cazador Musical", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color(0xFF00F0FF)
                        )
                    )

                    // Smart DJ Transition Chip
                    FilterChip(
                        selected = localUi.isSmartDj,
                        onClick = {
                            val newState = !localUi.isSmartDj
                            localUi.isSmartDj = newState
                            smartDjManager.isSmartDjEnabled = newState
                            val msg = if (newState) "Transición DJ: ACTIVADA" else "Transición DJ: DESACTIVADA"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        label = {
                            Text(
                                text = if (localUi.isSmartDj) "Smart DJ: ON" else "Smart DJ",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF10B981).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFF10B981),
                            labelColor = Color(0xFF10B981)
                        )
                    )

                    // Mood Aura Chip
                    FilterChip(
                        selected = false,
                        onClick = { localUi.showMoodAuraDialog = true },
                        label = { Text("Mood Aura", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color(0xFFA855F7)
                        )
                    )

                    // AI Stem Mixer Chip
                    FilterChip(
                        selected = stemManager.isEnabled,
                        onClick = { localUi.showStemMixerDialog = true },
                        label = { Text("AI Stem Mixer", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF38BDF8).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFF38BDF8),
                            labelColor = Color(0xFF38BDF8)
                        )
                    )

                    // Linterna Rítmica / Flashlight Beat Chip
                    FilterChip(
                        selected = isFlashlightActive,
                        onClick = {
                            AuraHaptic.click(view)
                            onToggleFlashlight()
                        },
                        label = {
                            Text(
                                text = if (isFlashlightActive) "Linterna Beat: ON" else "Linterna Beat",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFFBBF24).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFFF59E0B),
                            labelColor = Color(0xFFFBBF24)
                        )
                    )

                    // Giroscopio 3D Holográfico Chip
                    FilterChip(
                        selected = isGyro3dEnabled,
                        onClick = {
                            AuraHaptic.click(view)
                            isGyro3dEnabled = !isGyro3dEnabled
                            val msg = if (isGyro3dEnabled) "Giroscopio 3D: ACTIVADO (inclina el teléfono)" else "Giroscopio 3D: Desactivado"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        label = {
                            Text(
                                text = if (isGyro3dEnabled) "Giroscopio 3D: ON" else "Giroscopio 3D",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF00F0FF).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFF00F0FF),
                            labelColor = Color(0xFF38BDF8)
                        )
                    )

                    // Club Party Strobe Chip
                    FilterChip(
                        selected = false,
                        onClick = {
                            AuraHaptic.click(view)
                            localUi.showClubPartyDialog = true
                        },
                        label = { Text("Modo Club RGB", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color(0xFFFBBF24)
                        )
                    )

                    // Stealth Panic Calculator Disguise Chip
                    FilterChip(
                        selected = false,
                        onClick = { localUi.showStealthCalculator = true },
                        label = { Text("Calculadora Secreta", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color(0xFFC5D2E0)
                        )
                    )

                    // 8D Audio Chip
                    FilterChip(
                        selected = localUi.isSpatial8D,
                        onClick = {
                            val newState = !localUi.isSpatial8D
                            localUi.isSpatial8D = newState
                            EqualizerManager.instance.setSpatial8DEnabled(newState)
                            val msg = if (newState) "Sonido Espacial 8D: ACTIVADO" else "Sonido Espacial 8D: DESACTIVADO"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        label = { Text("8D Espacial", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF00F0FF).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFF00F0FF)
                        )
                    )

                    // Wave Control Chip
                    FilterChip(
                        selected = isWaveEnabled,
                        onClick = onToggleWave,
                        label = { Text("Wave Control", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF10B981).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFF10B981)
                        )
                    )

                    // Neon Edge Lighting Chip
                    FilterChip(
                        selected = localUi.isEdgeLightingEnabled,
                        onClick = {
                            localUi.isEdgeLightingEnabled = !localUi.isEdgeLightingEnabled
                            val msg = if (localUi.isEdgeLightingEnabled) "Borde Neón: ACTIVADO" else "Borde Neón: DESACTIVADO"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        label = { Text("Borde Neón", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFFF0055).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFFFF0055)
                        )
                    )

                    // Share Story Card Chip
                    FilterChip(
                        selected = false,
                        onClick = { StoryShareHelper.shareMusicStory(context, currentMedia) },
                        label = { Text("Estado / Historia", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color(0xFFEC4899)
                        )
                    )

                    // Kira Card Share Chip (tarjeta negra + sello rojo + REGLA #XX)
                    FilterChip(
                        selected = false,
                        onClick = {
                            AuraHaptic.click(view)
                            com.auraplayer.ui.components.KiraShareCardRenderer.shareKiraCard(
                                context = context,
                                song = currentMedia,
                                lMode = lMode
                            )
                        },
                        label = { Text("Tarjeta Kira", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = DeathNoteColors.BloodRed
                        )
                    )

                    // DJ Soundboard Chip
                    FilterChip(
                        selected = false,
                        onClick = { localUi.showSoundboardDialog = true },
                        label = { Text("DJ Soundboard", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color(0xFFFFD700)
                        )
                    )

                    // Wrapped Stats Chip
                    FilterChip(
                        selected = false,
                        onClick = onOpenWrapped,
                        label = { Text("Wrapped", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color(0xFF38BDF8)
                        )
                    )

                    // Audio Vibe Mode Chip (Slowed+Reverb / Nightcore / Normal)
                    FilterChip(
                        selected = vibeMode != com.auraplayer.audio.AudioVibe.NORMAL,
                        onClick = {
                            val next = onCycleVibe()
                            Toast.makeText(context, "${next.icon} Modo: ${next.label}", Toast.LENGTH_SHORT).show()
                        },
                        label = { Text("${vibeMode.icon} ${vibeMode.label}", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFA855F7).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFFA855F7)
                        )
                    )

                    // Bass Haptics Chip
                    FilterChip(
                        selected = isHapticBass,
                        onClick = onToggleHapticBass,
                        label = { Text("Bajos Hápticos", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFF59E0B).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFFF59E0B)
                        )
                    )

                    // WhatsApp Sticker Generator Chip
                    FilterChip(
                        selected = false,
                        onClick = { localUi.showStickerDialog = true },
                        label = { Text("Crear Sticker", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color(0xFF25D366)
                        )
                    )

                    // Karaoke Vocal Remover Chip
                    FilterChip(
                        selected = localUi.isKaraokeActive,
                        onClick = {
                            localUi.isKaraokeActive = com.auraplayer.audio.KaraokeVocalManager.instance
                                .setKaraokeEnabled(!localUi.isKaraokeActive, context)
                        },
                        label = { Text(if (localUi.isKaraokeActive) "Karaoke: ACTIVO" else "Modo Karaoke", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFE040FB).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFFE040FB),
                            labelColor = Color(0xFFE040FB)
                        )
                    )

                    // Pitch & Speed Shifter Chip
                    FilterChip(
                        selected = false,
                        onClick = { localUi.showPitchSpeedDialog = true },
                        label = { Text("Tono & Temp", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color(0xFF38BDF8)
                        )
                    )

                    // 1-Tap Slowed Chip
                    val isSlowedActive = playbackSpeed == 0.85f
                    FilterChip(
                        selected = isSlowedActive,
                        onClick = {
                            AuraHaptic.click(view)
                            if (isSlowedActive) {
                                onAudioFxChange(1.0f, 1.0f)
                                Toast.makeText(context, "Velocidad Normal (1.0x)", Toast.LENGTH_SHORT).show()
                            } else {
                                val pitchMultiplier = Math.pow(2.0, -2.0 / 12.0).toFloat()
                                onAudioFxChange(0.85f, pitchMultiplier)
                                Toast.makeText(context, "Modo Slowed Activado (0.85x)", Toast.LENGTH_SHORT).show()
                            }
                        },
                        label = { Text(if (isSlowedActive) "Slowed: ON" else "Slowed", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF8B5CF6).copy(alpha = 0.35f),
                            selectedLabelColor = Color(0xFFA78BFA),
                            labelColor = Color(0xFFA78BFA)
                        )
                    )

                    // 1-Tap Nightcore Chip
                    val isNightcoreActive = playbackSpeed == 1.25f
                    FilterChip(
                        selected = isNightcoreActive,
                        onClick = {
                            AuraHaptic.click(view)
                            if (isNightcoreActive) {
                                onAudioFxChange(1.0f, 1.0f)
                                Toast.makeText(context, "Velocidad Normal (1.0x)", Toast.LENGTH_SHORT).show()
                            } else {
                                val pitchMultiplier = Math.pow(2.0, 2.0 / 12.0).toFloat()
                                onAudioFxChange(1.25f, pitchMultiplier)
                                Toast.makeText(context, "Modo Nightcore Activado (1.25x)", Toast.LENGTH_SHORT).show()
                            }
                        },
                        label = { Text(if (isNightcoreActive) "Nightcore: ON" else "Nightcore", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFEC4899).copy(alpha = 0.35f),
                            selectedLabelColor = Color(0xFFF472B6),
                            labelColor = Color(0xFFF472B6)
                        )
                    )

                    // 9:16 Story Lyric Card Chip
                    FilterChip(
                        selected = false,
                        onClick = { localUi.showStoryCardDialog = true },
                        label = { Text("Historia 9:16", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color(0xFFEC4899)
                        )
                    )

                    // 3D Fullscreen Visualizer & OLED Saver Chip
                    FilterChip(
                        selected = false,
                        onClick = { localUi.showFullscreenVisualizer = true },
                        label = { Text("Visualizador 3D", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color(0xFF00F0FF)
                        )
                    )

                    // Quick EQ Chip
                    FilterChip(
                        selected = false,
                        onClick = {
                            AuraHaptic.click(view)
                            localUi.showQuickEqDialog = true
                        },
                        label = { Text("EQ Rápido", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color(0xFF38BDF8)
                        )
                    )

                    // Relax Ambience Chip
                    val ambienceMgr = remember { RelaxAmbienceManager.instance }
                    FilterChip(
                        selected = ambienceMgr.currentSound != com.auraplayer.audio.AmbienceSound.NONE,
                        onClick = {
                            AuraHaptic.click(view)
                            localUi.showRelaxAmbienceDialog = true
                        },
                        label = {
                            Text(
                                if (ambienceMgr.currentSound != com.auraplayer.audio.AmbienceSound.NONE)
                                    "${ambienceMgr.currentSound.emoji} ${ambienceMgr.currentSound.title}"
                                else "Relax & Ambiente",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF38BDF8).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFF38BDF8),
                            labelColor = Color(0xFF38BDF8)
                        )
                    )
                }
                    }
                }

                PlayerColumnSection {
                // Primary Playback Controls (#1 staggered reveal)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .notebookReveal(delayMillis = 140),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Shuffle
                    IconButton(
                        onClick = {
                            AuraHaptic.click(view)
                            coroutineScope.launch {
                                shuffleRotation.snapTo(0f)
                                shuffleRotation.animateTo(
                                    360f,
                                    spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)
                                )
                            }
                            onShuffleToggle()
                        },
                        modifier = Modifier
                            .graphicsLayer { rotationZ = shuffleRotation.value }
                            .clip(CircleShape)
                            .background(if (isShuffle) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent)
                            .bounceClick()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Aleatorio",
                            tint = if (isShuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Previous (hard-cut notebook ink button)
                    IconButton(
                        onClick = {
                            AuraHaptic.tick(view)
                            coroutineScope.launch {
                                prevNudge.snapTo(0f)
                                prevNudge.animateTo(-6f, tween(70, easing = FastOutSlowInEasing))
                                prevNudge.animateTo(0f, tween(90, easing = FastOutSlowInEasing))
                            }
                            onPreviousClick()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .deathNoteGlitchPress()
                            .graphicsLayer { translationX = prevNudge.value }
                            .notebookHardShadow(offsetX = 4.dp, offsetY = 4.dp, cornerRadius = 2.dp)
                            .clip(ChamferShape(6.dp))
                            .background(DeathNoteColors.Panel)
                            .border(
                                1.dp,
                                if (isPlaying) dnAccent.copy(alpha = 0.65f) else CursedNotebookColors.InkStroke,
                                ChamferShape(6.dp)
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Anterior",
                            modifier = Modifier.size(26.dp),
                            tint = CursedNotebookColors.Bone
                        )
                    }

                    // Cursed Notebook Play / Pause (black circle, blood-red ring, inverts on press)
                    PlayPauseMorphButton(
                        isPlaying = isPlaying,
                        onClick = {
                            AuraHaptic.heavy(view)
                            onPlayPauseClick()
                        },
                        modifier = Modifier.deathNoteGlitchPress(),
                        size = 74.dp,
                        iconSize = 38.dp,
                        primaryColor = if (lMode) DeathNoteColors.ColdTeal else DeathNoteColors.BloodRed,
                        secondaryColor = CursedNotebookColors.Bone
                    )

                    // Next (hard-cut notebook ink button)
                    IconButton(
                        onClick = {
                            AuraHaptic.tick(view)
                            coroutineScope.launch {
                                nextNudge.snapTo(0f)
                                nextNudge.animateTo(6f, tween(70, easing = FastOutSlowInEasing))
                                nextNudge.animateTo(0f, tween(90, easing = FastOutSlowInEasing))
                            }
                            onNextClick()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .deathNoteGlitchPress()
                            .graphicsLayer { translationX = nextNudge.value }
                            .notebookHardShadow(offsetX = 4.dp, offsetY = 4.dp, cornerRadius = 2.dp)
                            .clip(ChamferShape(6.dp))
                            .background(DeathNoteColors.Panel)
                            .border(
                                1.dp,
                                if (isPlaying) dnAccent.copy(alpha = 0.65f) else CursedNotebookColors.InkStroke,
                                ChamferShape(6.dp)
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Siguiente",
                            modifier = Modifier.size(26.dp),
                            tint = CursedNotebookColors.Bone
                        )
                    }

                    // Repeat with Elastic Pop Animation
                    IconButton(
                        onClick = {
                            AuraHaptic.click(view)
                            coroutineScope.launch {
                                repeatBounce.animateTo(1.35f, tween(100))
                                repeatBounce.animateTo(1f, spring(dampingRatio = 0.5f))
                            }
                            onRepeatToggle()
                        },
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = repeatBounce.value
                                scaleY = repeatBounce.value
                            }
                            .clip(CircleShape)
                            .background(if (repeatMode != RepeatMode.OFF) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent)
                            .bounceClick()
                    ) {
                        Icon(
                            imageVector = when (repeatMode) {
                                RepeatMode.ONE -> Icons.Default.RepeatOne
                                else -> Icons.Default.Repeat
                            },
                            contentDescription = "Repetir",
                            tint = if (repeatMode != RepeatMode.OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                }

                PlayerColumnSection {
                // Ergonomic Quick Controls & View Switcher
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Quick Volume Booster
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (boostPercent > 100) Color(0xFFFF5722).copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, if (boostPercent > 100) Color(0xFFFF5722).copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                        modifier = Modifier
                            .clickable {
                                AuraHaptic.click(view)
                                localUi.showVolumeBoosterDialog = true
                            }
                            .bounceClick()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = if (boostPercent > 100) Color(0xFFFF5722) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (boostPercent > 100) "Booster $boostPercent%" else "Booster",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (boostPercent > 100) Color(0xFFFF7043) else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Next Track / Queue Quick-Peek Pill
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 6.dp)
                        .deathNoteGlitchPress()
                        .clip(ChamferShape(6.dp))
                        .background(DeathNoteColors.Panel.copy(alpha = 0.80f))
                        .border(1.dp, DeathNoteColors.PanelBorder, ChamferShape(6.dp))
                        .clickable {
                            AuraHaptic.click(view)
                            localUi.showQueueSheet = true
                        }
                        .bounceClick()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Ver Cola de Reproducción",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
                }
            }

            // Floating Cyberpunk HUD (Volume / Brightness)
            AnimatedVisibility(
                visible = localUi.isHudVisible,
                enter = fadeIn() + scaleIn(initialScale = 0.82f),
                exit = fadeOut() + scaleOut(targetScale = 0.82f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Box(
                    modifier = Modifier
                        .shadow(28.dp, RoundedCornerShape(24.dp), spotColor = activeAccent.copy(alpha = 0.65f))
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xE610172A), Color(0xF2060913))
                            )
                        )
                        .border(
                            1.2.dp,
                            Brush.horizontalGradient(
                                listOf(activeAccent.copy(alpha = 0.80f), Color(0xFF8B5CF6).copy(alpha = 0.40f))
                            ),
                            RoundedCornerShape(24.dp)
                        )
                        .padding(horizontal = 26.dp, vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = localUi.hudIcon, contentDescription = null, tint = activeAccent, modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(text = localUi.hudText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        // Cyberpunk Neon Glow Bar
                        Box(
                            modifier = Modifier
                                .width(140.dp)
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White.copy(alpha = 0.15f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(localUi.hudPercent.coerceIn(0f, 1f))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(activeAccent, Color(0xFF00F0FF))
                                        )
                                    )
                            )
                        }
                    }
                }
            }

            // Pocket Lock Overlay
            AnimatedVisibility(
                visible = localUi.isPocketLocked,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.88f))
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent()
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(90.dp)
                                .shadow(
                                    elevation = 16.dp,
                                    shape = CircleShape,
                                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                    ambientColor = Color.Black
                                )
                                .clip(CircleShape)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0xFF24324D),
                                            Color(0xFF101726)
                                        )
                                    )
                                )
                                .clickable {
                                    AuraHaptic.heavy(view)
                                    localUi.isPocketLocked = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Desbloquear pantalla",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Text(
                            text = "Modo Bolsillo",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Toca para desbloquear",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Shinigami Eyes: ojo rojo/teal parpadeante en esquina (gated)
            ShinigamiEyeCorner(
                active = shinigamiEyesEnabled,
                lMode = lMode,
                isCreator = uiState.isCreator,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 74.dp, end = 12.dp)
            )
            // Sello JUDGED persistente en Now Playing (oculto en modo L)
            DeathNoteSeal(
                visible = isFavorite || isJudged,
                lMode = lMode,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp)
            )
            // Capa exclusiva del creador: marco HUD chamferado, sello Shinigami
            // giratorio con ojo central, barrido de escaneo y etiqueta SYS://CREATOR.
            CreatorAuraOverlay(
                isCreator = uiState.isCreator,
                isPlaying = isPlaying,
                lMode = lMode,
                modifier = Modifier.fillMaxSize()
            )
            // Cinemáticas Death Note: giro de página + tajo de tinta al cambiar
            // de pista y flash de inversión al alternar modo L / modo Luz.
            DeathNoteTrackChangeOverlay(
                trackKey = lyricsSongKey,
                lMode = lMode,
                isCreator = uiState.isCreator,
                modifier = Modifier.fillMaxSize()
            )
            DeathNoteModeSwitchOverlay(
                lMode = lMode,
                isCreator = uiState.isCreator,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (showGestureHelp) {
        com.auraplayer.ui.components.PlayerGesturesHelpDialog(
            enabledVolume = gestureVolumeEnabled,
            enabledBrightness = gestureBrightnessEnabled,
            enabledDoubleTap = gestureDoubleTapEnabled,
            enabledSwipeTrack = gestureSwipeTrackEnabled,
            onDismiss = {
                gestureHelpPrefs.edit().putBoolean("seen", true).apply()
                showGestureHelp = false
            }
        )
    }

    // Audiophile Technical Spec Sheet & Bit-Perfect DAC Studio Dialog
    if (localUi.showAudioSpecSheet) {
        com.auraplayer.ui.components.AudiophileDacHudDialog(
            song = currentMedia,
            durationMs = durationMs,
            onDismiss = { localUi.showAudioSpecSheet = false }
        )
    }

    // Aura Audio FX Studio Dialog (Slowed, Nightcore, Vaporwave, Custom Pitch & Speed)
    if (localUi.showFxDialog) {
        PlayerFxDialog(
            playbackSpeed = playbackSpeed,
            playbackPitch = playbackPitch,
            onAudioFxChange = onAudioFxChange,
            onDismiss = { localUi.showFxDialog = false }
        )
    }

    // Interactive Queue Sheet Modal — HUD futurista (arrastrar para reordenar + guardar como playlist)
    if (localUi.showQueueSheet) {
        PlayerQueueSheet(
            currentMedia = currentMedia,
            isPlaying = isPlaying,
            isShuffle = isShuffle,
            queueSongs = queueSongs,
            librarySongs = librarySongs,
            context = context,
            view = view,
            playerPlaylistManager = playerPlaylistManager,
            onQueueSongClick = onQueueSongClick,
            onPlayHistorySong = onPlayHistorySong,
            onShuffleToggle = onShuffleToggle,
            onDismiss = { localUi.showQueueSheet = false }
        )
    }

    // Player Secondary Tools BottomSheet
    if (localUi.showMoreToolsSheet) {
        PlayerMoreOptionsSheet(
            isHeadphonesConnected = isHeadphonesConnected,
            isShakeEnabled = isShakeEnabled,
            onOpenHeadphones = onOpenHeadphones,
            onOpenCarMode = onOpenCarMode,
            onOpenStandBy = onOpenStandBy,
            onOpenLofiCafe = { localUi.showLofiCafeDialog = true },
            onOpenAuraGalaxy = { localUi.showGalaxyDialog = true },
            onOpenBoombox80s = { localUi.showBoomboxDialog = true },
            onOpenPixelArcade = { localUi.showPixelArcadeDialog = true },
            onOpenSteampunk = { localUi.showSteampunkDialog = true },
            onOpenAquaZen = { localUi.showAquaZenDialog = true },
            onOpenSupercar = { localUi.showSupercarDialog = true },
            onOpenMinidisc = { localUi.showMinidiscDialog = true },
            onOpenHoloCockpit = { localUi.showHoloCockpitDialog = true },
            onOpenSanctuary = { localUi.showSanctuaryDialog = true },
            onOpenMysteriousThemes = { localUi.showMysteriousThemeDialog = true },
            onOpenArcaneFrequency = { localUi.showArcaneFrequencyDialog = true },
            onOpenOracle = { localUi.showOracleCard = true },
            onToggleShake = onToggleShake,
            onPocketLock = { localUi.isPocketLocked = true },
            onDeleteSong = { localUi.showDeleteConfirmDialog = true },
            onDismiss = { localUi.showMoreToolsSheet = false }
        )
    }

    // Delete Confirmation Dialog
    if (localUi.showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { localUi.showDeleteConfirmDialog = false },
            title = {
                Text(
                    text = "¿Eliminar canción?",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                Text(
                    text = "Se eliminará permanentemente '${currentMedia.title}' del almacenamiento de tu teléfono.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        localUi.showDeleteConfirmDialog = false
                        onDeleteSong(currentMedia)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Eliminar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { localUi.showDeleteConfirmDialog = false }) {
                    Text("Cancelar")
                }
            },
            containerColor = Color(0xFF101422),
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Audio Cutter & Ringtone Maker Dialog
    if (localUi.showCutterDialog) {
        AudioCutterDialog(
            song = currentMedia,
            onDismiss = { localUi.showCutterDialog = false }
        )
    }

    // Party Soundboard Dialog
    if (localUi.showSoundboardDialog) {
        SoundboardDialog(
            onDismiss = { localUi.showSoundboardDialog = false }
        )
    }

    // Smart TV Wi-Fi Cast Dialog (DLNA/UPnP + System Cast)
    if (localUi.showSmartTvCastDialog) {
        SmartTvCastDialog(
            currentSong = currentMedia,
            allSongs = if (queueSongs.isNotEmpty()) queueSongs else listOf(currentMedia),
            onDismiss = { localUi.showSmartTvCastDialog = false }
        )
    }

    // Calibrated Acoustic DSP Profile Selector Dialog
    if (localUi.showQuickDspDialog) {
        AlertDialog(
            onDismissRequest = { localUi.showQuickDspDialog = false },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { localUi.showQuickDspDialog = false }) {
                    Text("Cerrar", color = activeAccent, fontWeight = FontWeight.Bold)
                }
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("◆", fontSize = 20.sp)
                    Text(
                        text = "Calibración Acústica DSP",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            },
            text = {
                val dspManager = com.auraplayer.audio.EqualizerManager.instance
                val currentIdx = dspManager.currentPresetIndex
                val presets = listOf(
                    Triple(13, "Beats Studio & Solo","Graves profundos y pegada contundente"),
                    Triple(14, "Sennheiser Momentum / HD","Escena amplia audiófila y agudos cristalinos"),
                    Triple(15, "Altavoz Bluetooth Party","Volumen y dinámica para exteriores"),
                    Triple(8, "AirPods / AirPods Pro","Bajos cálidos y firma balanceada"),
                    Triple(9, "Sony WH-1000XM / WF","Sub-bajos y cancelación acústica"),
                    Triple(10, "Samsung Galaxy Buds","Firma Harman Neutra y voces claras"),
                    Triple(11, "JBL Pure Bass Series","Graves de club y alta pegada"),
                    Triple(1, "Super Bass Booster","Realce masivo de frecuencias graves"),
                    Triple(7, "Vocal Pop & Acústico","Claridad vocal y medios detallados"),
                    Triple(0, "Referencia Plana (Flat)","Curva neutra de estudio sin coloración")
                )

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(presets, key = { it.first }) { (presetIdx, title, subtitle) ->
                        val isSelected = currentIdx == presetIdx
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    AuraHaptic.click(view)
                                    dspManager.applyPreset(presetIdx)
                                    localUi.showQuickDspDialog = false
                                    Toast.makeText(context, "Perfil: $title", Toast.LENGTH_SHORT).show()
                                },
                            color = if (isSelected) activeAccent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) activeAccent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.08f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) activeAccent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }
                                if (isSelected) {
                                    Text("✓", color = activeAccent, fontWeight = FontWeight.Black, fontSize = 16.sp)
                                }
                            }
                        }
                    }
                }
            },
            containerColor = Color(0xFF0F1523),
            shape = RoundedCornerShape(24.dp)
        )
    }

    // WhatsApp Sticker Generator Dialog
    if (localUi.showStickerDialog) {
        com.auraplayer.ui.components.StickerGeneratorDialog(
            song = currentMedia,
            onDismiss = { localUi.showStickerDialog = false }
        )
    }

    // Pitch & Speed Shifter Dialog
    if (localUi.showPitchSpeedDialog) {
        com.auraplayer.ui.components.PitchSpeedDialog(
            initialSpeed = playbackSpeed,
            initialPitch = playbackPitch,
            onApply = onAudioFxChange,
            onDismiss = { localUi.showPitchSpeedDialog = false }
        )
    }

    // 9:16 Story Lyric Card Generator
    if (localUi.showStoryCardDialog) {
        com.auraplayer.ui.components.StoryCardDialog(
            song = currentMedia,
            initialQuote = if (localUi.storyCardInitialQuote.isNotBlank()) localUi.storyCardInitialQuote else "“La música expresa lo que no se puede decir y aquello que no puede callarse.”",
            onDismiss = {
                localUi.showStoryCardDialog = false
                localUi.storyCardInitialQuote = ""
            }
        )
    }

    // 3D Fullscreen Visualizer & OLED Pure Black
    if (localUi.showFullscreenVisualizer) {
        com.auraplayer.ui.components.VisualizerFullscreenDialog(
            song = currentMedia,
            isPlaying = isPlaying,
            onDismiss = { localUi.showFullscreenVisualizer = false }
        )
    }

    // Quick 3-Band Equalizer Dialog
    if (localUi.showQuickEqDialog) {
        com.auraplayer.ui.components.QuickEqDialog(
            onDismiss = { localUi.showQuickEqDialog = false }
        )
    }

    // Relax & Ambience Mixer Dialog
    if (localUi.showRelaxAmbienceDialog) {
        RelaxAmbienceDialog(
            onDismiss = { localUi.showRelaxAmbienceDialog = false }
        )
    }

    // Synced Lyrics LRC Dialog (Página del Cuaderno)
    if (localUi.showSyncedLyricsDialog) {
        PositionAware(currentPositionState) { pos ->
            SyncedLyricsDialog(
                song = currentMedia,
                currentPositionMs = pos,
                lyricsViewModel = lyricsViewModel,
                onSeekTo = onSeek,
                onDismiss = { localUi.showSyncedLyricsDialog = false },
                lMode = isLModeActive,
                isCreator = uiState.isCreator,
                offsetMs = lyricsOffsetMs,
                onOffsetChange = updateLyricsOffset,
                fontSizeMultiplier = lyricsFontSize,
                onFontSizeChange = updateLyricsFontSize
            )
        }
    }

    // Retro iPod Classic Skin Dialog
    if (localUi.showIpodClassicDialog) {
        PositionAware(currentPositionState) { pos ->
            IpodClassicSkin(
                song = currentMedia,
                isPlaying = isPlaying,
                currentPositionMs = pos,
                durationMs = durationMs,
                onTogglePlay = onPlayPauseClick,
                onNext = onNextClick,
                onPrevious = onPreviousClick,
                onSeekRelative = onSeekRelative,
                onDismiss = { localUi.showIpodClassicDialog = false }
            )
        }
    }

    // Audio Quality Inspector Dialog
    if (localUi.showAudioQualityDialog) {
        AudioQualityDialog(
            song = currentMedia,
            onDismiss = { localUi.showAudioQualityDialog = false }
        )
    }

    // AI Stem Mixer Studio Dialog
    if (localUi.showStemMixerDialog) {
        StemMixerDialog(
            isPlaying = isPlaying,
            stemManager = stemManager,
            onDismiss = { localUi.showStemMixerDialog = false }
        )
    }

    // Modo Lofi Chill Cafe Dialog
    if (localUi.showLofiCafeDialog) {
        LofiCafeDialog(
            currentMedia = currentMedia,
            isPlaying = isPlaying,
            onPlayPauseClick = onPlayPauseClick,
            onNextClick = onNextClick,
            onPreviousClick = onPreviousClick,
            onDismiss = { localUi.showLofiCafeDialog = false }
        )
    }

    // Aura DNA: Galaxia Musical Dialog
    if (localUi.showGalaxyDialog) {
        AuraGalaxyDialog(
            songs = if (queueSongs.isNotEmpty()) queueSongs else (currentMedia?.let { listOf(it) } ?: emptyList()),
            currentMedia = currentMedia,
            onSongClick = { song ->
                val idx = queueSongs.indexOfFirst { it.id == song.id }
                if (idx != -1) {
                    onQueueSongClick(song, idx)
                }
            },
            onDismiss = { localUi.showGalaxyDialog = false }
        )
    }

    // Modo Boombox 80s Retro Stereo Dialog
    if (localUi.showBoomboxDialog) {
        PositionAware(currentPositionState) { pos ->
            Boombox80sDialog(
                currentMedia = currentMedia,
                isPlaying = isPlaying,
                currentPosition = pos,
                duration = durationMs,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onPreviousClick = onPreviousClick,
                onDismiss = { localUi.showBoomboxDialog = false }
            )
        }
    }

    // Modo Retro Arcade 16-Bit Dialog
    if (localUi.showPixelArcadeDialog) {
        PixelArcadeDialog(
            currentMedia = currentMedia,
            isPlaying = isPlaying,
            onPlayPauseClick = onPlayPauseClick,
            onNextClick = onNextClick,
            onPreviousClick = onPreviousClick,
            onDismiss = { localUi.showPixelArcadeDialog = false }
        )
    }

    // Fonógrafo Steampunk 1890 Dialog
    if (localUi.showSteampunkDialog) {
        SteampunkPhonographDialog(
            currentMedia = currentMedia,
            isPlaying = isPlaying,
            onPlayPauseClick = onPlayPauseClick,
            onNextClick = onNextClick,
            onPreviousClick = onPreviousClick,
            onDismiss = { localUi.showSteampunkDialog = false }
        )
    }

    // Acuario Zen Bioluminiscente Dialog
    if (localUi.showAquaZenDialog) {
        AquaZenDialog(
            currentMedia = currentMedia,
            isPlaying = isPlaying,
            onPlayPauseClick = onPlayPauseClick,
            onNextClick = onNextClick,
            onPreviousClick = onPreviousClick,
            onDismiss = { localUi.showAquaZenDialog = false }
        )
    }

    // Modo Supercar Cockpit GT Dialog
    if (localUi.showSupercarDialog) {
        PositionAware(currentPositionState) { pos ->
            SupercarCockpitDialog(
                currentMedia = currentMedia,
                isPlaying = isPlaying,
                currentPositionMs = pos,
                durationMs = effectiveDurationMs,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onPreviousClick = onPreviousClick,
                onDismiss = { localUi.showSupercarDialog = false }
            )
        }
    }

    // Modo Minidisc Hi-MD 2000s Dialog
    if (localUi.showMinidiscDialog) {
        PositionAware(currentPositionState) { pos ->
            MinidiscRetroDialog(
                currentMedia = currentMedia,
                isPlaying = isPlaying,
                currentPositionMs = pos,
                durationMs = effectiveDurationMs,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onPreviousClick = onPreviousClick,
                onDismiss = { localUi.showMinidiscDialog = false }
            )
        }
    }

    // Aura Holo-Cockpit 2077 Dialog
    if (localUi.showHoloCockpitDialog) {
        HoloCockpitDialog(
            currentMedia = currentMedia,
            isPlaying = isPlaying,
            onPlayPauseClick = onPlayPauseClick,
            onNextClick = onNextClick,
            onPreviousClick = onPreviousClick,
            onDismiss = { localUi.showHoloCockpitDialog = false }
        )
    }

    // Santuario Nocturno Vela Viva Dialog
    if (localUi.showSanctuaryDialog) {
        AuraSanctuaryDialog(
            currentMedia = currentMedia,
            isPlaying = isPlaying,
            onPlayPauseClick = onPlayPauseClick,
            onNextClick = onNextClick,
            onPreviousClick = onPreviousClick,
            onDismiss = { localUi.showSanctuaryDialog = false }
        )
    }

    // Stealth Panic Calculator Disguise Dialog
    if (localUi.showStealthCalculator) {
        StealthCalculatorDialog(
            onUnlock = { localUi.showStealthCalculator = false }
        )
    }

    // Club Party Strobe Hub Dialog
    if (localUi.showClubPartyDialog) {
        ClubPartyDialog(
            isPlaying = isPlaying,
            onDismiss = { localUi.showClubPartyDialog = false }
        )
    }

    // Modo Conducción / Coche Inteligente Dialog
    if (localUi.showCarDriveModeDialog) {
        PositionAware(currentPositionState) { pos ->
            CarDriveModeDialog(
                song = currentMedia,
                isPlaying = isPlaying,
                currentPositionMs = pos,
                durationMs = durationMs,
                onPlayPause = onPlayPauseClick,
                onNext = onNextClick,
                onPrevious = onPreviousClick,
                onDismiss = { localUi.showCarDriveModeDialog = false }
            )
        }
    }

    // Cazador Musical (Song Hunter) Dialog
    if (localUi.showSongHunterDialog) {
        SongHunterDialog(
            onPlayOrSearch = { query ->
                localUi.showSongHunterDialog = false
                onDismiss()
                onSearchOnline(query)
            },
            onDismiss = { localUi.showSongHunterDialog = false }
        )
    }

    // Mood Aura / Rueda de Emociones Dialog
    if (localUi.showMoodAuraDialog) {
        MoodWheelDialog(
            allSongs = emptyList(),
            onMoodSelected = { mood, _ ->
                localUi.showMoodAuraDialog = false
                Toast.makeText(context, "Sintonizando Mood Aura: ${mood.title}", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { localUi.showMoodAuraDialog = false }
        )
    }

    // Super Booster de Volumen 200% Dialog
    if (localUi.showVolumeBoosterDialog) {
        com.auraplayer.ui.components.VolumeBoosterDialog(
            onDismiss = { localUi.showVolumeBoosterDialog = false }
        )
    }

    // Modo ZAP Dialog
    if (localUi.showZapDialog) {
        ZapDialog(
            zapManager = zapManager,
            isCurrentlyActive = zapManager.isZapActive,
            onStartZap = { seconds ->
                zapManager.previewDurationSeconds = seconds
                zapManager.startZap(com.auraplayer.MainActivity.activeController, coroutineScope)
                localUi.showZapDialog = false
                Toast.makeText(context, "Modo ZAP Activo: Explorando cada ${seconds}s", Toast.LENGTH_SHORT).show()
            },
            onStopZap = {
                zapManager.stopZap()
                localUi.showZapDialog = false
                Toast.makeText(context, "Modo ZAP Detenido", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { localUi.showZapDialog = false }
        )
    }

    // Party Link / Silent Disco Dialog
    if (localUi.showPartyLinkDialog) {
        val currentPosState = remember { mutableLongStateOf(0L) }
        LaunchedEffect(Unit) {
            currentPosState.longValue = currentPositionState.value
            androidx.compose.runtime.snapshotFlow { currentPositionState.value }.collect { currentPosState.longValue = it }
        }
        PartyLinkDialog(
            partyManager = partyLinkManager,
            currentMedia = currentMedia,
            currentPosMs = currentPosState,
            isPlaying = isPlaying,
            onSyncPlay = { title, pos, playing ->
                Toast.makeText(context, "Sincronizando con Party Link: $title", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { localUi.showPartyLinkDialog = false }
        )
    }

    // Mysterious Themes & Colors In-Player Dialog
    if (localUi.showMysteriousThemeDialog) {
        MysteriousThemeDialog(
            currentAccent = currentThemeAccentState,
            onAccentChange = { newAccent ->
                currentThemeAccentState = newAccent
                playerPlaylistManager.setThemeAccent(newAccent)
                onAccentChange(newAccent)
            },
            onDismiss = { localUi.showMysteriousThemeDialog = false }
        )
    }

    // Consola de Resonancia Arcana & Frecuencias Solfeggio
    if (localUi.showArcaneFrequencyDialog) {
        ArcaneFrequencyDialog(
            currentHz = localUi.currentArcaneHz,
            onApplyFrequency = { hz, pitchRatio ->
                localUi.currentArcaneHz = hz
                onAudioFxChange(1.0f, pitchRatio)
                localUi.showArcaneFrequencyDialog = false
            },
            onDismiss = { localUi.showArcaneFrequencyDialog = false }
        )
    }

    // El Oráculo de DaVE: Predicción Esotérica de la Canción del Día
    if (localUi.showOracleCard) {
        val candidateSongs = remember(queueSongs, currentMedia) {
            if (queueSongs.isNotEmpty()) queueSongs else listOf(currentMedia)
        }
        val predicted = remember(candidateSongs) {
            predictDailySong(candidateSongs, context.getSharedPreferences("dave_oracle", Context.MODE_PRIVATE))
                ?: Pair(currentMedia, 92)
        }
        OracleCard(
            predictedSong = predicted.first,
            confidencePercent = predicted.second,
            onPlay = {
                val idx = queueSongs.indexOfFirst { it.id == predicted.first.id }
                if (idx >= 0) {
                    onQueueSongClick(predicted.first, idx)
                } else {
                    onPlayPauseClick()
                }
                localUi.showOracleCard = false
            },
            onDismiss = { localUi.showOracleCard = false }
        )
    }

    // Hora de la Muerte: velo sutil durante el fade de sueño (últimos 10 s o fin de pista)
    if (sleepTimerManager != null) {
        val sleepState by sleepTimerManager.state.collectAsState()
        val veilAlpha = if (sleepState.isSleepFadeActive) {
            (1f - sleepState.fadeFactor).coerceIn(0f, 1f)
        } else 0f
        if (veilAlpha > 0.01f) {
            val sleepAccent = if (isLModeActive) DeathNoteColors.ColdTeal else DeathNoteColors.BloodRed
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(DeathNoteColors.Void.copy(alpha = veilAlpha * 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (sleepState.sleepTimerEndOfTrack) {
                            "HORA DE MUERTE // FIN DE PISTA"
                        } else {
                            "HORA DE MUERTE // ${com.auraplayer.audio.SleepTimerLogic.formatMmSs(sleepState.sleepTimerRemainingMs)}"
                        },
                        color = sleepAccent.copy(alpha = 0.4f + veilAlpha * 0.6f),
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerFxDialog(
    playbackSpeed: Float,
    playbackPitch: Float,
    onAudioFxChange: (Float, Float) -> Unit,
    onDismiss: () -> Unit
) {
    var tempSpeed by remember { mutableFloatStateOf(playbackSpeed) }
    var tempPitch by remember { mutableFloatStateOf(playbackPitch) }

    AlertDialog(
        onDismissRequest = { onDismiss() },
        containerColor = Color(0xFF101422),
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "DaVE Studio FX",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        },
        text = {
            Column {
                Text(
                    text = "Estilos y Efectos Predefinidos:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))

                // Preset Buttons Grid
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerFxPresetButton("Original","1.0x", tempSpeed == 1.0f && tempPitch == 1.0f, Modifier.weight(1f)) {
                        tempSpeed = 1.0f
                        tempPitch = 1.0f
                        onAudioFxChange(1.0f, 1.0f)
                    }
                    PlayerFxPresetButton("Slowed","0.85x", tempSpeed == 0.85f && tempPitch == 0.85f, Modifier.weight(1f)) {
                        tempSpeed = 0.85f
                        tempPitch = 0.85f
                        onAudioFxChange(0.85f, 0.85f)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerFxPresetButton("Nightcore","1.25x", tempSpeed == 1.25f && tempPitch == 1.25f, Modifier.weight(1f)) {
                        tempSpeed = 1.25f
                        tempPitch = 1.25f
                        onAudioFxChange(1.25f, 1.25f)
                    }
                    PlayerFxPresetButton("Vaporwave","0.75x", tempSpeed == 0.75f && tempPitch == 0.75f, Modifier.weight(1f)) {
                        tempSpeed = 0.75f
                        tempPitch = 0.75f
                        onAudioFxChange(0.75f, 0.75f)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Semitones Vocal Pitch Shift Chips (Karaoke Key Shifter)
                Text(text = "Cambio de Tonalidad Vocal (Semitonos):", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(-3 to "-3♭", -2 to "-2♭", -1 to "-1♭", 0 to "0", 1 to "+1♯", 2 to "+2♯", 3 to "+3♯").forEach { (semi, lbl) ->
                        val pitchVal = Math.pow(2.0, semi.toDouble() / 12.0).toFloat()
                        val isSelected = kotlin.math.abs(tempPitch - pitchVal) < 0.03f
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                .clickable {
                                    tempPitch = pitchVal
                                    onAudioFxChange(tempSpeed, tempPitch)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Speed Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Velocidad de Reproducción", style = MaterialTheme.typography.bodySmall, color = Color.White)
                    Text(String.format(Locale.getDefault(), "%.2fx", tempSpeed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = tempSpeed,
                    onValueChange = {
                        tempSpeed = it
                        onAudioFxChange(tempSpeed, tempPitch)
                    },
                    valueRange = 0.5f..2.0f,
                    steps = 14,
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Pitch Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Tono Musical (Pitch Shift)", style = MaterialTheme.typography.bodySmall, color = Color.White)
                    Text(String.format(Locale.getDefault(), "%.2fx", tempPitch), style = MaterialTheme.typography.bodySmall, color = Color(0xFFEC4899), fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = tempPitch,
                    onValueChange = {
                        tempPitch = it
                        onAudioFxChange(tempSpeed, tempPitch)
                    },
                    valueRange = 0.5f..2.0f,
                    steps = 14,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFFEC4899), activeTrackColor = Color(0xFFEC4899))
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Listo", color = Color.White)
            }
        }
    )
}

@Composable
internal fun QueueSelectionBar(
    selectedCount: Int,
    totalCount: Int,
    onToggleAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allSelected = totalCount > 0 && selectedCount == totalCount
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(FuturisticCutShape)
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF10203A), Color(0xFF0A1428))
                )
            )
            .border(
                1.dp,
                FuturisticHudColors.Magenta.copy(alpha = 0.55f),
                FuturisticCutShape
            )
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                stateDescription = "$selectedCount de $totalCount canciones seleccionadas"
            },
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "SELECCIÓN MÚLTIPLE // $selectedCount DE $totalCount",
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            color = FuturisticHudColors.TextPrimary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onToggleAll,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (allSelected) "QUITAR TODO" else "TODO",
                    color = FuturisticHudColors.Cyan,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
            TextButton(
                onClick = onDeleteSelected,
                enabled = selectedCount > 0,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "ELIMINAR ($selectedCount)",
                    color = if (selectedCount > 0) FuturisticHudColors.Magenta else FuturisticHudColors.TextMuted,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
            TextButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "CANCELAR",
                    color = FuturisticHudColors.TextMuted,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun PlayerQueueSheet(
    currentMedia: MediaModel,
    isPlaying: Boolean,
    isShuffle: Boolean,
    queueSongs: List<MediaModel>,
    librarySongs: List<MediaModel>,
    context: Context,
    view: View,
    playerPlaylistManager: PlaylistManager,
    onQueueSongClick: (MediaModel, Int) -> Unit,
    onPlayHistorySong: (MediaModel) -> Unit,
    onShuffleToggle: () -> Unit,
    onDismiss: () -> Unit
) {
    var queueDisplay by remember(queueSongs) { mutableStateOf(queueSongs) }
    var queueTab by remember { mutableIntStateOf(0) } // 0 Cola, 1 Siguiente, 2 Historial
    var queueUndo by remember { mutableStateOf<QueueUndoSnapshot?>(null) }
    var queueUndoMessage by remember { mutableStateOf("Cola vaciada") }
    var queueSelectionMode by remember { mutableStateOf(false) }
    var queueSelectedIndices by remember { mutableStateOf(setOf<Int>()) }
    var showSaveQueueDialog by remember { mutableStateOf(false) }
    var queueSaveName by remember { mutableStateOf("") }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val queueListState = rememberLazyListState()
    val queueRowHeightPx = with(LocalDensity.current) { 78.dp.toPx() }
    val latestQueueDisplay = rememberUpdatedState(queueDisplay)
    // Claves estables al reordenar (la clave no depende de la posición) y únicas
    // aunque la cola repita la misma canción varias veces.
    val queueRowKeys = remember(queueDisplay) {
        val counts = mutableMapOf<String, Int>()
        queueDisplay.map { song ->
            val base = if (song.id > 0L) "local_${song.id}"
            else "online_${song.title}_${song.artist}"
            val seen = counts.getOrDefault(base, 0)
            counts[base] = seen + 1
            "q_${base}_$seen"
        }
    }
    // El índice del controller es la fuente fiable también para pistas online,
    // cuyos MediaModel sintetizados no comparten el id con currentMedia.
    val queueControllerIndex = MainActivity.activeController?.currentMediaItemIndex ?: -1
    fun matchesCurrent(song: MediaModel): Boolean =
        song.id == currentMedia.id ||
            (song.title == currentMedia.title && song.artist == currentMedia.artist)
    val queueCurrentIndex = queueControllerIndex
        .takeIf { idx -> idx in queueDisplay.indices && matchesCurrent(queueDisplay[idx]) }
        ?: queueDisplay.indexOfFirst(::matchesCurrent)
    val nextSongs = if (queueCurrentIndex in queueDisplay.indices) {
        queueDisplay.drop(queueCurrentIndex + 1)
    } else {
        emptyList()
    }
    val historySongs = remember(queueSongs, librarySongs, currentMedia.id) {
        val pool = (librarySongs + queueSongs + listOf(currentMedia)).distinctBy { it.id }
        val byId = pool.associateBy { it.id }
        playerPlaylistManager.getRecentlyPlayedIds()
            .mapNotNull { byId[it] }
            .distinctBy { it.id }
            .take(60)
    }
    LaunchedEffect(currentMedia.id, queueDisplay.size, queueTab, queueCurrentIndex) {
        if (queueTab == 0) {
            if (queueCurrentIndex > 0) {
                queueListState.scrollToItem((queueCurrentIndex - 1).coerceAtLeast(0))
            }
        } else {
            queueListState.scrollToItem(0)
        }
    }
    LaunchedEffect(queueUndo) {
        if (queueUndo != null) {
            delay(7000L)
            queueUndo = null
        }
    }
    LaunchedEffect(queueTab) {
        if (queueTab != 0) {
            queueSelectionMode = false
            queueSelectedIndices = emptySet()
        }
    }
    fun captureQueueUndo() {
        val ctrl = MainActivity.activeController ?: return
        runCatching {
            val previousItems = (0 until ctrl.mediaItemCount).map { ctrl.getMediaItemAt(it) }
            queueUndo = QueueUndoSnapshot(
                entries = queueDisplay.toList(),
                mediaItems = previousItems,
                currentIndex = ctrl.currentMediaItemIndex,
                positionMs = ctrl.currentPosition,
                wasPlaying = ctrl.isPlaying
            )
        }
    }
    fun removeQueueAt(index: Int, message: String) {
        if (index !in queueDisplay.indices) return
        captureQueueUndo()
        val ctrl = MainActivity.activeController
        if (ctrl != null) {
            runCatching {
                if (index in 0 until ctrl.mediaItemCount) ctrl.removeMediaItem(index)
            }
        }
        queueDisplay = queueDisplay.filterIndexed { i, _ -> i != index }
        queueSelectedIndices = queueSelectedIndices
            .filter { it != index }
            .map { if (it > index) it - 1 else it }
            .toSet()
        queueUndoMessage = message
    }
    ModalBottomSheet(
        onDismissRequest = { onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = FuturisticHudColors.Void,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(46.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                FuturisticHudColors.Cyan,
                                FuturisticHudColors.Violet,
                                FuturisticHudColors.Magenta
                            )
                        )
                    )
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF070D1E),
                            FuturisticHudColors.Void,
                            Color(0xFF050912)
                        )
                    )
                )
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HudScreenHeader(
                    title = "Cola de Reproducción",
                    subtitle = "DAVE // MATRIZ DE COLA // " + when (queueTab) {
                        0 -> "${queueDisplay.size} canciones en cola"
                        1 -> "${nextSongs.size} a continuación"
                        else -> "${historySongs.size} reproducidas recientemente"
                    },
                    modifier = Modifier.weight(1f),
                    accent = FuturisticHudColors.Cyan,
                    titleColor = FuturisticHudColors.TextPrimary,
                    titleFontFamily = FontFamily.Monospace,
                    subtitleFontFamily = FontFamily.Monospace,
                    titleLetterSpacing = 1.2.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (queueTab == 0 && queueDisplay.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                AuraHaptic.click(view)
                                queueSaveName = QueueHudLogic.suggestedPlaylistName(
                                    playerPlaylistManager.getPlaylists().map { it.name }
                                )
                                showSaveQueueDialog = true
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.BookmarkAdd,
                                contentDescription = "Guardar cola como playlist",
                                tint = FuturisticHudColors.Cyan
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            AuraHaptic.click(view)
                            onShuffleToggle()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Mezclar cola",
                            tint = if (isShuffle) FuturisticHudColors.Cyan else FuturisticHudColors.TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (queueTab == 0 && queueDisplay.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                AuraHaptic.click(view)
                                queueSelectionMode = !queueSelectionMode
                                queueSelectedIndices = emptySet()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = if (queueSelectionMode) {
                                    "Cancelar selección múltiple"
                                } else {
                                    "Seleccionar varias canciones de la cola"
                                },
                                tint = if (queueSelectionMode) FuturisticHudColors.Magenta else FuturisticHudColors.Cyan
                            )
                        }
                    }
                    if (queueTab == 0 && queueDisplay.size > 1 && !queueSelectionMode) {
                        IconButton(
                            onClick = {
                                AuraHaptic.click(view)
                                captureQueueUndo()
                                val ctrl = MainActivity.activeController
                                if (ctrl != null) {
                                    runCatching {
                                        val currentIdx = ctrl.currentMediaItemIndex
                                        while (ctrl.mediaItemCount > currentIdx + 1) {
                                            ctrl.removeMediaItem(ctrl.mediaItemCount - 1)
                                        }
                                        repeat(currentIdx.coerceAtLeast(0)) {
                                            ctrl.removeMediaItem(0)
                                        }
                                    }
                                }
                                queueDisplay = queueDisplay.filter { it.id == currentMedia.id }
                                    .ifEmpty { listOf(currentMedia) }
                                queueUndoMessage = "Cola vaciada"
                                queueSelectedIndices = emptySet()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Vaciar cola (dejar solo la canción actual)",
                                tint = FuturisticHudColors.Magenta
                            )
                        }
                    }
                    IconButton(onClick = { onDismiss() }) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Cerrar",
                            tint = FuturisticHudColors.Cyan
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Pestañas holográficas: Cola / Siguiente / Historial
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val tabs = listOf(
                    Triple("Cola", queueDisplay.size, Icons.AutoMirrored.Filled.QueueMusic),
                    Triple("Siguiente", nextSongs.size, Icons.Default.PlayArrow),
                    Triple("Historial", historySongs.size, Icons.Default.History)
                )
                tabs.forEachIndexed { tabIndex, (label, count, icon) ->
                    val isSelectedTab = queueTab == tabIndex
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(FuturisticCutShape)
                            .background(
                                if (isSelectedTab) {
                                    Brush.horizontalGradient(
                                        listOf(
                                            FuturisticHudColors.Cyan.copy(alpha = 0.24f),
                                            FuturisticHudColors.Violet.copy(alpha = 0.2f)
                                        )
                                    )
                                } else {
                                    Brush.linearGradient(
                                        listOf(Color(0xFF0B1428), Color(0xFF070C1A))
                                    )
                                }
                            )
                            .border(
                                1.dp,
                                if (isSelectedTab) {
                                    Brush.linearGradient(
                                        listOf(FuturisticHudColors.Cyan, FuturisticHudColors.Violet)
                                    )
                                } else {
                                    Brush.linearGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.09f),
                                            Color.White.copy(alpha = 0.03f)
                                        )
                                    )
                                },
                                FuturisticCutShape
                            )
                            .clickable(role = Role.Tab) {
                                AuraHaptic.click(view)
                                queueTab = tabIndex
                            }
                            .padding(vertical = 12.dp)
                            .semantics {
                                contentDescription = "$label, $count canciones"
                                selected = isSelectedTab
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isSelectedTab) FuturisticHudColors.Cyan else FuturisticHudColors.TextMuted,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "$label ($count)",
                            fontSize = 12.sp,
                            fontWeight = if (isSelectedTab) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelectedTab) FuturisticHudColors.TextPrimary else FuturisticHudColors.TextMuted,
                            maxLines = 1
                        )
                    }
                }
            }

            if (queueSelectionMode && queueTab == 0) {
                QueueSelectionBar(
                    selectedCount = queueSelectedIndices.size,
                    totalCount = queueDisplay.size,
                    onToggleAll = {
                        AuraHaptic.click(view)
                        queueSelectedIndices = QueueHudLogic.toggleAllSelected(
                            selected = queueSelectedIndices,
                            itemCount = queueDisplay.size
                        )
                    },
                    onDeleteSelected = {
                        if (queueSelectedIndices.isNotEmpty()) {
                            AuraHaptic.click(view)
                            val removed = queueSelectedIndices
                            captureQueueUndo()
                            val ctrl = MainActivity.activeController
                            if (ctrl != null) {
                                runCatching {
                                    removed.sortedDescending().forEach { idx ->
                                        if (idx in 0 until ctrl.mediaItemCount) ctrl.removeMediaItem(idx)
                                    }
                                }
                            }
                            queueDisplay = QueueHudLogic.removeIndices(queueDisplay, removed)
                            queueUndoMessage = if (removed.size == 1) {
                                "Canción eliminada de la cola"
                            } else {
                                "${removed.size} canciones eliminadas de la cola"
                            }
                            queueSelectedIndices = emptySet()
                            queueSelectionMode = false
                        }
                    },
                    onCancel = {
                        AuraHaptic.tick(view)
                        queueSelectionMode = false
                        queueSelectedIndices = emptySet()
                    },
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            if (queueUndo != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(FuturisticCutShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFF10203A),
                                    Color(0xFF0A1428)
                                )
                            )
                        )
                        .border(
                            1.dp,
                            Brush.linearGradient(
                                listOf(
                                    FuturisticHudColors.Cyan.copy(alpha = 0.55f),
                                    FuturisticHudColors.Magenta.copy(alpha = 0.35f)
                                )
                            ),
                            FuturisticCutShape
                        )
                        .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = null,
                        tint = FuturisticHudColors.Magenta,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = queueUndoMessage,
                        color = FuturisticHudColors.TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            AuraHaptic.tick(view)
                            val undo = queueUndo
                            if (undo != null) {
                                val ctrl = MainActivity.activeController
                                if (ctrl != null) {
                                    runCatching {
                                        ctrl.setMediaItems(undo.mediaItems, undo.currentIndex, undo.positionMs)
                                        ctrl.prepare()
                                        if (undo.wasPlaying) ctrl.play() else ctrl.pause()
                                    }
                                }
                                queueDisplay = undo.entries
                                queueUndo = null
                                queueSelectionMode = false
                                queueSelectedIndices = emptySet()
                            }
                        }
                    ) {
                        Text(
                            text = "DESHACER",
                            color = FuturisticHudColors.Cyan,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (queueTab) {
                0 -> if (queueDisplay.isEmpty()) {
                    HudEmptyState(
                        title = "Cola vacía",
                        message = "Añade canciones desde tu biblioteca o mantén pulsada una pista para reproducirla a continuación.",
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        accent = FuturisticHudColors.Cyan,
                        actionLabel = "CERRAR",
                        onAction = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                LazyColumn(
                    state = queueListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = queueDisplay,
                        key = { idx, _ -> queueRowKeys.getOrElse(idx) { "q_row_$idx" } }
                    ) { index, song ->
                        val isPlayingThis = index == queueCurrentIndex || song.id == currentMedia.id
                        val isSelectedForRemoval = index in queueSelectedIndices
                        val isDraggingThis = draggingIndex == index
                        val latestIndex = rememberUpdatedState(index)
                        val rowKey = queueRowKeys.getOrElse(index) { "q_row_$index" }
                        val swipeX = remember(rowKey) { Animatable(0f) }
                        val swipeScope = rememberCoroutineScope()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    translationX = swipeX.value
                                    translationY = if (isDraggingThis) dragOffsetY else 0f
                                    scaleX = if (isDraggingThis) 1.02f else 1f
                                    scaleY = if (isDraggingThis) 1.02f else 1f
                                    alpha = if (isDraggingThis) 0.96f else 1f
                                }
                                .pointerInput(rowKey, queueSelectionMode) {
                                    if (!queueSelectionMode) {
                                        detectHorizontalDragGestures(
                                            onHorizontalDrag = { change, dragAmount ->
                                                change.consume()
                                                swipeScope.launch {
                                                    swipeX.snapTo((swipeX.value + dragAmount).coerceIn(-QUEUE_SWIPE_MAX_PX, 0f))
                                                }
                                            },
                                            onDragEnd = {
                                                if (swipeX.value < -QUEUE_SWIPE_DISMISS_PX) {
                                                    AuraHaptic.heavy(view)
                                                    removeQueueAt(latestIndex.value, "Canción deslizada fuera de la cola")
                                                } else {
                                                    swipeScope.launch { swipeX.animateTo(0f, tween(160)) }
                                                }
                                            },
                                            onDragCancel = {
                                                swipeScope.launch { swipeX.animateTo(0f, tween(160)) }
                                            }
                                        )
                                    }
                                }
                                .shadow(
                                    elevation = if (isPlayingThis || isDraggingThis) 8.dp else 3.dp,
                                    shape = FuturisticCutShape,
                                    spotColor = if (isPlayingThis) FuturisticHudColors.Cyan.copy(alpha = 0.45f) else Color.Black
                                )
                                .clip(FuturisticCutShape)
                                .background(
                                    Brush.linearGradient(
                                        if (isSelectedForRemoval) {
                                            listOf(Color(0xFF3A1020), Color(0xFF1C0A18), Color(0xFF0A0610))
                                        } else if (isPlayingThis) {
                                            listOf(Color(0xFF12305A), Color(0xFF0B1A36), Color(0xFF070E1E))
                                        } else {
                                            listOf(Color(0xFF0E1A32), Color(0xFF091224), Color(0xFF060B16))
                                        }
                                    )
                                )
                                .border(
                                    1.dp,
                                    Brush.linearGradient(
                                        if (isSelectedForRemoval) {
                                            listOf(
                                                FuturisticHudColors.Magenta.copy(alpha = 0.9f),
                                                FuturisticHudColors.Cyan.copy(alpha = 0.5f)
                                            )
                                        } else if (isPlayingThis) {
                                            listOf(
                                                FuturisticHudColors.Cyan.copy(alpha = 0.85f),
                                                FuturisticHudColors.Violet.copy(alpha = 0.65f)
                                            )
                                        } else {
                                            listOf(
                                                Color.White.copy(alpha = 0.09f),
                                                FuturisticHudColors.Violet.copy(alpha = 0.22f)
                                            )
                                        }
                                    ),
                                    FuturisticCutShape
                                )
                                .clickable {
                                    AuraHaptic.click(view)
                                    if (queueSelectionMode) {
                                        queueSelectedIndices = QueueHudLogic.toggleSelection(
                                            selected = queueSelectedIndices,
                                            index = index,
                                            itemCount = queueDisplay.size
                                        )
                                    } else {
                                        onQueueSongClick(song, index)
                                        onDismiss()
                                    }
                                }
                                .padding(start = 10.dp, end = 6.dp, top = 9.dp, bottom = 9.dp)
                                .semantics {
                                    if (queueSelectionMode) {
                                        stateDescription = if (isSelectedForRemoval) "Seleccionada para eliminar" else "No seleccionada"
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (queueSelectionMode) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = if (isSelectedForRemoval) FuturisticHudColors.Magenta else FuturisticHudColors.TextMuted.copy(alpha = 0.55f),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = (index + 1).toString().padStart(2, '0'),
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isPlayingThis) FuturisticHudColors.Cyan else FuturisticHudColors.TextMuted.copy(alpha = 0.9f),
                                modifier = Modifier.width(22.dp)
                            )
                            // Cover or Note Icon
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(FuturisticCutShape)
                                    .border(
                                        1.dp,
                                        if (isPlayingThis) FuturisticHudColors.Cyan.copy(alpha = 0.7f)
                                        else Color.White.copy(alpha = 0.08f),
                                        FuturisticCutShape
                                    )
                                    .background(FuturisticHudColors.Void),
                                contentAlignment = Alignment.Center
                            ) {
                                if (song.artworkUri != null) {
                                    AsyncImage(
                                        model = song.artworkUri,
                                        contentDescription = song.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = FuturisticHudColors.Cyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                if (isPlayingThis && isPlaying) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.5f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.GraphicEq,
                                            contentDescription = null,
                                            tint = FuturisticHudColors.Cyan,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                    fontWeight = if (isPlayingThis) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isPlayingThis) FuturisticHudColors.Cyan else FuturisticHudColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${song.artist} • ${song.formattedDuration}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = if (isPlayingThis) FuturisticHudColors.TextMuted else FuturisticHudColors.TextMuted.copy(alpha = 0.9f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (isPlayingThis) {
                                Box(
                                    modifier = Modifier
                                        .clip(FuturisticCutShape)
                                        .background(FuturisticHudColors.Cyan.copy(alpha = 0.16f))
                                        .border(1.dp, FuturisticHudColors.Cyan.copy(alpha = 0.45f), FuturisticCutShape)
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "Sonando",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = FuturisticHudColors.Cyan
                                    )
                                }
                                Spacer(modifier = Modifier.width(2.dp))
                            }

                            if (!queueSelectionMode) {
                                if (index != queueCurrentIndex) {
                                    IconButton(
                                        onClick = {
                                            AuraHaptic.click(view)
                                            val from = latestIndex.value
                                            val list = latestQueueDisplay.value
                                            val target = QueueHudLogic.playNextIndex(queueCurrentIndex, from, list.size)
                                            if (target >= 0) {
                                                captureQueueUndo()
                                                MainActivity.activeController?.let { ctrl ->
                                                    runCatching {
                                                        if (from in 0 until ctrl.mediaItemCount && target in 0 until ctrl.mediaItemCount) {
                                                            ctrl.moveMediaItem(from, target)
                                                        }
                                                    }
                                                }
                                                queueDisplay = QueueHudLogic.moveToPlayNext(list, queueCurrentIndex, from)
                                                queueUndoMessage = "\"${song.title}\" se reproducirá a continuación"
                                            }
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlaylistPlay,
                                            contentDescription = "Reproducir siguiente: ${song.title}",
                                            tint = FuturisticHudColors.Cyan.copy(alpha = 0.85f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                // Tirador futurista: arrastra verticalmente para reordenar
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .semantics {
                                            contentDescription = "Mantén y arrastra para reordenar ${song.title}"
                                        }
                                        .pointerInput(song.id, song.title) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    AuraHaptic.tick(view)
                                                    draggingIndex = latestIndex.value
                                                    dragOffsetY = 0f
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    val currentList = latestQueueDisplay.value
                                                    val from = latestIndex.value.coerceIn(0, (currentList.size - 1).coerceAtLeast(0))
                                                    val currentOffset = if (draggingIndex == from) dragOffsetY else 0f
                                                    val newOffset = currentOffset + dragAmount.y
                                                    dragOffsetY = newOffset
                                                    val target = QueueHudLogic.targetIndex(
                                                        fromIndex = from,
                                                        dragDeltaY = newOffset,
                                                        rowHeightPx = queueRowHeightPx,
                                                        itemCount = currentList.size
                                                    )
                                                    if (target != from && target in currentList.indices) {
                                                        AuraHaptic.click(view)
                                                        MainActivity.activeController?.moveMediaItem(from, target)
                                                        queueDisplay = QueueHudLogic.moveItem(currentList, from, target)
                                                        draggingIndex = target
                                                        dragOffsetY = 0f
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
                                        contentDescription = "Reordenar",
                                        tint = FuturisticHudColors.Cyan.copy(alpha = 0.8f),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        AuraHaptic.click(view)
                                        removeQueueAt(latestIndex.value, "Canción eliminada de la cola")
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Quitar de la cola",
                                        tint = FuturisticHudColors.TextMuted,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                }
                1 -> if (nextSongs.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("No hay más canciones en la cola", color = FuturisticHudColors.TextMuted)
                    }
                } else {
                    LazyColumn(
                        state = queueListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = nextSongs,
                            key = { idx, song -> "next_${song.id}_$idx" }
                        ) { offset, song ->
                            val realIndex = if (queueCurrentIndex >= 0) queueCurrentIndex + 1 + offset else offset
                            QueueCompactSongRow(
                                song = song,
                                isCurrent = false,
                                isPlaying = isPlaying,
                                accent = FuturisticHudColors.Cyan,
                                onClick = {
                                    AuraHaptic.click(view)
                                    onQueueSongClick(song, realIndex)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
                else -> if (historySongs.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("Aún no hay historial reciente", color = FuturisticHudColors.TextMuted)
                    }
                } else {
                    LazyColumn(
                        state = queueListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = historySongs,
                            key = { idx, song -> "hist_${song.id}_$idx" }
                        ) { _, song ->
                            QueueCompactSongRow(
                                song = song,
                                isCurrent = song.id == currentMedia.id,
                                isPlaying = isPlaying,
                                accent = FuturisticHudColors.Cyan,
                                onClick = {
                                    AuraHaptic.click(view)
                                    onPlayHistorySong(song)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showSaveQueueDialog) {
        val localIds = remember(queueDisplay) { QueueHudLogic.localSongIds(queueDisplay) }
        val skippedOnline = queueDisplay.size - localIds.size
        AlertDialog(
            onDismissRequest = { showSaveQueueDialog = false },
            containerColor = Color(0xFF060B18),
            shape = RoundedCornerShape(22.dp),
            title = {
                Column {
                    Text(
                        text = "GUARDAR COLA // PLAYLIST",
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                        color = FuturisticHudColors.Cyan
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Nueva lista",
                        color = FuturisticHudColors.TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = queueSaveName,
                        onValueChange = { queueSaveName = it.take(48) },
                        singleLine = true,
                        label = { Text("Nombre de la lista") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = when {
                            localIds.isEmpty() -> "La cola solo tiene pistas online. Las listas locales guardan canciones de tu biblioteca."
                            skippedOnline > 0 -> "${localIds.size} canciones locales se guardarán (${skippedOnline} online omitidas)."
                            else -> "${localIds.size} canciones se guardarán en la lista."
                        },
                        fontSize = 12.sp,
                        color = FuturisticHudColors.TextMuted
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = queueSaveName.isNotBlank() && localIds.isNotEmpty(),
                    onClick = {
                        val created = playerPlaylistManager.createPlaylistWithSongs(queueSaveName, localIds)
                        Toast.makeText(
                            context,
                            "Playlist \"${created.name}\" creada con ${created.songIds.size} canciones",
                            Toast.LENGTH_SHORT
                        ).show()
                        showSaveQueueDialog = false
                    }
                ) {
                    Text(
                        text = "GUARDAR",
                        color = FuturisticHudColors.Cyan,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveQueueDialog = false }) {
                    Text("Cancelar", color = FuturisticHudColors.TextMuted)
                }
            }
        )
    }
}

@Composable
private fun QueueCompactSongRow(
    song: MediaModel,
    isCurrent: Boolean,
    isPlaying: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                if (isCurrent) 6.dp else 2.5.dp,
                FuturisticCutShape,
                spotColor = if (isCurrent) accent.copy(alpha = 0.4f) else Color.Black
            )
            .clip(FuturisticCutShape)
            .background(
                Brush.linearGradient(
                    if (isCurrent) listOf(Color(0xFF12305A), Color(0xFF0B1A36), Color(0xFF070E1E))
                    else listOf(Color(0xFF0E1A32), Color(0xFF091224), Color(0xFF060B16))
                )
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    if (isCurrent) listOf(accent.copy(alpha = 0.85f), FuturisticHudColors.Violet.copy(alpha = 0.65f))
                    else listOf(Color.White.copy(alpha = 0.09f), FuturisticHudColors.Violet.copy(alpha = 0.22f))
                ),
                FuturisticCutShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp)
            .semantics { contentDescription = "Reproducir ${song.title} de ${song.artist}" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(FuturisticCutShape)
                .border(
                    1.dp,
                    if (isCurrent) accent.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.08f),
                    FuturisticCutShape
                )
                .background(FuturisticHudColors.Void),
            contentAlignment = Alignment.Center
        ) {
            if (song.artworkUri != null) {
                AsyncImage(
                    model = song.artworkUri,
                    contentDescription = song.title,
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
            if (isCurrent && isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = FuturisticHudColors.Cyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = if (isCurrent) FuturisticHudColors.Cyan else FuturisticHudColors.TextPrimary,
                fontSize = 13.5.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${song.artist} • ${song.formattedDuration}",
                color = FuturisticHudColors.TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isCurrent) {
            Box(
                modifier = Modifier
                    .clip(FuturisticCutShape)
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.dp, accent.copy(alpha = 0.45f), FuturisticCutShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "Sonando",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
        } else {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "Reproducir",
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Lee la posición de reproducción dentro de su propio ámbito de recomposición
 * para que la pantalla principal no se recomponga en cada tick de posición.
 */
@Composable
private fun PositionAware(
    positionState: State<Long>,
    content: @Composable (Long) -> Unit
) {
    content(positionState.value)
}

@Composable
private fun PlayerSection(content: @Composable () -> Unit) {
    content()
}

@Composable
private fun ColumnScope.PlayerColumnSection(content: @Composable ColumnScope.() -> Unit) {
    content()
}

@Stable
private class PlayerScreenLocalState(
    initialSpatial8D: Boolean,
    initialSmartDj: Boolean,
    initialViralMode: com.auraplayer.audio.ViralAudioMode,
    initialNightDrc: Boolean,
    initialQueueSheet: Boolean,
    initialKaraokeActive: Boolean,
    initialSilenceTrimmer: Boolean,
    initialLoudnessNormalizer: Boolean,
    initialBubbleActive: Boolean,
    initialVideoCoverEnabled: Boolean
) {
    var isEdgeLightingEnabled by mutableStateOf(false)
    var isSpatial8D by mutableStateOf(initialSpatial8D)

    var showSoundboardDialog by mutableStateOf(false)
    var showSyncedLyricsDialog by mutableStateOf(false)
    var showIpodClassicDialog by mutableStateOf(false)
    var showAudioQualityDialog by mutableStateOf(false)
    var showQuickDspDialog by mutableStateOf(false)
    var showStemMixerDialog by mutableStateOf(false)
    var showStealthCalculator by mutableStateOf(false)
    var showLofiCafeDialog by mutableStateOf(false)
    var showGalaxyDialog by mutableStateOf(false)
    var showBoomboxDialog by mutableStateOf(false)
    var showPixelArcadeDialog by mutableStateOf(false)
    var showSteampunkDialog by mutableStateOf(false)
    var showAquaZenDialog by mutableStateOf(false)
    var showSupercarDialog by mutableStateOf(false)
    var showMinidiscDialog by mutableStateOf(false)
    var showHoloCockpitDialog by mutableStateOf(false)
    var showSanctuaryDialog by mutableStateOf(false)
    var showClubPartyDialog by mutableStateOf(false)
    var showCarDriveModeDialog by mutableStateOf(false)
    var showSongHunterDialog by mutableStateOf(false)
    var showMoodAuraDialog by mutableStateOf(false)
    var showVolumeBoosterDialog by mutableStateOf(false)
    var showMysteriousThemeDialog by mutableStateOf(false)

    var isSmartDj by mutableStateOf(initialSmartDj)
    var currentViralMode by mutableStateOf(initialViralMode)
    var currentCanvasLoop by mutableStateOf(CanvasLoopTheme.OFF)
    var isNightDrcActive by mutableStateOf(initialNightDrc)

    var currentArcaneHz by mutableIntStateOf(432)
    var showArcaneFrequencyDialog by mutableStateOf(false)
    var showOracleCard by mutableStateOf(false)
    var showFxDialog by mutableStateOf(false)
    var showCutterDialog by mutableStateOf(false)
    var showDeleteConfirmDialog by mutableStateOf(false)
    var showQueueSheet by mutableStateOf(initialQueueSheet)
    var showMoreToolsSheet by mutableStateOf(false)

    var showAudioSpecSheet by mutableStateOf(false)

    var showStickerDialog by mutableStateOf(false)
    var showPitchSpeedDialog by mutableStateOf(false)
    var showStoryCardDialog by mutableStateOf(false)
    var storyCardInitialQuote by mutableStateOf("")
    var showFullscreenVisualizer by mutableStateOf(false)
    var showQuickEqDialog by mutableStateOf(false)
    var showRelaxAmbienceDialog by mutableStateOf(false)
    var isKaraokeActive by mutableStateOf(initialKaraokeActive)
    var isSilenceTrimmerActive by mutableStateOf(initialSilenceTrimmer)
    var isLoudnessNormalizerActive by mutableStateOf(initialLoudnessNormalizer)
    var showZapDialog by mutableStateOf(false)
    var showPartyLinkDialog by mutableStateOf(false)
    var showSmartTvCastDialog by mutableStateOf(false)
    var isZenMode by mutableStateOf(false)
    var isSavingVideoOffline by mutableStateOf(false)
    var isBubbleActive by mutableStateOf(initialBubbleActive)
    var isVideoCoverEnabled by mutableStateOf(initialVideoCoverEnabled)

    var dynamicArtworkColor by mutableStateOf<Color?>(null)
    var tiltX by mutableFloatStateOf(0f)
    var tiltY by mutableFloatStateOf(0f)

    var hudText by mutableStateOf("")
    var hudIcon by mutableStateOf(Icons.AutoMirrored.Filled.VolumeUp)
    var hudPercent by mutableFloatStateOf(0f)
    var isHudVisible by mutableStateOf(false)
    var isPocketLocked by mutableStateOf(false)

    var supernovaTrigger by mutableLongStateOf(0L)
}
