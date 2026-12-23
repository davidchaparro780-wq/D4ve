package com.auraplayer.data.repository

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupPlaylist(
    val id: String,
    val name: String,
    val songIds: List<Long> = emptyList(),
    val updatedAt: Long = 0L
)

/** Ajustes respaldables; los campos nulos no estaban presentes en el archivo. */
data class BackupSettings(
    val fadePlayback: Boolean? = null,
    val pauseOnHeadphonesDisconnect: Boolean? = null,
    val resumeOnHeadphonesConnect: Boolean? = null,
    val hideShortAudioSec: Int? = null,
    val hapticEnabled: Boolean? = null,
    val keepScreenOnPlayer: Boolean? = null,
    val dynamicPaletteEnabled: Boolean? = null,
    val visualizerSensitivity: Float? = null,
    val notifyUpdates: Boolean? = null,
    val themeAccent: String? = null,
    val crossfadeSeconds: Int? = null,
    val replayGainEnabled: Boolean? = null,
    val lModeEnabled: Boolean? = null,
    val shinigamiEyes: Boolean? = null,
    val sleepMode: String? = null,
    val sleepRemainingMs: Long? = null,
    val eqEnabled: Boolean? = null,
    val eqSpatial8d: Boolean? = null,
    val eqBass: Int? = null,
    val eqVirtualizer: Int? = null,
    val eqLoudness: Int? = null,
    val eqPresetIndex: Int? = null,
    val eqBands: List<Float> = emptyList()
)

data class BackupQueueEntry(
    val id: Long,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val artworkUri: String? = null,
    val durationMs: Long = 0L
)

data class BackupQueue(
    val entries: List<BackupQueueEntry> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val wasPlaying: Boolean = false
)

data class BackupSnapshot(
    val version: Int = BackupCodec.FORMAT_VERSION,
    val timestamp: Long = 0L,
    val favorites: Set<Long> = emptySet(),
    val judged: Set<Long> = emptySet(),
    val playlists: List<BackupPlaylist> = emptyList(),
    val history: List<Long> = emptyList(),
    val playCounts: Map<Long, Int> = emptyMap(),
    val settings: BackupSettings = BackupSettings(),
    val queue: BackupQueue? = null
)

data class BackupM3uTrackInfo(
    val title: String,
    val artist: String,
    val durationMs: Long = 0L,
    val location: String
)

data class BackupM3uEntry(
    val durationSec: Long = 0L,
    val artist: String = "",
    val title: String = "",
    val location: String = "",
    val trackId: Long? = null
)

data class BackupM3uPlaylist(
    val name: String,
    val entries: List<BackupM3uEntry> = emptyList()
)

/**
 * Códec puro de copias de seguridad (Part 6):
 * - JSON compatible con versiones anteriores (v1) y con campos nuevos opcionales.
 * - ZIP con `backup.json` + `playlists.m3u`.
 * - Importación parcial segura: una sección corrupta no invalida las demás.
 * - M3U estándar extendido con `#PLAYLIST` y `#DAVE-ID` para conservar IDs.
 */
object BackupCodec {
    const val FORMAT_VERSION = 1
    const val ZIP_BACKUP_ENTRY = "backup.json"
    const val ZIP_M3U_ENTRY = "playlists.m3u"

    /** Tamaño máximo del archivo comprimido/JSON/M3U cargado en memoria (10 MB). */
    const val MAX_BACKUP_FILE_BYTES = 10 * 1024 * 1024

    /** Tamaño máximo total descomprimido de un ZIP de copia (20 MB). */
    const val MAX_ZIP_TOTAL_BYTES = 20 * 1024 * 1024

    /** Número máximo de entradas admitidas en un ZIP de copia. */
    const val MAX_ZIP_ENTRIES = 64

    private const val STREAM_BUFFER_BYTES = 8 * 1024

