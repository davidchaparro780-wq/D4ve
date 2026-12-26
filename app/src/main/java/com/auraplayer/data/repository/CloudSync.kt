package com.auraplayer.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Favorito/Juzgado sincronizable con sello Kira y timestamp para resolver conflictos. */
data class SyncFavorite(
    val trackId: Long,
    val favorite: Boolean = true,
    val judged: Boolean = false,
    val updatedAt: Long = 0L
)

/** Metadatos mínimos de una pista dentro de una playlist en la nube. */
data class SyncTrackMeta(
    val id: Long,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    /** Fuente de la pista ("" si desconocida). Las pistas locales se marcan "local". */
    val source: String = ""
)

data class SyncPlaylist(
    val id: String,
    val name: String,
    val trackIds: List<Long> = emptyList(),
    val tracks: List<SyncTrackMeta> = emptyList(),
    val updatedAt: Long = 0L,
    /** Tombstone: la playlist fue borrada en updatedAt y no debe resucitar desde otro dispositivo. */
    val deleted: Boolean = false
)

/** Evento de escucha por pista: fuente, momento y duración escuchada. */
data class ListeningHistoryItem(
    val trackId: String,
    val title: String,
    val artist: String,
    val source: String,
    val playedAt: Long,
    val listenedMs: Long
)

/** Ajustes sincronizables (modo L, Shinigami Eyes, preset EQ y tema). */
data class SyncSettings(
    val lMode: Boolean = false,
    val shinigamiEyes: Boolean? = null,
    val eqPreset: Int = 0,
    val theme: String = "MYSTIC_OBSIDIAN",
    val updatedAt: Long = 0L,
    // Timestamp independiente por ajuste: cambiar el tema no debe pisar L mode/EQ/ojos.
    val lModeUpdatedAt: Long = updatedAt,
    val shinigamiEyesUpdatedAt: Long = updatedAt,
    val eqPresetUpdatedAt: Long = updatedAt,
    val themeUpdatedAt: Long = updatedAt
)

/** Snapshot completo bajo users/{uid}. */
data class CloudSyncSnapshot(
    val favorites: List<SyncFavorite> = emptyList(),
    val playlists: List<SyncPlaylist> = emptyList(),
    val history: List<ListeningHistoryItem> = emptyList(),
    val settings: SyncSettings? = null,
    val updatedAt: Long = 0L
)

object CloudSyncJson {
    private const val MAX_HISTORY = 500

    fun encode(snapshot: CloudSyncSnapshot): String = JSONObject().apply {
        put("version", 1)
        put("updatedAt", snapshot.updatedAt)
        put("favorites", JSONArray().apply {
            snapshot.favorites.forEach { fav ->
                put(JSONObject().apply {
                    put("trackId", fav.trackId)
                    put("favorite", fav.favorite)
                    put("judged", fav.judged)
                    put("updatedAt", fav.updatedAt)
                })
            }
        })
        put("playlists", JSONArray().apply {
            snapshot.playlists.forEach { pl ->
                put(JSONObject().apply {
                    put("id", pl.id)
                    put("name", pl.name)
                    put("updatedAt", pl.updatedAt)
                    if (pl.deleted) put("deleted", true)
                    put("trackIds", JSONArray().apply { pl.trackIds.forEach { put(it) } })
                    put("tracks", JSONArray().apply {
                        pl.tracks.forEach { t ->
                            put(JSONObject().apply {
                                put("id", t.id)
                                put("title", t.title)
                                put("artist", t.artist)
                                put("album", t.album)
                                put("durationMs", t.durationMs)
                                if (t.source.isNotBlank()) put("source", t.source)
                            })
                        }
                    })
                })
            }
        })
        put("history", JSONArray().apply {
            snapshot.history.take(MAX_HISTORY).forEach { item ->
                put(JSONObject().apply {
                    put("trackId", item.trackId)
                    put("title", item.title)
                    put("artist", item.artist)
                    put("source", item.source)
                    put("playedAt", item.playedAt)
                    put("listenedMs", item.listenedMs)
                })
            }
        })
        snapshot.settings?.let { s ->
            put("settings", JSONObject().apply {
                put("lMode", s.lMode)
                if (s.shinigamiEyes != null) put("shinigamiEyes", s.shinigamiEyes) else put("shinigamiEyes", JSONObject.NULL)
                put("eqPreset", s.eqPreset)
                put("theme", s.theme)
                put("updatedAt", s.updatedAt)
                put("lModeUpdatedAt", s.lModeUpdatedAt)
                put("shinigamiEyesUpdatedAt", s.shinigamiEyesUpdatedAt)
                put("eqPresetUpdatedAt", s.eqPresetUpdatedAt)
                put("themeUpdatedAt", s.themeUpdatedAt)
            })
        } ?: put("settings", JSONObject.NULL)
    }.toString()

