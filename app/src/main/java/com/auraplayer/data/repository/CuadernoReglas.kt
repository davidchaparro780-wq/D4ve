package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.auraplayer.data.model.MediaModel
import com.auraplayer.ui.viewmodel.PlayerEvent
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/** Etiqueta exacta del estado vacío de cualquier regla. */
const val CUADERNO_EMPTY_LABEL = "// SIN PISTAS — REGLA VACÍA"

/** Las cinco reglas del "Cuaderno de Reglas" (Death Note). */
enum class CuadernoRegla(
    val id: String,
    val label: String,
    val title: String
) {
    ESCRITOS("escritos", "REGLA I // JUZGADOS", "Escritos / Juzgados"),
    CONDENADOS("condenados", "REGLA II // CONDENADOS", "Condenados"),
    JUZGADOS_40S("juzgados_40s", "REGLA III // JUZGADOS 40S", "Juzgados (40s)"),
    DESCARGADAS("descargadas", "REGLA IV // DESCARGADAS", "Descargadas"),
    MAS_ESCUCHADAS("mas_escuchadas", "REGLA V // MÁS ESCUCHADAS", "Más escuchadas")
}

/** Entrada persistida de una pista condenada por saltarse antes de los 40 s. */
data class CondenadoEntry(
    val trackId: String,
    val title: String,
    val artist: String = "",
    val skippedAt: Long = 0L,
    val positionMs: Long = 0L,
    val count: Int = 1
)

/** Entradas necesarias para evaluar todas las reglas de una vez. */
data class CuadernoReglasInput(
    val songs: List<MediaModel> = emptyList(),
    val favoriteIds: Set<Long> = emptySet(),
    val judgedIds: Set<Long> = emptySet(),
    val history: List<ListeningHistoryItem> = emptyList(),
    val reachedFortyTrackIds: Set<String> = emptySet(),
    val condenados: List<CondenadoEntry> = emptyList(),
    val offlineRecords: List<OfflineDownloadRecord> = emptyList(),
    val playCountProvider: (Long) -> Int = { 0 }
)

/**
 * Lógica pura y determinista de las smart playlists "Cuaderno de Reglas".
 * Todas las reglas deduplican por id estable (fuente + rawTrackId o título-artista).
 */
object CuadernoReglasLogic {

