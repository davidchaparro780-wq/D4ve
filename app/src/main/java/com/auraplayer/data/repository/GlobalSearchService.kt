package com.auraplayer.data.repository

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Proveedores de búsqueda inyectables para pruebas unitarias sin red. */
internal data class SearchProviders(
    val youtube: suspend (String) -> List<OnlineTrack> = { emptyList() },
    val audius: suspend (String) -> List<OnlineTrack> = { emptyList() },
    val archive: suspend (String) -> List<OnlineTrack> = { emptyList() },
    val jamendo: suspend (String, Boolean) -> List<OnlineTrack> = { _, _ -> emptyList() },
    val soulseek: suspend (String) -> List<OnlineTrack> = { emptyList() },
    val ccMixter: suspend (String) -> List<OnlineTrack> = { emptyList() },
    val ccMixterTrending: suspend (String) -> List<OnlineTrack> = { emptyList() },
    val deezer: suspend (String) -> List<OnlineTrack> = { emptyList() },
    val deezerCharts: suspend () -> List<OnlineTrack> = { emptyList() },
    val deezerPreview: (String, String) -> String? = { _, _ -> null },
    val sourceError: (String) -> String? = { null },
    val youtubeBlockReason: () -> String? = { null },
    val youtubeSuggestions: suspend (String) -> List<String> = { emptyList() },
    val youtubeCuratedPlaylist: suspend (String) -> List<OnlineTrack> = { emptyList() }
)

