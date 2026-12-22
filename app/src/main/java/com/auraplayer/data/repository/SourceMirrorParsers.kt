package com.auraplayer.data.repository

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.util.MediaTitleCleaner
import org.json.JSONObject
import java.net.URLEncoder

data class PipedSearchItem(
    val videoId: String,
    val title: String,
    val uploader: String,
    val durationSec: Int,
    val thumbnailUrl: String
)

data class PipedStreams(
    val audioUrls: List<String> = emptyList(),
    val muxedVideoUrls: List<String> = emptyList(),
    val adaptiveVideoUrls: List<String> = emptyList()
)

/**
 * Parseo puro de respuestas de instancias Piped y Cobalt para poder probar en JVM
 * los respaldos de resolución sin depender de Android ni de red real.
 */
object PipedResponseParser {

    fun searchUrl(mirror: String, query: String): String =
        "${mirror.trimEnd('/')}/search?q=${URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")}&filter=videos"

    fun streamsUrl(mirror: String, videoId: String): String =
        "${mirror.trimEnd('/')}/streams/${URLEncoder.encode(videoId.trim(), "UTF-8")}"

    /** `items` de Piped `/search`; ignora canales, playlists y elementos sin videoId válido. */
    fun parseSearch(raw: String?): List<PipedSearchItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val root = JSONObject(raw)
            val items = root.optJSONArray("items") ?: return emptyList()
            buildList {
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    val type = item.optString("type", "")
                    if (type.isNotBlank() && !type.equals("stream", ignoreCase = true)) continue
                    val url = item.optString("url", "")
                    val idFromUrl = when {
                        url.contains("v=") -> url.substringAfter("v=").substringBefore("&").substringBefore("#")
                        url.contains("youtu.be/") -> url.substringAfter("youtu.be/").substringBefore("?").substringBefore("#")
                        else -> ""
                    }
                    val videoId = idFromUrl.ifBlank { item.optString("id", "").removePrefix("/watch?v=") }
                    if (videoId.isBlank()) continue
                    val title = item.optString("title", "Canción").trim().ifBlank { "Canción" }
                    val uploader = item.optString("uploaderName", item.optString("uploader", "Artista"))
                        .trim().ifBlank { "Artista" }
                    val duration = item.optInt("duration", 0).coerceAtLeast(0)
                    val thumb = item.optString("thumbnail", "").trim()
                    add(PipedSearchItem(videoId, title, uploader, duration, thumb))
                }
            }.distinctBy { it.videoId }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun searchItemsToTracks(items: List<PipedSearchItem>): List<OnlineTrack> =
        items.map { item ->
            val thumb = item.thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/${item.videoId}/hqdefault.jpg" }
            OnlineTrack(
                id = "yt_${item.videoId}",
                realSourceName = "youtube",
                rawTrackId = item.videoId,
                title = MediaTitleCleaner.cleanTitle(item.title, item.uploader),
                artist = MediaTitleCleaner.cleanArtist(item.title, item.uploader),
                album = "YouTube Music",
                durationSec = item.durationSec,
                audioUrl = "https://www.youtube.com/watch?v=${item.videoId}",
                coverUrl = thumb,
                format = "M4A",
                bitrateKbps = 0,
                license = "YouTube",
                source = "YouTube",
                isDownloadable = true
            )
        }

    /** `audioStreams` / `videoStreams` de Piped `/streams/{id}`. */
    fun parseStreams(raw: String?): PipedStreams {
        if (raw.isNullOrBlank()) return PipedStreams()
        return try {
            val root = JSONObject(raw)
            val audio = root.optJSONArray("audioStreams")
            val video = root.optJSONArray("videoStreams")
            val audioUrls = mutableListOf<Pair<String, Int>>()
            if (audio != null) {
                for (i in 0 until audio.length()) {
                    val fmt = audio.optJSONObject(i) ?: continue
                    val url = fmt.optString("url", "")
                    if (url.isBlank()) continue
                    val mime = fmt.optString("mimeType", fmt.optString("format", ""))
                    val bitrate = fmt.optInt("bitrate", 0)
                    // Preferir MP4/M4A/AAC (compatible con Media3/Android) frente a Opus/WebM.
                    val score = bitrate + if (mime.contains("mp4", true) || mime.contains("m4a", true) || mime.contains("aac", true)) 1_000_000 else 0
                    audioUrls.add(url to score)
                }
            }
            val muxed = mutableListOf<Pair<String, Int>>()
            val adaptive = mutableListOf<Pair<String, Int>>()
            if (video != null) {
                for (i in 0 until video.length()) {
                    val fmt = video.optJSONObject(i) ?: continue
                    val url = fmt.optString("url", "")
                    if (url.isBlank()) continue
                    val mime = fmt.optString("mimeType", fmt.optString("format", ""))
                    if (mime.isNotBlank() && !mime.contains("mp4", true)) continue
                    val quality = fmt.optString("quality", "")
                    val height = Regex("(\\d{3,4})p").find(quality)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?: quality.filter { it.isDigit() }.toIntOrNull() ?: 0
                    val score = when {
                        height in 360..720 -> height
                        height > 720 -> 500
                        else -> 240
                    }
                    val videoOnly = fmt.optBoolean("videoOnly", false)
                    if (videoOnly) adaptive.add(url to score) else muxed.add(url to score)
                }
            }
            PipedStreams(
                audioUrls = audioUrls.sortedByDescending { it.second }.map { it.first }.distinct(),
                muxedVideoUrls = muxed.sortedByDescending { it.second }.map { it.first }.distinct(),
                adaptiveVideoUrls = adaptive.sortedByDescending { it.second }.map { it.first }.distinct()
            )
        } catch (_: Exception) {
            PipedStreams()
        }
    }
}

/** Parseo puro de la respuesta de Cobalt API (status stream/tunnel/redirect/picker). */
object CobaltResponseParser {
    fun extractUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return try {
            val root = JSONObject(raw)
            val status = root.optString("status", "")
            if (status.isNotBlank() && status !in setOf("stream", "tunnel", "redirect", "success", "picker")) {
                return null
            }
            val direct = root.optString("url", "").trim()
            if (direct.isNotBlank()) return direct
            val picker = root.optJSONArray("picker")
            if (picker != null && picker.length() > 0) {
                val first = picker.optJSONObject(0)
                first?.optString("url", "")?.trim()?.takeIf { it.isNotBlank() }
            } else null
        } catch (_: Exception) {
            null
        }
    }
}
