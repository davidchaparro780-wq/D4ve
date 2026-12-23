package com.auraplayer.data.repository

import android.content.Context
import android.net.Uri
import android.os.Environment
import com.auraplayer.audio.CrossfadeManager
import com.auraplayer.audio.EqualizerManager
import com.auraplayer.audio.SleepTimerManager
import com.auraplayer.data.model.MediaModel
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupSummary(
    val playlists: Int = 0,
    val favorites: Int = 0,
    val settings: Int = 0,
    val queueSongs: Int = 0,
    val historyEntries: Int = 0,
    val tracksMatched: Int = 0,
    val warnings: Int = 0
) {
    fun toMessage(): String {
        return "Copia restaurada: $playlists listas, $favorites favoritos, $settings ajustes y $queueSongs canciones en la cola" +
            if (historyEntries > 0) ", $historyEntries entradas de historial" else ""
    }
}

class BackupManager(private val context: Context) {

    companion object {
        private const val TAG = "BackupManager"
        private const val FORMAT_VERSION = BackupCodec.FORMAT_VERSION
    }

    private val playlistManager = PlaylistManager(context)
    private val favoritesManager = FavoritesManager(context)
    private val queueStore = QueueStore(context)
    private val settingsManager = SettingsManager.getInstance(context)
    private val equalizerManager = EqualizerManager.instance
    private val crossfadeManager = CrossfadeManager(context)
    private val sleepPrefs = context.getSharedPreferences(SleepTimerManager.PREFS_NAME, Context.MODE_PRIVATE)

    // ---------------------------------------------------------------------
    // Exportación
    // ---------------------------------------------------------------------

    suspend fun buildSnapshot(): BackupSnapshot = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        equalizerManager.initPrefs(context)
        val sleepMode = sleepPrefs.getString(SleepTimerManager.KEY_MODE, null)
        val sleepDeadline = sleepPrefs.getLong(SleepTimerManager.KEY_DEADLINE, 0L)
        val sleepRemaining = if (sleepDeadline > now) sleepDeadline - now else 0L

