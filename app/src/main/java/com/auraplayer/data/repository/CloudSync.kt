package com.auraplayer.data.repository

import kotlinx.coroutines.CancellationException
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
    val durationMs: Long = 0L
)

data class SyncPlaylist(
    val id: String,
    val name: String,
    val trackIds: List<Long> = emptyList(),
    val tracks: List<SyncTrackMeta> = emptyList(),
    val updatedAt: Long = 0L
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
    val updatedAt: Long = 0L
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
                    put("trackIds", JSONArray().apply { pl.trackIds.forEach { put(it) } })
                    put("tracks", JSONArray().apply {
                        pl.tracks.forEach { t ->
                            put(JSONObject().apply {
                                put("id", t.id)
                                put("title", t.title)
                                put("artist", t.artist)
                                put("album", t.album)
                                put("durationMs", t.durationMs)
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
                                            durationMs = t.optLong("durationMs", 0L)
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
                                    updatedAt = o.optLong("updatedAt", 0L)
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
                    SyncSettings(
                        lMode = s.optBoolean("lMode", false),
                        shinigamiEyes = eyes,
                        eqPreset = s.optInt("eqPreset", 0),
                        theme = s.optString("theme", "MYSTIC_OBSIDIAN"),
                        updatedAt = s.optLong("updatedAt", 0L)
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
                val winner = when {
                    incoming.updatedAt > current.updatedAt -> incoming
                    incoming.updatedAt < current.updatedAt -> current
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
            merged[incoming.id] = when {
                current == null -> incoming
                incoming.updatedAt > current.updatedAt -> incoming
                incoming.updatedAt < current.updatedAt -> current
                else -> {
                    // Empate: conserva metadatos del más reciente y unifica pistas.
                    val ids = (current.trackIds + incoming.trackIds).distinct()
                    val metas = (current.tracks + incoming.tracks).distinctBy { it.id }
                    current.copy(trackIds = ids, tracks = metas, updatedAt = current.updatedAt)
                }
            }
        }
        return merged.values.sortedByDescending { it.updatedAt }
    }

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

    fun mergeSettings(local: SyncSettings?, remote: SyncSettings?): SyncSettings? = when {
        local == null -> remote
        remote == null -> local
        remote.updatedAt > local.updatedAt -> remote
        else -> local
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
object CloudSyncEvents {
    @Volatile
    var onLocalChange: (() -> Unit)? = null

    @Volatile
    private var suppressDepth: Int = 0

    @Synchronized
    fun notifyChanged() {
        if (suppressDepth == 0) onLocalChange?.invoke()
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

    suspend fun sync(uid: String, isGuest: Boolean): CloudSyncResult {
        val localSnapshot = local.readLocal()
        if (isGuest || uid.isBlank()) {
            return CloudSyncResult.GuestLocalOnly(localSnapshot)
        }
        return try {
            val remoteSnapshot = remote.pull(uid)
            val merged = if (remoteSnapshot == null) {
                localSnapshot
            } else {
                CloudSyncMerge.merge(localSnapshot, remoteSnapshot)
            }
            val applied = local.applyMerged(merged)
            val stamped = applied.copy(updatedAt = maxOf(applied.updatedAt, System.currentTimeMillis()))
            remote.push(uid, stamped)
            CloudSyncResult.Synced(stamped, pushed = true)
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
