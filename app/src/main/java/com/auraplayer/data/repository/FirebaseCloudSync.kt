package com.auraplayer.data.repository

import com.auraplayer.audio.EqualizerManager
import com.auraplayer.util.AppLog
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Transporte Firestore real bajo `users/{uid}`.
 * Guarda favoritos/Juzgados, playlists con metadatos, historial de escucha y ajustes.
 * Cualquier fallo (sin red, sin configuración, sin permisos) se propaga al coordinador
 * que degrada a almacenamiento local sin romper la app.
 */
class FirestoreCloudSyncRemote(
    private val firestoreProvider: () -> FirebaseFirestore = { FirebaseFirestore.getInstance() }
) : CloudSyncRemote {

    companion object {
        private const val TAG = "FirestoreCloudSync"
        private const val COLLECTION = "users"
        private const val SCHEMA_VERSION = 1
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnCompleteListener { task ->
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
            AppLog.w(TAG, "No se pudo leer el documento remoto (${e.javaClass.simpleName})")
            throw e
        }
        if (!snapshot.exists()) return null
        val data = snapshot.data ?: return null
        val decoded = try {
            CloudSyncJson.decode(JSONObject(data).toString())
        } catch (e: Exception) {
            AppLog.w(TAG, "Documento remoto con formato inválido", e)
            null
        }
        return decoded
    }

    override suspend fun push(uid: String, snapshot: CloudSyncSnapshot) {
        try {
            val json = JSONObject(CloudSyncJson.encode(snapshot))
            val payload = mutableMapOf<String, Any>(
                "schemaVersion" to SCHEMA_VERSION,
                "updatedAt" to snapshot.updatedAt,
                "favorites" to jsonArrayToPlainList(json.optJSONArray("favorites")),
                "playlists" to jsonArrayToPlainList(json.optJSONArray("playlists")),
                "history" to jsonArrayToPlainList(json.optJSONArray("history"))
            )
            json.optJSONObject("settings")?.let { settings ->
                payload["settings"] = jsonObjectToPlainMap(settings)
            }
            document(uid).set(payload, SetOptions.merge()).awaitResult()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo escribir el documento remoto (${e.javaClass.simpleName})")
            throw e
        }
    }

    private fun jsonArrayToPlainList(array: JSONArray?): List<Any?> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                add(jsonValueToPlain(array.opt(i)))
            }
        }
    }

    private fun jsonObjectToPlainMap(obj: JSONObject): Map<String, Any?> {
        val map = linkedMapOf<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            map[key] = jsonValueToPlain(obj.opt(key))
        }
        return map
    }

    private fun jsonValueToPlain(value: Any?): Any? = when (value) {
        null, JSONObject.NULL -> null
        is JSONObject -> jsonObjectToPlainMap(value)
        is JSONArray -> jsonArrayToPlainList(value)
        is Boolean, is Number, is String -> value
        else -> value.toString()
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
        val playlists = playlistManager.getPlaylists().map { playlist ->
            SyncPlaylist(
                id = playlist.id,
                name = playlist.name,
                trackIds = playlist.songIds,
                tracks = playlist.songIds.mapNotNull { trackMetaProvider(it) },
                updatedAt = playlist.updatedAt
            )
        }
        val history = historyManager.getHistory()
        val settingsUpdatedAt = maxOf(
            settingsManager.getLModeUpdatedAt(),
            settingsManager.getShinigamiEyesUpdatedAt(),
            equalizerManager.getSyncUpdatedAt(),
            playlistManager.getThemeAccentUpdatedAt()
        )
        val settings = SyncSettings(
            lMode = settingsManager.lModeEnabled,
            shinigamiEyes = settingsManager.shinigamiEyesPreference,
            eqPreset = equalizerManager.currentPresetIndexSafe(),
            theme = playlistManager.getThemeAccent(),
            updatedAt = settingsUpdatedAt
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
            playlistManager.replaceFromSync(
                snapshot.playlists.map { playlist ->
                    Playlist(
                        id = playlist.id,
                        name = playlist.name,
                        songIds = playlist.trackIds,
                        updatedAt = playlist.updatedAt
                    )
                }
            )
            historyManager.replaceFromSync(snapshot.history)
            snapshot.settings?.let { settings ->
                settingsManager.setLModeFromSync(settings.lMode, settings.updatedAt)
                settingsManager.setShinigamiEyesFromSync(settings.shinigamiEyes, settings.updatedAt)
                equalizerManager.applyPresetFromSync(settings.eqPreset, settings.updatedAt)
                playlistManager.setThemeAccentFromSync(settings.theme, settings.updatedAt)
            }
        }
        return readLocal()
    }
}