    /**
     * Lee un stream en memoria con un límite estricto de bytes.
     * Lanza [IllegalArgumentException] si se supera [maxBytes] sin cargar el resto.
     */
    internal fun readBytesLimited(input: InputStream, maxBytes: Int = MAX_BACKUP_FILE_BYTES): ByteArray {
        require(maxBytes > 0) { "El límite de lectura debe ser positivo" }
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(STREAM_BUFFER_BYTES)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("El archivo supera el tamaño máximo permitido")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    // ---------------------------------------------------------------------
    // JSON
    // ---------------------------------------------------------------------

    fun encode(snapshot: BackupSnapshot): String {
        val root = JSONObject()
        root.put("version", snapshot.version)
        root.put("timestamp", snapshot.timestamp)
        root.put("playlists", JSONArray().apply {
            snapshot.playlists.forEach { pl ->
                put(JSONObject().apply {
                    put("id", pl.id)
                    put("name", pl.name)
                    put("songs", JSONArray().apply { pl.songIds.forEach { put(it) } })
                    if (pl.updatedAt > 0L) put("updatedAt", pl.updatedAt)
                })
            }
        })
        root.put("favorites", JSONArray().apply { snapshot.favorites.sorted().forEach { put(it) } })
        if (snapshot.judged.isNotEmpty()) {
            root.put("judged", JSONArray().apply { snapshot.judged.sorted().forEach { put(it) } })
        }
        root.put("history", JSONArray().apply { snapshot.history.forEach { put(it) } })
        root.put("play_counts", JSONObject().apply {
            snapshot.playCounts.forEach { (id, count) -> put(id.toString(), count) }
        })
        root.put("settings", encodeSettings(snapshot.settings))
        snapshot.queue?.let { queue ->
            root.put("queue", JSONObject().apply {
                put("entries", JSONArray().apply {
                    queue.entries.forEach { entry ->
                        put(JSONObject().apply {
                            put("id", entry.id)
                            put("uri", entry.uri)
                            put("title", entry.title)
                            put("artist", entry.artist)
                            put("album", entry.album)
                            put("artwork", entry.artworkUri ?: "")
                            put("duration", entry.durationMs)
                        })
                    }
                })
                put("currentIndex", queue.currentIndex)
                put("positionMs", queue.positionMs)
                put("wasPlaying", queue.wasPlaying)
            })
        }
        return root.toString(2)
    }

    private fun encodeSettings(s: BackupSettings): JSONObject = JSONObject().apply {
        s.fadePlayback?.let { put("fade_playback", it) }
        s.pauseOnHeadphonesDisconnect?.let { put("pause_on_headphones_disconnect", it) }
        s.resumeOnHeadphonesConnect?.let { put("resume_on_headphones_connect", it) }
        s.hideShortAudioSec?.let { put("hide_short_audio_sec", it) }
        s.hapticEnabled?.let { put("haptic_enabled", it) }
        s.keepScreenOnPlayer?.let { put("keep_screen_on_player", it) }
        s.dynamicPaletteEnabled?.let { put("dynamic_palette_enabled", it) }
        s.visualizerSensitivity?.let { put("visualizer_sensitivity", it.toDouble()) }
        s.notifyUpdates?.let { put("notify_updates", it) }
        s.themeAccent?.let { put("theme_accent", it) }
        s.crossfadeSeconds?.let { put("crossfade_seconds", it) }
        s.replayGainEnabled?.let { put("replaygain_enabled", it) }
        s.lModeEnabled?.let { put("l_mode_enabled", it) }
        s.shinigamiEyes?.let { put("shinigami_eyes", it) }
        s.sleepMode?.let { put("sleep_mode", it) }
        s.sleepRemainingMs?.let { put("sleep_remaining_ms", it) }
        val eq = JSONObject()
        s.eqEnabled?.let { eq.put("enabled", it) }
        s.eqSpatial8d?.let { eq.put("spatial_8d", it) }
        s.eqBass?.let { eq.put("bass", it) }
        s.eqVirtualizer?.let { eq.put("virtualizer", it) }
        s.eqLoudness?.let { eq.put("loudness", it) }
        s.eqPresetIndex?.let { eq.put("preset_index", it) }
        if (s.eqBands.isNotEmpty()) {
            eq.put("bands", JSONArray().apply { s.eqBands.forEach { put(it.toDouble()) } })
        }
        if (eq.length() > 0) put("equalizer", eq)
    }

    /** Decodifica JSON de forma tolerante: si una sección está corrupta se omiten solo sus datos. */
    fun decode(raw: String?): BackupSnapshot? {
        if (raw.isNullOrBlank()) return null
        if (raw.length > MAX_BACKUP_FILE_BYTES) return null
        val root = try {
            JSONObject(raw)
        } catch (_: Exception) {
            return null
        }
        val version = root.optInt("version", FORMAT_VERSION)
        if (version != FORMAT_VERSION) return null

        val playlists = runCatching {
            root.optJSONArray("playlists")?.let { array ->
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val name = obj.optString("name", "").trim()
                        if (name.isBlank()) continue
                        val id = obj.optString("id", "").ifBlank { "pl_$i" }
                        val songs = obj.optJSONArray("songs")
                        val ids = buildList {
                            if (songs != null) {
                                for (j in 0 until songs.length()) {
                                    val value = songs.optLong(j, -1L)
                                    if (value > 0L && value !in this) add(value)
                                }
                            }
                        }
                        add(BackupPlaylist(id, name, ids, obj.optLong("updatedAt", 0L)))
                    }
                }
            } ?: emptyList()
        }.getOrDefault(emptyList())

