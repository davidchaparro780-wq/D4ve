package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.auraplayer.data.model.MediaModel
import com.auraplayer.util.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class Playlist(
    val id: String,
    val name: String,
    val songIds: List<Long>,
    val updatedAt: Long = 0L
)

data class TagOverride(
    val title: String,
    val artist: String,
    val album: String,
    val genre: String = "",
    val year: String = "",
    val customCoverPath: String = ""
)

class PlaylistManager(context: Context) {

    companion object {
        private const val TAG = "PlaylistManager"
        private const val KEY_PLAYLISTS_DATA = "playlists_data"

        /**
         * Caché compartida por SharedPreferences dentro del proceso: todas las instancias de
         * PlaylistManager (UI, sync, backups) observan la misma lista sin recalcular JSON.
         */
        private class PlaylistCache {
            @Volatile var loaded: Boolean = false
            var playlists: List<Playlist> = emptyList()
            val state = MutableStateFlow<List<Playlist>>(emptyList())
            val stateFlow: StateFlow<List<Playlist>> = state.asStateFlow()
            val revision = MutableStateFlow(0)
            val revisionFlow: StateFlow<Int> = revision.asStateFlow()
            @Volatile var settingsLoaded: Boolean = false
            @Volatile var crossfadeSeconds: Int = com.auraplayer.audio.PlaybackPolishLogic.DEFAULT_CROSSFADE_SECONDS
            @Volatile var replayGainEnabled: Boolean = true
        }

        private val caches = java.util.WeakHashMap<SharedPreferences, PlaylistCache>()

        @Synchronized
        private fun cacheFor(prefs: SharedPreferences): PlaylistCache =
            caches.getOrPut(prefs) { PlaylistCache() }
    }

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences("aura_playlists_store", Context.MODE_PRIVATE)
    private val cache: PlaylistCache = cacheFor(prefs)

    /** Flujo reactivo de playlists: emite al crear, borrar, editar o sincronizar. */
    val playlistsFlow: StateFlow<List<Playlist>> = cache.stateFlow

    /** Contador monótono de cambios; útil para recordar derivados sin copiar listas obsoletas. */
    val revision: StateFlow<Int> = cache.revisionFlow

    init {
        getPlaylists()
    }

    // --- PLAY COUNT & HISTORY (AIMP / Pulsar Smart Playlists) ---

    fun recordPlay(songId: Long) {
        if (com.auraplayer.util.IncognitoMode.isEnabled(appContext)) return
        val currentCount = prefs.getInt("count_$songId", 0)
        prefs.edit().putInt("count_$songId", currentCount + 1).apply()

        // Update recently played list (max 50)
        val history = getRecentlyPlayedIds().toMutableList()
        history.remove(songId)
        history.add(0, songId)
        if (history.size > 50) {
            history.removeAt(history.size - 1)
        }
        val jsonArray = JSONArray(history)
        prefs.edit().putString("recent_history", jsonArray.toString()).apply()
    }

    fun getPlayCount(songId: Long): Int {
        return prefs.getInt("count_$songId", 0)
    }

