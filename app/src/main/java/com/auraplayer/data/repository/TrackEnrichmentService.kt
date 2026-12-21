package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/** Resultado de enriquecimiento de metadatos/carátula para una pista. */
data class TrackEnrichment(
    val fingerprint: String,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val artworkUrl: String = "",
    val provider: String = "",
    val updatedAt: Long = 0L,
    val negative: Boolean = false
)

data class EnrichmentCandidate(
    val title: String,
    val artist: String,
    val album: String = "",
    val artworkUrl: String = "",
    val provider: String = ""
)

/**
 * Lógica pura del enriquecimiento de carátulas/metadatos (Part 5).
 *
 * - Fuentes elegibles: Audius, Archive, Jamendo, Soulseek, ccMixter y Música local.
 * - Fingerprint estable (SHA-256 normalizado) para cachear artwork y evitar llamadas repetidas.
 * - Política offline / ahorro de datos: sin red no se consulta; con Data Saver solo bajo petición explícita.
 * - Puntuación y selección del mejor candidato entre iTunes, Deezer y MusicBrainz.
 */
object TrackEnrichmentLogic {
    val ELIGIBLE_SOURCES = setOf("audius", "archive", "jamendo", "soulseek", "ccmixter", "local")
    const val MIN_MATCH_SCORE = 55
    const val POSITIVE_TTL_MS = 30L * 24L * 60L * 60L * 1000L
    const val NEGATIVE_TTL_MS = 7L * 24L * 60L * 60L * 1000L
    const val PROVIDER_ITUNES = "itunes"
    const val PROVIDER_DEEZER = "deezer"
    const val PROVIDER_MUSICBRAINZ = "musicbrainz"
    const val PROVIDER_NONE = "none"

    fun normalize(raw: String?): String {
        val base = raw?.trim().orEmpty()
        if (base.isEmpty()) return ""
        val decomposed = Normalizer.normalize(base, Normalizer.Form.NFD)
        val noAccents = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val withoutBrackets = noAccents
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("\\[[^]]*]"), " ")
            .replace(Regex("(?i)\\b(feat|ft|featuring|remaster(ed)?|version|official|audio|video)\\b.*$"), " ")
        return withoutBrackets.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun fingerprint(title: String, artist: String, album: String = ""): String {
        val key = "${normalize(title)}|${normalize(artist)}|${normalize(album)}"
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    fun isEligibleSource(source: String?, realSourceName: String?): Boolean {
        val candidates = listOfNotNull(source, realSourceName)
            .flatMap { it.split(',', ';', '/', ' ', '|') }
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotBlank() }
        return candidates.any { token ->
            ELIGIBLE_SOURCES.any { eligible ->
                token == eligible || token.contains(eligible)
            }
        }
    }

    fun isPlaceholderArtist(raw: String?): Boolean {
        val value = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return value.isBlank() ||
            value == "unknown" ||
            value == "<unknown>" ||
            value == "artista desconocido" ||
            value == "unknown artist" ||
            value.startsWith("unknown ")
    }

    fun isPlaceholderTitle(raw: String?): Boolean {
        val value = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return value.isBlank() ||
            value == "unknown" ||
            value == "<unknown>" ||
            value == "pista local" ||
            value == "audio"
    }

    /**
     * Determina si una pista necesita enriquecimiento: fuente elegible y algún campo
     * (carátula, título, artista o álbum) ausente o genérico.
     */
    fun needsEnrichment(
        title: String?,
        artist: String?,
        album: String?,
        artworkUri: String?,
        source: String?,
        realSourceName: String? = null
    ): Boolean {
        if (!isEligibleSource(source, realSourceName)) return false
        val missingArtwork = artworkUri.isNullOrBlank()
        val missingTitle = isPlaceholderTitle(title)
        val missingArtist = isPlaceholderArtist(artist)
        val missingAlbum = album.isNullOrBlank() ||
            album.trim().equals("unknown", ignoreCase = true) ||
            album.trim().equals("unknown album", ignoreCase = true) ||
            album.trim().equals("álbum desconocido", ignoreCase = true)
        return missingArtwork || missingTitle || missingArtist || missingAlbum
    }

    /** Política offline / ahorro de datos: primero local; sin red o con Data Saver no se consulta. */
    fun allowNetwork(online: Boolean, dataSaver: Boolean, force: Boolean = false): Boolean =
        online && (!dataSaver || force)

    fun isCacheFresh(cached: TrackEnrichment?, nowMs: Long): Boolean {
        if (cached == null) return false
        val ttl = if (cached.negative) NEGATIVE_TTL_MS else POSITIVE_TTL_MS
        val age = nowMs - cached.updatedAt
        return age in 0..ttl
    }

