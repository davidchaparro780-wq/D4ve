package com.auraplayer.data.repository

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Repositorio oficial de Deezer (previews de 30s sin autenticación) como último respaldo
 * en la cadena de fuentes cuando las fuentes completas no devuelven coincidencias.
 */
class DeezerFallbackRepository {

    companion object {
        private const val TAG = "DeezerFallbackRepo"
        const val API_BASE = "https://api.deezer.com"
        const val USER_AGENT = "DaVEPlayer/6.6.1"
    }

    @Volatile
    var lastError: String? = null
        private set

    suspend fun searchTracks(query: String, limit: Int = 20): List<OnlineTrack> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        if (!SourceChainConfig.isEnabled("Deezer") || SourceChainConfig.isInCooldown("Deezer")) {
            return@withContext emptyList()
        }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val requestLimit = (limit * 2).coerceIn(1, 25)
        fetchList("$API_BASE/search?q=$encoded&limit=$requestLimit", isChart = false, queryFilter = trimmed)
    }

    suspend fun getCharts(limit: Int = 25): List<OnlineTrack> = withContext(Dispatchers.IO) {
        if (!SourceChainConfig.isEnabled("Deezer") || SourceChainConfig.isInCooldown("Deezer")) {
            return@withContext emptyList()
        }
        fetchList("$API_BASE/chart/0/tracks?limit=${limit.coerceIn(1, 30)}", isChart = true)
    }

    fun fetchFreshPreview(artist: String, title: String): String? {
        if (!SourceChainConfig.isEnabled("Deezer") || SourceChainConfig.isInCooldown("Deezer")) return null
        var conn: HttpURLConnection? = null
        return try {
            val encoded = URLEncoder.encode("$artist $title".trim(), "UTF-8")
            conn = (URL("$API_BASE/search?q=$encoded&limit=5").openConnection() as HttpURLConnection).apply {
                connectTimeout = 2800
                readTimeout = 3000
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (conn.responseCode == 200) {
                val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val data = root.optJSONArray("data")
                var matchedPreview: String? = null
                if (data != null) {
                    for (i in 0 until data.length()) {
                        val item = data.optJSONObject(i) ?: continue
                        val itemTitle = item.optString("title", "").trim()
                        val itemArtist = item.optJSONObject("artist")?.optString("name", "")?.trim().orEmpty()
                        // Nunca sustituir la pista por el preview de un resultado distinto.
                        if (!TrackMatchPolicy.matches(itemTitle, itemArtist, title, artist)) continue
                        val preview = item.optString("preview", "").trim()
                        if (preview.isNotBlank()) {
                            matchedPreview = preview
                            break
                        }
                    }
                }
                if (matchedPreview != null) {
                    SourceChainConfig.recordSourceUsed("Deezer")
                    matchedPreview
                } else null
            } else {
                if (conn.responseCode == 429 || conn.responseCode == 403) {
                    SourceChainConfig.setCooldown("Deezer", YouTubeMusicRepository.parseRetryAfterMs(conn.getHeaderField("Retry-After")), "HTTP ${conn.responseCode}")
                }
                null
            }
        } catch (e: Exception) {
            runCatching { AppLog.w(TAG, "Fallo obteniendo preview Deezer: ${e.message}") }
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchList(urlStr: String, isChart: Boolean, queryFilter: String? = null): List<OnlineTrack> {
        val list = mutableListOf<OnlineTrack>()
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2800
                readTimeout = 3000
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val code = conn.responseCode
            if (code == 429 || code == 403) {
                SourceChainConfig.setCooldown("Deezer", YouTubeMusicRepository.parseRetryAfterMs(conn.getHeaderField("Retry-After")), "HTTP $code")
                lastError = "Deezer limitó temporalmente las solicitudes (HTTP $code)."
                return list
            }
            if (code != 200) {
                lastError = "Deezer respondió HTTP $code."
                return list
            }
            val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val data = root.optJSONArray("data") ?: return list
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val id = item.optLong("id")
                val title = item.optString("title", "Canción").trim()
                val artist = item.optJSONObject("artist")?.optString("name", "Artista")?.trim() ?: "Artista"
                val albumObj = item.optJSONObject("album")
                val album = albumObj?.optString("title", "Álbum")?.trim() ?: "Álbum"
                val duration = item.optInt("duration", 0)
                val preview = item.optString("preview", "")
                val cover = albumObj?.optString("cover_big", "")?.ifBlank { albumObj.optString("cover_medium", "") } ?: ""
                if (title.isNotBlank() && preview.isNotBlank() &&
                    (queryFilter.isNullOrBlank() || TrackMatchPolicy.isRelevantToQuery(title, artist, queryFilter))
                ) {
                    list.add(
                        OnlineTrack(
                            id = if (isChart) "dz_chart_$id" else "dz_$id",
                            title = title,
                            artist = artist,
                            album = album,
                            durationSec = duration,
                            audioUrl = preview,
                            coverUrl = cover,
                            format = "Preview 30s",
                            bitrateKbps = 128,
                            license = if (isChart) "Top Chart (Preview)" else "Deezer Preview 30s",
                            source = "Deezer",
                            isDownloadable = false,
                            realSourceName = "deezer-preview",
                            rawTrackId = id.toString(),
                            streamUrl = preview,
                            isPreview = true,
                            audioFormat = "mp3"
                        )
                    )
                }
            }
            if (list.isNotEmpty()) {
                lastError = null
                SourceChainConfig.recordSourceUsed("Deezer")
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            lastError = "No se pudo conectar con Deezer."
            runCatching { AppLog.w(TAG, "Fallo Deezer: ${e.message}") }
        } finally {
            conn?.disconnect()
        }
        return list
    }
}
