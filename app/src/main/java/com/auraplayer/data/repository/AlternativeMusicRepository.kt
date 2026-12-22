package com.auraplayer.data.repository

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class ArchiveDoc(
    val identifier: String,
    val title: String,
    val creator: String,
    val licenseUrl: String
)

data class ArchiveMp3Choice(
    val downloadUrl: String,
    val durationSec: Int,
    val fileName: String
)

/**
 * Repositorio de fuentes de música abiertas y documentadas (sin login, sin scraping):
 *  - Audius Public REST API v1 (https://api.audius.co/v1, app_name=DaVEPlayer)
 *  - Internet Archive Open Source Audio API (https://archive.org, collection:opensource_audio)
 */
class AlternativeMusicRepository {

    companion object {
        private const val TAG = "AlternativeMusicRepo"
        const val AUDIUS_BASE_URL = "https://api.audius.co/v1"
        const val AUDIUS_APP_NAME = "DaVEPlayer"
        const val ARCHIVE_SEARCH_URL = "https://archive.org/advancedsearch.php"
        const val USER_AGENT = "DaVEPlayer/6.6.1"

        fun getAudiusStreamUrl(trackId: String): String {
            val cleanId = trackId.removePrefix("au_").trim()
            val encodedId = URLEncoder.encode(cleanId, "UTF-8").replace("+", "%20")
            return "$AUDIUS_BASE_URL/tracks/$encodedId/stream?app_name=$AUDIUS_APP_NAME"
        }

        fun encodeArchivePath(fileName: String): String {
            return fileName.split("/").joinToString("/") { segment ->
                URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
            }
        }

        fun parseDurationSeconds(raw: String?): Int {
            if (raw.isNullOrBlank()) return 0
            val trimmed = raw.trim()
            if (trimmed.contains(":")) {
                val parts = trimmed.split(":").mapNotNull { it.toIntOrNull() }
                return when (parts.size) {
                    2 -> parts[0] * 60 + parts[1]
                    3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                    else -> 0
                }
            }
            return trimmed.toDoubleOrNull()?.toInt()?.coerceAtLeast(0) ?: 0
        }

        fun parseAudiusTracks(json: String, requireDownloadable: Boolean = false): List<OnlineTrack> {
            val list = mutableListOf<OnlineTrack>()
            val root = JSONObject(json)
            val data = root.optJSONArray("data") ?: return list

            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                if (item.optBoolean("is_stream_gated", false)) continue
                if (item.has("is_available") && !item.optBoolean("is_available", true)) continue

                val id = item.optString("id", "").trim()
                val title = item.optString("title", "").trim()
                val duration = item.optInt("duration", 0)
                if (id.isBlank() || title.isBlank() || duration < 15) continue

                val isDownloadable = item.optBoolean("is_downloadable", false)
                if (requireDownloadable && !isDownloadable) continue

                val artist = item.optJSONObject("user")?.optString("name", "")?.trim()
                    .takeUnless { it.isNullOrBlank() } ?: "Artista Audius"
                val genre = item.optString("genre", "").trim().ifBlank { "Audius" }
                val artworkObj = item.optJSONObject("artwork")
                val cover = artworkObj?.optString("480x480", "")?.ifBlank {
                    artworkObj.optString("1000x1000", "").ifBlank {
                        artworkObj.optString("150x150", "")
                    }
                } ?: ""

                list.add(
                    OnlineTrack(
                        id = "au_$id",
                        title = title,
                        artist = artist,
                        album = genre,
                        durationSec = duration,
                        audioUrl = getAudiusStreamUrl(id),
                        coverUrl = cover,
                        format = if (isDownloadable) "MP3" else "Stream MP3",
                        bitrateKbps = 0,
                        license = if (isDownloadable) "Audius (descarga libre)" else "Audius (solo streaming)",
                        source = "Audius",
                        isDownloadable = isDownloadable,
                        realSourceName = "audius",
                        rawTrackId = id,
                        streamUrl = getAudiusStreamUrl(id),
                        isPreview = false,
                        audioFormat = "mp3"
                    )
                )
            }
            return list
        }