    fun score(candidate: EnrichmentCandidate, queryTitle: String, queryArtist: String): Int {
        val nTitle = normalize(queryTitle)
        val nArtist = normalize(queryArtist)
        val cTitle = normalize(candidate.title)
        val cArtist = normalize(candidate.artist)
        if (cTitle.isBlank()) return 0
        var score = 0
        if (nTitle.isNotBlank()) {
            score += when {
                cTitle == nTitle -> 55
                cTitle.startsWith(nTitle) || nTitle.startsWith(cTitle) -> 34
                cTitle.contains(nTitle) || nTitle.contains(cTitle) -> 24
                else -> {
                    val qWords = nTitle.split(' ').filter { it.length > 2 }
                    val hits = qWords.count { it in cTitle }
                    if (qWords.isNotEmpty() && hits > 0) (hits * 18) / qWords.size else return 0
                }
            }
        }
        if (nArtist.isNotBlank()) {
            score += when {
                cArtist.isBlank() -> 0
                cArtist == nArtist -> 35
                cArtist.contains(nArtist) || nArtist.contains(cArtist) -> 22
                else -> {
                    val qWords = nArtist.split(' ').filter { it.length > 2 }
                    val hits = qWords.count { it in cArtist }
                    if (qWords.isNotEmpty() && hits > 0) (hits * 20) / qWords.size else 0
                }
            }
        } else {
            score += 10
        }
        if (candidate.artworkUrl.isNotBlank()) score += 10
        return score
    }

    fun pickBest(
        candidates: List<EnrichmentCandidate>,
        queryTitle: String,
        queryArtist: String,
        minScore: Int = MIN_MATCH_SCORE
    ): EnrichmentCandidate? =
        candidates
            .map { it to score(it, queryTitle, queryArtist) }
            .filter { (candidate, score) -> score >= minScore && candidate.artworkUrl.isNotBlank() }
            .maxByOrNull { it.second }
            ?.first

    // ---------------------------------------------------------------------
    // Parseo de respuestas públicas (puro, testeable en JVM)
    // ---------------------------------------------------------------------

