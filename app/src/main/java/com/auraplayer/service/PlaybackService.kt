package com.auraplayer.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.auraplayer.MainActivity
import com.auraplayer.audio.EqualizerManager
import com.auraplayer.audio.PlaybackPolishLogic
import com.auraplayer.audio.ReplayGainTags
import com.auraplayer.audio.SleepTimerLogic
import com.auraplayer.audio.SleepTimerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.google.common.util.concurrent.SettableFuture

class PlaybackService : MediaLibraryService() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())
    private val libraryScope = CoroutineScope(Dispatchers.IO + Job())

    private fun <T> runLibraryAsync(block: suspend () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        libraryScope.launch {
            try {
                future.set(block())
            } catch (e: kotlinx.coroutines.CancellationException) {
                future.cancel(true)
            } catch (e: Throwable) {
                future.setException(e)
            }
        }
        return future
    }

    private suspend fun loadLibrarySongs(): List<com.auraplayer.data.model.MediaModel> =
        runCatching { com.auraplayer.data.repository.MediaRepository(this@PlaybackService).loadAudioFiles() }
            .getOrDefault(emptyList())

    /** Controladores de confianza: app, sistema/Android Auto; el resto no recibe comandos propios. */
    private fun isTrustedController(controller: MediaSession.ControllerInfo): Boolean {
        val pkg = controller.packageName.orEmpty()
        return pkg == packageName ||
            pkg == "android" ||
            pkg.startsWith("com.android.") ||
            pkg.startsWith("com.google.android.")
    }
    private var mediaSession: MediaLibrarySession? = null
    private var lastWidgetUpdateMs = 0L
    private var silenceTrimmer: com.auraplayer.audio.SilenceTrimmerManager? = null
    private var lastAppliedPlayerVolume: Float = -1f
    lateinit var player: ExoPlayer
    private var crossfadeDeckPlayer: ExoPlayer? = null
    private var isOverlapActive = false
    private var isPerformingCrossfadeHandoff = false
    private var overlapSourceMediaId: String? = null
    private var overlapSourceIndex: Int = -1
    @Volatile
    private var currentEffectiveFactor = 1f
    @Volatile
    private var appliedPauseAtEndOfMediaItems = false
    @Volatile
    private var replayGainDb: Float? = null
    @Volatile
    private var replayGainFactor: Float = 1f
    private var replayGainJob: Job? = null
    private lateinit var appPlaylistManager: com.auraplayer.data.repository.PlaylistManager

    /** Aplica el volumen solo cuando cambia de forma audible (evita writes redundantes cada tick). */
    private fun applyPlayerVolume(volume: Float) {
        val target = volume.coerceIn(0f, 1f)
        if (kotlin.math.abs(target - lastAppliedPlayerVolume) > 0.0005f) {
            lastAppliedPlayerVolume = target
            try {
                player.volume = target
            } catch (_: Exception) {
            }
        }
    }

    private fun refreshReplayGainForCurrentItem(p: Player) {
        replayGainJob?.cancel()
        val extras = p.currentMediaItem?.mediaMetadata?.extras
        val tags = mutableMapOf<String, String>()
        if (extras != null) {
            for (key in listOf(
                "replaygain_track_gain", "REPLAYGAIN_TRACK_GAIN",
                "replaygain_album_gain", "REPLAYGAIN_ALBUM_GAIN"
            )) {
                extras.getString(key)?.let { tags[key] = it }
            }
        }
        replayGainDb = PlaybackPolishLogic.replayGainDbFromTags(tags)
        val enabled = if (::appPlaylistManager.isInitialized) appPlaylistManager.isReplayGainEnabled() else true
        replayGainFactor = PlaybackPolishLogic.replayGainLinearGain(replayGainDb, enabled = enabled)
            .coerceIn(0f, 1f)

        // Si el MediaItem no trae extras ReplayGain, leer etiquetas del archivo local en segundo plano.
        if (replayGainDb == null) {
            val item = p.currentMediaItem
            val uri = item?.localConfiguration?.uri
            val mediaId = item?.mediaId
            if (uri != null) {
                replayGainJob = serviceScope.launch(Dispatchers.IO) {
                    val fileTags = try {
                        contentResolver.openInputStream(uri)?.use { ReplayGainTags.readFromStream(it) } ?: emptyMap()
                    } catch (_: Exception) {
                        emptyMap()
                    }
                    val db = PlaybackPolishLogic.replayGainDbFromTags(fileTags) ?: return@launch
                    withContext(Dispatchers.Main) {
                        if (player.currentMediaItem?.mediaId == mediaId) {
                            replayGainDb = db
                            val enabledNow = if (::appPlaylistManager.isInitialized) {
                                appPlaylistManager.isReplayGainEnabled()
                            } else true
                            replayGainFactor = PlaybackPolishLogic.replayGainLinearGain(db, enabled = enabledNow)
                                .coerceIn(0f, 1f)
                        }
                    }
                }
            }
        }
    }

    /** Cierra el solapamiento actual y entrega el control a la pista siguiente en el deck principal. */
    private fun handoffCrossfadeToNext() {
        val deck = crossfadeDeckPlayer ?: return
        val nextIdx = player.nextMediaItemIndex
        val deckPos = runCatching { deck.currentPosition }.getOrDefault(0L)
        val resumeMs = PlaybackPolishLogic.crossfadeResumePositionMs(deckPos, player.duration)
        isOverlapActive = false
        overlapSourceMediaId = null
        overlapSourceIndex = -1
        try { deck.pause() } catch (_: Exception) {}
        try { deck.stop() } catch (_: Exception) {}
        if (nextIdx in 0 until player.mediaItemCount) {
            isPerformingCrossfadeHandoff = true
            try {
                player.seekTo(nextIdx, resumeMs)
            } catch (_: Exception) {
                isPerformingCrossfadeHandoff = false
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "aura_playback_channel"
        @Volatile
        var activePlayer: ExoPlayer? = null
            private set

        @Volatile
        var isCurrentlyPlaying: Boolean = false
            internal set
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val httpDataSourceFactory = androidx.media3.datasource.DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20000)
            .setReadTimeoutMs(20000)

        val defaultDataSourceFactory = androidx.media3.datasource.DefaultDataSource.Factory(this, httpDataSourceFactory)

        // ccMixter exige Referer https://ccmixter.org/ en sus URLs /content; el resto conserva sus cabeceras.
        val headerAwareDataSourceFactory = androidx.media3.datasource.ResolvingDataSource.Factory(defaultDataSourceFactory) { dataSpec ->
            val headers = com.auraplayer.data.repository.CcMixterRepository.requestHeadersFor(dataSpec.uri.toString())
            if (headers.isEmpty()) dataSpec else dataSpec.withAdditionalHeaders(headers)
        }

        val mediaSourceFactory = try {
            val cache = com.auraplayer.audio.AuraMediaCache.getInstance(this)
            val cacheDataSourceFactory = androidx.media3.datasource.cache.CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(headerAwareDataSourceFactory)
                .setFlags(androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            androidx.media3.exoplayer.source.DefaultMediaSourceFactory(this)
                .setDataSourceFactory(cacheDataSourceFactory)
        } catch (e: Exception) {
            com.auraplayer.util.AppLog.w("PlaybackService", "Error al inicializar CacheDataSource, fallback a defaultDataSourceFactory", e)
            androidx.media3.exoplayer.source.DefaultMediaSourceFactory(this)
                .setDataSourceFactory(headerAwareDataSourceFactory)
        }

        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 2000,
                /* maxBufferMs = */ 30000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 1000
            )
            .build()

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus= */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        activePlayer = player

        crossfadeDeckPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus= */ false)
            .build()

        silenceTrimmer = com.auraplayer.audio.SilenceTrimmerManager.getInstance(this)
        player.skipSilenceEnabled = silenceTrimmer?.isEnabled == true

        EqualizerManager.instance.initPrefs(this)
        EqualizerManager.instance.attachToAudioSession(player.audioSessionId)
        com.auraplayer.audio.RealtimeVisualizerManager.instance.init(this)
        com.auraplayer.audio.RealtimeVisualizerManager.instance.attachToAudioSession(player.audioSessionId)

        val playlistManager = com.auraplayer.data.repository.PlaylistManager(this)
        appPlaylistManager = playlistManager
        EqualizerManager.instance.setReplayGainEnabled(playlistManager.isReplayGainEnabled())
        com.auraplayer.audio.LoudnessNormalizerManager.getInstance(this).applyLoudness()

        com.auraplayer.audio.VibeModeManager.init(this)
        com.auraplayer.audio.VibeModeManager.setVibe(com.auraplayer.audio.VibeModeManager.currentVibe, player)
        com.auraplayer.audio.VolumeBoosterManager.instance.init(this)
        com.auraplayer.audio.BassHapticManager.instance.init(this)

        player.addListener(object : androidx.media3.common.Player.Listener {
            private val plays = PlayCounter(playlistManager::recordPlay)

            override fun onEvents(player: androidx.media3.common.Player, events: androidx.media3.common.Player.Events) {
                plays.update(
                    player.currentMediaItem?.mediaId,
                    transition = events.contains(androidx.media3.common.Player.EVENT_MEDIA_ITEM_TRANSITION),
                    playing = player.isPlaying,
                    ended = player.playbackState == androidx.media3.common.Player.STATE_ENDED
                )
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                if (isOverlapActive && !isPerformingCrossfadeHandoff) {
                    val deck = crossfadeDeckPlayer
                    val deckPos = if (reason == androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                        runCatching { deck?.currentPosition ?: 0L }.getOrDefault(0L)
                    } else 0L
                    isOverlapActive = false
                    overlapSourceMediaId = null
                    overlapSourceIndex = -1
                    try { deck?.pause() } catch (_: Exception) {}
                    try { deck?.stop() } catch (_: Exception) {}
                    applyPlayerVolume(currentEffectiveFactor)
                    // Si la pista entrante ya sonó en el deck durante el crossfade, continuar
                    // desde esa posición en vez de repetir su introducción desde 0.
                    if (reason == androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                        val resumeMs = PlaybackPolishLogic.crossfadeResumePositionMs(deckPos, player.duration)
                        if (resumeMs > 0L) {
                            isPerformingCrossfadeHandoff = true
                            try {
                                player.seekTo(resumeMs)
                            } catch (_: Exception) {
                                isPerformingCrossfadeHandoff = false
                            }
                        }
                    }
                }
                isPerformingCrossfadeHandoff = false
                EqualizerManager.instance.setReplayGainEnabled(playlistManager.isReplayGainEnabled())
                refreshReplayGainForCurrentItem(player)
                com.auraplayer.audio.LoudnessNormalizerManager.getInstance(this@PlaybackService).applyLoudness()
                val st = silenceTrimmer ?: com.auraplayer.audio.SilenceTrimmerManager
                    .getInstance(this@PlaybackService).also { silenceTrimmer = it }
                player.skipSilenceEnabled = st.isEnabled
                val startTrimMs = st.getTrimmedStartPositionMs(player.duration)
                if (startTrimMs > 0 && player.currentPosition < startTrimMs) {
                    player.seekTo(startTrimMs)
                }
                com.auraplayer.widget.DaVEAppWidgetProvider.updateWidgetFromPlayer(this@PlaybackService, player)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                isCurrentlyPlaying = isPlaying
                try {
                    com.auraplayer.audio.RealtimeVisualizerManager.instance.setPlaybackPlaying(isPlaying)
                } catch (_: Throwable) {}
                if (!isPlaying && isOverlapActive) {
                    isOverlapActive = false
                    overlapSourceMediaId = null
                    overlapSourceIndex = -1
                    try { crossfadeDeckPlayer?.stop() } catch (_: Exception) {}
                }
                if (!isPlaying) {
                    applyPlayerVolume(currentEffectiveFactor)
                }
                com.auraplayer.widget.DaVEAppWidgetProvider.updateWidgetFromPlayer(this@PlaybackService, player)
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != androidx.media3.common.C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                    EqualizerManager.instance.attachToAudioSession(audioSessionId)
                    com.auraplayer.audio.RealtimeVisualizerManager.instance.attachToAudioSession(audioSessionId)
                }
            }
        })

        // DJ Crossfade & 8D Spatial Audio Real-time Volume Engine with Battery Saver
        serviceScope.launch {
            while (isActive) {
                // Hora de la Muerte: deadline por reloj real; pausa aunque la UI no esté viva.
                val timedDeadlineNow = SleepTimerManager.globalTimedDeadlineMs
                if (timedDeadlineNow > 0L && System.currentTimeMillis() >= timedDeadlineNow) {
                    try {
                        player.pause()
                    } catch (_: Exception) {
                    }
                    SleepTimerManager.globalTimedDeadlineMs = 0L
                    SleepTimerManager.globalFadeFactor = 1f
                    com.auraplayer.widget.DaVEAppWidgetProvider.updateWidgetFromPlayer(this@PlaybackService, player)
                }
                // Hora de la Muerte: al final de la pista pausa limpia sin doble avance.
                val sleepEndActive = SleepTimerManager.globalEndOfTrackActive
                if (sleepEndActive != appliedPauseAtEndOfMediaItems) {
                    appliedPauseAtEndOfMediaItems = sleepEndActive
                    try {
                        player.setPauseAtEndOfMediaItems(sleepEndActive)
                    } catch (_: Exception) {
                    }
                }
                if (!player.isPlaying) {
                    // Restaura volumen si se canceló el temporizador mientras estaba en pausa.
                    if (!sleepEndActive && SleepTimerManager.globalTimedDeadlineMs == 0L &&
                        (player.volume < 0.999f || lastAppliedPlayerVolume < 0.999f)
                    ) {
                        applyPlayerVolume(1f)
                        currentEffectiveFactor = 1f
                    }
                    // Mantiene el countdown del widget actualizado en pausa mientras Hora de Muerte esté activo.
                    val sleepActiveWhilePaused = sleepEndActive || SleepTimerManager.globalTimedDeadlineMs > 0L
                    if (sleepActiveWhilePaused) {
                        val nowPaused = System.currentTimeMillis()
                        if (nowPaused - lastWidgetUpdateMs >= 1000L) {
                            lastWidgetUpdateMs = nowPaused
                            com.auraplayer.widget.DaVEAppWidgetProvider.updateWidgetFromPlayer(this@PlaybackService, player)
                        }
                    }
                    // Battery Saver: When player is paused, rest instead of polling CPU
                    delay(if (sleepActiveWhilePaused) 250 else 1000)
                    continue
                }

                // Check A-B loop
                com.auraplayer.audio.ABRepeatManager.instance.checkPositionAndLoop(player.currentPosition) { targetA ->
                    player.seekTo(targetA)
                }

                // Smart Silence Trimmer: Outro Skip
                val st = silenceTrimmer ?: com.auraplayer.audio.SilenceTrimmerManager
                    .getInstance(this@PlaybackService).also { silenceTrimmer = it }
                if (st.isEnabled && !sleepEndActive && player.duration > 20_000L && st.shouldTrimOutro(player.currentPosition, player.duration)) {
                    if (player.hasNextMediaItem()) {
                        player.seekToNextMediaItem()
                    }
                }

                val crossfadeSec = playlistManager.getCrossfadeSeconds()
                val is8D = EqualizerManager.instance.isSpatial8DEnabled
                val spatialFactor = if (is8D && player.isPlaying) {
                    val angle = (System.currentTimeMillis() % 8500L) / 8500.0 * 2.0 * Math.PI
                    val distance = kotlin.math.cos(angle).toFloat()
                    val dynamicStrength = (800 + (200 * ((distance + 1f) / 2f))).toInt().toShort()
                    EqualizerManager.instance.updateSpatial8DDynamics(dynamicStrength)
                    0.93f + 0.07f * kotlin.math.sin(angle).toFloat()
                } else 1.0f
                // Fade de sueño: suave por reloj real en los últimos 10 s y fade final de pista (~4 s).
                val nowMs = System.currentTimeMillis()
                val timedDeadline = SleepTimerManager.globalTimedDeadlineMs
                val timedFade = if (timedDeadline > 0L) {
                    SleepTimerLogic.fadeFactorForRemaining(timedDeadline - nowMs)
                } else 1f
                val endFade = if (sleepEndActive && player.duration > 0L) {
                    SleepTimerLogic.endOfTrackFadeFactor(player.currentPosition, player.duration)
                } else 1f
                val sleepFade = (timedFade * endFade).coerceIn(0f, 1f)
                SleepTimerManager.globalEndOfTrackFadeActive = sleepEndActive && endFade < 1f
                SleepTimerManager.globalFadeFactor = sleepFade
                replayGainFactor = PlaybackPolishLogic.replayGainLinearGain(
                    replayGainDb,
                    enabled = playlistManager.isReplayGainEnabled()
                ).coerceIn(0f, 1f)
                val effectiveFactor = PlaybackPolishLogic.effectiveVolumeFactor(
                    spatialFactor = spatialFactor,
                    sleepFade = sleepFade,
                    replayGainFactor = replayGainFactor,
                    manuallyPaused = false
                )
                currentEffectiveFactor = effectiveFactor

                if (PlaybackPolishLogic.shouldApplyCrossfade(
                        crossfadeSeconds = crossfadeSec,
                        durationMs = player.duration,
                        repeatOne = player.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE,
                        hasNext = player.hasNextMediaItem(),
                        nextIndexDiffers = player.nextMediaItemIndex != player.currentMediaItemIndex,
                        sleepEndOfTrackActive = sleepEndActive
                    )
                ) {
                    val crossfadeMs = crossfadeSec * 1000L
                    val remainingMs = (player.duration - player.currentPosition).coerceAtLeast(0L)
                    val currentId = player.currentMediaItem?.mediaId
                    val currentIndex = player.currentMediaItemIndex
                    val deck = crossfadeDeckPlayer

                    if (remainingMs in 1..crossfadeMs && deck != null) {
                        if (!isOverlapActive && !(overlapSourceMediaId == currentId && overlapSourceIndex == currentIndex)) {
                            val nextIdx = player.nextMediaItemIndex
                            if (nextIdx in 0 until player.mediaItemCount) {
                                val nextItem = player.getMediaItemAt(nextIdx)
                                isOverlapActive = true
                                overlapSourceMediaId = currentId
                                overlapSourceIndex = currentIndex
                                try {
                                    deck.volume = 0f
                                    deck.playbackParameters = player.playbackParameters
                                    deck.setMediaItem(nextItem)
                                    deck.prepare()
                                    deck.play()
                                } catch (_: Exception) {
                                    isOverlapActive = false
                                    overlapSourceMediaId = null
                                    overlapSourceIndex = -1
                                }
                            }
                        }
                        if (isOverlapActive) {
                            // Ambos decks deben sonar a la misma velocidad/tono.
                            runCatching { deck.playbackParameters = player.playbackParameters }
                            val progress = (1f - (remainingMs.toFloat() / crossfadeMs.toFloat())).coerceIn(0f, 1f)
                            val (outGain, inGain) = PlaybackPolishLogic.crossfadeGains(progress)
                            applyPlayerVolume((outGain * effectiveFactor).coerceIn(0f, 1f))
                            deck.volume = (inGain * effectiveFactor).coerceIn(0f, 1f)

                            if (remainingMs <= PlaybackPolishLogic.CROSSFADE_HANDOFF_REMAINING_MS) {
                                handoffCrossfadeToNext()
                                applyPlayerVolume(effectiveFactor)
                            }
                        }
                    } else {
                        if (isOverlapActive) {
                            if (remainingMs <= 0L) {
                                // La pista actual terminó justo antes de que el bucle hiciera el handoff:
                                // continuar la siguiente desde donde la dejó el deck, no desde 0.
                                handoffCrossfadeToNext()
                                applyPlayerVolume(effectiveFactor)
                            } else {
                                isOverlapActive = false
                                overlapSourceMediaId = null
                                overlapSourceIndex = -1
                                try { deck?.stop() } catch (_: Exception) {}
                            }
                        } else if (remainingMs > crossfadeMs) {
                            // Al alejarse del final (seek hacia atrás) se permite un nuevo crossfade.
                            overlapSourceMediaId = null
                            overlapSourceIndex = -1
                        }
                        applyPlayerVolume(effectiveFactor)
                    }
                } else {
                    if (isOverlapActive) {
                        isOverlapActive = false
                        overlapSourceMediaId = null
                        overlapSourceIndex = -1
                        try { crossfadeDeckPlayer?.stop() } catch (_: Exception) {}
                    } else {
                        overlapSourceMediaId = null
                        overlapSourceIndex = -1
                    }
                    applyPlayerVolume(effectiveFactor)
                }

                // Widget: refresco por segundo para progreso/countdown; si no hay widgets
                // colocados el proveedor sale sin construir RemoteViews ni decodificar carátulas.
                val activeDeadlineForWidget = SleepTimerManager.globalTimedDeadlineMs
                val nowWidget = System.currentTimeMillis()
                if (com.auraplayer.audio.PlaybackPerformanceLogic.shouldRefreshWidget(
                        isPlaying = player.isPlaying,
                        timedDeadlineMs = activeDeadlineForWidget,
                        nowMs = nowWidget
                    )
                ) {
                    if (nowWidget - lastWidgetUpdateMs >= com.auraplayer.audio.PlaybackPerformanceLogic.WIDGET_COUNTDOWN_INTERVAL_MS) {
                        lastWidgetUpdateMs = nowWidget
                        com.auraplayer.widget.DaVEAppWidgetProvider.updateWidgetFromPlayer(this@PlaybackService, player)
                    }
                }
                delay(
                    com.auraplayer.audio.PlaybackPerformanceLogic.serviceTickDelayMs(
                        isOverlapActive = isOverlapActive,
                        is8DEnabled = is8D,
                        abLoopActive = com.auraplayer.audio.ABRepeatManager.instance.isActive.value ||
                            com.auraplayer.audio.AbLooperManager.instance.isEnabled,
                        crossfadeSeconds = crossfadeSec,
                        remainingMs = (player.duration - player.currentPosition).coerceAtLeast(0L),
                        timedSleepDeadlineMs = timedDeadline,
                        nowMs = nowMs,
                        endOfTrackFadeActive = sleepEndActive
                    )
                )
            }
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val favoriteCommand = androidx.media3.session.SessionCommand("ACTION_TOGGLE_FAVORITE", android.os.Bundle.EMPTY)
        val shuffleCommand = androidx.media3.session.SessionCommand("ACTION_TOGGLE_SHUFFLE", android.os.Bundle.EMPTY)

        val favoriteButton = androidx.media3.session.CommandButton.Builder()
            .setDisplayName("Favorito")
            .setIconResId(com.auraplayer.R.drawable.ic_favorite_notification)
            .setSessionCommand(favoriteCommand)
            .build()

        val shuffleButton = androidx.media3.session.CommandButton.Builder()
            .setDisplayName("Aleatorio")
            .setIconResId(com.auraplayer.R.drawable.ic_shuffle_notification)
            .setSessionCommand(shuffleCommand)
            .build()

        val sessionCallback = object : MediaLibrarySession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                if (!isTrustedController(controller)) {
                    return MediaSession.ConnectionResult.reject()
                }
                val connectionResult = super.onConnect(session, controller)
                val commandsBuilder = connectionResult.availableSessionCommands.buildUpon()
                // Los comandos personalizados (favorito/aleatorio) solo se exponen a la propia app.
                if (controller.packageName == packageName) {
                    commandsBuilder.add(favoriteCommand).add(shuffleCommand)
                }
                return MediaSession.ConnectionResult.accept(
                    commandsBuilder.build(),
                    connectionResult.availablePlayerCommands
                )
            }

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val rootItem = MediaItem.Builder()
                    .setMediaId("root")
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setIsBrowsable(true)
                            .setIsPlayable(false)
                            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                            .setTitle("DaVE Player")
                            .build()
                    )
                    .build()
                return Futures.immediateFuture(LibraryResult.ofItem(rootItem, params))
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                if (parentId == "root") {
                    val items = listOf(
                        buildBrowsableFolder("recent", "🕒 Recientes"),
                        buildBrowsableFolder("favorites", "❤️ Favoritos"),
                        buildBrowsableFolder("playlists", "📂 Playlists"),
                        buildBrowsableFolder("songs", "🎵 Todas las Canciones")
                    )
                    return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
                }
                if (parentId == "playlists") {
                    val items = playlistManager.getPlaylists().map { pl ->
                        buildBrowsableFolder("playlist_${pl.id}", "${pl.name} (${pl.songIds.size})")
                    }
                    return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
                }
                // La carga de biblioteca se hace en IO sin bloquear el hilo principal.
                return runLibraryAsync {
                    val allSongs = loadLibrarySongs()
                    val filtered = when {
                        parentId == "recent" -> {
                            val ids = playlistManager.getRecentlyPlayedIds()
                            val byId = allSongs.associateBy { it.id }
                            ids.mapNotNull { byId[it] }
                        }
                        parentId == "favorites" -> {
                            val favMgr = com.auraplayer.data.repository.FavoritesManager(this@PlaybackService)
                            allSongs.filter { favMgr.isFavorite(it.id) }
                        }
                        parentId.startsWith("playlist_") -> {
                            val plId = parentId.removePrefix("playlist_")
                            val pl = playlistManager.getPlaylists().find { it.id == plId }
                            val idSet = pl?.songIds?.toSet() ?: emptySet()
                            allSongs.filter { idSet.contains(it.id) }
                        }
                        else -> allSongs
                    }
                    LibraryResult.ofItemList(
                        ImmutableList.copyOf(filtered.take(200).map { toPlayableMediaItem(it) }),
                        params
                    )
                }
            }

            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>
            ): ListenableFuture<MutableList<MediaItem>> {
                return runLibraryAsync {
                    val allSongs = loadLibrarySongs()
                    val byId = allSongs.associateBy { it.id.toString() }
                    mediaItems.map { item ->
                        val query = item.requestMetadata.searchQuery
                        when {
                            byId.containsKey(item.mediaId) -> toPlayableMediaItem(byId[item.mediaId]!!)
                            !query.isNullOrBlank() -> {
                                val match = allSongs.firstOrNull {
                                    it.title.contains(query, true) || it.artist.contains(query, true)
                                }
                                if (match != null) toPlayableMediaItem(match) else item
                            }
                            else -> item
                        }
                    }.toMutableList()
                }
            }

            override fun onGetSearchResult(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                return runLibraryAsync {
                    val allSongs = loadLibrarySongs()
                    val matches = allSongs.filter {
                        it.title.contains(query, true) || it.artist.contains(query, true)
                    }.take(50).map { toPlayableMediaItem(it) }
                    LibraryResult.ofItemList(ImmutableList.copyOf(matches), params)
                }
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: androidx.media3.session.SessionCommand,
                args: android.os.Bundle
            ): ListenableFuture<androidx.media3.session.SessionResult> {
                // Los comandos personalizados solo se aceptan de la propia app.
                if (controller.packageName != packageName) {
                    return Futures.immediateFuture(
                        androidx.media3.session.SessionResult(
                            androidx.media3.session.SessionResult.RESULT_ERROR_PERMISSION_DENIED
                        )
                    )
                }
                when (customCommand.customAction) {
                    "ACTION_TOGGLE_FAVORITE" -> {
                        val mediaId = player.currentMediaItem?.mediaId?.toLongOrNull()
                        if (mediaId != null && mediaId > 0L) {
                            libraryScope.launch {
                                val favManager = com.auraplayer.data.repository.FavoritesManager(this@PlaybackService)
                                val isFav = favManager.toggleFavorite(mediaId)
                                android.os.Handler(android.os.Looper.getMainLooper()).post {
                                    android.widget.Toast.makeText(
                                        this@PlaybackService,
                                        if (isFav) "❤️ Añadida a Favoritos" else "Eliminada de Favoritos",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    }
                    "ACTION_TOGGLE_SHUFFLE" -> {
                        val newMode = !player.shuffleModeEnabled
                        player.shuffleModeEnabled = newMode
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            android.widget.Toast.makeText(
                                this@PlaybackService,
                                if (newMode) "🔀 Modo Aleatorio Activado" else "Modo Aleatorio Desactivado",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
                return Futures.immediateFuture(
                    androidx.media3.session.SessionResult(androidx.media3.session.SessionResult.RESULT_SUCCESS)
                )
            }
        }

        mediaSession = MediaLibrarySession.Builder(this, player, sessionCallback)
            .setSessionActivity(pendingIntent)
            .setCustomLayout(listOf(favoriteButton, shuffleButton))
            .build()
    }

    private fun buildBrowsableFolder(id: String, title: String): MediaItem {
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .build()
            )
            .build()
    }

    private fun toPlayableMediaItem(song: com.auraplayer.data.model.MediaModel): MediaItem {
        return MediaItem.Builder()
            .setMediaId(song.id.toString())
            .setUri(song.uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .setArtworkUri(song.artworkUri)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .build()
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "DaVE Player Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Reproducción de música en segundo plano de DaVE Player"
                setShowBadge(false)
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager?.createNotificationChannel(channel)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaSession
    }

    override fun onDestroy() {
        if (activePlayer == player) {
            activePlayer = null
        }
        isCurrentlyPlaying = false
        serviceScope.cancel()
        libraryScope.cancel()
        try { com.auraplayer.audio.RealtimeVisualizerManager.instance.release() } catch (_: Exception) {}
        try { EqualizerManager.instance.release() } catch (_: Exception) {}
        try {
            crossfadeDeckPlayer?.release()
            crossfadeDeckPlayer = null
        } catch (_: Exception) {}
        try {
            if (::player.isInitialized) {
                player.release()
            }
        } catch (_: Exception) {}
        mediaSession?.run {
            try { release() } catch (_: Exception) {}
            mediaSession = null
        }
        super.onDestroy()
    }
}