    fun getRecentlyPlayedIds(): List<Long> {
        val jsonStr = prefs.getString("recent_history", "[]") ?: "[]"
        return try {
            val jsonArray = JSONArray(jsonStr)
            val list = mutableListOf<Long>()
            for (i in 0 until jsonArray.length()) {
                list.add(jsonArray.getLong(i))
            }
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Todos los contadores de reproducción persistidos (para copias de seguridad). */
    fun getAllPlayCounts(): Map<Long, Int> {
        val result = mutableMapOf<Long, Int>()
        prefs.all.forEach { (key, value) ->
            if (key.startsWith("count_") && value is Int && value > 0) {
                val id = key.removePrefix("count_").toLongOrNull()
                if (id != null && id > 0L) result[id] = value
            }
        }
        return result
    }

    /** Restaura historial reciente y contadores desde una copia (fusión segura). */
    fun restoreHistory(history: List<Long>, playCounts: Map<Long, Int>) {
        val editor = prefs.edit()
        playCounts.forEach { (id, count) ->
            if (id > 0L && count > 0) {
                val current = prefs.getInt("count_$id", 0)
                editor.putInt("count_$id", maxOf(current, count))
            }
        }
        if (history.isNotEmpty()) {
            val merged = (history.filter { it > 0L } + getRecentlyPlayedIds())
                .distinct()
                .take(50)
            editor.putString("recent_history", JSONArray(merged).toString())
        }
        editor.apply()
    }

    /**
     * Smart Playlist: Detects the user's most listened to songs based on play counts.
     * Returns the tracks ordered by play count descending.
     */
    fun getMostPlayedSongs(allSongs: List<MediaModel>, limit: Int = 30): List<MediaModel> {
        if (allSongs.isEmpty()) return emptyList()
        val songsWithCounts = allSongs.map { song ->
            song to getPlayCount(song.id)
        }
        val played = songsWithCounts
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first }

        return if (played.isNotEmpty()) {
            played.take(limit)
        } else {
            // If no play counts recorded yet, provide first batch as initial recommendation
            allSongs.take(minOf(limit, allSongs.size))
        }
    }

    // --- CUSTOM PLAYLISTS (Musicolet / Poweramp Style) ---

    fun getPlaylists(): List<Playlist> {
        synchronized(cache) {
            if (!cache.loaded) {
                val parsed = parsePlaylists(prefs.getString(KEY_PLAYLISTS_DATA, "[]") ?: "[]")
                cache.playlists = parsed
                cache.state.value = parsed
                cache.loaded = true
            }
            return cache.playlists
        }
    }

    private fun parsePlaylists(jsonStr: String): List<Playlist> {
        return try {
            val jsonArray = JSONArray(jsonStr)
            buildList(jsonArray.length()) {
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val id = obj.optString("id", "")
                    if (id.isBlank()) continue
                    val name = obj.optString("name", "")
                    val songsArr = obj.optJSONArray("songs")
                    val songs = buildList(songsArr?.length() ?: 0) {
                        if (songsArr != null) {
                            for (j in 0 until songsArr.length()) {
                                songsArr.optLong(j, 0L).takeIf { it > 0L }?.let { add(it) }
                            }
                        }
                    }
                    add(Playlist(id, name, songs, obj.optLong("updatedAt", 0L)))
                }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudieron leer las playlists locales", e)
            emptyList()
        }
    }

    fun getPlaylistById(id: String): Playlist? {
        if (id.isBlank()) return null
        return getPlaylists().firstOrNull { it.id == id }
    }

    fun createPlaylist(name: String): Playlist {
        val current = getPlaylists().toMutableList()
        val id = System.currentTimeMillis().toString()
        val newPl = Playlist(id, name, emptyList(), System.currentTimeMillis())
        current.add(0, newPl)
        savePlaylists(current)
        return newPl
    }

    /** Crea una playlist con pistas locales en una sola escritura (id > 0, sin duplicados). */
    fun createPlaylistWithSongs(name: String, songIds: List<Long>): Playlist {
        val current = getPlaylists().toMutableList()
        val baseId = System.currentTimeMillis().toString()
        var id = baseId
        var suffix = 1
        while (current.any { it.id == id }) {
            id = "${baseId}_${suffix++}"
        }
        val cleanName = name.trim().ifBlank { "Mi cola" }
        val cleanIds = songIds.filter { it > 0L }.distinct()
        val newPl = Playlist(id, cleanName, cleanIds, System.currentTimeMillis())
        current.add(0, newPl)
        savePlaylists(current)
        return newPl
    }

    fun deletePlaylist(id: String) {
        if (id.isBlank()) return
        val current = getPlaylists().filter { it.id != id }
        val now = System.currentTimeMillis()
        val tombstone = maxOf(now, prefs.getLong("playlist_deleted_ts_$id", 0L))
        CloudSyncEvents.suppressing {
            writePlaylists(current, notify = false)
            prefs.edit().putLong("playlist_deleted_ts_$id", tombstone).apply()
        }
        CloudSyncEvents.notifyChanged()
    }

    fun addSongToPlaylist(playlistId: String, songId: Long): Boolean {
        val current = getPlaylists().toMutableList()
        val index = current.indexOfFirst { it.id == playlistId }
        if (index != -1) {
            val pl = current[index]
            if (!pl.songIds.contains(songId)) {
                val updatedSongs = pl.songIds + songId
                current[index] = pl.copy(songIds = updatedSongs, updatedAt = System.currentTimeMillis())
                savePlaylists(current)
                return true
            }
        }
        return false
    }

    /** Reordena una pista dentro de la playlist (arrastrar y soltar). */
    fun moveSongInPlaylist(playlistId: String, fromIndex: Int, toIndex: Int): Boolean {
        val current = getPlaylists().toMutableList()
        val index = current.indexOfFirst { it.id == playlistId }
        val pl = current.getOrNull(index)
        val ids = pl?.songIds?.toMutableList()
        val valid = ids != null && fromIndex in ids.indices && toIndex in ids.indices && fromIndex != toIndex
        if (pl != null && ids != null && valid) {
            val moved = ids.removeAt(fromIndex)
            ids.add(toIndex, moved)
            current[index] = pl.copy(songIds = ids, updatedAt = System.currentTimeMillis())
            savePlaylists(current)
        }
        return pl != null && valid
    }

    fun removeSongFromPlaylist(playlistId: String, songId: Long) {
        val current = getPlaylists().toMutableList()
        val index = current.indexOfFirst { it.id == playlistId }
        if (index != -1) {
            val pl = current[index]
            val updatedSongs = pl.songIds.filter { it != songId }
            current[index] = pl.copy(songIds = updatedSongs, updatedAt = System.currentTimeMillis())
            savePlaylists(current)
        }
    }

    fun savePlaylists(playlists: List<Playlist>) {
        writePlaylists(playlists.map { pl ->
            if (pl.updatedAt > 0L) pl else pl.copy(updatedAt = System.currentTimeMillis())
        }, notify = true)
    }

    private fun writePlaylists(playlists: List<Playlist>, notify: Boolean) {
        val clean = playlists.toList()
        val jsonArray = JSONArray()
        clean.forEach { pl ->
            val obj = JSONObject()
            obj.put("id", pl.id)
            obj.put("name", pl.name)
            obj.put("songs", JSONArray(pl.songIds))
            obj.put("updatedAt", pl.updatedAt)
            jsonArray.put(obj)
        }
        prefs.edit().putString(KEY_PLAYLISTS_DATA, jsonArray.toString()).apply()
        synchronized(cache) {
            cache.playlists = clean
            cache.state.value = clean
            cache.loaded = true
            cache.revision.value += 1
        }
        if (notify) CloudSyncEvents.notifyChanged()
    }

    private fun reloadCacheFromPrefs() {
        synchronized(cache) {
            cache.loaded = false
        }
        getPlaylists()
        synchronized(cache) {
            cache.revision.value += 1
        }
    }

    /**
     * Reemplaza playlists y tombstones locales con el resultado fusionado sin disparar otro sync.
     * Los tombstones deben conservarse para que un borrado local siga ganando en próximos syncs.
     */
    fun replaceFromSync(
        playlists: List<Playlist>,
        deletedTombstones: Map<String, Long> = emptyMap()
    ) {
        CloudSyncEvents.suppressing {
            val editor = prefs.edit()
            prefs.all.keys.filter { it.startsWith("playlist_deleted_ts_") }.forEach { editor.remove(it) }
            deletedTombstones.forEach { (id, ts) ->
                if (id.isNotBlank() && ts > 0L) editor.putLong("playlist_deleted_ts_$id", ts)
            }
            editor.apply()
            writePlaylists(playlists, notify = false)
        }
    }

    /** Tombstones de playlists borradas: id -> timestamp de borrado. */
    fun getDeletedPlaylistTombstones(): Map<String, Long> =
        prefs.all.mapNotNull { (key, value) ->
            if (key.startsWith("playlist_deleted_ts_") && value is Long && value > 0L) {
                key.removePrefix("playlist_deleted_ts_") to value
            } else {
                null
            }
        }.toMap()

    fun getPlaylistSyncUpdatedAt(): Long {
        val maxPl = getPlaylists().maxOfOrNull { it.updatedAt } ?: 0L
        return maxOf(maxPl, prefs.getLong("theme_accent_ts", 0L))
    }

    fun getDeletedPlaylistIdsSince(ts: Long): Set<String> =
        prefs.all.filter { (k, v) ->
            k.startsWith("playlist_deleted_ts_") && v is Long && v > ts
        }.map { it.key.removePrefix("playlist_deleted_ts_") }.toSet()

    // --- TAG EDITOR PERSISTENCE (Pulsar / Musicolet Style) ---

    fun saveTagOverride(
        songId: Long,
        title: String,
        artist: String,
        album: String,
        genre: String = "",
        year: String = "",
        customCoverPath: String = ""
    ) {
        val existing = getTagOverride(songId)
        val finalCover = if (customCoverPath.isNotBlank()) customCoverPath else (existing?.customCoverPath ?: "")
        val obj = JSONObject().apply {
            put("title", title)
            put("artist", artist)
            put("album", album)
            put("genre", genre)
            put("year", year)
            if (finalCover.isNotBlank()) {
                put("cover", finalCover)
            }
        }
        prefs.edit().putString("tag_$songId", obj.toString()).apply()
    }

    fun removeCustomCover(songId: Long) {
        val existing = getTagOverride(songId)
        if (existing != null) {
            val obj = JSONObject().apply {
                put("title", existing.title)
                put("artist", existing.artist)
                put("album", existing.album)
                put("genre", existing.genre)
                put("year", existing.year)
            }
            prefs.edit().putString("tag_$songId", obj.toString()).apply()
        }
    }

    fun getTagOverride(songId: Long): TagOverride? {
        val jsonStr = prefs.getString("tag_$songId", null) ?: return null
        return try {
            val obj = JSONObject(jsonStr)
            TagOverride(
                title = obj.optString("title", ""),
                artist = obj.optString("artist", ""),
                album = obj.optString("album", ""),
                genre = obj.optString("genre", ""),
                year = obj.optString("year", ""),
                customCoverPath = obj.optString("cover", "")
            )
        } catch (e: Exception) {
            null
        }
    }

    // --- COPIA DE SEGURIDAD & RESTAURACIÓN (.davebackup JSON) ---

    fun exportBackupJson(): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("timestamp", System.currentTimeMillis())
        root.put("playlists", JSONArray(prefs.getString(KEY_PLAYLISTS_DATA, "[]")))

        val tagsObj = JSONObject()
        prefs.all.forEach { (k, v) ->
            if (k.startsWith("tag_") && v is String) {
                tagsObj.put(k, v)
            }
        }
        root.put("tags", tagsObj)
        root.put("theme_accent", getThemeAccent())
        root.put("crossfade_sec", getCrossfadeSeconds())
        return root.toString(2)
    }

