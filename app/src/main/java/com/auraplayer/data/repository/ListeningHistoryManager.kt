package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.auraplayer.util.AppLog
import com.auraplayer.util.IncognitoMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Historial de escucha por pista (fuente, playedAt y duración escuchada).
 * Persistido localmente y sincronizable con Firestore (offline-first).
 */
class ListeningHistoryManager(context: Context) {

    companion object {
        private const val TAG = "ListeningHistoryManager"
        const val PREFS_NAME = "dave_listening_history"
        private const val KEY_ITEMS = "items_v1"
        const val MAX_ITEMS = 500
        private const val LISTENED_NOTIFY_INTERVAL_MS = 30_000L
        const val FORTY_SECONDS_MS = 40_000L

        /** Caché compartida por SharedPreferences: una sola lectura y un flujo reactivo. */
        private class HistoryCache {
            @Volatile var loaded: Boolean = false
            var items: List<ListeningHistoryItem> = emptyList()
            val state = MutableStateFlow<List<ListeningHistoryItem>>(emptyList())
            val stateFlow: StateFlow<List<ListeningHistoryItem>> = state.asStateFlow()
            val revision = MutableStateFlow(0)
            val revisionFlow: StateFlow<Int> = revision.asStateFlow()
        }

        private val caches = java.util.WeakHashMap<SharedPreferences, HistoryCache>()

        @Synchronized
        private fun cacheFor(prefs: SharedPreferences): HistoryCache =
            caches.getOrPut(prefs) { HistoryCache() }

        private fun parseHistory(raw: String?): List<ListeningHistoryItem> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val trackId = o.optString("trackId", "")
                        if (trackId.isBlank()) continue
                        add(
                            ListeningHistoryItem(
                                trackId = trackId,
                                title = o.optString("title", ""),
                                artist = o.optString("artist", ""),
                                source = o.optString("source", ""),
                                playedAt = o.optLong("playedAt", 0L),
                                listenedMs = o.optLong("listenedMs", 0L)
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                AppLog.w(TAG, "No se pudo leer el historial de escucha", e)
                emptyList()
            }
        }
    }

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val cache: HistoryCache = cacheFor(prefs)

    /** Flujo reactivo del historial: sustituye el sondeo periódico de 2 s. */
    val history: StateFlow<List<ListeningHistoryItem>> = cache.stateFlow
    val revision: StateFlow<Int> = cache.revisionFlow

    init {
        getHistory()
    }

    @Synchronized
    fun getHistory(): List<ListeningHistoryItem> {
        val snapshot = synchronized(cache) {
            if (!cache.loaded) {
                val parsed = parseHistory(prefs.getString(KEY_ITEMS, null))
                cache.items = parsed
                cache.state.value = parsed
                cache.loaded = true
            }
            cache.items
        }
        return snapshot
    }

    private fun save(items: List<ListeningHistoryItem>, publish: Boolean = true) {
        val trimmed = items.take(MAX_ITEMS)
        val arr = JSONArray()
        trimmed.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("trackId", item.trackId)
                    put("title", item.title)
                    put("artist", item.artist)
                    put("source", item.source)
                    put("playedAt", item.playedAt)
                    put("listenedMs", item.listenedMs)
                }
            )
        }
        prefs.edit().putString(KEY_ITEMS, arr.toString()).apply()
        synchronized(cache) {
            cache.items = trimmed
            cache.loaded = true
            if (publish) {
                cache.state.value = trimmed
                cache.revision.value += 1
            }
        }
    }

    /** Registra el inicio de una pista; cada pista escuchada cuenta como un evento. */
    @Synchronized
    fun recordPlayStart(
        trackId: String,
        title: String,
        artist: String,
        source: String,
        playedAt: Long = System.currentTimeMillis()
    ): ListeningHistoryItem? {
        // Modo incógnito: no registrar nada mientras esté activo.
        if (IncognitoMode.isEnabled(appContext)) return null
        val cleanId = trackId.trim()
        if (cleanId.isBlank()) return null
        val current = getHistory().toMutableList()
        val last = current.lastOrNull()
        if (last != null && last.trackId == cleanId && (playedAt - last.playedAt).let { it in 0..1500L }) {
            return last
        }
        val item = ListeningHistoryItem(
            trackId = cleanId,
            title = title.trim(),
            artist = artist.trim(),
            source = source.trim(),
            playedAt = playedAt,
            listenedMs = 0L
        )
        current.add(item)
        while (current.size > MAX_ITEMS) current.removeAt(0)
        save(current)
        CloudSyncEvents.notifyChanged()
        return item
    }

    private var lastListenedNotifyAt = 0L

    /**
     * Suma tiempo escuchado real a la última reproducción de la pista activa.
     * Notifica al sync con throttle para no escribir Firestore cada 5 s; [forceNotify]
     * se usa al pausar/cambiar de pista para no perder el último tramo.
     */
    @Synchronized
    fun addListened(
        trackId: String,
        deltaMs: Long,
        forceNotify: Boolean = false
    ): ListeningHistoryItem? {
        if (IncognitoMode.isEnabled(appContext)) return null
        if (trackId.isBlank() || deltaMs <= 0L) return null
        val current = getHistory().toMutableList()
        val idx = current.indexOfLast { it.trackId == trackId }
        if (idx < 0) return null
        val previousMs = current[idx].listenedMs
        val updated = current[idx].copy(listenedMs = previousMs + deltaMs.coerceAtMost(60_000L))
        current[idx] = updated
        val crossedForty = previousMs < FORTY_SECONDS_MS && updated.listenedMs >= FORTY_SECONDS_MS
        save(current, publish = forceNotify || crossedForty)
        val now = System.currentTimeMillis()
        if (forceNotify || now - lastListenedNotifyAt >= LISTENED_NOTIFY_INTERVAL_MS) {
            lastListenedNotifyAt = now
            CloudSyncEvents.notifyChanged()
        }
        return updated
    }

    /** Fusiona historial remoto y local por (trackId, playedAt) y conserva la mayor duración. */
    @Synchronized
    fun mergeFromCloud(remote: List<ListeningHistoryItem>): List<ListeningHistoryItem> {
        val merged = CloudSyncEvents.suppressing {
            val result = CloudSyncMerge.mergeHistory(getHistory(), remote)
            save(result)
            result
        }
        return merged
    }

    /** Reemplaza el historial local con el snapshot fusionado sin disparar otro sync. */
    @Synchronized
    fun replaceFromSync(items: List<ListeningHistoryItem>) {
        CloudSyncEvents.suppressing {
            save(items.sortedByDescending { it.playedAt }.take(MAX_ITEMS))
        }
    }

    @Synchronized
    fun totalListenedMs(): Long = getHistory().sumOf { it.listenedMs.coerceAtLeast(0L) }
}