    fun decode(raw: String?): CloudSyncSnapshot? {
        if (raw.isNullOrBlank()) return null
        return try {
            val obj = JSONObject(raw)
            CloudSyncSnapshot(
                favorites = obj.optJSONArray("favorites")?.let { arr ->
                    buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            add(
                                SyncFavorite(
                                    trackId = o.optLong("trackId", 0L),
                                    favorite = o.optBoolean("favorite", true),
                                    judged = o.optBoolean("judged", false),
                                    updatedAt = o.optLong("updatedAt", 0L)
                                )
                            )
                        }
                    }
                }.orEmpty(),
                playlists = obj.optJSONArray("playlists")?.let { arr ->
                    buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            val idsArr = o.optJSONArray("trackIds")
                            val ids = buildList {
                                if (idsArr != null) for (j in 0 until idsArr.length()) add(idsArr.optLong(j, 0L))
                            }
                            val tracksArr = o.optJSONArray("tracks")
                            val tracks = buildList {
                                if (tracksArr != null) for (j in 0 until tracksArr.length()) {
                                    val t = tracksArr.optJSONObject(j) ?: continue
                                    add(
                                        SyncTrackMeta(
                                            id = t.optLong("id", 0L),
                                            title = t.optString("title", ""),
                                            artist = t.optString("artist", ""),
                                            album = t.optString("album", ""),
                                            durationMs = t.optLong("durationMs", 0L),
                                            source = t.optString("source", "")
                                        )
                                    )
                                }
                            }
                            add(
                                SyncPlaylist(
                                    id = o.optString("id", ""),
                                    name = o.optString("name", "Playlist"),
                                    trackIds = ids,
                                    tracks = tracks,
                                    updatedAt = o.optLong("updatedAt", 0L),
                                    deleted = o.optBoolean("deleted", false)
                                )
                            )
                        }
                    }
                }.orEmpty(),
                history = obj.optJSONArray("history")?.let { arr ->
                    buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            add(
                                ListeningHistoryItem(
                                    trackId = o.optString("trackId", ""),
                                    title = o.optString("title", ""),
                                    artist = o.optString("artist", ""),
                                    source = o.optString("source", ""),
                                    playedAt = o.optLong("playedAt", 0L),
                                    listenedMs = o.optLong("listenedMs", 0L)
                                )
                            )
                        }
                    }
                }.orEmpty(),
                settings = if (obj.isNull("settings")) null else obj.optJSONObject("settings")?.let { s ->
                    val eyes = if (s.has("shinigamiEyes") && !s.isNull("shinigamiEyes")) s.optBoolean("shinigamiEyes") else null
                    val legacyUpdatedAt = s.optLong("updatedAt", 0L)
                    SyncSettings(
                        lMode = s.optBoolean("lMode", false),
                        shinigamiEyes = eyes,
                        eqPreset = s.optInt("eqPreset", 0),
                        theme = s.optString("theme", "MYSTIC_OBSIDIAN"),
                        updatedAt = legacyUpdatedAt,
                        lModeUpdatedAt = if (s.has("lModeUpdatedAt")) s.optLong("lModeUpdatedAt", legacyUpdatedAt) else legacyUpdatedAt,
                        shinigamiEyesUpdatedAt = if (s.has("shinigamiEyesUpdatedAt")) s.optLong("shinigamiEyesUpdatedAt", legacyUpdatedAt) else legacyUpdatedAt,
                        eqPresetUpdatedAt = if (s.has("eqPresetUpdatedAt")) s.optLong("eqPresetUpdatedAt", legacyUpdatedAt) else legacyUpdatedAt,
                        themeUpdatedAt = if (s.has("themeUpdatedAt")) s.optLong("themeUpdatedAt", legacyUpdatedAt) else legacyUpdatedAt
                    )
                },
                updatedAt = obj.optLong("updatedAt", 0L)
            )
        } catch (_: Exception) {
            null
        }
    }
}