    fun importBackupJson(jsonStr: String): Boolean {
        return try {
            val root = JSONObject(jsonStr)
            validatePlaylistBackup(root)
            val editor = prefs.edit()
            var playlistsChanged = false
            if (root.has("playlists")) {
                editor.putString(KEY_PLAYLISTS_DATA, root.getJSONArray("playlists").toString())
                playlistsChanged = true
            }
            if (root.has("tags")) {
                val tagsObj = root.getJSONObject("tags")
                val keys = tagsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    editor.putString(k, tagsObj.getString(k))
                }
            }
            if (root.has("theme_accent")) {
                editor.putString("theme_accent", root.getString("theme_accent"))
            }
            val importedCrossfade = if (root.has("crossfade_sec")) {
                val normalized = com.auraplayer.audio.PlaybackPolishLogic.normalizeCrossfadeSeconds(root.getInt("crossfade_sec"))
                editor.putInt("audio_crossfade_sec", normalized)
                normalized
            } else null
            editor.apply()
            if (importedCrossfade != null) {
                cache.crossfadeSeconds = importedCrossfade
                cache.settingsLoaded = true
            }
            if (playlistsChanged) reloadCacheFromPrefs()
            true
        } catch (e: Exception) {
            AppLog.e(TAG, "No se pudo importar el respaldo de la app", e)
            false
        }
    }

    // --- DJ CROSSFADE SETTINGS (Poweramp Style) ---

    private fun ensurePlaybackSettingsLoaded() {
        if (cache.settingsLoaded) return
        synchronized(cache) {
            if (!cache.settingsLoaded) {
                cache.crossfadeSeconds = com.auraplayer.audio.PlaybackPolishLogic.normalizeCrossfadeSeconds(
                    prefs.getInt("audio_crossfade_sec", com.auraplayer.audio.PlaybackPolishLogic.DEFAULT_CROSSFADE_SECONDS)
                )
                cache.replayGainEnabled = prefs.getBoolean("audio_replay_gain", true)
                cache.settingsLoaded = true
            }
        }
    }

    fun getCrossfadeSeconds(): Int {
        ensurePlaybackSettingsLoaded()
        return cache.crossfadeSeconds
    }

    fun setCrossfadeSeconds(sec: Int) {
        val normalized = com.auraplayer.audio.PlaybackPolishLogic.normalizeCrossfadeSeconds(sec)
        prefs.edit().putInt("audio_crossfade_sec", normalized).apply()
        cache.crossfadeSeconds = normalized
        cache.settingsLoaded = true
    }

    // --- CYBER THEME ACCENT (BlackPlayer Style) ---

    fun getThemeAccent(): String {
        return prefs.getString("theme_accent", "MYSTIC_OBSIDIAN") ?: "MYSTIC_OBSIDIAN"
    }

    fun setThemeAccent(accent: String) {
        prefs.edit()
            .putString("theme_accent", accent)
            .putLong("theme_accent_ts", System.currentTimeMillis())
            .apply()
        CloudSyncEvents.notifyChanged()
    }

    fun setThemeAccentFromSync(accent: String, updatedAt: Long) {
        CloudSyncEvents.suppressing {
            prefs.edit()
                .putString("theme_accent", accent)
                .putLong("theme_accent_ts", updatedAt)
                .apply()
        }
    }

    fun getThemeAccentUpdatedAt(): Long = prefs.getLong("theme_accent_ts", 0L)

    // --- SPOTIFY REPLAYGAIN & AUTOPLAY ---

    fun isReplayGainEnabled(): Boolean {
        ensurePlaybackSettingsLoaded()
        return cache.replayGainEnabled
    }

    fun setReplayGainEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("audio_replay_gain", enabled).apply()
        cache.replayGainEnabled = enabled
        cache.settingsLoaded = true
    }

    fun isAutoplayEnabled(): Boolean {
        return prefs.getBoolean("audio_autoplay_radio", true)
    }

    fun setAutoplayEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("audio_autoplay_radio", enabled).apply()
    }

    // --- DOWNLOAD QUALITY SETTING (320 kbps Hi-Fi vs 160 kbps Fast) ---

    fun getDownloadQuality(): String {
        return prefs.getString("download_quality", "320") ?: "320"
    }

    fun setDownloadQuality(quality: String) {
        prefs.edit().putString("download_quality", quality).apply()
    }

    fun buildM3u8Content(playlist: Playlist, allSongs: List<MediaModel>): String {
        val byId = allSongs.associateBy { it.id }
        return formatM3u8(playlist.name, playlist.songIds.mapNotNull { id ->
            val song = byId[id] ?: return@mapNotNull null
            M3uTrack(song.duration, song.artist, song.title, song.path.ifBlank { song.uri.toString() })
        })
    }

    fun exportPlaylistToM3u8(context: Context, destination: android.net.Uri, playlist: Playlist, songs: List<MediaModel>) {
        val content = buildM3u8Content(playlist, songs)
        checkNotNull(context.contentResolver.openOutputStream(destination, "wt"))
            .bufferedWriter(Charsets.UTF_8).use { it.write(content) }
    }
}
