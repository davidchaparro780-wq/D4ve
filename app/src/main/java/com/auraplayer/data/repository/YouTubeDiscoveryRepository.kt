package com.auraplayer.data.repository

import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Playlist curada de YouTube para descubrir música sin necesidad de escribir una búsqueda.
 * Los IDs provienen de las listas que usaba YT3 (global, populares, pop, K-pop y países).
 */
data class CuratedYouTubePlaylist(
    val key: String,
    val title: String,
    val subtitle: String,
    val playlistId: String
) {
    val url: String get() = "https://www.youtube.com/playlist?list=$playlistId"
}

/**
 * Lógica pura (sin Android) para sugerencias de búsqueda de YouTube y catálogo de playlists.
 * Se mantiene separada para poder probarla en JVM sin red.
 */
object YouTubeDiscoveryLogic {
    private const val TAG = "YouTubeDiscovery"
    const val SUGGESTIONS_ENDPOINT = "https://suggestqueries.google.com/complete/search"
    const val MAX_SUGGESTIONS = 8

    /** Playlists base usadas por YT3 para tendencias globales. */
    val BASE_PLAYLISTS: List<CuratedYouTubePlaylist> = listOf(
        CuratedYouTubePlaylist(
            key = "global_popular",
            title = "TOP GLOBAL",
            subtitle = "Músicas populares",
            playlistId = "PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI"
        ),
        CuratedYouTubePlaylist(
            key = "weekly_recent",
            title = "POPULARES / RECIENTES",
            subtitle = "Éxitos de la semana",
            playlistId = "PLFgquLnL59alW3xmYiWRaoz0oM3H17Lth"
        ),
        CuratedYouTubePlaylist(
            key = "top_pop",
            title = "TOP POP",
            subtitle = "Mejores canciones pop",
            playlistId = "PLDIoUOhQQPlXr63I_vwF9GD8sAKh77dWU"
        ),
        CuratedYouTubePlaylist(
            key = "top_kpop",
            title = "TOP K-POP",
            subtitle = "Mejores canciones K-Pop",
            playlistId = "PL4fGSI1pDJn6jXS_Tv_N9B8Z0HTRVJE0m"
        )
    )

    /** Playlists regionales presentes en YT3 (clave = código ISO de país en minúsculas). */
    val COUNTRY_PLAYLISTS: Map<String, CuratedYouTubePlaylist> = mapOf(
        "es" to CuratedYouTubePlaylist(
            key = "country_es",
            title = "TOP ESPAÑA",
            subtitle = "Popular en España",
            playlistId = "PLFgquLnL59anUbTCum31nHshzm-3pAMP-"
        ),
        "mx" to CuratedYouTubePlaylist(
            key = "country_mx",
            title = "TOP MÉXICO",
            subtitle = "Popular en México",
            playlistId = "PL4fGSI1pDJn5cDciLg1q9tabl7gzBZWOp"
        ),
        "pt" to CuratedYouTubePlaylist(
            key = "country_pt",
            title = "TOP BRASIL",
            subtitle = "Popular en Brasil",
            playlistId = "PL4fGSI1pDJn6G_VdIB6wxGYzuai0iA1hC"
        ),
        "tr" to CuratedYouTubePlaylist(
            key = "country_tr",
            title = "TOP TURQUÍA",
            subtitle = "Popular en Turquía",
            playlistId = "PLFgquLnL59an-05S-d-D1md6qdfjC0GOO"
        )
    )

    /**
     * Catálogo de playlists para descubrir música: las base + la regional del país
     * indicado (si existe y no está duplicada).
     */
    fun curatedPlaylists(countryCode: String? = Locale.getDefault().country): List<CuratedYouTubePlaylist> {
        val code = countryCode?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val country = COUNTRY_PLAYLISTS[code] ?: return BASE_PLAYLISTS
        if (BASE_PLAYLISTS.any { it.playlistId == country.playlistId }) return BASE_PLAYLISTS
        return BASE_PLAYLISTS + country
    }

    /** URL del autocompletado de YouTube (mismo endpoint que usaba YT3, forzado a HTTPS). */
    fun buildSuggestionsUrl(query: String, language: String = "es"): String {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val hl = URLEncoder.encode(language.trim().lowercase(Locale.ROOT).ifBlank { "es" }, "UTF-8")
        return "$SUGGESTIONS_ENDPOINT?client=firefox&ds=yt&hl=$hl&q=$q"
    }

    /** Parsea la respuesta JSON de Google Suggest: `["consulta", ["sugerencia 1", ...]]`. */
    fun parseSuggestions(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val root = JSONArray(raw)
            val items = root.optJSONArray(1) ?: return emptyList()
            buildList {
                for (i in 0 until items.length()) {
                    val suggestion = items.optString(i).trim()
                    if (suggestion.isNotEmpty() && suggestion !in this) add(suggestion)
                    if (size >= MAX_SUGGESTIONS) break
                }
            }
        } catch (e: Exception) {
            AppLog.d(TAG, "Respuesta de sugerencias inválida (${e.javaClass.simpleName})")
            emptyList()
        }
    }
}

/**
 * Cliente de descubrimiento de YouTube: autocompletado de búsqueda y catálogo de playlists.
 * Las playlists se resuelven con [GlobalSearchService.loadCuratedYouTubePlaylist] /
 * [YouTubeMusicRepository.extractPlaylist] para reutilizar InnerTube/NewPipe/Invidious.
 */
class YouTubeDiscoveryRepository(
    private val fetchText: (String) -> String? = ::youtubeDiscoveryHttpGet
) {
    suspend fun suggestions(
        query: String,
        language: String = Locale.getDefault().language.ifBlank { "es" }
    ): List<String> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        val url = YouTubeDiscoveryLogic.buildSuggestionsUrl(q, language)
        val raw = try {
            fetchText(url)
        } catch (e: Exception) {
            AppLog.d(TAG, "No se pudieron obtener sugerencias de YouTube (${e.javaClass.simpleName})")
            null
        }
        YouTubeDiscoveryLogic.parseSuggestions(raw)
    }

    fun curatedPlaylists(countryCode: String? = Locale.getDefault().country): List<CuratedYouTubePlaylist> =
        YouTubeDiscoveryLogic.curatedPlaylists(countryCode)

    companion object {
        private const val TAG = "YouTubeDiscovery"
    }
}

private const val YOUTUBE_DISCOVERY_CONNECT_TIMEOUT_MS = 2500
private const val YOUTUBE_DISCOVERY_READ_TIMEOUT_MS = 3000
private const val YOUTUBE_DISCOVERY_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

private fun youtubeDiscoveryHttpGet(url: String): String? {
    var connection: HttpURLConnection? = null
    return try {
        connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = YOUTUBE_DISCOVERY_CONNECT_TIMEOUT_MS
            readTimeout = YOUTUBE_DISCOVERY_READ_TIMEOUT_MS
            requestMethod = "GET"
            setRequestProperty("User-Agent", YOUTUBE_DISCOVERY_USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        if (connection.responseCode !in 200..299) return null
        connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        try { connection?.disconnect() } catch (_: Throwable) {}
    }
}