class GlobalSearchService private constructor(
    @Suppress("unused") private val spotifyService: SpotifyMetadataService?,
    private val youtubeRepo: YouTubeMusicRepository?,
    private val soulseekRepo: SoulseekRepository?,
    private val altRepo: AlternativeMusicRepository?,
    private val ccMixterRepo: CcMixterRepository?,
    private val deezerRepo: DeezerFallbackRepository?,
    private val overrideProviders: SearchProviders?
) {

    constructor(
        spotifyService: SpotifyMetadataService = SpotifyMetadataService(),
        youtubeRepo: YouTubeMusicRepository = YouTubeMusicRepository(),
        soulseekRepo: SoulseekRepository = SoulseekRepository.getInstance(),
        altRepo: AlternativeMusicRepository = AlternativeMusicRepository(),
        ccMixterRepo: CcMixterRepository = CcMixterRepository(),
        deezerRepo: DeezerFallbackRepository = DeezerFallbackRepository()
    ) : this(spotifyService, youtubeRepo, soulseekRepo, altRepo, ccMixterRepo, deezerRepo, null)

    internal constructor(providers: SearchProviders) : this(null, null, null, null, null, null, providers)

    private val jamendoClient = JamendoSearchClient()
    private val youtubeDiscoveryRepo = YouTubeDiscoveryRepository()
    private val tag = "GlobalSearch"
    private val trendingCache = java.util.concurrent.ConcurrentHashMap<String, List<OnlineTrack>>()

    /**
     * Sugerencias de búsqueda de YouTube (autocompletado Google Suggest).
     * Respeta el interruptor global de la fuente YouTube; no requiere red de anuncios ni backend propio.
     */
    suspend fun getYouTubeSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2 || !SourceChainConfig.isEnabled("YouTube")) return@withContext emptyList()
        val providers = overrideProviders
        if (providers != null) {
            providers.youtubeSuggestions(q)
        } else {
            youtubeDiscoveryRepo.suggestions(q)
        }
    }

    /** Playlists curadas de YouTube (globales + país del dispositivo) para descubrir música. */
    fun getCuratedYouTubePlaylists(countryCode: String = Locale.getDefault().country): List<CuratedYouTubePlaylist> =
        youtubeDiscoveryRepo.curatedPlaylists(countryCode)

    /**
     * Carga las pistas de una playlist curada reutilizando la cadena InnerTube -> NewPipe -> Invidious.
     */
    suspend fun loadCuratedYouTubePlaylist(playlistId: String): List<OnlineTrack> = withContext(Dispatchers.IO) {
        val cleanId = playlistId.trim()
        if (cleanId.isBlank() || !SourceChainConfig.isEnabled("YouTube")) return@withContext emptyList()
        val tracks = overrideProviders?.youtubeCuratedPlaylist?.invoke(cleanId)
            ?: youtubeRepo?.extractPlaylist(cleanId)
            ?: emptyList()
        if (tracks.isNotEmpty()) {
            SourceChainConfig.recordSourceUsed("YouTube")
        }
        tracks
    }

    private suspend fun searchYouTubeSource(query: String): List<OnlineTrack> =
        overrideProviders?.youtube?.invoke(query) ?: youtubeRepo?.searchYouTube(query) ?: emptyList()

    private suspend fun searchAudiusSource(query: String): List<OnlineTrack> =
        overrideProviders?.audius?.invoke(query) ?: altRepo?.searchAudius(query, limit = 15) ?: emptyList()

    private suspend fun searchArchiveSource(query: String): List<OnlineTrack> =
        overrideProviders?.archive?.invoke(query) ?: altRepo?.searchArchive(query, limit = 5) ?: emptyList()

    private suspend fun searchJamendoSource(query: String, isTrending: Boolean): List<OnlineTrack> =
        overrideProviders?.jamendo?.invoke(query, isTrending) ?: jamendoClient.search(query, isTrending)

    private suspend fun searchSoulseekSource(query: String): List<OnlineTrack> =
        overrideProviders?.soulseek?.invoke(query) ?: soulseekRepo?.search(query) ?: emptyList()

    private suspend fun searchCcMixterSource(query: String): List<OnlineTrack> =
        overrideProviders?.ccMixter?.invoke(query) ?: ccMixterRepo?.searchTracks(query) ?: emptyList()

    private suspend fun searchCcMixterTrending(genre: String): List<OnlineTrack> =
        overrideProviders?.ccMixterTrending?.invoke(genre) ?: ccMixterRepo?.getTrending(genre) ?: emptyList()

    private suspend fun searchDeezerSource(query: String): List<OnlineTrack> =
        overrideProviders?.deezer?.invoke(query) ?: deezerRepo?.searchTracks(query) ?: emptyList()

    private suspend fun searchDeezerChartsSource(): List<OnlineTrack> =
        overrideProviders?.deezerCharts?.invoke() ?: deezerRepo?.getCharts(30) ?: emptyList()

    private fun deezerPreviewSource(artist: String, title: String): String? =
        overrideProviders?.deezerPreview?.invoke(artist, title) ?: deezerRepo?.fetchFreshPreview(artist, title)

    private fun sourceErrorFor(source: String): String? =
        overrideProviders?.sourceError?.invoke(source) ?: when (source) {
            "ccMixter" -> ccMixterRepo?.lastError
            "Deezer" -> deezerRepo?.lastError
            else -> null
        }

    private fun youtubeBlockReason(): String? =
        overrideProviders?.youtubeBlockReason?.invoke() ?: youtubeRepo?.lastBlockReason

    private fun ensureSourceEnabled(selectedSource: String) {
        if (selectedSource == "Todas") return
        if (!SourceChainConfig.isEnabled(selectedSource)) {
            throw java.io.IOException("La fuente $selectedSource está desactivada desde el Panel del Creador.")
        }
    }

    suspend fun searchOrExtract(input: String, selectedSource: String = "Todas"): List<OnlineTrack> = withContext(Dispatchers.IO) {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        ensureSourceEnabled(selectedSource)
        if (selectedSource == "Soulseek") {
            if (!SourceChainConfig.isEnabled("Soulseek")) throw java.io.IOException("La fuente Soulseek está desactivada desde el Panel del Creador.")
            return@withContext searchSoulseekSource(trimmed)
        }
        if (selectedSource == "Audius") {
            return@withContext SourceChainConfig.dedupeAndRank(searchAudiusSource(trimmed), trimmed)
        }
        if (selectedSource == "Archive") {
            return@withContext SourceChainConfig.dedupeAndRank(searchArchiveSource(trimmed), trimmed)
        }
        if (selectedSource == "ccMixter") return@withContext searchFederated(trimmed, selectedSource)
        val extractedLink = SearchLinkParser.firstUrl(trimmed)
        if (extractedLink != null) return@withContext extractFromUrl(extractedLink)
        searchFederated(trimmed, selectedSource)
    }

    suspend fun getTrending(genre: String = "Trending", selectedSource: String = "Todas"): List<OnlineTrack> = withContext(Dispatchers.IO) {
        if (selectedSource == "Soulseek") return@withContext emptyList()
        val trendingQuery = if (genre.isBlank() || genre.equals("Trending", true) || genre.equals("Todas", true)) "" else genre
        if (selectedSource == "Audius") {
            if (!SourceChainConfig.isEnabled("Audius")) return@withContext emptyList()
            val audiusTrending = overrideProviders?.audius?.invoke(genre) ?: altRepo?.getTrendingAudius(genre) ?: emptyList()
            return@withContext if (audiusTrending.isNotEmpty()) SourceChainConfig.dedupeAndRank(audiusTrending, "") else getRealFallbackCatalog()
        }
        if (selectedSource == "Archive") {
            if (!SourceChainConfig.isEnabled("Archive")) return@withContext emptyList()
            val archiveQuery = if (trendingQuery.isBlank()) "ambient OR electronic" else trendingQuery
            val archiveTrending = overrideProviders?.archive?.invoke(archiveQuery) ?: altRepo?.searchArchive(archiveQuery, limit = 6) ?: emptyList()
            return@withContext if (archiveTrending.isNotEmpty()) SourceChainConfig.dedupeAndRank(archiveTrending, "") else getRealFallbackCatalog()
        }
        if (selectedSource == "ccMixter") {
            if (!SourceChainConfig.isEnabled("ccMixter")) return@withContext emptyList()
            val ccTrending = withTimeoutOrNull(3000) { searchCcMixterTrending(genre) } ?: emptyList()
            return@withContext if (ccTrending.isNotEmpty()) SourceChainConfig.dedupeAndRank(ccTrending, trendingQuery) else getRealFallbackCatalog()
        }
        val cacheKey = "${genre.lowercase().trim()}_$selectedSource"
        trendingCache[cacheKey]?.let { cached ->
            if (cached.isNotEmpty()) return@withContext cached
        }

        val list = mutableListOf<OnlineTrack>()
        val isTikTok = genre.equals("TikTok", ignoreCase = true) || genre.contains("tiktok", ignoreCase = true)
        val youtubeCooldown = SourceChainConfig.isYouTubeSearchCoolingDown()

        try {
            coroutineScope {
                val deezerDeferred = async {
                    if (!SourceChainConfig.isEnabled("Deezer") || (selectedSource != "Todas" && selectedSource != "Deezer")) {
                        return@async emptyList<OnlineTrack>()
                    }
                    withTimeoutOrNull(3500) {
                        when {
                            isTikTok -> {
                                val viral = searchDeezerSource("tiktok viral 2025")
                                if (viral.isNotEmpty()) viral else searchDeezerSource("tiktok hits")
                            }
                            trendingQuery.isBlank() -> searchDeezerChartsSource()
                            else -> searchDeezerSource(trendingQuery)
                        }
                    } ?: emptyList()
                }

                val jamendoDeferred = async {
                    if (!isTikTok && SourceChainConfig.isEnabled("Jamendo") && (selectedSource == "Todas" || selectedSource == "Jamendo")) {
                        withTimeoutOrNull(3000) {
                            searchJamendoSource(trendingQuery, isTrending = true)
                        } ?: emptyList()
                    } else {
                        emptyList()
                    }
                }

                val audiusDeferred = async {
                    if (!isTikTok && SourceChainConfig.isEnabled("Audius") && (selectedSource == "Todas" || selectedSource == "Audius")) {
                        withTimeoutOrNull(3500) {
                            overrideProviders?.audius?.invoke(trendingQuery) ?: altRepo?.getTrendingAudius(trendingQuery, limit = 15) ?: emptyList()
                        } ?: emptyList()
                    } else {
                        emptyList()
                    }
                }

                val ccMixterDeferred = async {
                    if (!isTikTok && SourceChainConfig.isEnabled("ccMixter") &&
                        !SourceChainConfig.isInCooldown("ccMixter") &&
                        (selectedSource == "Todas" || selectedSource == "ccMixter")
                    ) {
                        withTimeoutOrNull(3000) { searchCcMixterTrending(genre) } ?: emptyList()
                    } else {
                        emptyList()
                    }
                }

                if (youtubeCooldown) {
                    AppLog.d(tag, "YouTube en pausa por cooldown; tendencias usan fuentes abiertas")
                }

                val deezerTracks = deezerDeferred.await()
                val audiusTracks = audiusDeferred.await()
                val jamendoTracks = jamendoDeferred.await()
                val ccMixterTracks = ccMixterDeferred.await()

                list.addAll(deezerTracks)
                list.addAll(audiusTracks)
                list.addAll(jamendoTracks)
                list.addAll(ccMixterTracks)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(tag, "Fallo en charts en vivo, se usa catálogo local", e)
        }

        if (list.isEmpty()) {
            list.addAll(getRealFallbackCatalog())
        }

        val result = SourceChainConfig.dedupeAndRank(list, trendingQuery)
        if (result.isNotEmpty()) {
            trendingCache[cacheKey] = result
        }
        result
    }

    fun fetchFreshDeezerPreview(artist: String, title: String): String? {
        return try {
            deezerPreviewSource(artist, title)
        } catch (e: Exception) {
            AppLog.w(tag, "Fallo al obtener preview fresco de Deezer", e)
            null
        }
    }

    suspend fun resolveValidAudioUrl(track: OnlineTrack): String = withContext(Dispatchers.IO) {
        // Audius and Internet Archive provide direct official stream URLs
        if (track.audioUrl.contains("api.audius.co", ignoreCase = true)) {
            return@withContext track.audioUrl
        }
        if (track.id.startsWith("au_")) {
            return@withContext AlternativeMusicRepository.getAudiusStreamUrl(track.id)
        }
        if (track.id.startsWith("ia_") || track.audioUrl.contains("archive.org/download/", ignoreCase = true)) {
            return@withContext track.audioUrl
        }
        if (CcMixterRepository.isCcMixterUrl(track.audioUrl) || track.id.startsWith("cc_")) {
            SourceChainConfig.recordSourceUsed("ccMixter")
            return@withContext track.audioUrl
        }
        // If already a direct audio stream URL, return immediately
        if (track.audioUrl.contains("googlevideo.com", ignoreCase = true)) {
            AppLog.d(tag, "resolveValidAudioUrl: ya es stream directo de googlevideo")
            return@withContext track.audioUrl
        }

        if (track.source == "YouTube" || track.id.startsWith("yt_") || track.license == "YouTube" || track.audioUrl.contains("youtube.com") || track.audioUrl.contains("youtu.be")) {
            val videoId = when {
                track.id.startsWith("yt_") -> track.id.removePrefix("yt_")
                track.audioUrl.contains("v=") -> track.audioUrl.substringAfter("v=").substringBefore("&").substringBefore("#")
                track.audioUrl.contains("youtu.be/") -> track.audioUrl.substringAfter("youtu.be/").substringBefore("?").substringBefore("#")
                track.audioUrl.contains("/shorts/") -> track.audioUrl.substringAfter("/shorts/").substringBefore("?").substringBefore("#")
                else -> ""
            }
            if (videoId.isNotBlank()) {
                AppLog.d(tag, "resolveValidAudioUrl: resolviendo stream de YouTube videoId=$videoId")
                val streamUrl = youtubeRepo?.resolveAudioStream(videoId)
                if (!streamUrl.isNullOrBlank()) {
                    SourceChainConfig.recordSourceUsed("YouTube")
                    AppLog.d(tag, "resolveValidAudioUrl: URL de stream directo obtenida")
                    return@withContext streamUrl
                }
                AppLog.w(tag, "resolveValidAudioUrl: YouTube no disponible para videoId=$videoId, buscando alternativa abierta")
                val openTrack = altRepo?.searchAndResolveFullTrack(track.artist, track.title, requireDownloadable = false)
                if (openTrack != null && openTrack.audioUrl.isNotBlank() &&
                    TrackMatchPolicy.matches(openTrack.title, openTrack.artist, track.title, track.artist)
                ) {
                    AppLog.d(tag, "resolveValidAudioUrl: usando alternativa abierta ${openTrack.source}")
                    SourceChainConfig.recordSourceUsed(SourceChainConfig.detectSourceForUrl(openTrack.audioUrl, openTrack.source))
                    return@withContext openTrack.audioUrl
                }
            }
        }
        if (track.audioUrl.contains("hdnea=") || track.audioUrl.contains("jamendo") || track.audioUrl.contains("tikwm") ||
            track.audioUrl.contains("radio-browser") || track.audioUrl.contains("googlevideo.com") ||
            track.audioUrl.contains("dzcdn.net")
        ) {
            return@withContext track.audioUrl
        }
        val fresh = fetchFreshDeezerPreview(track.artist, track.title)
        if (!fresh.isNullOrBlank()) {
            AppLog.d(tag, "resolveValidAudioUrl: usando preview de Deezer como alternativa")
            SourceChainConfig.recordSourceUsed("Deezer")
            return@withContext fresh
        }
        val pointsToYouTubePage = track.source.equals("YouTube", ignoreCase = true) ||
            track.id.startsWith("yt_") ||
            track.audioUrl.contains("youtube.com/watch", ignoreCase = true) ||
            track.audioUrl.contains("youtu.be/", ignoreCase = true)
        if (pointsToYouTubePage) return@withContext ""
        track.audioUrl
    }

    private suspend fun extractFromUrl(urlStr: String): List<OnlineTrack> = withContext(Dispatchers.IO) {
        val list = mutableListOf<OnlineTrack>()
        val ytRepo = youtubeRepo ?: return@withContext emptyList()

        // 1. YouTube / YouTube Music (playlists, álbumes, videos, shorts, live y enlaces embebidos)
        if (SearchLinkParser.isYouTubeUrl(urlStr) || SearchLinkParser.extractYouTubePlaylistId(urlStr) != null) {
            val playlistId = SearchLinkParser.extractYouTubePlaylistId(urlStr)
            if (!playlistId.isNullOrBlank()) {
                val plTracks = ytRepo.extractPlaylist(playlistId)
                if (plTracks.isNotEmpty()) {
                    return@withContext plTracks
                }
            }
            val videoId = SearchLinkParser.extractYouTubeVideoId(urlStr).orEmpty()
            if (videoId.isNotBlank()) {
                val track = ytRepo.extractSingleVideo(videoId)
                if (track != null) {
                    list.add(track)
                    return@withContext list
                }
            }
        }

        // 2. Deezer (Albums, Playlists, Tracks)
        if (urlStr.contains("deezer.com", ignoreCase = true)) {
            try {
                if (urlStr.contains("/album/")) {
                    val albumId = urlStr.substringAfter("/album/").substringBefore("?").substringBefore("/")
                    val apiUrl = "https://api.deezer.com/album/$albumId"
                    val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 4000
                        readTimeout = 4000
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", "Mozilla/5.0")
                    }
                    if (conn.responseCode == 200) {
                        val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        val albumTitle = root.optString("title", "Álbum")
                        val artistName = root.optJSONObject("artist")?.optString("name", "Artista") ?: "Artista"
                        val cover = root.optString("cover_xl", root.optString("cover_big", ""))
                        val tracksData = root.optJSONObject("tracks")?.optJSONArray("data")
                        if (tracksData != null) {
                            for (i in 0 until tracksData.length()) {
                                val t = tracksData.getJSONObject(i)
                                val tid = t.optLong("id")
                                val tTitle = t.optString("title", "Pista")
                                val tArtist = t.optJSONObject("artist")?.optString("name", artistName) ?: artistName
                                val dur = t.optInt("duration", 0)
                                val preview = t.optString("preview", "")
                                list.add(
                                    OnlineTrack(
                                        id = "dz_$tid",
                                        title = tTitle,
                                        artist = tArtist,
                                        album = albumTitle,
                                        durationSec = dur,
                                        audioUrl = preview,
                                        coverUrl = cover,
                                        format = "MP3",
                                        bitrateKbps = 0,
                                        license = "Preview 30s Deezer (no descargable)",
                                        source = "Deezer",
                                        isDownloadable = false,
                                        realSourceName = "deezer-preview",
                                        rawTrackId = tid.toString(),
                                        streamUrl = preview,
                                        isPreview = true,
                                        audioFormat = "mp3"
                                    )
                                )
                            }
                            if (list.isNotEmpty()) return@withContext list
                        }
                    }
                } else if (urlStr.contains("/playlist/")) {
                    val playlistId = urlStr.substringAfter("/playlist/").substringBefore("?").substringBefore("/")
                    val apiUrl = "https://api.deezer.com/playlist/$playlistId"
                    val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 4000
                        readTimeout = 4000
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", "Mozilla/5.0")
                    }
                    if (conn.responseCode == 200) {
                        val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        val plTitle = root.optString("title", "Lista de Reproducción")
                        val plCover = root.optString("picture_xl", root.optString("picture_big", ""))
                        val tracksData = root.optJSONObject("tracks")?.optJSONArray("data")
                        if (tracksData != null) {
                            for (i in 0 until tracksData.length()) {
                                val t = tracksData.getJSONObject(i)
                                val tid = t.optLong("id")
                                val tTitle = t.optString("title", "Pista")
                                val tArtist = t.optJSONObject("artist")?.optString("name", "Artista") ?: "Artista"
                                val tCover = t.optJSONObject("album")?.optString("cover_big", plCover) ?: plCover
                                val dur = t.optInt("duration", 0)
                                val preview = t.optString("preview", "")
                                list.add(
                                    OnlineTrack(
                                        id = "dz_$tid",
                                        title = tTitle,
                                        artist = tArtist,
                                        album = plTitle,
                                        durationSec = dur,
                                        audioUrl = preview,
                                        coverUrl = tCover,
                                        format = "MP3",
                                        bitrateKbps = 0,
                                        license = "Preview 30s Deezer (no descargable)",
                                        source = "Deezer",
                                        isDownloadable = false,
                                        realSourceName = "deezer-preview",
                                        rawTrackId = tid.toString(),
                                        streamUrl = preview,
                                        isPreview = true,
                                        audioFormat = "mp3"
                                    )
                                )
                            }
                            if (list.isNotEmpty()) return@withContext list
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.w(tag, "Fallo al extraer álbum o playlist de Deezer desde URL", e)
            }
        }

        // 3. Spotify (Resolve title via oEmbed and Search)
        if (urlStr.contains("spotify.com", ignoreCase = true)) {
            try {
                val encoded = URLEncoder.encode(urlStr, "UTF-8")
                val oembedUrl = "https://open.spotify.com/oembed?url=$encoded"
                val conn = (URL(oembedUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                }
                if (conn.responseCode == 200) {
                    val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val title = root.optString("title", "")
                    if (title.isNotBlank()) {
                        val searchResults = searchFederated(title, "Todas")
                        if (searchResults.isNotEmpty()) return@withContext searchResults
                    }
                }
            } catch (e: Exception) {
                AppLog.w(tag, "Fallo al resolver metadatos de Spotify vía oEmbed", e)
            }
        }

        // 4. TikTok Video / Audio
        if (urlStr.contains("tiktok.com", ignoreCase = true)) {
            try {
                val encodedUrl = URLEncoder.encode(urlStr, "UTF-8")
                val apiUrl = "https://www.tikwm.com/api/?url=$encodedUrl"
                val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13)")
                }
                if (conn.responseCode == 200) {
                    val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    if (root.optInt("code", -1) == 0) {
                        val data = root.optJSONObject("data")
                        val musicInfo = data?.optJSONObject("music_info")
                        val title = (musicInfo?.optString("title") ?: data?.optString("title"))
                            .takeUnless { it.isNullOrBlank() } ?: "Audio TikTok"
                        val author = (musicInfo?.optString("author") ?: data?.optJSONObject("author")?.optString("nickname"))
                            .takeUnless { it.isNullOrBlank() } ?: "TikTok"
                        val cover = (musicInfo?.optString("cover") ?: data?.optString("cover")).orEmpty()

                        val videoDuration = data?.optInt("duration", 0) ?: 0
                        val musicDuration = musicInfo?.optInt("duration", 0) ?: 0
                        val realDuration = if (musicDuration > 0) musicDuration else if (videoDuration > 0) videoDuration else 60

                        val musicUrl = data?.optString("music", "") ?: ""
                        val playUrl = data?.optString("play", "") ?: ""

                        val audioUrl = if (musicUrl.isNotBlank()) {
                            musicUrl
                        } else if (playUrl.isNotBlank()) {
                            playUrl
                        } else {
                            ""
                        }

                        if (audioUrl.isNotBlank()) {
                            list.add(
                                OnlineTrack(
                                    id = "tt_${data?.optString("id", System.currentTimeMillis().toString())}",
                                    title = title,
                                    artist = author,
                                    album = "TikTok Audio Completo",
                                    durationSec = realDuration,
                                    audioUrl = audioUrl,
                                    coverUrl = cover,
                                    format = "MP3",
                                    bitrateKbps = 0,
                                    license = "Pista Completa TikTok",
                                    source = "TikTok",
                                    isDownloadable = true,
                                    isPreview = false
                                )
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.w(tag, "Fallo al extraer audio de TikTok desde URL", e)
            }
        } else if (SearchLinkParser.isDirectAudioUrl(urlStr)) {
            val ext = SearchLinkParser.audioExtension(urlStr)?.uppercase(Locale.ROOT) ?: "MP3"
            val fileName = SearchLinkParser.directAudioTitle(urlStr)
            list.add(OnlineTrack(
                id = "direct_${System.currentTimeMillis()}",
                title = fileName.ifBlank { "Pista Completa Web" },
                artist = "Enlace Directo",
                album = "Descarga Directa",
                durationSec = 0,
                audioUrl = SearchLinkParser.normalizeInput(urlStr),
                coverUrl = "",
                format = ext,
                bitrateKbps = 0,
                license = "Pista Completa (bitrate real de la fuente)",
                source = "Enlace Web",
                isDownloadable = true,
                audioFormat = ext.lowercase(Locale.ROOT)
            ))
        }
        list
    }

    private suspend fun searchFederated(query: String, selectedSource: String, isTrending: Boolean = false): List<OnlineTrack> = coroutineScope {
        val wantsAll = selectedSource == "Todas"
        val youtubeEnabled = SourceChainConfig.isEnabled("YouTube")
        val youtubePaused = SourceChainConfig.isYouTubeSearchCoolingDown()
        val audiusEnabled = SourceChainConfig.isEnabled("Audius")
        val archiveEnabled = SourceChainConfig.isEnabled("Archive")
        val jamendoEnabled = SourceChainConfig.isEnabled("Jamendo")
        val soulseekEnabled = SourceChainConfig.isEnabled("Soulseek")
        val ccMixterEnabled = SourceChainConfig.isEnabled("ccMixter") && !SourceChainConfig.isInCooldown("ccMixter")
        val deezerEnabled = SourceChainConfig.isEnabled("Deezer") && !SourceChainConfig.isInCooldown("Deezer")

        val youtubeDeferred = async {
            if ((wantsAll || selectedSource == "YouTube") && youtubeEnabled && !youtubePaused) {
                withTimeoutOrNull(10000) { searchYouTubeSource(query) } ?: emptyList()
            } else {
                emptyList()
            }
        }

        val deezerDeferred = async {
            if ((wantsAll || selectedSource == "Deezer") && deezerEnabled) {
                withTimeoutOrNull(3500) { searchDeezerSource(query) } ?: emptyList()
            } else {
                emptyList()
            }
        }

        val jamendoDeferred = async {
            if ((wantsAll || selectedSource == "Jamendo") && jamendoEnabled) {
                withTimeoutOrNull(3000) { searchJamendoSource(query, isTrending) } ?: emptyList()
            } else {
                emptyList()
            }
        }

        val audiusDeferred = async {
            if ((wantsAll || selectedSource == "Audius") && audiusEnabled) {
                withTimeoutOrNull(4000) { searchAudiusSource(query) } ?: emptyList()
            } else {
                emptyList()
            }
        }

        val archiveDeferred = async {
            if ((wantsAll || selectedSource == "Archive") && archiveEnabled) {
                withTimeoutOrNull(4500) { searchArchiveSource(query) } ?: emptyList()
            } else {
                emptyList()
            }
        }

        val soulseekDeferred = async {
            if (!soulseekEnabled || (selectedSource != "Todas" && selectedSource != "Soulseek")) return@async emptyList<OnlineTrack>()
            try {
                withTimeoutOrNull(4000) { searchSoulseekSource(query) } ?: emptyList()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }

        val ccMixterDeferred = async {
            if ((wantsAll || selectedSource == "ccMixter") && ccMixterEnabled) {
                withTimeoutOrNull(3000) { searchCcMixterSource(query) } ?: emptyList()
            } else {
                emptyList()
            }
        }

        val buckets = listOf(
            "YouTube" to youtubeDeferred.await(),
            "Audius" to audiusDeferred.await(),
            "Archive" to archiveDeferred.await(),
            "Jamendo" to jamendoDeferred.await(),
            "Soulseek" to soulseekDeferred.await(),
            "ccMixter" to ccMixterDeferred.await(),
            "Deezer" to deezerDeferred.await()
        )

        var merged = buckets.flatMap { it.second }
        if (merged.isEmpty() && wantsAll) {
            val q = query.lowercase().trim()
            merged = getRealFallbackCatalog().filter {
                it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
            }
        }

        if (merged.isEmpty()) {
            val reason = when {
                selectedSource == "YouTube" && (youtubePaused || youtubeBlockReason() != null) -> {
                    val raw = youtubeBlockReason() ?: "YouTube en pausa temporal"
                    YouTubeMusicRepository.formatUserFriendlyBlockMessage(raw)
                }
                selectedSource != "Todas" -> sourceErrorFor(selectedSource)
                    ?: "No se pudieron cargar resultados de $selectedSource. Verifica tu conexión o prueba Audius, Jamendo, Archive o ccMixter."
                else -> "No se pudieron cargar resultados. Verifica tu conexión o prueba Audius, Jamendo, Archive o ccMixter."
            }
            throw java.io.IOException(reason)
        }

        val usedSource = buckets.firstOrNull { it.second.isNotEmpty() }?.first
            ?: merged.firstOrNull()?.source
        if (!usedSource.isNullOrBlank()) {
            val normalizedSource = when {
                usedSource.contains("Deezer", true) || usedSource.contains("TikTok", true) || usedSource.contains("Tendencias", true) -> "Deezer"
                usedSource.contains("Archive", true) -> "Archive"
                else -> usedSource
            }
            SourceChainConfig.recordSourceUsed(normalizedSource)
        }

        SourceChainConfig.dedupeAndRank(merged, query)
    }

    fun getRealFallbackCatalog(): List<OnlineTrack> = FallbackCatalog.tracks
}
