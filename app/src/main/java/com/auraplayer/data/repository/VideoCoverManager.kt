package com.auraplayer.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.auraplayer.data.model.MediaModel
import com.auraplayer.util.AppLog
import com.auraplayer.util.MediaTitleCleaner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class ResolvedVideoCover(
    val uri: Uri,
    val sourceLabel: String, // "Video Elegido", "Video Local", "Video Oficial"
    val userAgent: String? = null
)

/**
 * Gestor de Video en Carátula ("Video Cover / Spotify Canvas" para DaVE Player).
 * Prioridad de resolución:
 * 1. Video asignado manualmente por el usuario desde su galería/archivos.
 * 2. Video local coincidente en MediaStore (ej. descargado con Snaptube, Movies o DaVEPlayer).
 * 3. Stream de videoclip oficial en YouTube (silenciado, sin interferir con el audio Hi-Fi).
 */
class VideoCoverManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("dave_video_covers", Context.MODE_PRIVATE)
    private val ytRepo: YouTubeMusicRepository by lazy { YouTubeMusicRepository() }
    private val offlineDir = java.io.File(appContext.filesDir, "offline_video_covers").apply {
        if (!exists()) mkdirs()
    }

    // Caché en RAM de URLs resueltas por song.id para evitar búsquedas repetidas
    private val sessionCache = ConcurrentHashMap<Long, ResolvedVideoCover?>()

    fun getOfflineFile(songId: Long): java.io.File = java.io.File(offlineDir, "vcover_$songId.mp4")

    fun hasOfflineVideoCover(songId: Long): Boolean {
        val f = getOfflineFile(songId)
        return f.exists() && f.length() > 10_000L
    }

    fun deleteOfflineVideoCover(songId: Long) {
        try { getOfflineFile(songId).delete() } catch (_: Throwable) {}
        sessionCache.remove(songId)
    }

    suspend fun saveVideoCoverOffline(song: MediaModel, source: ResolvedVideoCover): ResolvedVideoCover? = withContext(Dispatchers.IO) {
        try {
            val dest = getOfflineFile(song.id)
            val tmp = java.io.File(offlineDir, "tmp_${song.id}.mp4")
            val uriStr = source.uri.toString()
            if (uriStr.startsWith("http")) {
                val conn = (java.net.URL(uriStr).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 15000
                    setRequestProperty("User-Agent", source.userAgent ?: "Mozilla/5.0 (Linux; Android 12; Quest 3) AppleWebKit/537.36")
                }
                if (conn.responseCode in 200..299) {
                    conn.inputStream.use { input ->
                        tmp.outputStream().use { output -> input.copyTo(output) }
                    }
                }
            } else {
                appContext.contentResolver.openInputStream(source.uri)?.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
            }
            if (tmp.exists() && tmp.length() > 10_000L) {
                if (dest.exists()) dest.delete()
                tmp.renameTo(dest)
                val offlineResolved = ResolvedVideoCover(Uri.fromFile(dest), "Video Offline")
                sessionCache[song.id] = offlineResolved
                return@withContext offlineResolved
            } else {
                tmp.delete()
            }
        } catch (t: Throwable) {
            AppLog.w(TAG, "Error guardando video offline: ${t.message}")
        }
        null
    }

    var isVideoCoverEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        }

    fun setCustomVideoCover(songId: Long, uri: Uri) {
        prefs.edit().putString("$KEY_CUSTOM_PREFIX$songId", uri.toString()).apply()
        sessionCache[songId] = ResolvedVideoCover(uri, "Video Elegido")
    }

    fun clearCustomVideoCover(songId: Long) {
        prefs.edit().remove("$KEY_CUSTOM_PREFIX$songId").apply()
        sessionCache.remove(songId)
    }

    fun hasCustomVideoCover(songId: Long): Boolean {
        return !prefs.getString("$KEY_CUSTOM_PREFIX$songId", null).isNullOrBlank()
    }

    fun invalidateCache(songId: Long) {
        sessionCache.remove(songId)
    }

    suspend fun resolveVideoForSong(song: MediaModel): ResolvedVideoCover? = withContext(Dispatchers.IO) {
        try {
            // 1. Video personalizado elegido por el usuario
            val customUriStr = prefs.getString("$KEY_CUSTOM_PREFIX${song.id}", null)
            if (!customUriStr.isNullOrBlank()) {
                return@withContext ResolvedVideoCover(Uri.parse(customUriStr), "Video Elegido")
            }

            // 1.5 Video guardado para modo Offline
            if (hasOfflineVideoCover(song.id)) {
                val resolved = ResolvedVideoCover(Uri.fromFile(getOfflineFile(song.id)), "Video Offline")
                sessionCache[song.id] = resolved
                return@withContext resolved
            }

            // Revisar caché en memoria
            if (sessionCache.containsKey(song.id)) {
                return@withContext sessionCache[song.id]
            }

            // 2. Buscar video local coincidente en MediaStore (cero datos móviles)
            val localMatch = findMatchingLocalVideo(song)
            if (localMatch != null) {
                val resolved = ResolvedVideoCover(localMatch, "Video Local")
                sessionCache[song.id] = resolved
                return@withContext resolved
            }

            // 3. Buscar videoclip oficial en YouTube y resolver stream de video
            val cleaned = MediaTitleCleaner.clean(song.title, song.artist)
            val artistPart = (cleaned.artist ?: song.artist)
                .takeIf { it.isNotBlank() && !it.equals("<unknown>", true) && !it.equals("Artista Desconocido", true) }
                ?: ""
            val query = "$artistPart ${cleaned.title} official video".trim()
            if (query.length >= 3) {
                val results = ytRepo.searchYouTube(query)
                val topVideo = results.firstOrNull()
                if (topVideo != null) {
                    val cleanVideoId = topVideo.id.removePrefix("yt_")
                    val resolvedPair = ytRepo.resolveVideoStreamWithAgent(cleanVideoId)
                        ?: ytRepo.queryCobaltApi(cleanVideoId, isVideo = true)?.let {
                            Pair(it, "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                        }
                    if (resolvedPair != null && resolvedPair.first.startsWith("http")) {
                        val resolved = ResolvedVideoCover(
                            uri = Uri.parse(resolvedPair.first),
                            sourceLabel = "Video Oficial",
                            userAgent = resolvedPair.second
                        )
                        sessionCache[song.id] = resolved
                        return@withContext resolved
                    }
                }
            }
        } catch (t: Throwable) {
            AppLog.w(TAG, "No se pudo resolver video para ${song.title}: ${t.message}")
        }

        sessionCache[song.id] = null
        null
    }

    private fun findMatchingLocalVideo(song: MediaModel): Uri? {
        return try {
            val cleanedTitle = MediaTitleCleaner.clean(song.title, song.artist).title
                .lowercase()
                .replace(Regex("[^a-z0-9 ]"), " ")
                .trim()
            val tokens = cleanedTitle.split(Regex("\\s+")).filter { it.length >= 3 }.take(3)
            if (tokens.isEmpty()) return null

            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.TITLE
            )
            appContext.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)

                var checked = 0
                while (cursor.moveToNext() && checked < 250) {
                    checked++
                    val name = (cursor.getString(nameCol) ?: "").lowercase()
                    val vTitle = (cursor.getString(titleCol) ?: "").lowercase()
                    val combined = "$name $vTitle"
                    if (tokens.all { combined.contains(it) }) {
                        val id = cursor.getLong(idCol)
                        return ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    }
                }
            }
            null
        } catch (t: Throwable) {
            AppLog.w(TAG, "Error buscando video local: ${t.message}")
            null
        }
    }

    companion object {
        private const val TAG = "VideoCoverManager"
        private const val KEY_ENABLED = "video_cover_enabled"
        private const val KEY_CUSTOM_PREFIX = "custom_video_"

        @Volatile
        private var INSTANCE: VideoCoverManager? = null

        fun getInstance(context: Context): VideoCoverManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: VideoCoverManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