        val favorites = runCatching {
            root.optJSONArray("favorites")?.let { array ->
                buildSet {
                    for (i in 0 until array.length()) {
                        val value = array.optLong(i, -1L)
                        if (value > 0L) add(value)
                    }
                }
            } ?: emptySet()
        }.getOrDefault(emptySet())

        val judged = runCatching {
            root.optJSONArray("judged")?.let { array ->
                buildSet {
                    for (i in 0 until array.length()) {
                        val value = array.optLong(i, -1L)
                        if (value > 0L) add(value)
                    }
                }
            } ?: emptySet()
        }.getOrDefault(emptySet())

        val history = runCatching {
            root.optJSONArray("history")?.let { array ->
                buildList {
                    for (i in 0 until array.length()) {
                        val value = array.optLong(i, -1L)
                        if (value > 0L && value !in this) add(value)
                    }
                }
            } ?: emptyList()
        }.getOrDefault(emptyList())

        val playCounts = runCatching {
            root.optJSONObject("play_counts")?.let { obj ->
                buildMap {
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val id = key.toLongOrNull() ?: continue
                        val count = obj.optInt(key, 0)
                        if (id > 0L && count > 0) put(id, count)
                    }
                }
            } ?: emptyMap()
        }.getOrDefault(emptyMap())

        val settings = runCatching {
            root.optJSONObject("settings")?.let { decodeSettings(it) }
        }.getOrNull() ?: BackupSettings()

        val queue = runCatching { decodeQueue(root.optJSONObject("queue")) }.getOrNull()

        return BackupSnapshot(
            version = version,
            timestamp = root.optLong("timestamp", 0L),
            favorites = favorites,
            judged = judged,
            playlists = playlists,
            history = history,
            playCounts = playCounts,
            settings = settings,
            queue = queue
        )
    }

    private fun decodeSettings(o: JSONObject): BackupSettings {
        val eq = o.optJSONObject("equalizer")
        val bands = eq?.optJSONArray("bands")?.let { array ->
            buildList {
                for (i in 0 until minOf(array.length(), 10)) {
                    add(array.optDouble(i, 0.0).toFloat())
                }
            }
        } ?: emptyList()
        fun optBool(obj: JSONObject?, key: String): Boolean? =
            if (obj != null && obj.has(key)) obj.optBoolean(key, false) else null
        fun optInt(obj: JSONObject?, key: String): Int? =
            if (obj != null && obj.has(key)) obj.optInt(key, 0) else null
        fun optFloat(obj: JSONObject?, key: String): Float? =
            if (obj != null && obj.has(key)) obj.optDouble(key, 0.0).toFloat() else null
        fun optString(obj: JSONObject?, key: String): String? =
            if (obj != null && obj.has(key) && !obj.isNull(key)) obj.optString(key, "") else null
        fun optLong(obj: JSONObject?, key: String): Long? =
            if (obj != null && obj.has(key)) obj.optLong(key, 0L) else null

        return BackupSettings(
            fadePlayback = optBool(o, "fade_playback"),
            pauseOnHeadphonesDisconnect = optBool(o, "pause_on_headphones_disconnect"),
            resumeOnHeadphonesConnect = optBool(o, "resume_on_headphones_connect"),
            hideShortAudioSec = optInt(o, "hide_short_audio_sec"),
            hapticEnabled = optBool(o, "haptic_enabled"),
            keepScreenOnPlayer = optBool(o, "keep_screen_on_player"),
            dynamicPaletteEnabled = optBool(o, "dynamic_palette_enabled"),
            visualizerSensitivity = optFloat(o, "visualizer_sensitivity"),
            notifyUpdates = optBool(o, "notify_updates"),
            themeAccent = optString(o, "theme_accent"),
            crossfadeSeconds = optInt(o, "crossfade_seconds"),
            replayGainEnabled = optBool(o, "replaygain_enabled"),
            lModeEnabled = optBool(o, "l_mode_enabled"),
            shinigamiEyes = optBool(o, "shinigami_eyes"),
            sleepMode = optString(o, "sleep_mode"),
            sleepRemainingMs = optLong(o, "sleep_remaining_ms"),
            eqEnabled = optBool(eq, "enabled"),
            eqSpatial8d = optBool(eq, "spatial_8d"),
            eqBass = optInt(eq, "bass"),
            eqVirtualizer = optInt(eq, "virtualizer"),
            eqLoudness = optInt(eq, "loudness"),
            eqPresetIndex = optInt(eq, "preset_index"),
            eqBands = bands
        )
    }

    private fun decodeQueue(o: JSONObject?): BackupQueue? {
        if (o == null) return null
        val array = o.optJSONArray("entries") ?: return null
        val entries = buildList {
            for (i in 0 until array.length()) {
                val entry = array.optJSONObject(i) ?: continue
                val uri = entry.optString("uri", "").trim()
                if (uri.isBlank()) continue
                add(
                    BackupQueueEntry(
                        id = entry.optLong("id", 0L),
                        uri = uri,
                        title = entry.optString("title", "Canción"),
                        artist = entry.optString("artist", "Artista"),
                        album = entry.optString("album", ""),
                        artworkUri = entry.optString("artwork", "").ifBlank { null },
                        durationMs = entry.optLong("duration", 0L)
                    )
                )
            }
        }
        if (entries.isEmpty()) return null
        val index = o.optInt("currentIndex", 0).coerceIn(0, entries.lastIndex)
        return BackupQueue(
            entries = entries,
            currentIndex = index,
            positionMs = o.optLong("positionMs", 0L),
            wasPlaying = o.optBoolean("wasPlaying", false)
        )
    }

    // ---------------------------------------------------------------------
    // ZIP (backup.json + playlists.m3u)
    // ---------------------------------------------------------------------

    fun isZip(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()

    fun encodeZip(snapshot: BackupSnapshot): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(ZIP_BACKUP_ENTRY))
            zip.write(encode(snapshot).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(ZIP_M3U_ENTRY))
            zip.write(encodeM3u(snapshot.playlists).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return out.toByteArray()
    }

    fun decodeZip(bytes: ByteArray): BackupSnapshot? {
        if (!isZip(bytes)) return null
        if (bytes.size > MAX_BACKUP_FILE_BYTES) return null
        var backupJson: String? = null
        var m3uText: String? = null
        var entryCount = 0
        var totalRead = 0
        val buffer = ByteArray(STREAM_BUFFER_BYTES)
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    entryCount++
                    if (entryCount > MAX_ZIP_ENTRIES) return null
                    val name = entry.name.substringAfterLast('/').lowercase(Locale.ROOT)
                    val wantsContent = name == ZIP_BACKUP_ENTRY || name == ZIP_M3U_ENTRY
                    val out = if (wantsContent) ByteArrayOutputStream() else null
                    var entryRead = 0
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        totalRead += read
                        if (totalRead > MAX_ZIP_TOTAL_BYTES) return null
                        entryRead += read
                        if (out != null) {
                            if (entryRead > MAX_BACKUP_FILE_BYTES) return null
                            out.write(buffer, 0, read)
                        }
                    }
                    if (out != null) {
                        val content = out.toByteArray().toString(Charsets.UTF_8)
                        if (name == ZIP_BACKUP_ENTRY) backupJson = content else m3uText = content
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } catch (_: Exception) {
            return null
        }
        val fromJson = backupJson?.let { decode(it) }
        if (fromJson != null) return fromJson
        val fromM3u = m3uText?.let { parseM3u(it) } ?: return null
        if (fromM3u.isEmpty()) return null
        return snapshotFromM3u(fromM3u, System.currentTimeMillis())
    }

    // ---------------------------------------------------------------------
    // M3U
    // ---------------------------------------------------------------------

    fun encodeM3u(
        playlists: List<BackupPlaylist>,
        tracks: Map<Long, BackupM3uTrackInfo> = emptyMap()
    ): String = buildString {
        fun clean(value: String) = value.replace('\r', ' ').replace('\n', ' ')
        appendLine("#EXTM3U")
        playlists.forEach { playlist ->
            appendLine("#PLAYLIST:${clean(playlist.name)}")
            playlist.songIds.forEach { id ->
                val info = tracks[id]
                val artist = info?.artist?.ifBlank { "Artista desconocido" } ?: "Artista desconocido"
                val title = info?.title?.ifBlank { "Pista $id" } ?: "Pista $id"
                val durationSec = (info?.durationMs ?: 0L).coerceAtLeast(0L) / 1000L
                val location = info?.location?.ifBlank { null } ?: "dave://track/$id"
                appendLine("#DAVE-ID:$id")
                appendLine("#EXTINF:$durationSec,${clean(artist)} - ${clean(title)}")
                appendLine(clean(location))
            }
        }
    }

    fun parseM3u(raw: String?): List<BackupM3uPlaylist> {
        if (raw.isNullOrBlank()) return emptyList()
        val result = mutableListOf<BackupM3uPlaylist>()
        var currentName = ""
        val currentEntries = mutableListOf<BackupM3uEntry>()
        var pendingDuration = 0L
        var pendingArtist = ""
        var pendingTitle = ""
        var pendingId: Long? = null
        var sawExtM3u = false

        fun flush() {
            if (currentName.isNotBlank() || currentEntries.isNotEmpty()) {
                result.add(
                    BackupM3uPlaylist(
                        name = currentName.ifBlank { "Lista importada" },
                        entries = currentEntries.toList()
                    )
                )
            }
            currentEntries.clear()
            currentName = ""
            pendingDuration = 0L
            pendingArtist = ""
            pendingTitle = ""
            pendingId = null
        }

        raw.lineSequence().forEach { rawLine ->
            val line = rawLine.trim().removePrefix("\uFEFF")
            if (line.isBlank()) return@forEach
            when {
                line.equals("#EXTM3U", ignoreCase = true) -> {
                    sawExtM3u = true
                }
                line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                    if (currentEntries.isNotEmpty() || currentName.isNotBlank()) flush()
                    currentName = line.substringAfter(':').trim()
                }
                line.startsWith("#DAVE-ID:", ignoreCase = true) -> {
                    pendingId = line.substringAfter(':').trim().toLongOrNull()?.takeIf { it > 0L }
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val payload = line.substringAfter(':')
                    val comma = payload.indexOf(',')
                    if (comma >= 0) {
                        pendingDuration = payload.substring(0, comma).trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        val meta = payload.substring(comma + 1).trim()
                        val sep = meta.indexOf(" - ")
                        if (sep > 0) {
                            pendingArtist = meta.substring(0, sep).trim()
                            pendingTitle = meta.substring(sep + 3).trim()
                        } else {
                            pendingArtist = ""
                            pendingTitle = meta
                        }
                    }
                }
                line.startsWith("#") -> {
                    // Otras directivas (EXTGRP, etc.) se ignoran de forma segura.
                }
                else -> {
                    val location = line
                    val idFromUri = if (location.startsWith("dave://track/")) {
                        location.removePrefix("dave://track/").substringBefore('?').toLongOrNull()
                    } else null
                    currentEntries.add(
                        BackupM3uEntry(
                            durationSec = pendingDuration,
                            artist = pendingArtist,
                            title = pendingTitle,
                            location = location,
                            trackId = pendingId ?: idFromUri
                        )
                    )
                    pendingDuration = 0L
                    pendingArtist = ""
                    pendingTitle = ""
                    pendingId = null
                }
            }
        }
        flush()
        if (result.isEmpty() && !sawExtM3u) return emptyList()
        return result
    }

    fun snapshotFromM3u(parsed: List<BackupM3uPlaylist>, nowMs: Long): BackupSnapshot {
        val playlists = parsed.mapIndexed { index, pl ->
            val ids = pl.entries.mapNotNull { it.trackId }.distinct()
            BackupPlaylist(
                id = "m3u_${nowMs}_$index",
                name = pl.name.ifBlank { "Lista importada" },
                songIds = ids,
                updatedAt = nowMs
            )
        }
        return BackupSnapshot(
            version = FORMAT_VERSION,
            timestamp = nowMs,
            playlists = playlists
        )
    }
}