/** Reglas puras de fusión/conflicto por timestamps (offline-first). */
object CloudSyncMerge {
    const val MAX_HISTORY = 500

    fun merge(local: CloudSyncSnapshot, remote: CloudSyncSnapshot): CloudSyncSnapshot {
        val favorites = mergeFavorites(local.favorites, remote.favorites)
        val playlists = mergePlaylists(local.playlists, remote.playlists)
        val history = mergeHistory(local.history, remote.history)
        val settings = mergeSettings(local.settings, remote.settings)
        val latestTimestamp = maxOf(
            local.updatedAt,
            remote.updatedAt,
            favorites.maxOfOrNull { it.updatedAt } ?: 0L,
            playlists.maxOfOrNull { it.updatedAt } ?: 0L,
            history.maxOfOrNull { it.playedAt } ?: 0L,
            settings?.updatedAt ?: 0L
        )
        return CloudSyncSnapshot(
            favorites = favorites,
            playlists = playlists,
            history = history,
            settings = settings,
            updatedAt = latestTimestamp
        )
    }

    fun mergeFavorites(local: List<SyncFavorite>, remote: List<SyncFavorite>): List<SyncFavorite> {
        val merged = linkedMapOf<Long, SyncFavorite>()
        (local + remote).forEach { incoming ->
            val current = merged[incoming.trackId]
            if (current == null) {
                merged[incoming.trackId] = incoming
            } else {
                val currentCleared = !current.favorite && !current.judged
                val incomingCleared = !incoming.favorite && !incoming.judged
                val winner = when {
                    incoming.updatedAt > current.updatedAt -> incoming
                    incoming.updatedAt < current.updatedAt -> current
                    // Empate: un tombstone (sin favorito ni juicio) gana para no resucitar;
                    // si ambos conservan algún flag, se unifican como antes.
                    currentCleared -> current.copy(updatedAt = maxOf(current.updatedAt, incoming.updatedAt))
                    incomingCleared -> incoming.copy(updatedAt = maxOf(current.updatedAt, incoming.updatedAt))
                    else -> current.copy(
                        favorite = current.favorite || incoming.favorite,
                        judged = current.judged || incoming.judged,
                        updatedAt = maxOf(current.updatedAt, incoming.updatedAt)
                    )
                }
                merged[incoming.trackId] = winner
            }
        }
        return merged.values.sortedBy { it.trackId }
    }

    fun mergePlaylists(local: List<SyncPlaylist>, remote: List<SyncPlaylist>): List<SyncPlaylist> {
        val merged = linkedMapOf<String, SyncPlaylist>()
        (local + remote).forEach { incoming ->
            if (incoming.id.isBlank()) return@forEach
            val current = merged[incoming.id]
            merged[incoming.id] = if (current == null) {
                normalizePlaylist(incoming)
            } else {
                mergePlaylistEntry(current, incoming)
            }
        }
        return merged.values.sortedByDescending { it.updatedAt }
    }

    private fun normalizePlaylist(playlist: SyncPlaylist): SyncPlaylist =
        if (playlist.deleted) {
            playlist.copy(name = "", trackIds = emptyList(), tracks = emptyList())
        } else {
            playlist.copy(tracks = playlist.tracks.distinctBy { it.id })
        }

    private fun mergePlaylistEntry(current: SyncPlaylist, incoming: SyncPlaylist): SyncPlaylist {
        if (incoming.updatedAt > current.updatedAt) return normalizePlaylist(incoming)
        if (incoming.updatedAt < current.updatedAt) return normalizePlaylist(current)
        // Empate: un tombstone gana para que un borrado no resucite.
        if (current.deleted != incoming.deleted) {
            return normalizePlaylist(if (current.deleted) current else incoming)
        }
        if (current.deleted && incoming.deleted) {
            return current.copy(updatedAt = maxOf(current.updatedAt, incoming.updatedAt))
        }
        // Empate entre playlists activas: unifica pistas conservando metadatos de ambos.
        val ids = (current.trackIds + incoming.trackIds).distinct()
        val metas = linkedMapOf<Long, SyncTrackMeta>()
        current.tracks.forEach { metas[it.id] = it }
        incoming.tracks.forEach { metas.putIfAbsent(it.id, it) }
        return current.copy(
            trackIds = ids,
            tracks = ids.mapNotNull { metas[it] }.ifEmpty { metas.values.toList() },
            updatedAt = current.updatedAt
        )
    }

