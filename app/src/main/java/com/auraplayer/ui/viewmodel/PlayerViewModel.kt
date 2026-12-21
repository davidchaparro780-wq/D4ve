package com.auraplayer.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.auraplayer.audio.SleepTimerMode
import com.auraplayer.audio.SleepTimerState
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.model.RepeatMode
import com.auraplayer.data.model.TrackMetadata
import com.auraplayer.data.model.toTrackMetadata
import com.auraplayer.data.repository.SourceChainConfig
import com.auraplayer.ui.deathnote.DeathNoteLogic
import com.auraplayer.ui.motion.MotionGate
import com.auraplayer.ui.motion.MotionPreferences
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Umbral de escucha (40s) para los hooks de Phase 3. */
const val FORTY_SECONDS_MS: Long = 40_000L

/** Tiempo de escucha efectiva más allá de 40s necesario para revelar toda la carátula. */
const val TRACK_ART_REVEAL_DURATION_MS: Long = 40_000L

/**
 * Cola de reproducción expuesta por [PlayerUiState].
 */
data class PlayerQueueState(
    /** Índice de la pista actual dentro de la cola (-1 si está vacía). */
    val currentIndex: Int = -1,
    /** Pistas que se reproducirán después de la actual. */
    val upNext: List<MediaModel> = emptyList(),
    /** Pistas reproducidas anteriormente en esta sesión. */
    val history: List<MediaModel> = emptyList()
)

/**
 * Información del usuario/creador para la UI del reproductor.
 */
data class PlayerCreatorInfo(
    /** Nombre visible del usuario autenticado (vacío si es invitado/sin sesión). */
    val displayName: String = "",
    /** True solo cuando CreatorConfig reconoce al correo verificado del creador. */
    val isCreator: Boolean = false
)

/**
 * Eventos efímeros del reproductor (Phase 3).
 */
sealed interface PlayerEvent {
    /**
     * Se emite una sola vez por pista cuando el usuario la cambia antes de
     * alcanzar los 40 segundos escuchados.
     */
    data class SkipBeforeFortySeconds(
        val trackId: String,
        val title: String,
        val positionMs: Long
    ) : PlayerEvent
}

/**
 * Contrato mínimo de transporte para que [PlayerViewModel] envíe intenciones
 * al reproductor real (Media3) sin depender de Android en tests JVM.
 */
interface PlayerTransport {
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun skipNext()
    fun skipPrevious()
    fun selectTrack(track: MediaModel, index: Int) {}
    fun setShuffle(enabled: Boolean) {}
    fun setRepeatMode(mode: RepeatMode) {}
    fun setAudioFx(speed: Float, pitch: Float) {}
}

/**
 * Estado inmutable único del reproductor DaVE Player.
 */