    fun parseItunesResults(raw: String?): List<EnrichmentCandidate> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val results = JSONObject(raw).optJSONArray("results") ?: return emptyList()
            buildList {
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val title = item.optString("trackName", "").trim()
                    val artist = item.optString("artistName", "").trim()
                    if (title.isBlank()) continue
                    val rawArt = item.optString("artworkUrl100", "").trim()
                        .ifBlank { item.optString("artworkUrl60", "").trim() }
                    val art = rawArt
                        .replace("100x100bb", "600x600bb")
                        .replace("60x60bb", "600x600bb")
                        .replace("100x100", "600x600")
                    add(
                        EnrichmentCandidate(
                            title = title,
                            artist = artist,
                            album = item.optString("collectionName", "").trim(),
                            artworkUrl = art,
                            provider = PROVIDER_ITUNES
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseDeezerResults(raw: String?): List<EnrichmentCandidate> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val data = JSONObject(raw).optJSONArray("data") ?: return emptyList()
            buildList {
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val title = item.optString("title", "").trim()
                    if (title.isBlank()) continue
                    val albumObj = item.optJSONObject("album")
                    val artistObj = item.optJSONObject("artist")
                    val art = albumObj?.optString("cover_xl", "").orEmpty().trim()
                        .ifBlank { albumObj?.optString("cover_big", "").orEmpty().trim() }
                        .ifBlank { artistObj?.optString("picture_xl", "").orEmpty().trim() }
                    add(
                        EnrichmentCandidate(
                            title = title,
                            artist = artistObj?.optString("name", "").orEmpty().trim(),
                            album = albumObj?.optString("title", "").orEmpty().trim(),
                            artworkUrl = art,
                            provider = PROVIDER_DEEZER
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseMusicBrainzResults(raw: String?): List<EnrichmentCandidate> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val recordings = JSONObject(raw).optJSONArray("recordings") ?: return emptyList()
            buildList {
                for (i in 0 until recordings.length()) {
                    val rec = recordings.optJSONObject(i) ?: continue
                    val title = rec.optString("title", "").trim()
                    if (title.isBlank()) continue
                    val artistsArray = rec.optJSONArray("artist-credit")
                    val artist = buildString {
                        if (artistsArray != null) {
                            for (a in 0 until artistsArray.length()) {
                                val credit = artistsArray.optJSONObject(a) ?: continue
                                val name = credit.optString("name", "").orEmpty().trim()
                                if (name.isNotBlank()) {
                                    if (isNotEmpty()) append(" ")
                                    append(name)
                                }
                            }
                        }
                    }.trim()
                    val releases = rec.optJSONArray("releases")
                    val firstRelease = if (releases != null && releases.length() > 0) releases.optJSONObject(0) else null
                    val releaseId = firstRelease?.optString("id", "").orEmpty().trim()
                    val album = firstRelease?.optString("title", "").orEmpty().trim()
                    val art = if (releaseId.isNotBlank()) {
                        "https://coverartarchive.org/release/$releaseId/front-500"
                    } else ""
                    add(
                        EnrichmentCandidate(
                            title = title,
                            artist = artist,
                            album = album,
                            artworkUrl = art,
                            provider = PROVIDER_MUSICBRAINZ
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeCacheEntry(value: TrackEnrichment): String = JSONObject().apply {
        put("fingerprint", value.fingerprint)
        put("title", value.title)
        put("artist", value.artist)
        put("album", value.album)
        put("artworkUrl", value.artworkUrl)
        put("provider", value.provider)
        put("updatedAt", value.updatedAt)
        put("negative", value.negative)
    }.toString()

    fun decodeCacheEntry(raw: String?): TrackEnrichment? {
        if (raw.isNullOrBlank()) return null
        return try {
            val o = JSONObject(raw)
            TrackEnrichment(
                fingerprint = o.optString("fingerprint", ""),
                title = o.optString("title", ""),
                artist = o.optString("artist", ""),
                album = o.optString("album", ""),
                artworkUrl = o.optString("artworkUrl", ""),
                provider = o.optString("provider", PROVIDER_NONE),
                updatedAt = o.optLong("updatedAt", 0L),
                negative = o.optBoolean("negative", false)
            )
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Servicio de enriquecimiento con caché local por fingerprint y artwork en disco.
 * Consulta iTunes Search, Deezer y MusicBrainz con timeouts cortos y fallback seguro;
 * nunca lanza excepciones hacia la reproducción.
 */
class TrackEnrichmentRepository(
    context: Context,
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    private val artworkDir: File = File(context.applicationContext.filesDir, ART_DIR),
    private val timeoutMs: Int = 3500,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    companion object {
        private const val TAG = "TrackEnrichment"
        const val PREFS_NAME = "dave_track_enrichment_prefs"
        const val ART_DIR = "enrichment_art"
        private const val KEY_CACHE_PREFIX = "cache_"
        private const val MAX_CACHE_ENTRIES = 400
    }

    fun cached(fingerprint: String): TrackEnrichment? =
        TrackEnrichmentLogic.decodeCacheEntry(prefs.getString(KEY_CACHE_PREFIX + fingerprint, null))

    fun cachedArtworkFile(fingerprint: String): File? {
        val file = File(artworkDir, "$fingerprint.jpg")
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    fun cachedArtworkUri(fingerprint: String): String? =
        cachedArtworkFile(fingerprint)?.let { "file://${it.absolutePath}" }

    private fun saveCache(entry: TrackEnrichment) {
        val editor = prefs.edit()
        editor.putString(KEY_CACHE_PREFIX + entry.fingerprint, TrackEnrichmentLogic.encodeCacheEntry(entry))
        trimCacheIfNeeded(editor)
        editor.apply()
    }

    private fun trimCacheIfNeeded(editor: SharedPreferences.Editor) {
        val all = prefs.all
        val entries = all.keys.filter { it.startsWith(KEY_CACHE_PREFIX) }
        if (entries.size <= MAX_CACHE_ENTRIES) return
        val sorted = entries.mapNotNull { key ->
            val value = TrackEnrichmentLogic.decodeCacheEntry(all[key] as? String)
            if (value != null) key to value.updatedAt else null
        }.sortedBy { it.second }
        val excess = entries.size - MAX_CACHE_ENTRIES
        sorted.take(excess).forEach { (key, _) -> editor.remove(key) }
    }

    private fun readJson(url: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "GET"
                setRequestProperty("User-Agent", "DaVE/7.4 (https://github.com/davidchaparro780-wq/D4ve)")
                setRequestProperty("Accept", "application/json")
            }
            if (connection.responseCode in 200..299) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else null
        } catch (e: Exception) {
            AppLog.d(TAG, "Proveedor de enriquecimiento no disponible (${e.javaClass.simpleName})")
            null
        } finally {
            try { connection?.disconnect() } catch (_: Throwable) {}
        }
    }

    private fun downloadArtwork(url: String, fingerprint: String): File? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "GET"
                setRequestProperty("User-Agent", "DaVE/7.4 (https://github.com/davidchaparro780-wq/D4ve)")
            }
            if (connection.responseCode !in 200..299) return null
            val bytes = connection.inputStream.use { it.readBytes() }
            if (bytes.size < 128 || bytes.size > 8 * 1024 * 1024) return null
            artworkDir.mkdirs()
            val target = File(artworkDir, "$fingerprint.jpg")
            target.writeBytes(bytes)
            target
        } catch (e: Exception) {
            AppLog.d(TAG, "No se pudo descargar artwork enriquecido (${e.javaClass.simpleName})")
            null
        } finally {
            try { connection?.disconnect() } catch (_: Throwable) {}
        }
    }

    private fun fetchCandidates(title: String, artist: String): List<EnrichmentCandidate> {
        val query = listOf(title, artist).joinToString(" ").trim()
        if (query.length < 2) return emptyList()
        val encoded = URLEncoder.encode(query, "UTF-8")
        val result = mutableListOf<EnrichmentCandidate>()

        // 1. iTunes Search API
        readJson("https://itunes.apple.com/search?term=$encoded&entity=song&limit=5")
            ?.let { result += TrackEnrichmentLogic.parseItunesResults(it) }

        // 2. Deezer API
        if (result.none { TrackEnrichmentLogic.score(it, title, artist) >= TrackEnrichmentLogic.MIN_MATCH_SCORE && it.artworkUrl.isNotBlank() }) {
            readJson("https://api.deezer.com/search?q=$encoded&limit=5")
                ?.let { result += TrackEnrichmentLogic.parseDeezerResults(it) }
        }

        // 3. MusicBrainz (fallback)
        if (result.none { TrackEnrichmentLogic.score(it, title, artist) >= TrackEnrichmentLogic.MIN_MATCH_SCORE && it.artworkUrl.isNotBlank() }) {
            val mb = URLEncoder.encode("recording:\"$title\" AND artist:\"$artist\"", "UTF-8")
            readJson("https://musicbrainz.org/ws/2/recording?query=$mb&fmt=json&limit=5")
                ?.let { result += TrackEnrichmentLogic.parseMusicBrainzResults(it) }
        }
        return result
    }

    /**
     * Enriquece una pista si procede. Devuelve la entrada cacheada (positiva o negativa)
     * o null si no hay red, está en Data Saver o no se encontró nada.
     */
    suspend fun enrich(
        title: String,
        artist: String,
        album: String = "",
        online: Boolean,
        dataSaver: Boolean,
        force: Boolean = false
    ): TrackEnrichment? = withContext(Dispatchers.IO) {
        val fp = TrackEnrichmentLogic.fingerprint(title, artist, album)
        val now = nowProvider()
        val existing = cached(fp)
        if (TrackEnrichmentLogic.isCacheFresh(existing, now) && !force) {
            return@withContext existing
        }
        if (existing != null && !existing.negative && cachedArtworkFile(fp) != null && !force) {
            return@withContext existing
        }
        if (!TrackEnrichmentLogic.allowNetwork(online, dataSaver, force)) {
            return@withContext if (existing != null && TrackEnrichmentLogic.isCacheFresh(existing, now)) existing else null
        }
        try {
            val candidates = fetchCandidates(title, artist)
            val best = TrackEnrichmentLogic.pickBest(candidates, title, artist)
            if (best == null) {
                val negative = TrackEnrichment(
                    fingerprint = fp,
                    title = title,
                    artist = artist,
                    album = album,
                    provider = TrackEnrichmentLogic.PROVIDER_NONE,
                    updatedAt = now,
                    negative = true
                )
                saveCache(negative)
                return@withContext negative
            }
            if (cachedArtworkFile(fp) == null) {
                downloadArtwork(best.artworkUrl, fp)
            }
            val entry = TrackEnrichment(
                fingerprint = fp,
                title = best.title,
                artist = best.artist,
                album = best.album.ifBlank { album },
                artworkUrl = cachedArtworkUri(fp) ?: best.artworkUrl,
                provider = best.provider,
                updatedAt = now,
                negative = false
            )
            saveCache(entry)
            entry
        } catch (e: Exception) {
            AppLog.w(TAG, "Enriquecimiento omitido de forma segura (${e.javaClass.simpleName})")
            existing
        }
    }

    fun clearCache() {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(KEY_CACHE_PREFIX) }.forEach { editor.remove(it) }
        editor.apply()
        try { artworkDir.listFiles()?.forEach { it.delete() } } catch (_: Exception) {}
    }
}
