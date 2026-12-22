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

    private val DIACRITIC_MARKS = Regex("\\p{M}+")
    private val MULTI_SPACE = Regex("\\s+")

    fun normalizeText(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
        return decomposed
            .replace(DIACRITIC_MARKS, "")
            .lowercase()
            .replace(MULTI_SPACE, " ")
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

    /**
     * Índice de identidad por pista: evita recorrer todas las canciones por cada
     * entrada de historial/condenados al abrir el Cuaderno de Reglas.
     */
    private class SongIdentityIndex(private val songs: List<MediaModel>) {
        private val exact = HashMap<String, MutableList<Int>>()
        private val byTitle = HashMap<String, MutableList<Pair<Int, String>>>()

        init {
            songs.forEachIndexed { idx, song ->
                val raw = song.rawTrackId
                if (raw.isNotBlank()) exact.getOrPut(raw) { mutableListOf() }.add(idx)
                exact.getOrPut(song.id.toString()) { mutableListOf() }.add(idx)
                val path = song.path
                if (path.isNotBlank()) exact.getOrPut(path) { mutableListOf() }.add(idx)
                val title = normalizeText(song.title)
                if (title.isNotBlank()) {
                    val artist = normalizeText(song.artist)
                    byTitle.getOrPut(title) { mutableListOf() }.add(idx to artist)
                }
            }
        }

        fun matchingIndices(trackId: String, title: String, artist: String): List<Int> {
            val tid = trackId.trim()
            val result = LinkedHashSet<Int>()
            if (tid.isNotBlank()) {
                exact[tid]?.let { result.addAll(it) }
            }
            val normTitle = normalizeText(title)
            if (normTitle.isNotBlank()) {
                val candidates = byTitle[normTitle]
                if (candidates != null) {
                    val normArtist = normalizeText(artist)
                    candidates.forEach { (idx, songArtist) ->
                        if (songArtist.isBlank() || normArtist.isBlank() || songArtist == normArtist) {
                            result.add(idx)
                        }
                    }
                }
            }
            return result.toList()
        }
    }

    private fun accumulateListened(
        songs: List<MediaModel>,
        history: List<ListeningHistoryItem>,
        index: SongIdentityIndex
    ): Map<String, Long> {
        if (songs.isEmpty() || history.isEmpty()) return emptyMap()
        val listenedByKey = HashMap<String, Long>()
        val keyCache = arrayOfNulls<String>(songs.size)
        history.forEach { item ->
            val listened = item.listenedMs.coerceAtLeast(0L)
            if (listened <= 0L) return@forEach
            index.matchingIndices(item.trackId, item.title, item.artist).forEach { idx ->
                val key = keyCache[idx] ?: stableTrackKey(songs[idx]).also { keyCache[idx] = it }
                listenedByKey[key] = (listenedByKey[key] ?: 0L) + listened
            }
        }
        return listenedByKey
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
    ): List<MediaModel> = condenados(songs, entries, SongIdentityIndex(songs))

    private fun condenados(
        songs: List<MediaModel>,
        entries: List<CondenadoEntry>,
        index: SongIdentityIndex
    ): List<MediaModel> {
        if (songs.isEmpty() || entries.isEmpty()) return emptyList()
        val bestByKey = LinkedHashMap<String, Pair<MediaModel, CondenadoEntry>>()
        entries.forEach { entry ->
            index.matchingIndices(entry.trackId, entry.title, entry.artist).forEach { idx ->
                val song = songs[idx]
                val key = stableTrackKey(song)
                val existing = bestByKey[key]
                if (existing == null ||
                    entry.skippedAt > existing.second.skippedAt ||
                    (entry.skippedAt == existing.second.skippedAt && entry.count > existing.second.count)
                ) {
                    bestByKey[key] = song to entry
                }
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
        val listened = accumulateListened(songs, history, SongIdentityIndex(songs))
        return juzgados40s(songs, listened, reachedFortyTrackIds, thresholdMs)
    }

    private fun juzgados40s(
        songs: List<MediaModel>,
        listenedByKey: Map<String, Long>,
        reachedFortyTrackIds: Set<String>,
        thresholdMs: Long
    ): List<MediaModel> {
        if (songs.isEmpty()) return emptyList()
        val reachedSet = reachedFortyTrackIds
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toSet()
        data class Item(
            val song: MediaModel,
            val listened: Long,
            val normTitle: String,
            val normArtist: String
        )
        val reached = ArrayList<Item>()
        songs.forEach { song ->
            val key = stableTrackKey(song)
            val total = listenedByKey[key] ?: 0L
            val directReached = reachedSet.isNotEmpty() && (
                song.rawTrackId in reachedSet ||
                    song.id.toString() in reachedSet ||
                    song.path in reachedSet
                )
            if (total >= thresholdMs || directReached) {
                reached += Item(
                    song = song,
                    listened = total,
                    normTitle = normalizeText(song.title),
                    normArtist = normalizeText(song.artist)
                )
            }
        }
        return dedupe(
            reached.sortedWith(
                compareByDescending<Item> { it.listened }
                    .thenBy { it.normTitle }
                    .thenBy { it.normArtist }
            ).map { it.song }
        )
    }

    // ---------------------------------------------------------------------
    // Regla IV: Descargadas (OfflineDownloadIndex)
    // ---------------------------------------------------------------------
    fun descargadas(
        songs: List<MediaModel>,
        records: List<OfflineDownloadRecord>
    ): List<MediaModel> {
        if (songs.isEmpty()) return emptyList()
        val localTracks = songs.filter { LocalMusicMapper.isLocalTrack(it) }
        if (records.isEmpty() && localTracks.isEmpty()) return emptyList()
        val rawIds = Array(songs.size) { songs[it].rawTrackId.trim() }
        val idStrings = Array(songs.size) { songs[it].id.toString() }
        val paths = Array(songs.size) { songs[it].path.trim() }
        val fileNames = Array(songs.size) { paths[it].substringAfterLast('/').substringAfterLast('\\') }
        val normTitles = Array(songs.size) { normalizeText(songs[it].title) }
        val normArtists = Array(songs.size) { normalizeText(songs[it].artist) }
        val bestByKey = LinkedHashMap<String, Pair<MediaModel, OfflineDownloadRecord>>()
        records.forEach { record ->
            val recordTitle = normalizeText(record.title)
            val recordArtist = normalizeText(record.artist)
            val recordName = record.localPath.substringAfterLast('/').substringAfterLast('\\')
            songs.forEachIndexed { idx, song ->
                val raw = rawIds[idx]
                var matched = raw.isNotBlank() && (record.trackId == raw || record.rawTrackId == raw)
                if (!matched && idStrings[idx].isNotBlank() && record.trackId == idStrings[idx]) {
                    matched = true
                }
                val path = paths[idx]
                val fileName = fileNames[idx]
                if (!matched && path.isNotBlank()) {
                    if (record.localPath == path || record.localUri == path) {
                        matched = true
                    } else if (fileName.isNotBlank() && (record.fileName == fileName || recordName == fileName)) {
                        matched = true
                    }
                }
                if (!matched && fileName.isNotBlank() && record.fileName == fileName) {
                    matched = true
                }
                if (!matched) {
                    val normTitle = normTitles[idx]
                    val normArtist = normArtists[idx]
                    matched = normTitle.isNotBlank() &&
                        normTitle == recordTitle &&
                        (normArtist.isBlank() || recordArtist.isBlank() || normArtist == recordArtist)
                }
                if (matched) {
                    val key = stableTrackKey(song)
                    val existing = bestByKey[key]
                    if (existing == null || record.downloadedAt > existing.second.downloadedAt) {
                        bestByKey[key] = song to record
                    }
                }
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
        val listened = accumulateListened(songs, history, SongIdentityIndex(songs))
        return masEscuchadas(songs, listened, playCountProvider)
    }

    private fun masEscuchadas(
        songs: List<MediaModel>,
        listenedByKey: Map<String, Long>,
        playCountProvider: (Long) -> Int
    ): List<MediaModel> {
        if (songs.isEmpty()) return emptyList()
        data class Stats(
            val song: MediaModel,
            val plays: Int,
            val listenedMs: Long,
            val normTitle: String,
            val normArtist: String
        )
        val stats = songs.map { song ->
            val key = stableTrackKey(song)
            Stats(
                song = song,
                plays = playCountProvider(song.id).coerceAtLeast(0),
                listenedMs = listenedByKey[key] ?: 0L,
                normTitle = normalizeText(song.title),
                normArtist = normalizeText(song.artist)
            )
        }.filter { it.plays > 0 || it.listenedMs > 0L }
        return dedupe(
            stats.sortedWith(
                compareByDescending<Stats> { it.plays }
                    .thenByDescending { it.listenedMs }
                    .thenBy { it.normTitle }
                    .thenBy { it.normArtist }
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

    fun buildAll(input: CuadernoReglasInput): Map<CuadernoRegla, List<MediaModel>> {
        val index = SongIdentityIndex(input.songs)
        val listened = accumulateListened(input.songs, input.history, index)
        return linkedMapOf(
            CuadernoRegla.ESCRITOS to escritos(input.songs, input.favoriteIds, input.judgedIds),
            CuadernoRegla.CONDENADOS to condenados(input.songs, input.condenados, index),
            CuadernoRegla.JUZGADOS_40S to juzgados40s(
                input.songs,
                listened,
                input.reachedFortyTrackIds,
                40_000L
            ),
            CuadernoRegla.DESCARGADAS to descargadas(input.songs, input.offlineRecords),
            CuadernoRegla.MAS_ESCUCHADAS to masEscuchadas(
                input.songs,
                listened,
                input.playCountProvider
            )
        )
    }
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