        fun parseArchiveSearchDocs(json: String): List<ArchiveDoc> {
            val list = mutableListOf<ArchiveDoc>()
            val docs = JSONObject(json).optJSONObject("response")?.optJSONArray("docs") ?: return list

            for (i in 0 until docs.length()) {
                val obj = docs.optJSONObject(i) ?: continue
                val identifier = obj.optString("identifier", "").trim()
                if (identifier.isBlank()) continue
                val rawTitle = obj.opt("title")
                val title = when (rawTitle) {
                    is org.json.JSONArray -> rawTitle.optString(0, identifier)
                    else -> obj.optString("title", identifier)
                }.trim().ifBlank { identifier }
                val rawCreator = obj.opt("creator")
                val creator = when (rawCreator) {
                    is org.json.JSONArray -> rawCreator.optString(0, "Internet Archive")
                    else -> obj.optString("creator", "Internet Archive")
                }.trim().ifBlank { "Internet Archive" }
                val licenseUrl = obj.optString("licenseurl", "").trim()
                list.add(ArchiveDoc(identifier, title, creator, licenseUrl))
            }
            return list
        }

        fun pickOpenArchiveMp3(metadataJson: String, identifier: String): ArchiveMp3Choice? {
            val root = JSONObject(metadataJson)
            val meta = root.optJSONObject("metadata")
            if (meta?.optString("access-restricted-item", "false").equals("true", ignoreCase = true)) {
                return null
            }
            val files = root.optJSONArray("files") ?: return null
            var fallback: ArchiveMp3Choice? = null
            for (i in 0 until files.length()) {
                val file = files.optJSONObject(i) ?: continue
                if (file.optString("private", "false").equals("true", ignoreCase = true)) continue
                val name = file.optString("name", "").trim()
                if (!name.lowercase().endsWith(".mp3")) continue
                val duration = parseDurationSeconds(file.optString("length", ""))
                val url = "https://archive.org/download/$identifier/${encodeArchivePath(name)}"
                val choice = ArchiveMp3Choice(url, duration, name)
                val source = file.optString("source", "")
                if (source.equals("original", ignoreCase = true) && (duration == 0 || duration >= 30)) {
                    return choice
                }
                if (fallback == null && (duration == 0 || duration >= 30)) {
                    fallback = choice
                }
            }
            return fallback
        }
    }

    suspend fun searchAudius(
        query: String,
        limit: Int = 20,
        requireDownloadable: Boolean = false
    ): List<OnlineTrack> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        if (!SourceChainConfig.isEnabled("Audius") || SourceChainConfig.isInCooldown("Audius")) return@withContext emptyList()
        var conn: HttpURLConnection? = null
        try {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val url = "$AUDIUS_BASE_URL/tracks/search?query=$encoded&app_name=$AUDIUS_APP_NAME"
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 4000
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode == 200) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val parsed = parseAudiusTracks(body, requireDownloadable)
                    .filter { TrackMatchPolicy.isRelevantToQuery(it.title, it.artist, trimmed) }
                    .take(limit)
                if (parsed.isNotEmpty()) SourceChainConfig.recordSourceUsed("Audius")
                return@withContext parsed
            }
            AppLog.w(TAG, "Audius search respondió HTTP ${conn.responseCode} para query=$trimmed")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo en búsqueda Audius para query=$trimmed: ${e.message}")
        } finally {
            conn?.disconnect()
        }
        emptyList()
    }

    suspend fun getTrendingAudius(genre: String = "", limit: Int = 20): List<OnlineTrack> = withContext(Dispatchers.IO) {
        if (!SourceChainConfig.isEnabled("Audius") || SourceChainConfig.isInCooldown("Audius")) return@withContext emptyList()
        var conn: HttpURLConnection? = null
        try {
            val genreParam = if (genre.isNotBlank() && !genre.equals("Trending", true) && !genre.equals("Todas", true)) {
                "&genre=${URLEncoder.encode(genre.trim(), "UTF-8")}"
            } else ""
            val url = "$AUDIUS_BASE_URL/tracks/trending?app_name=$AUDIUS_APP_NAME$genreParam"
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 4000
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode == 200) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val parsed = parseAudiusTracks(body).take(limit)
                if (parsed.isNotEmpty()) SourceChainConfig.recordSourceUsed("Audius")
                return@withContext parsed
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo en trending Audius: ${e.message}")
        } finally {
            conn?.disconnect()
        }
        emptyList()
    }

    suspend fun searchArchive(query: String, limit: Int = 6): List<OnlineTrack> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        if (!SourceChainConfig.isEnabled("Archive") || SourceChainConfig.isInCooldown("Archive")) return@withContext emptyList()
        val results = mutableListOf<OnlineTrack>()
        var searchConn: HttpURLConnection? = null
        try {
            val safeQuery = trimmed.replace("\"", " ")
            val lucene = "mediatype:audio AND collection:opensource_audio AND format:\"VBR MP3\" AND NOT access-restricted-item:true AND ($safeQuery)"
            val encodedQ = URLEncoder.encode(lucene, "UTF-8")
            val searchUrl = "$ARCHIVE_SEARCH_URL?q=$encodedQ&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=licenseurl&rows=${limit.coerceIn(1, 10)}&output=json"
            searchConn = (URL(searchUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 4000
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            if (searchConn.responseCode != 200) return@withContext emptyList()
            val body = searchConn.inputStream.bufferedReader().use { it.readText() }
            val docs = parseArchiveSearchDocs(body)
            searchConn.disconnect()
            searchConn = null

            for (doc in docs.take(limit.coerceIn(1, 6))) {
                if (!TrackMatchPolicy.isRelevantToQuery(doc.title, doc.creator, trimmed)) continue
                var metaConn: HttpURLConnection? = null
                try {
                    val metaUrl = "https://archive.org/metadata/${doc.identifier}"
                    metaConn = (URL(metaUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 2500
                        readTimeout = 3000
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", USER_AGENT)
                    }
                    if (metaConn.responseCode != 200) continue
                    val metaBody = metaConn.inputStream.bufferedReader().use { it.readText() }
                    val chosen = pickOpenArchiveMp3(metaBody, doc.identifier) ?: continue
                    val licenseLabel = if (doc.licenseUrl.contains("creativecommons", true)) "Creative Commons" else "Open Source Audio"
                    results.add(
                        OnlineTrack(
                            id = "ia_${doc.identifier}",
                            title = doc.title,
                            artist = doc.creator,
                            album = "Internet Archive",
                            durationSec = chosen.durationSec,
                            audioUrl = chosen.downloadUrl,
                            coverUrl = "https://archive.org/services/img/${doc.identifier}",
                            format = "MP3 Libre",
                            bitrateKbps = 192,
                            license = licenseLabel,
                            source = "Archive",
                            isDownloadable = true,
                            realSourceName = "archive",
                            rawTrackId = doc.identifier,
                            streamUrl = chosen.downloadUrl,
                            isPreview = false,
                            audioFormat = "mp3"
                        )
                    )
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLog.d(TAG, "No se pudo leer metadata Archive ${doc.identifier}: ${e.message}")
                } finally {
                    metaConn?.disconnect()
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo en búsqueda Internet Archive para query=$trimmed: ${e.message}")
        } finally {
            searchConn?.disconnect()
        }
        if (results.isNotEmpty()) SourceChainConfig.recordSourceUsed("Archive")
        results
    }

    /**
     * Busca una pista alternativa completa en fuentes abiertas y documentadas.
     * Si requireDownloadable=true, solo devuelve pistas cuya licencia/API permite descarga.
     */
    suspend fun searchAndResolveFullTrack(
        artist: String,
        title: String,
        requireDownloadable: Boolean = false
    ): OnlineTrack? = withContext(Dispatchers.IO) {
        val query = "$artist $title".trim()
        if (query.isBlank()) return@withContext null

        val audiusMatch = searchAudius(query, limit = 5, requireDownloadable = requireDownloadable)
            .firstOrNull { TrackMatchPolicy.matches(it.title, it.artist, title, artist) }
        if (audiusMatch != null) return@withContext audiusMatch

        searchArchive(query, limit = 5)
            .firstOrNull { TrackMatchPolicy.matches(it.title, it.artist, title, artist) }
    }
}
