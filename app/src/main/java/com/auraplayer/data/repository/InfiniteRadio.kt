package com.auraplayer.data.repository

import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.model.TrackMetadata
import com.auraplayer.util.AppLog
import com.auraplayer.util.MediaTitleCleaner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Locale

/** Criterios de deduplicación para Radio infinita. */
data class RadioExclusion(
    val queue: List<MediaModel> = emptyList(),
    val history: List<MediaModel> = emptyList(),
    val recentTrackIds: Set<String> = emptySet(),
    val recentKeys: Set<String> = emptySet()
)

/** Resultado de una petición de Radio infinita (YouTube /next o fallback abierto). */
data class RadioFetchResult(
    val tracks: List<OnlineTrack> = emptyList(),
    val message: String? = null,
    val usedFallback: Boolean = false,
    val sourceLabel: String? = null,
    val youtubeBlockedOrSkipped: Boolean = false
)

/**
 * Lógica pura de Radio infinita: deduplicación contra cola/historial/recientes,
 * mapeo de metadatos y mensajes en español. Sin Android ni red para tests JVM.
 */
object InfiniteRadioLogic {
    const val MAX_RELATED_TRACKS = 5
    const val AUTO_APPEND_THRESHOLD_MS = 30_000L
    const val AUTO_APPEND_MIN_REMAINING_MS = 8_000L

    /** Orden de fallback abierto cuando YouTube no está disponible o no da resultados. */
    val FALLBACK_ORDER = listOf("Audius", "Archive", "Jamendo", "ccMixter", "Soulseek", "Deezer")