        BackupSnapshot(
            version = FORMAT_VERSION,
            timestamp = now,
            favorites = favoritesManager.getFavoriteIds(),
            judged = favoritesManager.getJudgedIds(),
            playlists = playlistManager.getPlaylists().map { pl ->
                BackupPlaylist(pl.id, pl.name, pl.songIds, pl.updatedAt)
            },
            history = playlistManager.getRecentlyPlayedIds(),
            playCounts = playlistManager.getAllPlayCounts(),
            settings = BackupSettings(
                fadePlayback = settingsManager.fadePlayback,
                pauseOnHeadphonesDisconnect = settingsManager.pauseOnHeadphonesDisconnect,
                resumeOnHeadphonesConnect = settingsManager.resumeOnHeadphonesConnect,
                hideShortAudioSec = settingsManager.hideShortAudioDurationSec,
                hapticEnabled = settingsManager.hapticFeedbackEnabled,
                keepScreenOnPlayer = settingsManager.keepScreenOnInPlayer,
                dynamicPaletteEnabled = settingsManager.dynamicPaletteEnabled,
                visualizerSensitivity = settingsManager.visualizerSensitivity,
                notifyUpdates = settingsManager.notifyUpdates,
                themeAccent = playlistManager.getThemeAccent(),
                crossfadeSeconds = playlistManager.getCrossfadeSeconds(),
                replayGainEnabled = playlistManager.isReplayGainEnabled(),
                lModeEnabled = settingsManager.lModeEnabled,
                shinigamiEyes = settingsManager.shinigamiEyesPreference,
                sleepMode = sleepMode,
                sleepRemainingMs = sleepRemaining,
                eqEnabled = equalizerManager.isEnabled,
                eqSpatial8d = equalizerManager.isSpatial8DEnabled,
                eqBass = equalizerManager.bassStrength.toInt(),
                eqVirtualizer = equalizerManager.virtualizerStrength.toInt(),
                eqLoudness = equalizerManager.loudnessGain,
                eqPresetIndex = equalizerManager.currentPresetIndex,
                eqBands = equalizerManager.bandLevels.toList()
            ),
            queue = queueStore.load()?.let { saved ->
                BackupQueue(
                    entries = saved.entries.map { entry ->
                        BackupQueueEntry(
                            id = entry.id,
                            uri = entry.uri,
                            title = entry.title,
                            artist = entry.artist,
                            album = entry.album,
                            artworkUri = entry.artworkUri,
                            durationMs = entry.durationMs
                        )
                    },
                    currentIndex = saved.currentIndex,
                    positionMs = saved.positionMs,
                    wasPlaying = saved.wasPlaying
                )
            }
        )
    }

    /** Exporta copia JSON clásica a la carpeta de descargas externa de la app. */
    suspend fun exportBackup(): Result<File> = withContext(Dispatchers.IO) {
        try {
            val snapshot = buildSnapshot()
            val content = BackupCodec.encode(snapshot)
            writeExportFile("aura_backup_${stamp()}.json", content.toByteArray(Charsets.UTF_8))
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo exportar la copia de seguridad", e)
            Result.failure(e)
        }
    }

    /** Exporta copia ZIP con `backup.json` + `playlists.m3u`. */
    suspend fun exportBackupZip(): Result<File> = withContext(Dispatchers.IO) {
        try {
            val snapshot = buildSnapshot()
            val bytes = BackupCodec.encodeZip(snapshot)
            writeExportFile("aura_backup_${stamp()}.zip", bytes)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo exportar la copia ZIP", e)
            Result.failure(e)
        }
    }

    /** Exporta todas las listas como M3U8 estándar (con `#DAVE-ID` para reimportar). */
    suspend fun exportM3u8(songs: List<MediaModel> = emptyList()): Result<File> = withContext(Dispatchers.IO) {
        try {
            val resolvedSongs = songs.ifEmpty {
                runCatching { MediaRepository(context).loadAudioFiles() }.getOrDefault(emptyList())
            }
            val content = buildM3u8Export(resolvedSongs)
            writeExportFile("aura_playlists_${stamp()}.m3u8", content.toByteArray(Charsets.UTF_8))
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo exportar la lista M3U", e)
            Result.failure(e)
        }
    }

    fun buildM3u8Export(songs: List<MediaModel>): String {
        val playlists = playlistManager.getPlaylists().map { pl ->
            BackupPlaylist(pl.id, pl.name, pl.songIds, pl.updatedAt)
        }.ifEmpty {
            listOf(
                BackupPlaylist(
                    id = "library",
                    name = "Biblioteca local",
                    songIds = songs.map { it.id },
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        val tracks = songs.associate { song ->
            song.id to BackupM3uTrackInfo(
                title = song.title,
                artist = song.artist,
                durationMs = song.duration,
                location = song.path.ifBlank { song.uri.toString() }
            )
        }
        return BackupCodec.encodeM3u(playlists, tracks)
    }

    private fun writeExportFile(name: String, bytes: ByteArray): Result<File> {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (dir == null) {
            AppLog.w(TAG, "No hay carpeta externa disponible para exportar la copia")
            return Result.failure(
                IllegalStateException("No hay almacenamiento disponible para guardar la copia")
            )
        }
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, name)
        file.writeBytes(bytes)
        AppLog.i(TAG, "Copia de seguridad exportada en ${file.absolutePath}")
        return Result.success(file)
    }

    private fun stamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())

    // ---------------------------------------------------------------------
    // Importación (JSON / ZIP / M3U) con restauración parcial segura
    // ---------------------------------------------------------------------

    suspend fun importBackup(uri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                BackupCodec.readBytesLimited(input, BackupCodec.MAX_BACKUP_FILE_BYTES)
            }
            if (bytes == null) {
                AppLog.w(TAG, "No se pudo abrir el archivo de copia seleccionado")
                return@withContext Result.failure(
                    IllegalStateException("No se pudo leer el archivo seleccionado")
                )
            }
            importBackupBytes(bytes)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo importar la copia de seguridad", e)
            Result.failure(e)
        }
    }

    /** Punto de entrada testeable: detecta ZIP (firma PK), JSON o M3U. */
    suspend fun importBackupBytes(bytes: ByteArray): Result<BackupSummary> {
        if (bytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("El archivo seleccionado está vacío"))
        }
        if (bytes.size > BackupCodec.MAX_BACKUP_FILE_BYTES) {
            return Result.failure(IllegalArgumentException("El archivo de copia supera el tamaño máximo permitido"))
        }
        return try {
            if (BackupCodec.isZip(bytes)) {
                val snapshot = BackupCodec.decodeZip(bytes)
                    ?: return Result.failure(IllegalArgumentException("El ZIP no contiene una copia válida"))
                applySnapshot(snapshot)
            } else {
                val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
                val trimmed = text.trimStart()
                if (trimmed.startsWith("#EXTM3U", ignoreCase = true) || trimmed.contains("#EXTINF:", ignoreCase = true)) {
                    importM3uText(text)
                } else if (trimmed.startsWith("<?xml", ignoreCase = true) || trimmed.startsWith("<playlist", ignoreCase = true)) {
                    importXspfText(text)
                } else {
                    val snapshot = BackupCodec.decode(text)
                        ?: return Result.failure(IllegalArgumentException("El archivo seleccionado no es una copia válida"))
                    applySnapshot(snapshot)
                }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "El archivo de copia no se pudo procesar", e)
            Result.failure(IllegalArgumentException("El archivo seleccionado no es una copia válida"))
        }
    }

    private fun applySnapshot(snapshot: BackupSnapshot): Result<BackupSummary> {
        if (snapshot.version != FORMAT_VERSION) {
            return Result.failure(IllegalArgumentException("La copia tiene un formato no compatible (versión ${snapshot.version})"))
        }
        var warnings = 0

        val playlistsRestored = runCatching { restorePlaylists(snapshot.playlists) }
            .onFailure { warnings++ }.getOrDefault(0)
        val favoritesRestored = runCatching { restoreFavorites(snapshot.favorites, snapshot.judged) }
            .onFailure { warnings++ }.getOrDefault(0)
        val historyEntries = runCatching {
            playlistManager.restoreHistory(snapshot.history, snapshot.playCounts)
            (snapshot.history.size + snapshot.playCounts.size)
        }.onFailure { warnings++ }.getOrDefault(0)
        val settingsRestored = runCatching { restoreSettings(snapshot.settings) }
            .onFailure { warnings++ }.getOrDefault(0)
        val queueSongs = runCatching { restoreQueue(snapshot.queue) }
            .onFailure { warnings++ }.getOrDefault(0)

        return Result.success(
            BackupSummary(
                playlists = playlistsRestored,
                favorites = favoritesRestored,
                settings = settingsRestored,
                queueSongs = queueSongs,
                historyEntries = historyEntries,
                warnings = warnings
            )
        )
    }

    private fun restorePlaylists(playlists: List<BackupPlaylist>): Int {
        var restored = 0
        playlists.forEach { backup ->
            val name = backup.name.trim()
            if (name.isBlank()) return@forEach
            val existing = playlistManager.getPlaylists().firstOrNull { it.name == name }
            val playlistId = existing?.id ?: playlistManager.createPlaylist(name).id
            backup.songIds.forEach { songId ->
                if (songId > 0L) playlistManager.addSongToPlaylist(playlistId, songId)
            }
            restored++
        }
        return restored
    }

    private fun restoreFavorites(favorites: Set<Long>, judged: Set<Long>): Int {
        var restored = 0
        if (favorites.isNotEmpty()) {
            favoritesManager.setFavorites(favoritesManager.getFavoriteIds() + favorites)
            restored = favorites.size
        }
        if (judged.isNotEmpty()) {
            favoritesManager.setJudged(favoritesManager.getJudgedIds() + judged)
        }
        return restored
    }

    private fun restoreSettings(s: BackupSettings): Int {
        var restored = 0
        s.fadePlayback?.let { settingsManager.setFadePlaybackEnabled(it); restored++ }
        s.pauseOnHeadphonesDisconnect?.let { settingsManager.setPauseOnHeadphonesDisconnectEnabled(it); restored++ }
        s.resumeOnHeadphonesConnect?.let { settingsManager.setResumeOnHeadphonesConnectEnabled(it); restored++ }
        s.hideShortAudioSec?.let { settingsManager.setHideShortAudioSec(it); restored++ }
        s.hapticEnabled?.let { settingsManager.setHapticEnabled(it); restored++ }
        s.keepScreenOnPlayer?.let { settingsManager.setKeepScreenOnInPlayerEnabled(it); restored++ }
        s.dynamicPaletteEnabled?.let { settingsManager.setDynamicPalette(it); restored++ }
        s.visualizerSensitivity?.let { settingsManager.setVisualizerSensitivityValue(it); restored++ }
        s.notifyUpdates?.let { settingsManager.setNotifyUpdatesEnabled(it); restored++ }
        s.themeAccent?.takeIf { it.isNotBlank() }?.let { playlistManager.setThemeAccent(it); restored++ }
        s.crossfadeSeconds?.let { seconds ->
            val normalized = com.auraplayer.audio.PlaybackPolishLogic.normalizeCrossfadeSeconds(seconds)
            playlistManager.setCrossfadeSeconds(normalized)
            crossfadeManager.crossfadeSeconds = normalized
            crossfadeManager.isCrossfadeEnabled = normalized > 0
            restored++
        }
        s.replayGainEnabled?.let {
            playlistManager.setReplayGainEnabled(it)
            EqualizerManager.instance.setReplayGainEnabled(it)
            restored++
        }
        s.lModeEnabled?.let { settingsManager.setLMode(it); restored++ }
        s.shinigamiEyes?.let { settingsManager.setShinigamiEyes(it); restored++ }
        s.sleepMode?.let { mode ->
            restoreSleepPrefs(mode, s.sleepRemainingMs ?: 0L)
            restored++
        }
        restored += restoreEqualizer(s)
        return restored
    }

    private fun restoreEqualizer(s: BackupSettings): Int {
        equalizerManager.initPrefs(context)
        var restored = 0
        s.eqEnabled?.let { equalizerManager.setEnabled(it); restored++ }
        s.eqSpatial8d?.let { equalizerManager.setSpatial8DEnabled(it); restored++ }
        s.eqBass?.let { equalizerManager.setBassBoostStrength(it.coerceIn(0, 1000).toShort()); restored++ }
        s.eqVirtualizer?.let { equalizerManager.setVirtualizerStrength(it.coerceIn(0, 1000).toShort()); restored++ }
        s.eqLoudness?.let { equalizerManager.setLoudnessGain(it.coerceIn(0, 1000)); restored++ }
        val presetIndex = s.eqPresetIndex
        if (presetIndex != null && presetIndex in 0..17) {
            equalizerManager.applyPreset(presetIndex)
            restored++
        } else if (s.eqBands.isNotEmpty()) {
            for (i in 0 until minOf(s.eqBands.size, equalizerManager.bandLevels.size)) {
                equalizerManager.setBandLevel(i, s.eqBands[i])
            }
            equalizerManager.setCustomPreset()
            restored++
        }
        return restored
    }

    private fun restoreSleepPrefs(modeName: String, remainingMs: Long) {
        val mode = runCatching { com.auraplayer.audio.SleepTimerMode.valueOf(modeName) }.getOrNull()
            ?: return
        when {
            mode == com.auraplayer.audio.SleepTimerMode.OFF -> {
                sleepPrefs.edit().remove(SleepTimerManager.KEY_MODE).remove(SleepTimerManager.KEY_DEADLINE).apply()
                SleepTimerManager.globalTimedDeadlineMs = 0L
                SleepTimerManager.globalEndOfTrackActive = false
            }
            mode == com.auraplayer.audio.SleepTimerMode.END_OF_TRACK -> {
                sleepPrefs.edit()
                    .putString(SleepTimerManager.KEY_MODE, mode.name)
                    .remove(SleepTimerManager.KEY_DEADLINE)
                    .apply()
                SleepTimerManager.globalTimedDeadlineMs = 0L
                SleepTimerManager.globalEndOfTrackActive = true
            }
            mode.isTimed && remainingMs > 0L -> {
                val deadline = System.currentTimeMillis() + remainingMs
                sleepPrefs.edit()
                    .putString(SleepTimerManager.KEY_MODE, mode.name)
                    .putLong(SleepTimerManager.KEY_DEADLINE, deadline)
                    .apply()
                SleepTimerManager.globalTimedDeadlineMs = deadline
            }
        }
    }

    private fun restoreQueue(queue: BackupQueue?): Int {
        if (queue == null || queue.entries.isEmpty()) return 0
        val entries = queue.entries.map { entry ->
            SavedQueueEntry(
                id = entry.id,
                uri = entry.uri,
                title = entry.title,
                artist = entry.artist,
                album = entry.album,
                artworkUri = entry.artworkUri?.takeIf { it.isNotBlank() },
                durationMs = entry.durationMs
            )
        }
        val index = queue.currentIndex.coerceIn(0, entries.lastIndex)
        queueStore.save(entries, index, queue.positionMs, queue.wasPlaying)
        return entries.size
    }

    // ---------------------------------------------------------------------
    // Importación M3U
    // ---------------------------------------------------------------------

    private suspend fun importM3uText(raw: String): Result<BackupSummary> {
        val parsed = BackupCodec.parseM3u(raw)
        if (parsed.isEmpty()) {
            return Result.failure(IllegalArgumentException("La lista M3U está vacía o no es válida"))
        }
        val songs = runCatching { MediaRepository(context).loadAudioFiles() }.getOrDefault(emptyList())
        var playlistsRestored = 0
        var matchedTracks = 0
        parsed.forEach { m3u ->
            val ids = m3u.entries.mapNotNull { entry ->
                val resolved = resolveM3uEntry(entry, songs)
                if (resolved != null) matchedTracks++
                resolved
            }.distinct()
            val name = m3u.name.ifBlank { "Lista importada" }
            val existing = playlistManager.getPlaylists().firstOrNull { it.name == name }
            val playlistId = existing?.id ?: playlistManager.createPlaylist(name).id
            ids.forEach { id -> playlistManager.addSongToPlaylist(playlistId, id) }
            playlistsRestored++
        }
        return Result.success(
            BackupSummary(
                playlists = playlistsRestored,
                tracksMatched = matchedTracks
            )
        )
    }

    private suspend fun importXspfText(raw: String): Result<BackupSummary> {
        val parsed = com.auraplayer.util.PlaylistPortability.parseXspf(raw)
            ?: return Result.failure(IllegalArgumentException("La lista XSPF está vacía o no es válida"))
        val songs = runCatching { MediaRepository(context).loadAudioFiles() }.getOrDefault(emptyList())
        val ids = com.auraplayer.util.PlaylistPortability.matchToSongs(parsed, songs)
        if (ids.isEmpty() && parsed.tracks.isEmpty()) {
            return Result.failure(IllegalArgumentException("La lista XSPF no contiene canciones"))
        }
        val name = parsed.name.ifBlank { "Lista importada" }
        val existing = playlistManager.getPlaylists().firstOrNull { it.name == name }
        val playlistId = existing?.id ?: playlistManager.createPlaylist(name).id
        ids.forEach { id -> playlistManager.addSongToPlaylist(playlistId, id) }
        return Result.success(
            BackupSummary(
                playlists = 1,
                tracksMatched = ids.size
            )
        )
    }

    private fun resolveM3uEntry(entry: BackupM3uEntry, songs: List<MediaModel>): Long? {
        entry.trackId?.takeIf { it > 0L }?.let { return it }
        if (songs.isEmpty()) return null
        val location = entry.location.trim()
        if (location.isNotBlank()) {
            songs.firstOrNull { song ->
                song.path == location ||
                    song.uri.toString() == location ||
                    song.streamUrl == location
            }?.let { return it.id }
        }
        val nTitle = normalizeForMatch(entry.title)
        val nArtist = normalizeForMatch(entry.artist)
        if (nTitle.isBlank()) return null
        return songs.firstOrNull { song ->
            val sTitle = normalizeForMatch(song.title)
            val sArtist = normalizeForMatch(song.artist)
            sTitle == nTitle && (nArtist.isBlank() || sArtist.isBlank() || sArtist == nArtist)
        }?.id
    }

    private fun normalizeForMatch(raw: String): String =
        raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9áéíóúüñ\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