    /**
     * Normaliza un snapshot para almacenarlo/restaurarlo por cuenta.
     * Garantiza que ajustes ausentes vuelvan a valores por defecto en vez de heredar
     * los de otra cuenta que usó el mismo dispositivo.
     */
    fun emptySnapshotForAccount(): CloudSyncSnapshot = CloudSyncSnapshot(
        settings = SyncSettings(updatedAt = 0L)
    )

    fun mergeHistory(local: List<ListeningHistoryItem>, remote: List<ListeningHistoryItem>): List<ListeningHistoryItem> {
        data class Key(val trackId: String, val playedAt: Long)
        val merged = linkedMapOf<Key, ListeningHistoryItem>()
        (local + remote).forEach { item ->
            if (item.trackId.isBlank() || item.playedAt <= 0L) return@forEach
            val key = Key(item.trackId, item.playedAt)
            val current = merged[key]
            merged[key] = if (current == null) {
                item
            } else {
                current.copy(
                    title = current.title.ifBlank { item.title },
                    artist = current.artist.ifBlank { item.artist },
                    source = current.source.ifBlank { item.source },
                    listenedMs = maxOf(current.listenedMs, item.listenedMs)
                )
            }
        }
        return merged.values
            .sortedByDescending { it.playedAt }
            .take(MAX_HISTORY)
    }

    fun mergeSettings(local: SyncSettings?, remote: SyncSettings?): SyncSettings? {
        if (local == null) return remote
        if (remote == null) return local
        @Suppress("UNCHECKED_CAST")
        fun <T> pick(localValue: T, localTs: Long, remoteValue: T, remoteTs: Long): Pair<T, Long> {
            if (remoteTs > localTs) return remoteValue to remoteTs
            if (localTs > remoteTs) return localValue to localTs
            if (localValue == remoteValue) return localValue to localTs
            // Empate real: desempate determinista e idempotente para que todos los
            // dispositivos converjan al mismo valor y no se pisen mutuamente.
            val winner: T = when {
                localValue is Boolean && remoteValue is Boolean -> (localValue || remoteValue) as T
                localValue is Int && remoteValue is Int -> maxOf(localValue, remoteValue) as T
                localValue is Long && remoteValue is Long -> maxOf(localValue, remoteValue) as T
                else -> {
                    val l = localValue?.toString().orEmpty()
                    val r = remoteValue?.toString().orEmpty()
                    if (l >= r) localValue else remoteValue
                }
            }
            return winner to localTs
        }

        val (lMode, lModeTs) = pick(local.lMode, local.lModeUpdatedAt, remote.lMode, remote.lModeUpdatedAt)
        val (eyes, eyesTs) = pick(local.shinigamiEyes, local.shinigamiEyesUpdatedAt, remote.shinigamiEyes, remote.shinigamiEyesUpdatedAt)
        val (eq, eqTs) = pick(local.eqPreset, local.eqPresetUpdatedAt, remote.eqPreset, remote.eqPresetUpdatedAt)
        val (theme, themeTs) = pick(local.theme, local.themeUpdatedAt, remote.theme, remote.themeUpdatedAt)
        val latest = maxOf(lModeTs, eyesTs, eqTs, themeTs)
        return SyncSettings(
            lMode = lMode,
            shinigamiEyes = eyes,
            eqPreset = eq,
            theme = theme,
            updatedAt = latest,
            lModeUpdatedAt = lModeTs,
            shinigamiEyesUpdatedAt = eyesTs,
            eqPresetUpdatedAt = eqTs,
            themeUpdatedAt = themeTs
        )
    }
}