data class PlayerUiState(
    /** Metadatos técnicos y de origen de la pista actual. */
    val currentTrack: TrackMetadata? = null,
    /** Modelo de medio actual (compatibilidad con la UI existente). */
    val currentMedia: MediaModel? = null,
    /** True mientras el reproductor está sonando. */
    val isPlaying: Boolean = false,
    /** Posición actual de reproducción en milisegundos. */
    val positionMs: Long = 0L,
    /** Duración de la pista actual en milisegundos. */
    val durationMs: Long = 0L,
    /** Posición del buffer conocido en milisegundos. */
    val bufferedMs: Long = 0L,
    /** True mientras el usuario está arrastrando/buscando una posición. */
    val isSeeking: Boolean = false,
    /** Estado de cola: índice actual, próximas pistas e historial. */
    val queue: PlayerQueueState = PlayerQueueState(),
    /** True si YouTube está en pausa por cooldown global. */
    val isYouTubeOnCooldown: Boolean = false,
    /** Milisegundos restantes del cooldown de YouTube (0 si no hay). */
    val cooldownRemainingMs: Long = 0L,
    /** Fuentes habilitadas actualmente en SourceChainConfig. */
    val activeSources: List<String> = emptyList(),
    /** Última fuente usada registrada en SourceChainConfig (null si ninguna). */
    val lastSourceUsed: String? = null,
    /** Información de creador/usuario autenticado. */
    val creator: PlayerCreatorInfo = PlayerCreatorInfo(),
    /** True si la reproducción aleatoria está activada. */
    val isShuffle: Boolean = false,
    /** Modo de repetición actual. */
    val repeatMode: RepeatMode = RepeatMode.OFF,
    /** Velocidad de reproducción aplicada. */
    val playbackSpeed: Float = 1.0f,
    /** Tono (pitch) aplicado. */
    val playbackPitch: Float = 1.0f,
    /** True si la carátula de video está habilitada en la UI. */
    val isVideoCoverEnabled: Boolean = true,
    /** Hook Phase 3: true al alcanzar/escuchar los primeros 40s de la pista. */
    val fortySecondMarkReached: Boolean = false,
    /** Hook Phase 3: fracción 0f..1f de revelado de carátula, solo avanza escuchando más allá de 40s. */
    val trackArtRevealFraction: Float = 0f,
    /** Modo activo del temporizador de sueño "Hora de la Muerte". */
    val sleepTimerMode: SleepTimerMode = SleepTimerMode.OFF,
    /** Milisegundos restantes del temporizador (o de la pista en modo fin de pista). */
    val sleepTimerRemainingMs: Long = 0L,
    /** True si el temporizador está armado para pausar al final de la pista actual. */
    val sleepTimerEndOfTrack: Boolean = false,
    /** True mientras el fade de sueño está activo (últimos 10 s o fade final de pista). */
    val isSleepFadeActive: Boolean = false
) {
    /** Índice actual de la cola (acceso directo). */
    val currentIndex: Int get() = queue.currentIndex
    /** Próximas pistas de la cola (acceso directo). */
    val upNext: List<MediaModel> get() = queue.upNext
    /** Historial de la cola (acceso directo). */
    val history: List<MediaModel> get() = queue.history
    /** Nombre visible del creador/usuario (acceso directo). */
    val displayName: String? get() = creator.displayName.takeIf { it.isNotBlank() }
    /** True si el usuario actual es el creador verificado (acceso directo). */
    val isCreator: Boolean get() = creator.isCreator
    /**
     * Fracción de reveal para consumo de UI. Con reduced motion se muestra la
     * carátula completa de inmediato (fallback accesible); sin reduced motion usa
     * el valor ya gated por [MotionGate.revealFraction].
     */
    val effectiveTrackArtRevealFraction: Float
        get() = DeathNoteLogic.resolveArtRevealFraction(
            trackArtRevealFraction = MotionGate.revealFraction(MotionPreferences.isReducedMotion, trackArtRevealFraction),
            reducedMotion = MotionPreferences.isReducedMotion
        )
}

/**
 * ViewModel modular para el estado del reproductor DaVE Player.
 * Centraliza el estado de reproducción, cola, metadatos de pista, fuentes,
 * creador y hooks de Phase 3 (40s / skip / reveal) desacoplando MainActivity
 * y PlayerScreen de la lógica de estado.
 */
class PlayerViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(
        PlayerUiState(
            activeSources = SourceChainConfig.enabledSources(),
            lastSourceUsed = SourceChainConfig.lastSourceUsed.takeIf { it.isNotBlank() && it != "—" }
        )
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<PlayerEvent>(
        replay = 1,
        extraBufferCapacity = 16
    )
    /** Flujo de eventos del reproductor (Phase 3). */
    val events: SharedFlow<PlayerEvent> = _events.asSharedFlow()

    private val _skipBeforeFortySeconds = MutableSharedFlow<PlayerEvent.SkipBeforeFortySeconds>(
        replay = 1,
        extraBufferCapacity = 8
    )
    /** Evento dedicado: skip antes de 40s, una vez por pista. */
    val skipBeforeFortySeconds: SharedFlow<PlayerEvent.SkipBeforeFortySeconds> =
        _skipBeforeFortySeconds.asSharedFlow()

    private var transport: PlayerTransport? = null
    private var queueItems: List<MediaModel> = emptyList()
    private var trackKey: String? = null
    private var lastPositionMs: Long = 0L
    private var revealListenedMs: Long = 0L
    private var earlySkipEmitted: Boolean = false

    init {
        refreshSourceState()
    }

    // ---------------------------------------------------------------------
    // Transporte / intenciones de reproducción
    // ---------------------------------------------------------------------

    fun bindTransport(playerTransport: PlayerTransport?) {
        transport = playerTransport
    }

    fun unbindTransport(playerTransport: PlayerTransport) {
        if (transport === playerTransport) transport = null
    }

    fun play() {
        _uiState.update { it.copy(isPlaying = true) }
        transport?.play()
    }

    fun pause() {
        _uiState.update { it.copy(isPlaying = false) }
        transport?.pause()
    }

    fun togglePlayPause() {
        if (_uiState.value.isPlaying) pause() else play()
    }

    fun beginSeek() {
        _uiState.update { it.copy(isSeeking = true) }
    }

    fun endSeek() {
        _uiState.update { it.copy(isSeeking = false) }
    }

    fun seekTo(positionMs: Long) {
        val duration = _uiState.value.durationMs
        val target = if (duration > 0L) {
            positionMs.coerceIn(0L, duration)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        val reached = _uiState.value.fortySecondMarkReached || target >= FORTY_SECONDS_MS
        _uiState.update {
            it.copy(
                positionMs = target,
                isSeeking = false,
                fortySecondMarkReached = reached
            )
        }
        // Un seek no cuenta como tiempo escuchado para el reveal, pero fija el
        // punto de partida para el siguiente delta de reproducción real.
        lastPositionMs = target
        transport?.seekTo(target)
    }

    fun seekBy(deltaMs: Long) {
        seekTo(_uiState.value.positionMs + deltaMs)
    }

    fun skipNext() {
        maybeEmitEarlySkip()
        val state = _uiState.value
        val items = queueItems
        val nextTrack = state.queue.upNext.firstOrNull() ?: run {
            val idx = state.queue.currentIndex
            if (idx >= 0 && idx + 1 < items.size) items[idx + 1] else null
        }
        if (nextTrack != null) {
            val nextIndex = findIndex(items, nextTrack).let { if (it >= 0) it else state.queue.currentIndex + 1 }
            moveToTrack(
                media = nextTrack,
                newIndex = nextIndex,
                items = items,
                newHistory = state.currentMedia?.let { old ->
                    if (mediaKey(old) != mediaKey(nextTrack)) (state.queue.history + old).takeLast(100)
                    else state.queue.history
                } ?: state.queue.history
            )
        }
        transport?.skipNext()
    }

    fun skipPrevious() {
        maybeEmitEarlySkip()
        val state = _uiState.value
        val previous = state.queue.history.lastOrNull()
        if (previous != null) {
            val items = queueItems
            val foundIndex = if (items.isEmpty()) -1 else findIndex(items, previous)
            val newItems = if (items.isEmpty()) {
                listOf(previous) + listOfNotNull(state.currentMedia) + state.queue.upNext
            } else {
                items
            }
            val newIndex = if (foundIndex >= 0) foundIndex else 0
            queueItems = newItems
            moveToTrack(
                media = previous,
                newIndex = newIndex,
                items = newItems,
                newHistory = state.queue.history.dropLast(1)
            )
        }
        transport?.skipPrevious()
    }

    /**
     * Intención de seleccionar una pista concreta (p. ej. desde la cola).
     * Si la pista actual se abandona antes de 40s, emite el evento una sola vez.
     */
    fun selectTrack(
        media: MediaModel,
        queue: List<MediaModel>? = null,
        index: Int = -1
    ) {
        val state = _uiState.value
        val oldKey = trackKey
        val newKey = mediaKey(media)
        if (oldKey != null && oldKey != newKey) {
            maybeEmitEarlySkip()
        }
        val items = when {
            queue != null -> queue.toList()
            queueItems.isNotEmpty() -> queueItems
            else -> listOf(media)
        }.let { provided ->
            if (provided.any { mediaKey(it) == newKey }) provided else listOf(media)
        }
        queueItems = items
        val resolvedIndex = when {
            index in items.indices && mediaKey(items[index]) == newKey -> index
            else -> findIndex(items, media).let { if (it >= 0) it else 0 }
        }
        val newHistory = if (state.currentMedia != null && oldKey != newKey) {
            (state.queue.history + state.currentMedia).takeLast(100)
        } else {
            state.queue.history
        }
        val sameTrack = oldKey == newKey
        if (sameTrack) {
            val upNext = items.drop(resolvedIndex + 1)
            _uiState.update {
                it.copy(
                    currentMedia = media,
                    currentTrack = media.toTrackMetadata(),
                    queue = it.queue.copy(
                        currentIndex = resolvedIndex,
                        upNext = upNext,
                        history = newHistory
                    )
                )
            }
        } else {
            moveToTrack(
                media = media,
                newIndex = resolvedIndex,
                items = items,
                newHistory = newHistory
            )
        }
        transport?.selectTrack(media, resolvedIndex)
    }

    fun toggleShuffle() = setShuffle(!_uiState.value.isShuffle)

    fun setShuffle(enabled: Boolean) {
        _uiState.update { it.copy(isShuffle = enabled) }
        transport?.setShuffle(enabled)
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        setRepeatMode(next)
    }

    fun setRepeatMode(mode: RepeatMode) {
        _uiState.update { it.copy(repeatMode = mode) }
        transport?.setRepeatMode(mode)
    }

    fun setAudioFx(speed: Float, pitch: Float) {
        _uiState.update { it.copy(playbackSpeed = speed, playbackPitch = pitch) }
        transport?.setAudioFx(speed, pitch)
    }

    // ---------------------------------------------------------------------
    // Fuentes / creador
    // ---------------------------------------------------------------------

    /** Relee cooldowns, fuentes activas y última fuente desde SourceChainConfig. */
    fun refreshSourceState(nowMs: Long = System.currentTimeMillis()) {
        val remaining = SourceChainConfig.youtubeCooldownRemainingMs(nowMs)
        val last = SourceChainConfig.lastSourceUsed.takeIf { it.isNotBlank() && it != "—" }
        _uiState.update {
            it.copy(
                isYouTubeOnCooldown = remaining > 0L,
                cooldownRemainingMs = remaining,
                activeSources = SourceChainConfig.enabledSources(),
                lastSourceUsed = last
            )
        }
    }

    /** Habilita/deshabilita una fuente delegando toda la lógica en SourceChainConfig. */
    fun toggleSource(source: String) {
        if (source !in SourceChainConfig.ORDERED_SOURCES) return
        setSourceEnabled(source, !SourceChainConfig.isEnabled(source))
    }

    /** Fija el estado de una fuente en SourceChainConfig y refresca el snapshot. */
    fun setSourceEnabled(source: String, enabled: Boolean) {
        if (source !in SourceChainConfig.ORDERED_SOURCES) return
        SourceChainConfig.setEnabled(source, enabled)
        refreshSourceState()
    }

    /** Limpia cooldowns de YouTube solo si el usuario es el creador verificado. */
    fun clearCooldown() {
        if (!_uiState.value.creator.isCreator) return
        SourceChainConfig.clearYouTubeCooldowns()
        refreshSourceState()
    }

    /** Limpia todos los cooldowns solo si el usuario es el creador verificado. */
    fun clearAllCooldowns() {
        if (!_uiState.value.creator.isCreator) return
        SourceChainConfig.clearAllCooldowns()
        refreshSourceState()
    }

    /** Limpia el cooldown de una fuente concreta solo si el usuario es creador. */
    fun clearCooldown(source: String) {
        if (!_uiState.value.creator.isCreator) return
        if (source == SourceChainConfig.YOUTUBE_SEARCH_KEY ||
            source == SourceChainConfig.YOUTUBE_PLAYER_KEY ||
            source == "YouTube"
        ) {
            SourceChainConfig.clearYouTubeCooldowns()
        } else {
            SourceChainConfig.clearCooldown(source)
        }
        refreshSourceState()
    }

    /** Actualiza la información de creador/usuario desde UserManager/CreatorConfig. */
    fun updateCreator(displayName: String?, isCreator: Boolean) {
        _uiState.update {
            it.copy(creator = PlayerCreatorInfo(displayName = displayName.orEmpty(), isCreator = isCreator))
        }
    }

    // ---------------------------------------------------------------------
    // Actualizaciones desde el reproductor / efectos de compatibilidad
    // ---------------------------------------------------------------------

    fun updateMedia(media: MediaModel?, durationMs: Long = media?.duration ?: 0L) {
        val newKey = mediaKey(media)
        val state = _uiState.value
        val changed = newKey != trackKey
        if (media == null) {
            trackKey = null
            _uiState.update {
                it.copy(
                    currentTrack = null,
                    currentMedia = null,
                    durationMs = if (durationMs > 0L) durationMs else 0L,
                    positionMs = 0L,
                    bufferedMs = 0L,
                    isSeeking = false,
                    fortySecondMarkReached = false,
                    trackArtRevealFraction = 0f
                )
            }
            lastPositionMs = 0L
            revealListenedMs = 0L
            earlySkipEmitted = false
            return
        }
        val resolvedDuration = if (durationMs > 0L) durationMs else media.duration
        if (changed) {
            trackKey = newKey
            lastPositionMs = 0L
            revealListenedMs = 0L
            earlySkipEmitted = false
            _uiState.update {
                it.copy(
                    currentMedia = media,
                    currentTrack = media.toTrackMetadata(),
                    durationMs = resolvedDuration,
                    positionMs = 0L,
                    bufferedMs = 0L,
                    isSeeking = false,
                    fortySecondMarkReached = false,
                    trackArtRevealFraction = 0f
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    currentMedia = media,
                    currentTrack = media.toTrackMetadata(),
                    durationMs = if (resolvedDuration > 0L) resolvedDuration else it.durationMs
                )
            }
        }
    }

    fun updatePlaybackState(
        isPlaying: Boolean,
        positionMs: Long,
        bufferedMs: Long = _uiState.value.bufferedMs,
        isSeeking: Boolean = _uiState.value.isSeeking
    ) {
        val state = _uiState.value
        if (state.currentMedia == null && state.currentTrack == null) {
            _uiState.update {
                it.copy(
                    isPlaying = isPlaying,
                    positionMs = positionMs.coerceAtLeast(0L),
                    bufferedMs = bufferedMs.coerceAtLeast(0L),
                    isSeeking = isSeeking
                )
            }
            return
        }
        val safePosition = positionMs.coerceAtLeast(0L)
        var reached = state.fortySecondMarkReached || safePosition >= FORTY_SECONDS_MS
        if (isPlaying && safePosition >= FORTY_SECONDS_MS) {
            val listenedStart = maxOf(lastPositionMs, FORTY_SECONDS_MS)
            if (safePosition > listenedStart) {
                revealListenedMs = (revealListenedMs + (safePosition - listenedStart))
                    .coerceIn(0L, TRACK_ART_REVEAL_DURATION_MS)
            }
        }
        val rawFraction = (revealListenedMs.toFloat() / TRACK_ART_REVEAL_DURATION_MS.toFloat())
            .coerceIn(0f, 1f)
        val gatedFraction = MotionGate.revealFraction(
            MotionPreferences.isReducedMotion,
            rawFraction
        )
        lastPositionMs = safePosition
        val resolvedDuration = when {
            state.durationMs > 0L -> state.durationMs
            state.currentMedia != null && state.currentMedia.duration > 0L -> state.currentMedia.duration
            else -> 0L
        }
        _uiState.update {
            it.copy(
                isPlaying = isPlaying,
                positionMs = safePosition,
                durationMs = resolvedDuration,
                bufferedMs = bufferedMs.coerceAtLeast(0L),
                isSeeking = isSeeking,
                fortySecondMarkReached = reached,
                trackArtRevealFraction = gatedFraction
            )
        }
    }

    fun updateBufferedState(bufferedMs: Long) {
        _uiState.update { it.copy(bufferedMs = bufferedMs.coerceAtLeast(0L)) }
    }

    /** Refleja el estado del temporizador de sueño en [PlayerUiState]. */
    fun updateSleepTimer(state: SleepTimerState) {
        _uiState.update {
            it.copy(
                sleepTimerMode = state.sleepTimerMode,
                sleepTimerRemainingMs = state.sleepTimerRemainingMs,
                sleepTimerEndOfTrack = state.sleepTimerEndOfTrack,
                isSleepFadeActive = state.isSleepFadeActive
            )
        }
    }

    /** Atajo para actualizar el temporizador de sueño con campos explícitos. */
    fun updateSleepTimer(
        mode: SleepTimerMode,
        remainingMs: Long,
        endOfTrack: Boolean,
        isFadeActive: Boolean
    ) {
        _uiState.update {
            it.copy(
                sleepTimerMode = mode,
                sleepTimerRemainingMs = remainingMs.coerceAtLeast(0L),
                sleepTimerEndOfTrack = endOfTrack,
                isSleepFadeActive = isFadeActive
            )
        }
    }

    fun updateAudioFx(speed: Float, pitch: Float) {
        _uiState.update { it.copy(playbackSpeed = speed, playbackPitch = pitch) }
    }

    fun updateModes(isShuffle: Boolean, repeatMode: RepeatMode) {
        _uiState.update { it.copy(isShuffle = isShuffle, repeatMode = repeatMode) }
    }

    /**
     * Actualiza la cola visible (índice, próximas pistas e historial).
     * No modifica la pista actual ni los hooks de 40s.
     */
    fun updateQueue(
        queue: List<MediaModel>,
        currentIndex: Int = _uiState.value.queue.currentIndex,
        history: List<MediaModel> = _uiState.value.queue.history
    ) {
        queueItems = queue.toList()
        if (queue.isEmpty()) {
            _uiState.update {
                it.copy(queue = it.queue.copy(currentIndex = -1, upNext = emptyList(), history = history))
            }
            return
        }
        val resolvedIndex = when {
            currentIndex in queue.indices -> currentIndex
            currentIndex < 0 -> 0
            else -> queue.lastIndex
        }
        val upNext = queue.drop(resolvedIndex + 1)
        _uiState.update {
            it.copy(
                queue = it.queue.copy(
                    currentIndex = resolvedIndex,
                    upNext = upNext,
                    history = history
                )
            )
        }
    }

    fun updateVideoCoverEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isVideoCoverEnabled = enabled) }
    }

    // ---------------------------------------------------------------------
    // Helpers internos de Phase 3
    // ---------------------------------------------------------------------

    private fun moveToTrack(
        media: MediaModel,
        newIndex: Int,
        items: List<MediaModel>,
        newHistory: List<MediaModel>
    ) {
        val safeIndex = if (items.isEmpty()) -1 else newIndex.coerceIn(0, items.lastIndex)
        val upNext = if (safeIndex >= 0) items.drop(safeIndex + 1) else emptyList()
        queueItems = items
        trackKey = mediaKey(media)
        lastPositionMs = 0L
        revealListenedMs = 0L
        earlySkipEmitted = false
        _uiState.update {
            it.copy(
                currentMedia = media,
                currentTrack = media.toTrackMetadata(),
                durationMs = media.duration,
                positionMs = 0L,
                bufferedMs = 0L,
                isSeeking = false,
                fortySecondMarkReached = false,
                trackArtRevealFraction = 0f,
                queue = PlayerQueueState(
                    currentIndex = safeIndex,
                    upNext = upNext,
                    history = newHistory
                )
            )
        }
    }

    private fun maybeEmitEarlySkip() {
        val state = _uiState.value
        val track = state.currentTrack ?: return
        if (earlySkipEmitted) return
        if (state.fortySecondMarkReached || state.positionMs >= FORTY_SECONDS_MS) return
        earlySkipEmitted = true
        val event = PlayerEvent.SkipBeforeFortySeconds(
            trackId = track.id,
            title = track.title,
            positionMs = state.positionMs
        )
        _events.tryEmit(event)
        _skipBeforeFortySeconds.tryEmit(event)
    }

    private fun findIndex(items: List<MediaModel>, media: MediaModel): Int {
        val key = mediaKey(media)
        return items.indexOfFirst { mediaKey(it) == key }
    }

    private fun mediaKey(media: MediaModel?): String? {
        if (media == null) return null
        val stream = media.streamUrl.ifBlank { media.path }
        val raw = media.rawTrackId.ifBlank {
            if (media.id > 0L) media.id.toString() else ""
        }
        return "${media.id}|${media.title}|$raw|$stream"
    }
}
