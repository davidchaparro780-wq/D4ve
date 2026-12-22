package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.model.TrackMetadata
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Estado compartido de Radio infinita entre UI (PlayerViewModel/MainActivity) y
 * PlaybackService. Persiste el toggle en SharedPreferences de forma segura y
 * mantiene un conjunto acotado de claves recientes para deduplicar relacionados.
 */
object InfiniteRadioManager {
    const val PREFS_NAME = "dave_radio_prefs"
    const val KEY_INFINITE_RADIO = "infinite_radio_enabled"
    private const val MAX_RECENT_KEYS = 120

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var repository: InfiniteRadioRepository = InfiniteRadioRepository()

    private val recentKeys = linkedSetOf<String>()
    private val recentIds = linkedSetOf<String>()
    private val fetchInFlight = AtomicBoolean(false)

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun attach(context: Context) {
        runCatching {
            val shared = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            attachPrefs(shared)
        }
    }

    internal fun attachPrefs(shared: SharedPreferences?) {
        prefs = shared
        val persisted = runCatching {
            shared?.getBoolean(KEY_INFINITE_RADIO, false) ?: false
        }.getOrDefault(false)
        _enabled.value = persisted
    }

    internal fun attachPrefsForTest(shared: SharedPreferences?) {
        attachPrefs(shared)
    }

    internal fun setRepositoryForTest(repo: InfiniteRadioRepository) {
        repository = repo
    }

    internal fun resetForTest() {
        synchronized(recentKeys) {
            recentKeys.clear()
            recentIds.clear()
        }
        fetchInFlight.set(false)
        _isLoading.value = false
        _statusMessage.value = null
    }

    fun isEnabled(): Boolean = _enabled.value

    fun setEnabled(enabled: Boolean) {
        _enabled.value = enabled
        runCatching {
            prefs?.edit()?.putBoolean(KEY_INFINITE_RADIO, enabled)?.apply()
        }
    }

    fun toggle() {
        setEnabled(!_enabled.value)
    }

    /** Sincroniza el estado leído de PlayerViewModel sin reescribir si ya coincide. */
    fun syncEnabledFromUi(enabled: Boolean) {
        if (_enabled.value == enabled) return
        setEnabled(enabled)
    }

    fun setStatusMessage(message: String?) {
        _statusMessage.value = message
    }

    fun addRecent(track: OnlineTrack) {
        val vid = InfiniteRadioLogic.videoIdOf(track)
        val key = InfiniteRadioLogic.keyOf(track)
        synchronized(recentKeys) {
            if (vid.isNotBlank()) {
                recentIds.add(vid)
                recentIds.add("yt_$vid")
            }
            if (key.isNotBlank() && key != "|") recentKeys.add(key)
            trimRecent()
        }
    }

    fun recordPlayed(media: MediaModel) {
        val vid = InfiniteRadioLogic.videoIdOf(media)
        val key = InfiniteRadioLogic.keyOf(media)
        synchronized(recentKeys) {
            if (vid.isNotBlank()) {
                recentIds.add(vid)
                recentIds.add("yt_$vid")
            }
            media.rawTrackId.takeIf { it.isNotBlank() }?.let { recentIds.add(it) }
            if (key.isNotBlank() && key != "|") recentKeys.add(key)
            trimRecent()
        }
    }

    private fun trimRecent() {
        while (recentKeys.size > MAX_RECENT_KEYS) {
            recentKeys.remove(recentKeys.first())
        }
        while (recentIds.size > MAX_RECENT_KEYS * 2) {
            recentIds.remove(recentIds.first())
        }
    }

    fun recentKeysSnapshot(): Set<String> = synchronized(recentKeys) { recentKeys.toSet() }

    fun recentIdsSnapshot(): Set<String> = synchronized(recentIds) { recentIds.toSet() }

    suspend fun fetchRelated(
        current: TrackMetadata,
        queue: List<MediaModel> = emptyList(),
        history: List<MediaModel> = emptyList(),
        extraRecentIds: Set<String> = emptySet()
    ): RadioFetchResult {
        if (!fetchInFlight.compareAndSet(false, true)) {
            return RadioFetchResult(message = "Buscando más relacionados…")
        }
        _isLoading.value = true
        return try {
            val exclusion = RadioExclusion(
                queue = queue,
                history = history,
                recentTrackIds = recentIdsSnapshot() + extraRecentIds,
                recentKeys = recentKeysSnapshot()
            )
            val result = repository.fetchRelated(current, exclusion)
            result.tracks.forEach { addRecent(it) }
            _statusMessage.value = result.message
            result
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = "No se pudieron obtener relacionados en este momento. La reproducción continuará con tu cola."
            _statusMessage.value = message
            RadioFetchResult(message = message)
        } finally {
            _isLoading.value = false
            fetchInFlight.set(false)
        }
    }
}