/** Transporte remoto (Firestore en producción, fake en tests). */
interface CloudSyncRemote {
    suspend fun pull(uid: String): CloudSyncSnapshot?
    suspend fun push(uid: String, snapshot: CloudSyncSnapshot)
}

/** Almacén local (SharedPreferences + managers de la app). */
interface CloudSyncLocalStore {
    fun readLocal(): CloudSyncSnapshot
    fun applyMerged(snapshot: CloudSyncSnapshot): CloudSyncSnapshot
}

/**
 * Señal de cambios locales para write-through debounced.
 * Mientras se aplica una fusión remota se suprime la señal para evitar bucles.
 */
/** Estado observable de cambios locales pendientes de subir a la nube. */
object PendingSyncTracker {
    private val _pending = MutableStateFlow(false)
    val pending: StateFlow<Boolean> = _pending.asStateFlow()

    fun markPending() {
        _pending.value = true
    }

    fun markSynced() {
        _pending.value = false
    }
}

object CloudSyncEvents {
    /** Agrupa ráfagas de cambios locales (sliders, ajustes, playlists) antes de escribir en Firestore. */
    const val LOCAL_CHANGE_DEBOUNCE_MS = 1200L

    @Volatile
    var onLocalChange: (() -> Unit)? = null

    @Volatile
    private var suppressDepth: Int = 0

    @Synchronized
    fun notifyChanged() {
        if (suppressDepth == 0) {
            PendingSyncTracker.markPending()
            onLocalChange?.invoke()
        }
    }

    @Synchronized
    fun <T> suppressing(block: () -> T): T {
        suppressDepth++
        try {
            return block()
        } finally {
            suppressDepth--
        }
    }
}

sealed class CloudSyncResult {
    abstract val snapshot: CloudSyncSnapshot
    data class Synced(override val snapshot: CloudSyncSnapshot, val pushed: Boolean) : CloudSyncResult()
    data class GuestLocalOnly(override val snapshot: CloudSyncSnapshot) : CloudSyncResult()
    data class OfflineFallback(override val snapshot: CloudSyncSnapshot, val message: String, val cause: String = "") : CloudSyncResult()
}

/**
 * Cerrojo compartido entre el sync y el cambio de cuenta local. Evita que un sync
 * en vuelo aplique datos de la cuenta A después de que la interfaz cambió a la cuenta B.
 */
object CloudSyncGate {
    internal val mutex = Mutex()
}

/**
 * Coordinador offline-first:
 * - Invitado: nunca toca la nube (solo almacenamiento local).
 * - Autenticado: pull → merge por timestamps → aplicar local → push.
 * - Cualquier fallo de Firestore degrada a almacenamiento local sin romper la app.
 */
class CloudSyncCoordinator(
    private val remote: CloudSyncRemote,
    private val local: CloudSyncLocalStore
) {
    companion object {
        const val OFFLINE_FALLBACK_MESSAGE =
            "Sincronización en la nube no disponible. Tus datos siguen guardados localmente."
    }

    suspend fun sync(uid: String, isGuest: Boolean): CloudSyncResult = CloudSyncGate.mutex.withLock {
        val localSnapshot = local.readLocal()
        if (isGuest || uid.isBlank()) {
            return@withLock CloudSyncResult.GuestLocalOnly(localSnapshot)
        }
        try {
            val remoteSnapshot = remote.pull(uid)
            val merged = if (remoteSnapshot == null) {
                localSnapshot
            } else {
                CloudSyncMerge.merge(localSnapshot, remoteSnapshot)
            }
            val applied = local.applyMerged(merged)
            // No inflar updatedAt con el reloj local en cada sync ni reescribir si nada cambió.
            val changed = remoteSnapshot == null || applied != remoteSnapshot
            if (changed) {
                // Si el usuario cambia de cuenta mientras se escribe, dejamos terminar la
                // escritura de la cuenta anterior antes de soltar el cerrojo (evita carreras).
                withContext(NonCancellable) {
                    remote.push(uid, applied)
                }
            }
            CloudSyncResult.Synced(applied, pushed = changed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CloudSyncResult.OfflineFallback(
                snapshot = localSnapshot,
                message = OFFLINE_FALLBACK_MESSAGE,
                cause = e.javaClass.simpleName
            )
        }
    }
}