    fun normalizeText(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /** Id estable: source + rawTrackId si existe; si no, source + título-artista normalizados. */
    fun stableTrackKey(song: MediaModel): String {
        val source = song.source.ifBlank { song.realSourceName }.trim().lowercase()
        val raw = song.rawTrackId.trim()
        return if (raw.isNotBlank()) {
            "$source|raw:$raw"
        } else {
            "$source|ta:${normalizeText(song.title)}|${normalizeText(song.artist)}"
        }
    }

    fun dedupe(songs: List<MediaModel>): List<MediaModel> {
        val seen = LinkedHashSet<String>()
        val result = ArrayList<MediaModel>(songs.size)
        songs.forEach { song ->
            if (seen.add(stableTrackKey(song))) result += song
        }
        return result
    }

    private fun matchesTrackId(song: MediaModel, trackId: String): Boolean {
        val tid = trackId.trim()
        if (tid.isBlank()) return false
        return tid == song.rawTrackId || tid == song.id.toString() || tid == song.path
    }

    private fun matchesIdentity(
        song: MediaModel,
        trackId: String,
        title: String,
        artist: String
    ): Boolean {
        val tid = trackId.trim()
        if (tid.isNotBlank()) {
            if (tid == song.rawTrackId || tid == song.id.toString() || tid == song.path) return true
        }
        val normTitle = normalizeText(song.title)
        if (normTitle.isBlank() || normTitle != normalizeText(title)) return false
        val normArtist = normalizeText(song.artist)
        val otherArtist = normalizeText(artist)
        return normArtist.isBlank() || otherArtist.isBlank() || normArtist == otherArtist
    }

    // ---------------------------------------------------------------------
    // Regla I: Escritos / Juzgados (favoritos + sello Kira)
    // ---------------------------------------------------------------------
    fun escritos(
        songs: List<MediaModel>,
        favoriteIds: Set<Long>,
        judgedIds: Set<Long>
    ): List<MediaModel> {
        val ids = favoriteIds + judgedIds
        if (ids.isEmpty()) return emptyList()
        return dedupe(songs.filter { it.id in ids })
    }

    // ---------------------------------------------------------------------
    // Regla II: Condenados (skips antes de 40 s)
    // ---------------------------------------------------------------------
    fun condenados(
        songs: List<MediaModel>,
        entries: List<CondenadoEntry>
    ): List<MediaModel> {
        if (songs.isEmpty() || entries.isEmpty()) return emptyList()
        val matched = mutableListOf<Pair<MediaModel, CondenadoEntry>>()
        entries.forEach { entry ->
            songs.forEach { song ->
                if (matchesIdentity(song, entry.trackId, entry.title, entry.artist)) {
                    matched += song to entry
                }
            }
        }
        val bestByKey = LinkedHashMap<String, Pair<MediaModel, CondenadoEntry>>()
        matched.forEach { pair ->
            val key = stableTrackKey(pair.first)
            val existing = bestByKey[key]
            if (existing == null ||
                pair.second.skippedAt > existing.second.skippedAt ||
                (pair.second.skippedAt == existing.second.skippedAt && pair.second.count > existing.second.count)
            ) {
                bestByKey[key] = pair
            }
        }
        return bestByKey.values
            .sortedWith(
                compareByDescending<Pair<MediaModel, CondenadoEntry>> { it.second.skippedAt }
                    .thenByDescending { it.second.count }
                    .thenBy { normalizeText(it.first.title) }
                    .thenBy { normalizeText(it.first.artist) }
            )
            .map { it.first }
    }

    // ---------------------------------------------------------------------
    // Regla III: Juzgados (>= 40 s escuchados)
    // ---------------------------------------------------------------------
    fun juzgados40s(
        songs: List<MediaModel>,
        history: List<ListeningHistoryItem>,
        reachedFortyTrackIds: Set<String> = emptySet(),
        thresholdMs: Long = 40_000L
    ): List<MediaModel> {
        if (songs.isEmpty()) return emptyList()
        val listenedByKey = mutableMapOf<String, Long>()
        history.forEach { item ->
            val listened = item.listenedMs.coerceAtLeast(0L)
            if (listened <= 0L) return@forEach
            songs.forEach { song ->
                if (matchesIdentity(song, item.trackId, item.title, item.artist)) {
                    val key = stableTrackKey(song)
                    listenedByKey[key] = (listenedByKey[key] ?: 0L) + listened
                }
            }
        }
        val reached = songs.filter { song ->
            val key = stableTrackKey(song)
            val total = listenedByKey[key] ?: 0L
            val directReached = reachedFortyTrackIds.any { rid -> matchesTrackId(song, rid) }
            total >= thresholdMs || directReached
        }
        return dedupe(
            reached.sortedWith(
                compareByDescending<MediaModel> { listenedByKey[stableTrackKey(it)] ?: 0L }
                    .thenBy { normalizeText(it.title) }
                    .thenBy { normalizeText(it.artist) }
            )
        )
    }

    // ---------------------------------------------------------------------
    // Regla IV: Descargadas (OfflineDownloadIndex)
    // ---------------------------------------------------------------------
    private fun recordMatchesSong(record: OfflineDownloadRecord, song: MediaModel): Boolean {
        val raw = song.rawTrackId.trim()
        if (raw.isNotBlank() && (record.trackId == raw || record.rawTrackId == raw)) return true
        if (song.id.toString().isNotBlank() && record.trackId == song.id.toString()) return true
        val path = song.path.trim()
        val fileName = path.substringAfterLast('/').substringAfterLast('\\')
        if (path.isNotBlank()) {
            if (record.localPath == path || record.localUri == path) return true
            val recordName = record.localPath.substringAfterLast('/').substringAfterLast('\\')
            if (fileName.isNotBlank() && (record.fileName == fileName || recordName == fileName)) return true
        }
        if (fileName.isNotBlank() && record.fileName == fileName) return true
        val normTitle = normalizeText(song.title)
        val normArtist = normalizeText(song.artist)
        val recordTitle = normalizeText(record.title)
        val recordArtist = normalizeText(record.artist)
        return normTitle.isNotBlank() &&
            normTitle == recordTitle &&
            (normArtist.isBlank() || recordArtist.isBlank() || normArtist == recordArtist)
    }

    fun descargadas(
        songs: List<MediaModel>,
        records: List<OfflineDownloadRecord>
    ): List<MediaModel> {
        if (songs.isEmpty()) return emptyList()
        val localTracks = songs.filter { LocalMusicMapper.isLocalTrack(it) }
        if (records.isEmpty() && localTracks.isEmpty()) return emptyList()
        val matched = mutableListOf<Pair<MediaModel, OfflineDownloadRecord>>()
        records.forEach { record ->
            songs.forEach { song ->
                if (recordMatchesSong(record, song)) matched += song to record
            }
        }
        val bestByKey = LinkedHashMap<String, Pair<MediaModel, OfflineDownloadRecord>>()
        matched.forEach { pair ->
            val key = stableTrackKey(pair.first)
            val existing = bestByKey[key]
            if (existing == null || pair.second.downloadedAt > existing.second.downloadedAt) {
                bestByKey[key] = pair
            }
        }
        val downloaded = bestByKey.values
            .sortedWith(
                compareByDescending<Pair<MediaModel, OfflineDownloadRecord>> { it.second.downloadedAt }
                    .thenBy { normalizeText(it.first.title) }
                    .thenBy { normalizeText(it.first.artist) }
            )
            .map { it.first }
        if (localTracks.isEmpty()) return downloaded
        val downloadedKeys = downloaded.map { stableTrackKey(it) }.toSet()
        val locals = dedupe(localTracks)
            .filter { stableTrackKey(it) !in downloadedKeys }
            .sortedWith(
                compareByDescending<MediaModel> { it.dateAdded }
                    .thenBy { normalizeText(it.title) }
                    .thenBy { normalizeText(it.artist) }
            )
        return downloaded + locals
    }

    // ---------------------------------------------------------------------
    // Regla V: Más escuchadas (playCount + tiempo escuchado, desempate por título)
    // ---------------------------------------------------------------------
    fun masEscuchadas(
        songs: List<MediaModel>,
        playCountProvider: (Long) -> Int,
        history: List<ListeningHistoryItem> = emptyList()
    ): List<MediaModel> {
        if (songs.isEmpty()) return emptyList()
        val listenedByKey = mutableMapOf<String, Long>()
        history.forEach { item ->
            val listened = item.listenedMs.coerceAtLeast(0L)
            if (listened <= 0L) return@forEach
            songs.forEach { song ->
                if (matchesIdentity(song, item.trackId, item.title, item.artist)) {
                    val key = stableTrackKey(song)
                    listenedByKey[key] = (listenedByKey[key] ?: 0L) + listened
                }
            }
        }
        data class Stats(val song: MediaModel, val plays: Int, val listenedMs: Long)
        val stats = songs.map { song ->
            val key = stableTrackKey(song)
            Stats(
                song = song,
                plays = playCountProvider(song.id).coerceAtLeast(0),
                listenedMs = listenedByKey[key] ?: 0L
            )
        }.filter { it.plays > 0 || it.listenedMs > 0L }
        return dedupe(
            stats.sortedWith(
                compareByDescending<Stats> { it.plays }
                    .thenByDescending { it.listenedMs }
                    .thenBy { normalizeText(it.song.title) }
                    .thenBy { normalizeText(it.song.artist) }
            ).map { it.song }
        )
    }

    // ---------------------------------------------------------------------
    // Resolución global
    // ---------------------------------------------------------------------
    fun resolve(rule: CuadernoRegla, input: CuadernoReglasInput): List<MediaModel> =
        when (rule) {
            CuadernoRegla.ESCRITOS -> escritos(input.songs, input.favoriteIds, input.judgedIds)
            CuadernoRegla.CONDENADOS -> condenados(input.songs, input.condenados)
            CuadernoRegla.JUZGADOS_40S -> juzgados40s(
                input.songs,
                input.history,
                input.reachedFortyTrackIds
            )
            CuadernoRegla.DESCARGADAS -> descargadas(input.songs, input.offlineRecords)
            CuadernoRegla.MAS_ESCUCHADAS -> masEscuchadas(
                input.songs,
                input.playCountProvider,
                input.history
            )
        }

    fun buildAll(input: CuadernoReglasInput): Map<CuadernoRegla, List<MediaModel>> =
        linkedMapOf(
            CuadernoRegla.ESCRITOS to resolve(CuadernoRegla.ESCRITOS, input),
            CuadernoRegla.CONDENADOS to resolve(CuadernoRegla.CONDENADOS, input),
            CuadernoRegla.JUZGADOS_40S to resolve(CuadernoRegla.JUZGADOS_40S, input),
            CuadernoRegla.DESCARGADAS to resolve(CuadernoRegla.DESCARGADAS, input),
            CuadernoRegla.MAS_ESCUCHADAS to resolve(CuadernoRegla.MAS_ESCUCHADAS, input)
        )
}

/** Codec JSON puro de las pistas condenadas. */
object CondenadosCodec {
    fun encode(entries: List<CondenadoEntry>): String {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("trackId", e.trackId)
                    put("title", e.title)
                    put("artist", e.artist)
                    put("skippedAt", e.skippedAt)
                    put("positionMs", e.positionMs)
                    put("count", e.count)
                }
            )
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<CondenadoEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val trackId = obj.optString("trackId", "")
                    val title = obj.optString("title", "")
                    if (trackId.isBlank() && title.isBlank()) continue
                    add(
                        CondenadoEntry(
                            trackId = trackId,
                            title = title,
                            artist = obj.optString("artist", ""),
                            skippedAt = obj.optLong("skippedAt", 0L),
                            positionMs = obj.optLong("positionMs", 0L),
                            count = obj.optInt("count", 1).coerceAtLeast(1)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

/**
 * Persistencia local de "Condenados" (saltos antes de 40 s).
 * Local-first; no se sincroniza en la nube para no violar las reglas de Firestore.
 */
class CondenadosStore(
    private val prefs: SharedPreferences,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    companion object {
        const val PREFS_NAME = "dave_cuaderno_reglas"
        const val KEY_ENTRIES = "condenados_v1"
    }

    @Synchronized
    fun getAll(): List<CondenadoEntry> =
        CondenadosCodec.decode(prefs.getString(KEY_ENTRIES, null))

    @Synchronized
    fun recordSkip(
        event: PlayerEvent.SkipBeforeFortySeconds,
        artist: String = "",
        skippedAt: Long = clock()
    ): List<CondenadoEntry> = recordSkip(
        trackId = event.trackId,
        title = event.title,
        artist = artist,
        positionMs = event.positionMs,
        skippedAt = skippedAt
    )

    @Synchronized
    fun recordSkip(
        trackId: String,
        title: String,
        artist: String = "",
        positionMs: Long = 0L,
        skippedAt: Long = clock()
    ): List<CondenadoEntry> {
        val cleanId = trackId.trim()
        val cleanTitle = title.trim()
        if (cleanId.isBlank() && cleanTitle.isBlank()) return getAll()
        val current = getAll().toMutableList()
        val index = current.indexOfFirst { existing ->
            if (cleanId.isNotBlank()) {
                existing.trackId == cleanId
            } else {
                CuadernoReglasLogic.normalizeText(existing.title) == CuadernoReglasLogic.normalizeText(cleanTitle) &&
                    CuadernoReglasLogic.normalizeText(existing.artist) == CuadernoReglasLogic.normalizeText(artist)
            }
        }
        if (index >= 0) {
            val existing = current[index]
            current[index] = existing.copy(
                trackId = cleanId.ifBlank { existing.trackId },
                title = cleanTitle.ifBlank { existing.title },
                artist = artist.ifBlank { existing.artist },
                skippedAt = skippedAt,
                positionMs = positionMs.coerceAtLeast(0L),
                count = existing.count + 1
            )
        } else {
            current.add(
                CondenadoEntry(
                    trackId = cleanId,
                    title = cleanTitle,
                    artist = artist.trim(),
                    skippedAt = skippedAt,
                    positionMs = positionMs.coerceAtLeast(0L),
                    count = 1
                )
            )
        }
        val updated = current.sortedByDescending { it.skippedAt }
        prefs.edit().putString(KEY_ENTRIES, CondenadosCodec.encode(updated)).apply()
        return updated
    }

    @Synchronized
    fun clear() {
        prefs.edit().remove(KEY_ENTRIES).apply()
    }
}
