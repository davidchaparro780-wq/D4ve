package com.auraplayer.data.repository

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.util.AppLog
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Cliente HTTP de Jamendo (música Creative Commons) extraído de GlobalSearchService.
 * Se comparte entre la búsqueda federada y la cadena de fallback de descargas.
 */
internal class JamendoSearchClient(
    private val clientId: String = "3dce8b55",
    private val logTag: String = "JamendoSearch"
) {
    fun search(query: String, isTrending: Boolean = false): List<OnlineTrack> {
        val list = mutableListOf<OnlineTrack>()
        if (!SourceChainConfig.isEnabled("Jamendo") || SourceChainConfig.isInCooldown("Jamendo")) return list
        var conn: HttpURLConnection? = null
        try {
            val urlStr = if (isTrending || query.isBlank()) {
                "https://api.jamendo.com/v3.0/tracks/?client_id=$clientId&format=json&limit=25&order=popularity_week&audioformat=mp32&include=musicinfo"
            } else {
                val encoded = URLEncoder.encode(query.trim(), "UTF-8")
                "https://api.jamendo.com/v3.0/tracks/?client_id=$clientId&format=json&limit=25&search=$encoded&order=popularity_total&audioformat=mp32&include=musicinfo"
            }

            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }

            if (conn.responseCode != 200) return list
            val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val results = root.optJSONArray("results") ?: return list

            for (i in 0 until results.length()) {
                val item = results.getJSONObject(i)
                val duration = item.optInt("duration", 0)
                if (duration < 30) continue

                val trackId = item.optString("id", "")
                val name = item.optString("name", "Canción").trim()
                val artist = item.optString("artist_name", "Artista").trim()
                val album = item.optString("album_name", "Álbum").trim()

                val audioUrl = item.optString("audio", "")
                    .ifBlank { item.optString("audiodownload", "") }

                val cover = item.optString("image", "")

                if (name.isNotBlank() && audioUrl.isNotBlank() &&
                    (isTrending || query.isBlank() || TrackMatchPolicy.isRelevantToQuery(name, artist, query))
                ) {
                    list.add(
                        OnlineTrack(
                            id = "jm_$trackId",
                            title = name,
                            artist = artist,
                            album = album,
                            durationSec = duration,
                            audioUrl = audioUrl,
                            coverUrl = cover,
                            format = "MP3",
                            bitrateKbps = 0,
                            license = "Creative Commons",
                            source = "Jamendo",
                            isDownloadable = true,
                            realSourceName = "jamendo",
                            rawTrackId = trackId,
                            streamUrl = audioUrl,
                            isPreview = false,
                            audioFormat = "mp3"
                        )
                    )
                }
            }
            if (list.isNotEmpty()) SourceChainConfig.recordSourceUsed("Jamendo")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(logTag, "Fallo al buscar en Jamendo la query=$query", e)
        } finally {
            conn?.disconnect()
        }
        return list
    }
}
