package com.auraplayer.data.repository

import com.auraplayer.audio.EqualizerManager
import com.auraplayer.util.AppLog
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Transporte Firestore real bajo `users/{uid}`.
 *
 * v7.1: el documento principal solo guarda metadatos y ajustes; favoritos, playlists e
 * historial viven en subcolecciones para no acercarse al límite de 1 MiB ni reescribir
 * todo el usuario en cada cambio. Los documentos legacy con arrays en el documento
 * principal se leen y se migran automáticamente al primer push.
 */
class FirestoreCloudSyncRemote(
    private val firestoreProvider: () -> FirebaseFirestore = { FirebaseFirestore.getInstance() }
) : CloudSyncRemote {

    companion object {
        private const val TAG = "FirestoreCloudSync"
        private const val COLLECTION = "users"
        private const val SCHEMA_VERSION = 2
        private const val COL_FAVORITES = "favorites"
        private const val COL_PLAYLISTS = "playlists"
        private const val COL_HISTORY = "history"
        private const val MAX_BATCH_OPS = 400
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnCompleteListener { task ->
            if (!cont.isActive) return@addOnCompleteListener
            if (task.isSuccessful) {
                cont.resume(task.result)
            } else {
                cont.resumeWithException(task.exception ?: IllegalStateException("Error de Firestore"))
            }
        }
    }

    private fun document(uid: String) =
        firestoreProvider().collection(COLLECTION).document(uid)

    override suspend fun pull(uid: String): CloudSyncSnapshot? {
        val snapshot = try {
            document(uid).get().awaitResult()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo leer el documento remoto (${e.javaClass.simpleName}: ${e.message})")
            throw e
        }
        if (!snapshot.exists()) return null
        val data = snapshot.data ?: return null
        val schemaVersion = (data["schemaVersion"] as? Number)?.toInt() ?: 1

        // Formato legacy v1: todo en arrays dentro del documento principal.
        if (schemaVersion < 2) {
            return try {
                CloudSyncJson.decode(JSONObject(data).toString())
            } catch (e: Exception) {
                AppLog.w(TAG, "Documento remoto legacy con formato inválido", e)
                null
            }
        }

        return try {
            val docRef = document(uid)
            val favoritesSnap = docRef.collection(COL_FAVORITES).get(Source.SERVER).awaitResult()
            val playlistsSnap = docRef.collection(COL_PLAYLISTS).get(Source.SERVER).awaitResult()
            val historySnap = docRef.collection(COL_HISTORY)
                .orderBy("playedAt", Query.Direction.DESCENDING)
                .limit(CloudSyncMerge.MAX_HISTORY.toLong())
                .get(Source.SERVER)
                .awaitResult()

            val favorites = favoritesSnap.documents.mapNotNull { doc ->
                parseFavorite(doc.data)
            }.sortedBy { it.trackId }

            val playlists = playlistsSnap.documents.mapNotNull { doc ->
                parsePlaylist(doc.data)
            }.sortedByDescending { it.updatedAt }

            val history = historySnap.documents.mapNotNull { doc ->
                parseHistoryItem(doc.data)
            }.sortedByDescending { it.playedAt }.take(CloudSyncMerge.MAX_HISTORY)

            val settings = parseSettings(data["settings"] as? Map<*, *>)
            val updatedAt = data["updatedAt"].asLong(0L)
            CloudSyncSnapshot(
                favorites = favorites,
                playlists = playlists,
                history = history,
                settings = settings,
                updatedAt = updatedAt
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudieron leer las subcolecciones remotas (${e.javaClass.simpleName}: ${e.message})")
            throw e
        }
    }

    override suspend fun push(uid: String, snapshot: CloudSyncSnapshot) {
        try {
            val firestore = firestoreProvider()
            val docRef = firestore.collection(COLLECTION).document(uid)

            // merge: el documento principal también guarda el perfil de la cuenta
            // (AccountDirectory) y el flag `disabled` del creador; nunca deben borrarse
            // al sincronizar. Los arrays legacy v1 se eliminan explícitamente.
            val existingRoot = try {
                docRef.get(Source.SERVER).awaitResult().data
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            val existingRootUpdatedAt = (existingRoot?.get("updatedAt") as? Number)?.toLong() ?: 0L
            val meta = mutableMapOf<String, Any>(
                "schemaVersion" to SCHEMA_VERSION,
                "updatedAt" to maxOf(existingRootUpdatedAt, snapshot.updatedAt),
                "serverUpdatedAt" to FieldValue.serverTimestamp(),
                "favorites" to FieldValue.delete(),
                "playlists" to FieldValue.delete(),
                "history" to FieldValue.delete()
            )
            snapshot.settings?.let { incoming ->
                val existingSettings = existingRoot?.get("settings") as? Map<*, *>
                val existingSettingsUpdatedAt = (existingSettings?.get("updatedAt") as? Number)?.toLong() ?: -1L
                if (incoming.updatedAt >= existingSettingsUpdatedAt) {
                    meta["settings"] = settingsToMap(incoming)
                }
            }
            docRef.set(meta, SetOptions.merge()).awaitResult()

            val favoriteDocs = snapshot.favorites.associate { fav ->
                fav.trackId.toString() to mapOf(
                    "trackId" to fav.trackId,
                    "favorite" to fav.favorite,
                    "judged" to fav.judged,
                    "updatedAt" to fav.updatedAt
                )
            }
            val playlistDocs = snapshot.playlists.filter { it.id.isNotBlank() }.associate { pl ->
                stableDocumentId(pl.id) to mapOf(
                    "id" to pl.id,
                    "name" to pl.name,
                    "trackIds" to pl.trackIds,
                    "tracks" to pl.tracks.map { t ->
                        mapOf(
                            "id" to t.id,
                            "title" to t.title,
                            "artist" to t.artist,
                            "album" to t.album,
                            "durationMs" to t.durationMs,
                            "source" to t.source
                        )
                    },
                    "updatedAt" to pl.updatedAt,
                    "deleted" to pl.deleted
                )
            }
            val historyDocs = snapshot.history
                .filter { it.trackId.isNotBlank() && it.playedAt > 0L }
                .take(CloudSyncMerge.MAX_HISTORY)
                .associate { item ->
                    stableDocumentId("${item.trackId}|${item.playedAt}") to mapOf(
                        "trackId" to item.trackId,
                        "title" to item.title,
                        "artist" to item.artist,
                        "source" to item.source,
                        "playedAt" to item.playedAt,
                        "listenedMs" to item.listenedMs
                    )
                }

            upsertCollection(firestore, docRef.collection(COL_FAVORITES), favoriteDocs)
            upsertCollection(firestore, docRef.collection(COL_PLAYLISTS), playlistDocs)
            upsertCollection(firestore, docRef.collection(COL_HISTORY), historyDocs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo escribir el documento remoto (${e.javaClass.simpleName}: ${e.message})")
            throw e
        }
    }

    /**
     * Sincronización aditiva: nunca borra documentos remotos ausentes del snapshot local,
     * porque un snapshot obsoleto de otro dispositivo podría eliminar cambios recientes.
     * Los borrados viajan como tombstones (favoritos con favorite/judged=false y playlists
     * con deleted=true). Para favoritos/playlists con `updatedAt`, una versión remota más
     * nueva no se pisa con datos locales antiguos.
     */
    private suspend fun upsertCollection(
        firestore: FirebaseFirestore,
        collection: com.google.firebase.firestore.CollectionReference,
        docs: Map<String, Map<String, Any?>>
    ) {
        if (docs.isEmpty()) return
        val existing = collection.get(Source.SERVER).awaitResult().documents.associateBy { it.id }
        val ops = mutableListOf<Pair<String, Map<String, Any?>>>()
        docs.forEach { (id, data) ->
            val remote = existing[id]?.data
            if (remote == null) {
                ops.add(id to data)
                return@forEach
            }
            val incomingUpdatedAt = (data["updatedAt"] as? Number)?.toLong()
            if (incomingUpdatedAt != null) {
                val remoteUpdatedAt = (remote["updatedAt"] as? Number)?.toLong() ?: 0L
                // Si el remoto es igual o más nuevo, no se pisa; el próximo pull fusionará.
                if (remoteUpdatedAt >= incomingUpdatedAt) return@forEach
                ops.add(id to data)
                return@forEach
            }
            // Documentos inmutables de historial: solo se escriben si faltan o mejoran listenedMs.
            val incomingListened = (data["listenedMs"] as? Number)?.toLong() ?: 0L
            val remoteListened = (remote["listenedMs"] as? Number)?.toLong() ?: 0L
            if (remoteListened >= incomingListened) return@forEach
            ops.add(id to data)
        }
        if (ops.isEmpty()) return

        ops.chunked(MAX_BATCH_OPS).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { (id, data) ->
                batch.set(collection.document(id), data)
            }
            batch.commit().awaitResult()
        }
    }

    private fun stableDocumentId(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun settingsToMap(s: SyncSettings): Map<String, Any?> = buildMap {
        put("lMode", s.lMode)
        s.shinigamiEyes?.let { put("shinigamiEyes", it) }
        put("eqPreset", s.eqPreset)
        put("theme", s.theme)
        put("updatedAt", s.updatedAt)
        put("lModeUpdatedAt", s.lModeUpdatedAt)
        put("shinigamiEyesUpdatedAt", s.shinigamiEyesUpdatedAt)
        put("eqPresetUpdatedAt", s.eqPresetUpdatedAt)
        put("themeUpdatedAt", s.themeUpdatedAt)
    }

    private fun parseSettings(map: Map<*, *>?): SyncSettings? {
        if (map == null) return null
        val legacyTs = map["updatedAt"].asLong(0L)
        val eyes = map["shinigamiEyes"] as? Boolean
        fun fieldTs(key: String): Long =
            if (map.containsKey(key)) map[key].asLong(legacyTs) else legacyTs
        return SyncSettings(
            lMode = map["lMode"] as? Boolean ?: false,
            shinigamiEyes = eyes,
            eqPreset = map["eqPreset"].asLong(0L).toInt(),
            theme = map["theme"] as? String ?: "MYSTIC_OBSIDIAN",
            updatedAt = legacyTs,
            lModeUpdatedAt = fieldTs("lModeUpdatedAt"),
            shinigamiEyesUpdatedAt = fieldTs("shinigamiEyesUpdatedAt"),
            eqPresetUpdatedAt = fieldTs("eqPresetUpdatedAt"),
            themeUpdatedAt = fieldTs("themeUpdatedAt")
        )
    }

    private fun parseFavorite(map: Map<String, Any>?): SyncFavorite? {
        if (map == null) return null
        val trackId = map["trackId"].asLong(0L)
        if (trackId == 0L && map["trackId"] == null) return null
        return SyncFavorite(
            trackId = trackId,
            favorite = map["favorite"] as? Boolean ?: false,
            judged = map["judged"] as? Boolean ?: false,
            updatedAt = map["updatedAt"].asLong(0L)
        )
    }

    private fun parsePlaylist(map: Map<String, Any>?): SyncPlaylist? {
        if (map == null) return null
        val id = map["id"] as? String ?: return null
        val trackIds = (map["trackIds"] as? List<*>)?.mapNotNull { it.asLongOrNull() } ?: emptyList()
        val tracks = (map["tracks"] as? List<*>)?.mapNotNull { raw ->
            val t = raw as? Map<*, *> ?: return@mapNotNull null
            SyncTrackMeta(
                id = t["id"].asLong(0L),
                title = t["title"] as? String ?: "",
                artist = t["artist"] as? String ?: "",
                album = t["album"] as? String ?: "",
                durationMs = t["durationMs"].asLong(0L),
                source = t["source"] as? String ?: ""
            )
        } ?: emptyList()
        return SyncPlaylist(
            id = id,
            name = map["name"] as? String ?: "",
            trackIds = trackIds,
            tracks = tracks,
            updatedAt = map["updatedAt"].asLong(0L),
            deleted = map["deleted"] as? Boolean ?: false
        )
    }

    private fun parseHistoryItem(map: Map<String, Any>?): ListeningHistoryItem? {
        if (map == null) return null
        val trackId = map["trackId"] as? String ?: return null
        val playedAt = map["playedAt"].asLong(0L)
        if (trackId.isBlank() || playedAt <= 0L) return null
        return ListeningHistoryItem(
            trackId = trackId,
            title = map["title"] as? String ?: "",
            artist = map["artist"] as? String ?: "",
            source = map["source"] as? String ?: "",
            playedAt = playedAt,
            listenedMs = map["listenedMs"].asLong(0L)
        )
    }

    private fun Any?.asLong(default: Long): Long = when (this) {
        is Number -> toLong()
        is String -> toLongOrNull() ?: default
        else -> default
    }

    private fun Any?.asLongOrNull(): Long? = when (this) {
        is Number -> toLong()
        is String -> toLongOrNull()
        else -> null
    }
}

/**
 * Almacén local que conecta el coordinador de sincronización con los managers
 * existentes de la app (favoritos, playlists, ajustes, EQ e historial).
 */
class LocalCloudSyncStore(
    private val favoritesManager: FavoritesManager,
    private val playlistManager: PlaylistManager,
    private val settingsManager: SettingsManager,
    private val equalizerManager: EqualizerManager,
    private val historyManager: ListeningHistoryManager,
    private val trackMetaProvider: (Long) -> SyncTrackMeta? = { null }
) : CloudSyncLocalStore {

    override fun readLocal(): CloudSyncSnapshot {
        val favorites = favoritesManager.getSyncFavorites()
        val activePlaylists = playlistManager.getPlaylists().map { playlist ->
            SyncPlaylist(
                id = playlist.id,
                name = playlist.name,
                trackIds = playlist.songIds,
                tracks = playlist.songIds.mapNotNull { trackMetaProvider(it) },
                updatedAt = playlist.updatedAt
            )
        }
        val tombstones = playlistManager.getDeletedPlaylistTombstones().map { (id, ts) ->
            SyncPlaylist(id = id, name = "", updatedAt = ts, deleted = true)
        }
        // Normaliza duplicados activo/tombstone conservando metadatos de pistas.
        val playlists = CloudSyncMerge.mergePlaylists(activePlaylists + tombstones, emptyList())

        val history = historyManager.getHistory()
        val lModeTs = settingsManager.getLModeUpdatedAt()
        val eyesTs = settingsManager.getShinigamiEyesUpdatedAt()
        val eqTs = equalizerManager.getSyncUpdatedAt()
        val themeTs = playlistManager.getThemeAccentUpdatedAt()
        val settingsUpdatedAt = maxOf(lModeTs, eyesTs, eqTs, themeTs)
        val settings = SyncSettings(
            lMode = settingsManager.lModeEnabled,
            shinigamiEyes = settingsManager.shinigamiEyesPreference,
            eqPreset = equalizerManager.currentPresetIndexSafe(),
            theme = playlistManager.getThemeAccent(),
            updatedAt = settingsUpdatedAt,
            lModeUpdatedAt = lModeTs,
            shinigamiEyesUpdatedAt = eyesTs,
            eqPresetUpdatedAt = eqTs,
            themeUpdatedAt = themeTs
        )
        val latest = maxOf(
            favorites.maxOfOrNull { it.updatedAt } ?: 0L,
            playlists.maxOfOrNull { it.updatedAt } ?: 0L,
            history.maxOfOrNull { it.playedAt } ?: 0L,
            settingsUpdatedAt
        )
        return CloudSyncSnapshot(
            favorites = favorites,
            playlists = playlists,
            history = history,
            settings = settings,
            updatedAt = latest
        )
    }

    override fun applyMerged(snapshot: CloudSyncSnapshot): CloudSyncSnapshot {
        CloudSyncEvents.suppressing {
            favoritesManager.applySyncedFavorites(snapshot.favorites)
            val activePlaylists = snapshot.playlists.filterNot { it.deleted }.map { playlist ->
                Playlist(
                    id = playlist.id,
                    name = playlist.name,
                    songIds = playlist.trackIds,
                    updatedAt = playlist.updatedAt
                )
            }
            val tombstones = snapshot.playlists
                .filter { it.deleted && it.id.isNotBlank() }
                .associate { it.id to it.updatedAt }
            playlistManager.replaceFromSync(activePlaylists, tombstones)
            historyManager.replaceFromSync(snapshot.history)
            snapshot.settings?.let { settings ->
                settingsManager.setLModeFromSync(settings.lMode, settings.lModeUpdatedAt)
                settingsManager.setShinigamiEyesFromSync(settings.shinigamiEyes, settings.shinigamiEyesUpdatedAt)
                equalizerManager.applyPresetFromSync(settings.eqPreset, settings.eqPresetUpdatedAt)
                playlistManager.setThemeAccentFromSync(settings.theme, settings.themeUpdatedAt)
            }
        }
        return readLocal()
    }
}