    fun normalizeKeyPart(raw: String?): String {
        val base = raw?.trim().orEmpty()
        if (base.isEmpty()) return ""
        val decomposed = Normalizer.normalize(base, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("\\[[^]]*]"), " ")
            .replace(Regex("(?i)\\b(feat|ft|featuring|official|video|audio|lyrics?|letra)\\b.*$"), " ")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun titleArtistKey(title: String?, artist: String?): String {
        val t = normalizeKeyPart(title)
        val a = normalizeKeyPart(artist)
        return if (t.isBlank() && a.isBlank()) "" else "$t|$a"
    }

    fun videoIdFromUrl(url: String?): String {
        val raw = url?.trim().orEmpty()
        if (raw.isBlank()) return ""
        return when {
            raw.contains("v=") -> raw.substringAfter("v=").substringBefore("&").substringBefore("#")
            raw.contains("youtu.be/") -> raw.substringAfter("youtu.be/").substringBefore("?").substringBefore("#")
            raw.contains("/shorts/") -> raw.substringAfter("/shorts/").substringBefore("?").substringBefore("#")
            raw.contains("/embed/") -> raw.substringAfter("/embed/").substringBefore("?").substringBefore("#")
            else -> ""
        }.trim()
    }

    fun videoIdOf(media: MediaModel): String {
        val raw = media.rawTrackId.trim()
        if (raw.isNotBlank() && !raw.startsWith("online_")) return raw.removePrefix("yt_")
        val id = media.id.toString()
        if (id.startsWith("yt_")) return id.removePrefix("yt_")
        return videoIdFromUrl(media.streamUrl.ifBlank { media.path })
    }

    fun videoIdOf(track: OnlineTrack): String {
        val raw = track.rawTrackId.trim()
        if (raw.isNotBlank()) return raw.removePrefix("yt_")
        val id = track.id.trim()
        if (id.startsWith("yt_")) return id.removePrefix("yt_")
        return videoIdFromUrl(track.audioUrl.ifBlank { track.streamUrl })
    }

    fun videoIdOf(metadata: TrackMetadata): String {
        val raw = metadata.rawTrackId.trim()
        if (raw.isNotBlank() && !raw.startsWith("online_")) return raw.removePrefix("yt_")
        val id = metadata.id.trim()
        if (id.startsWith("yt_")) return id.removePrefix("yt_")
        return videoIdFromUrl(metadata.streamUrl)
    }

    fun keyOf(media: MediaModel): String = titleArtistKey(media.title, media.artist)

    fun keyOf(track: OnlineTrack): String = titleArtistKey(track.title, track.artist)

    fun keyOf(metadata: TrackMetadata): String = titleArtistKey(metadata.title, metadata.artist)

    private fun collectExclusion(exclusion: RadioExclusion): Triple<Set<String>, Set<String>, Set<String>> {
        val ids = mutableSetOf<String>()
        val videoIds = mutableSetOf<String>()
        val keys = mutableSetOf<String>()
        ids.addAll(exclusion.recentTrackIds.filter { it.isNotBlank() })
        keys.addAll(exclusion.recentKeys.filter { it.isNotBlank() })
        (exclusion.queue + exclusion.history).forEach { media ->
            if (media.id > 0L) ids.add(media.id.toString())
            media.rawTrackId.takeIf { it.isNotBlank() }?.let { raw ->
                ids.add(raw)
                videoIds.add(raw.removePrefix("yt_"))
            }
            val stream = media.streamUrl.ifBlank { media.path }
            if (stream.isNotBlank()) ids.add(stream)
            val vid = videoIdOf(media)
            if (vid.isNotBlank()) videoIds.add(vid)
            val key = keyOf(media)
            if (key.isNotBlank() && key != "|") keys.add(key)
        }
        exclusion.recentTrackIds.forEach { raw ->
            videoIds.add(raw.removePrefix("yt_"))
            videoIdFromUrl(raw)?.takeIf { it.isNotBlank() }?.let { videoIds.add(it) }
        }
        exclusion.recentKeys.forEach { key ->
            val split = key.split("|")
            if (split.size == 2 && split[0].isNotBlank() && split[1].isNotBlank()) keys.add(key)
        }
        return Triple(ids, videoIds, keys)
    }

    fun isDuplicate(candidate: OnlineTrack, exclusion: RadioExclusion): Boolean {
        val (ids, videoIds, keys) = collectExclusion(exclusion)
        val candidateVideoId = videoIdOf(candidate)
        if (candidateVideoId.isNotBlank() && candidateVideoId in videoIds) return true
        val candidateIds = listOf(
            candidate.id,
            candidate.rawTrackId,
            candidate.audioUrl,
            candidate.streamUrl
        ).filter { it.isNotBlank() }
        if (candidateIds.any { it in ids }) return true
        val key = keyOf(candidate)
        if (key.isNotBlank() && key != "|" && key in keys) return true
        return false
    }

    /** Filtra duplicados, fuentes deshabilitadas y candidatos inválidos conservando orden. */
    fun filterCandidates(
        candidates: List<OnlineTrack>,
        exclusion: RadioExclusion,
        maxTracks: Int = MAX_RELATED_TRACKS
    ): List<OnlineTrack> {
        val result = mutableListOf<OnlineTrack>()
        val seenIds = mutableSetOf<String>()
        val seenKeys = mutableSetOf<String>()
        for (candidate in candidates) {
            if (result.size >= maxTracks.coerceAtLeast(0)) break
            if (candidate.title.isBlank() && candidate.artist.isBlank()) continue
            val vid = videoIdOf(candidate)
            if (vid.isNotBlank() && !seenIds.add(vid)) continue
            val key = keyOf(candidate)
            if (key.isNotBlank() && key != "|" && !seenKeys.add(key)) continue
            if (isDuplicate(candidate, exclusion)) continue
            if (!SourceChainConfig.isTrackSourceEnabled(candidate.source, candidate.audioUrl)) continue
            result.add(candidate)
        }
        return result
    }

    fun queryFor(metadata: TrackMetadata): String =
        listOf(metadata.artist.trim(), metadata.title.trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .trim()

    fun fallbackQuery(artist: String, title: String): String =
        listOf(artist.trim(), title.trim()).filter { it.isNotBlank() }.joinToString(" ").trim()

    fun youtubeSkipMessage(reason: String?, remainingMs: Long = 0L): String = when (reason) {
        "disabled" -> "YouTube está desactivado — Radio infinita usará fuentes abiertas."
        "cooldown" -> {
            val seconds = ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L)
            if (seconds > 0L) {
                "YouTube está en pausa (${seconds}s) — Radio infinita usará fuentes abiertas."
            } else {
                "YouTube está en pausa — Radio infinita usará fuentes abiertas."
            }
        }
        "blocked" -> "YouTube bloqueó la solicitud — Radio infinita usará fuentes abiertas."
        "no_video_id" -> "La pista actual no tiene un videoId de YouTube — Radio infinita usará fuentes abiertas."
        else -> "YouTube no está disponible — Radio infinita usará fuentes abiertas."
    }

    fun fallbackSuccessMessage(sourceLabel: String, count: Int, youtubeUnavailable: Boolean): String =
        if (youtubeUnavailable) {
            "YouTube no disponible — Radio infinita añadió $count relacionados desde $sourceLabel."
        } else {
            "Radio infinita añadió $count relacionados desde $sourceLabel."
        }

    fun successMessage(count: Int, sourceLabel: String = "YouTube"): String =
        "Radio infinita añadió $count relacionados desde $sourceLabel."

    fun friendlyNoResultsMessage(youtubeUnavailable: Boolean): String =
        if (youtubeUnavailable) {
            "No hay más relacionados disponibles y YouTube está en pausa. La reproducción continuará con tu cola."
        } else {
            "No se encontraron más relacionados. La reproducción continuará con tu cola."
        }

    /** True cuando conviene pedir relacionados automáticamente cerca del final. */
    fun shouldAutoFetch(
        isInfiniteRadioEnabled: Boolean,
        positionMs: Long,
        durationMs: Long,
        hasNextInQueue: Boolean
    ): Boolean {
        if (!isInfiniteRadioEnabled) return false
        if (hasNextInQueue) return false
        if (durationMs <= 0L) return false
        val remaining = (durationMs - positionMs.coerceAtLeast(0L)).coerceAtLeast(0L)
        val threshold = minOf(AUTO_APPEND_THRESHOLD_MS, maxOf(AUTO_APPEND_MIN_REMAINING_MS, durationMs / 10L))
        return remaining <= threshold && remaining > 0L
    }

    /** Convierte una pista InnerTube en OnlineTrack con la fuente real correcta. */
    fun InnerTubeTrack.toOnlineTrack(albumFallback: String = "YouTube"): OnlineTrack = OnlineTrack(
        id = "yt_$videoId",
        realSourceName = realSourceName.ifBlank { if (source.contains("music", true)) "youtubemusic" else "youtube" },
        rawTrackId = videoId,
        title = MediaTitleCleaner.cleanTitle(title, artist),
        artist = MediaTitleCleaner.cleanArtist(title, artist),
        album = album.ifBlank { albumFallback },
        durationSec = durationSec.coerceAtLeast(0),
        audioUrl = "https://www.youtube.com/watch?v=$videoId",
        coverUrl = YouTubeInnerTubeClient.normalizeThumbnailUrl(thumbnailUrl, videoId),
        format = "M4A",
        bitrateKbps = 0,
        license = "YouTube",
        source = source.ifBlank { "YouTube" },
        isDownloadable = true
    )
}

/** Proveedores de fallback abierto inyectables para Radio infinita (sin red en tests). */
data class RadioFallbackProviders(
    val audius: suspend (query: String, artist: String, title: String) -> List<OnlineTrack> = { query, _, _ ->
        if (!SourceChainConfig.isEnabled("Audius") || SourceChainConfig.isInCooldown("Audius")) {
            emptyList()
        } else {
            AlternativeMusicRepository().searchAudius(query, limit = 5)
        }
    },
    val archive: suspend (query: String, artist: String, title: String) -> List<OnlineTrack> = { query, _, _ ->
        if (!SourceChainConfig.isEnabled("Archive") || SourceChainConfig.isInCooldown("Archive")) {
            emptyList()
        } else {
            AlternativeMusicRepository().searchArchive(query, limit = 5)
        }
    },
    val jamendo: suspend (query: String, artist: String, title: String) -> List<OnlineTrack> = { query, _, _ ->
        if (!SourceChainConfig.isEnabled("Jamendo") || SourceChainConfig.isInCooldown("Jamendo")) {
            emptyList()
        } else {
            JamendoSearchClient().search(query)
        }
    },
    val ccMixter: suspend (query: String, artist: String, title: String) -> List<OnlineTrack> = { query, _, _ ->
        if (!SourceChainConfig.isEnabled("ccMixter") || SourceChainConfig.isInCooldown("ccMixter")) {
            emptyList()
        } else {
            CcMixterRepository().searchTracks(query, limit = 5)
        }
    },
    val soulseek: suspend (query: String, artist: String, title: String) -> List<OnlineTrack> = { query, _, _ ->
        if (!SourceChainConfig.isEnabled("Soulseek") || SourceChainConfig.isInCooldown("Soulseek")) {
            emptyList()
        } else {
            SoulseekRepository.getInstance().search(query, limit = 5)
        }
    },
    val deezer: suspend (query: String, artist: String, title: String) -> List<OnlineTrack> = { query, artist, title ->
        if (!SourceChainConfig.isEnabled("Deezer") || SourceChainConfig.isInCooldown("Deezer")) {
            emptyList()
        } else {
            val repo = DeezerFallbackRepository()
            val found = repo.searchTracks(query, limit = 5)
                .filter { TrackMatchPolicy.isRelevantToQuery(it.title, it.artist, query) }
            if (found.isNotEmpty()) {
                found
            } else {
                val previewUrl = repo.fetchFreshPreview(artist, title)
                if (previewUrl.isNullOrBlank()) {
                    emptyList()
                } else {
                    val id = "dz_radio_${kotlin.math.abs("$artist|$title".hashCode())}"
                    listOf(
                        OnlineTrack(
                            id = id,
                            title = title.ifBlank { "Preview" },
                            artist = artist.ifBlank { "Artista" },
                            album = "Deezer Preview",
                            durationSec = 30,
                            audioUrl = previewUrl,
                            coverUrl = "",
                            format = "Preview 30s",
                            bitrateKbps = 128,
                            license = "Deezer Preview 30s",
                            source = "Deezer",
                            isDownloadable = false,
                            realSourceName = "deezer-preview",
                            rawTrackId = id,
                            streamUrl = previewUrl,
                            isPreview = true,
                            audioFormat = "mp3"
                        )
                    )
                }
            }
        }
    }
)

/**
 * Repositorio de Radio infinita: usa `/next` de InnerTube cuando YouTube está
 * disponible y cae en orden a fuentes abiertas (Audius → Archive → Jamendo →
 * ccMixter → Soulseek → Deezer preview) respetando `disabledSources` y cooldowns.
 */
class InfiniteRadioRepository(
    private val client: YouTubeInnerTubeClient = YouTubeInnerTubeClient(),
    private val providers: RadioFallbackProviders = RadioFallbackProviders(),
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    companion object {
        private const val TAG = "InfiniteRadio"
    }

    suspend fun fetchRelated(
        current: TrackMetadata,
        exclusion: RadioExclusion = RadioExclusion(),
        maxTracks: Int = InfiniteRadioLogic.MAX_RELATED_TRACKS,
        nowMs: Long = nowProvider()
    ): RadioFetchResult = withContext(Dispatchers.IO) {
        val query = InfiniteRadioLogic.queryFor(current)
        if (query.isBlank()) {
            return@withContext RadioFetchResult(
                message = "La pista actual no tiene metadatos suficientes para buscar relacionados."
            )
        }

        val artist = current.artist.trim()
        val title = current.title.trim()
        var youtubeUnavailable = false
        var skipReason: String? = null
        var skipMessage: String? = null
        var youtubeCandidates: List<OnlineTrack> = emptyList()

        if (!SourceChainConfig.isEnabled("YouTube")) {
            youtubeUnavailable = true
            skipReason = "disabled"
        } else {
            val remaining = SourceChainConfig.youtubeCooldownRemainingMs(nowMs)
            val searchCooling = SourceChainConfig.isInCooldown(SourceChainConfig.YOUTUBE_SEARCH_KEY, nowMs)
            val playerCooling = SourceChainConfig.isInCooldown(SourceChainConfig.YOUTUBE_PLAYER_KEY, nowMs)
            if (remaining > 0L || searchCooling || playerCooling) {
                youtubeUnavailable = true
                skipReason = "cooldown"
                skipMessage = InfiniteRadioLogic.youtubeSkipMessage("cooldown", remaining)
            }
        }

        if (!youtubeUnavailable) {
            val videoId = InfiniteRadioLogic.videoIdOf(current)
            if (videoId.isBlank()) {
                youtubeUnavailable = true
                skipReason = "no_video_id"
            } else {
                try {
                    val result = client.next(videoId)
                    if (result.skipped || result.blocked) {
                        youtubeUnavailable = true
                        skipReason = if (result.blocked) "blocked" else (result.skipReason ?: "blocked")
                    } else if (result.isSuccess) {
                        val parsed = YouTubeInnerTubeClient.parseNextResults(result.json)
                        youtubeCandidates = InfiniteRadioLogic.filterCandidates(
                            candidates = InfiniteRadioLogic.run {
                                parsed.map { it.toOnlineTrack("YouTube") }
                            },
                            exclusion = exclusion,
                            maxTracks = maxTracks
                        )
                        if (youtubeCandidates.isNotEmpty()) {
                            SourceChainConfig.recordSourceUsed("YouTube")
                            return@withContext RadioFetchResult(
                                tracks = youtubeCandidates,
                                message = InfiniteRadioLogic.successMessage(youtubeCandidates.size, "YouTube"),
                                usedFallback = false,
                                sourceLabel = "YouTube",
                                youtubeBlockedOrSkipped = false
                            )
                        }
                    } else {
                        youtubeUnavailable = true
                        skipReason = "blocked"
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLog.w(TAG, "Fallo InnerTube /next para Radio infinita: ${e.message}")
                    youtubeUnavailable = true
                    skipReason = "blocked"
                }
            }
        }

        if (youtubeUnavailable) {
            val remaining = SourceChainConfig.youtubeCooldownRemainingMs(nowMs)
            skipMessage = when (skipReason) {
                "cooldown" -> InfiniteRadioLogic.youtubeSkipMessage("cooldown", remaining)
                "disabled" -> InfiniteRadioLogic.youtubeSkipMessage("disabled", 0L)
                "no_video_id" -> InfiniteRadioLogic.youtubeSkipMessage("no_video_id", 0L)
                else -> InfiniteRadioLogic.youtubeSkipMessage("blocked", 0L)
            }
        }

        // Fallback ordenado a fuentes abiertas; nunca invoca fuentes deshabilitadas o en cooldown.
        for (sourceName in InfiniteRadioLogic.FALLBACK_ORDER) {
            if (!SourceChainConfig.isEnabled(sourceName)) continue
            if (SourceChainConfig.isInCooldown(sourceName, nowMs)) continue
            val provider: suspend (String, String, String) -> List<OnlineTrack> = when (sourceName) {
                "Audius" -> providers.audius
                "Archive" -> providers.archive
                "Jamendo" -> providers.jamendo
                "ccMixter" -> providers.ccMixter
                "Soulseek" -> providers.soulseek
                "Deezer" -> providers.deezer
                else -> continue
            }
            val found = try {
                provider(query, artist, title)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.d(TAG, "Fallback $sourceName no disponible: ${e.javaClass.simpleName}")
                emptyList()
            }
            val filtered = InfiniteRadioLogic.filterCandidates(found, exclusion, maxTracks)
            if (filtered.isNotEmpty()) {
                SourceChainConfig.recordSourceUsed(sourceName)
                val message = buildString {
                    if (skipMessage != null) append(skipMessage).append(' ')
                    append(InfiniteRadioLogic.fallbackSuccessMessage(sourceName, filtered.size, youtubeUnavailable))
                }
                return@withContext RadioFetchResult(
                    tracks = filtered,
                    message = message,
                    usedFallback = true,
                    sourceLabel = sourceName,
                    youtubeBlockedOrSkipped = youtubeUnavailable
                )
            }
        }

        val message = buildString {
            if (skipMessage != null) append(skipMessage).append(' ')
            append(InfiniteRadioLogic.friendlyNoResultsMessage(youtubeUnavailable))
        }
        RadioFetchResult(
            tracks = emptyList(),
            message = message,
            usedFallback = true,
            sourceLabel = null,
            youtubeBlockedOrSkipped = youtubeUnavailable
        )
    }
}
