package com.auraplayer.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.auraplayer.data.model.MediaModel
import com.auraplayer.util.AppLog
import com.auraplayer.util.MediaTitleCleaner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class MediaRepository(private val context: Context) {

    companion object {
        private const val TAG = "MediaRepository"
        private val VIDEO_EXTENSIONS = setOf(
            "mp4", "mkv", "webm", "avi", "3gp", "mov", "flv", "wmv", "ts", "m4v", "mpg", "mpeg"
        )
        private val CALL_RECORDING_DIR_PREFIXES = listOf(
            "callrec", "call_rec", "call-rec", "call rec",
            "autocallrecorder", "cube_recorder", "phonerecord", "voicecall",
            "grabacion_llamada", "grabacion-llamada", "grabacion de llamada",
            "grabaciones_llamada", "grabaciones de llamadas",
            "llamada_", "llamada-", "llamadas "
        )
        private val CALL_RECORDING_FILE_REGEX = Regex(
            "^(?:" +
                "callrec.*|" +
                "call[ _-]?rec(?:ording)?.*|" +
                "call[ _-]?(?:\\d{6,}|\\d{4}[-_]\\d{2}[-_]\\d{2}).*|" +
                "acr[_-].*|" +
                "llamada[ _-]?(?:\\d{6,}|\\d{4}[-_]\\d{2}[-_]\\d{2}|grabada|recibida|perdida|realizada|entrante|saliente).*|" +
                "grabaci[oó]n(?:es)?[ _-]?(?:de[ _-])?llamadas?.*|" +
                "autocallrecorder.*|" +
                "cube[_-]?recorder.*|" +
                "phonerecord.*|" +
                "voicecall.*" +
            ")$"
        )

        private fun pathSegments(path: String): List<String> =
            path.replace('\\', '/').lowercase().split('/').filter { it.isNotBlank() }

        private fun hasDirectorySegment(segments: List<String>, segment: String): Boolean =
            segments.size > 1 && segments.dropLast(1).any { it == segment }

        private fun hasDirectorySequence(segments: List<String>, sequence: List<String>): Boolean {
            val directories = segments.dropLast(1)
            if (directories.size < sequence.size) return false
            return (0..directories.size - sequence.size).any { start ->
                sequence.indices.all { offset -> directories[start + offset] == sequence[offset] }
            }
        }

        private fun isCallRecordingDirectory(segment: String): Boolean {
            if (segment == "call" || segment == "calls" || segment == "llamada" || segment == "llamadas") return true
            return CALL_RECORDING_DIR_PREFIXES.any { segment.startsWith(it) }
        }

        private fun isCallRecording(segments: List<String>): Boolean {
            if (segments.isEmpty()) return false
            val directories = segments.dropLast(1)
            if (directories.any { isCallRecordingDirectory(it) }) return true
            return CALL_RECORDING_FILE_REGEX.matches(segments.last())
        }
    }

    val coverArtManager = CoverArtManager(context)

    suspend fun loadAudioFiles(): List<MediaModel> = withContext(Dispatchers.IO) {
        val audioList = mutableListOf<MediaModel>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.ALBUM_ID
        )

        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        val vaultManager = VaultManager(context)
        val localMusicRepository = LocalMusicRepository(context)

        val parseCursor: (android.database.Cursor) -> Unit = { cursor ->
            val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
            val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val dateAddedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
            val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)

            while (cursor.moveToNext()) {
                val id = if (idCol >= 0) cursor.getLong(idCol) else 0L
                if (id == 0L) continue

                val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else -1L
                val rawTitle = if (titleCol >= 0) cursor.getString(titleCol) ?: "Unknown Title" else "Unknown Title"
                val rawArtist = if (artistCol >= 0) cursor.getString(artistCol) ?: "Unknown Artist" else "Unknown Artist"
                val rawAlbum = if (albumCol >= 0) cursor.getString(albumCol) ?: "Unknown Album" else "Unknown Album"
                val duration = if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                val data = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L

                // 1. Skip if empty, inside vault, or marked as hidden
                if (data.isBlank() || vaultManager.isPathHidden(data)) {
                    continue
                }

                // 2. Filter out video files and downloaded video audios from music library
                val segments = pathSegments(data)
                val fileNameLower = segments.lastOrNull() ?: ""
                val ext = if (fileNameLower.contains('.')) fileNameLower.substringAfterLast('.').lowercase() else ""
                val isVideoExt = ext in VIDEO_EXTENSIONS
                val isVideoPath = hasDirectorySegment(segments, "whatsapp video") ||
                                  hasDirectorySegment(segments, "telegram video") ||
                                  hasDirectorySegment(segments, "movies") ||
                                  hasDirectorySegment(segments, "dcim") ||
                                  hasDirectorySegment(segments, "snaptube video") ||
                                  hasDirectorySequence(segments, listOf("snaptube", "download", "video")) ||
                                  (hasDirectorySegment(segments, "tiktok") && isVideoExt)
                if (isVideoExt || isVideoPath) {
                    continue
                }

                // 3. Filter out call recordings / audios de llamadas telefónicas
                if (isCallRecording(segments)) {
                    continue
                }

                val rawDateAdded = if (dateAddedCol >= 0) {
                    try { cursor.getLong(dateAddedCol) } catch (_: Exception) { 0L }
                } else 0L
                val dateAdded = if (rawDateAdded > 0L) rawDateAdded else {
                    try {
                        if (data.isNotBlank()) File(data).lastModified() / 1000L else 0L
                    } catch (_: Exception) { 0L }
                }

                // Clean artist & title if MediaStore indexed file as "Artist - Title" with unknown artist
                var finalArtist = if (rawArtist.equals("<unknown>", ignoreCase = true) || rawArtist.equals("Unknown Artist", ignoreCase = true) || rawArtist.isBlank()) {
                    "Artista desconocido"
                } else rawArtist

                var finalTitle = rawTitle
                if ((finalArtist == "Artista desconocido" || finalArtist.startsWith("Unknown")) && rawTitle.contains(" - ")) {
                    finalArtist = rawTitle.substringBefore(" - ").trim()
                    finalTitle = rawTitle.substringAfter(" - ").trim()
                }

                // Also check if filename has "Artist - Title" (common for downloaded songs)
                if (data.isNotBlank()) {
                    try {
                        val file = File(data)
                        val fileNameNoExt = file.nameWithoutExtension
                        if ((finalArtist == "Artista desconocido" || finalArtist.isBlank()) && fileNameNoExt.contains(" - ")) {
                            finalArtist = fileNameNoExt.substringBefore(" - ").replace("_", " ").trim()
                            if (finalTitle.isBlank() || finalTitle == rawTitle || finalTitle.contains("_")) {
                                finalTitle = fileNameNoExt.substringAfter(" - ").replace("_", " ").trim()
                            }
                        }
                    } catch (e: Exception) { AppLog.d(TAG, "No se pudo interpretar artista/título desde el nombre del archivo", e) }
                }

                // Limpieza visual de etiquetas de YouTube/descargas ("Official Video", "Artista - Título", canales VEVO/Topic).
                val cleanedTags = MediaTitleCleaner.cleanTrack(finalTitle, finalArtist)
                finalTitle = cleanedTags.title
                finalArtist = cleanedTags.artist

                val album = if (rawAlbum.equals("<unknown>", ignoreCase = true) || rawAlbum.equals("Unknown Album", ignoreCase = true) || rawAlbum.isBlank()) {
                    "Álbum desconocido"
                } else rawAlbum

                val contentUri = ContentUris.withAppendedId(collection, id)

                val mediaStoreArtUri = if (albumId > 0) {
                    ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
                } else null

                // 1. Verificar carátula local persistente guardada previamente en disco
                val localCoverUri = coverArtManager.getLocalCoverUri(id, finalArtist, finalTitle, data)
                    ?: coverArtManager.getLocalCoverUri(id, rawArtist, rawTitle, data)

                // 2. Carátula de MediaStore o, si falta, arte embebido en el archivo.
                val finalArtworkUri = localCoverUri
                    ?: mediaStoreArtUri
                    ?: localMusicRepository.extractEmbeddedArtUri(id, contentUri.toString())

                val folderName = try {
                    if (data.isNotBlank()) File(data).parentFile?.name ?: "Música" else "Música"
                } catch (e: Exception) {
                    "Música"
                }

                val mediaModel = MediaModel(
                    id = id,
                    title = finalTitle,
                    artist = finalArtist,
                    album = album,
                    duration = duration,
                    uri = contentUri,
                    artworkUri = finalArtworkUri,
                    isVideo = false,
                    folderName = folderName,
                    path = data,
                    size = size,
                    dateAdded = dateAdded,
                    source = LocalMusicMapper.SOURCE_LABEL,
                    realSourceName = LocalMusicMapper.REAL_SOURCE,
                    bitrateKbps = LocalMusicMapper.estimatedBitrateKbps(size, duration),
                    audioFormat = LocalMusicMapper.extensionOf(data),
                    isPreview = false,
                    isDownloadable = true,
                    streamUrl = contentUri.toString()
                )

                audioList.add(mediaModel)
            }
        }

        // Strategy 1: Standard broad query for Android MediaStore
        val primarySelection = "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= 0 OR ${MediaStore.Audio.Media.DURATION} IS NULL OR ${MediaStore.Audio.Media.DATA} LIKE '%DaVEPlayer%')"
        try {
            context.contentResolver.query(collection, projection, primarySelection, null, sortOrder)?.use { cursor ->
                parseCursor(cursor)
            }
        } catch (e: Exception) {
            AppLog.e(TAG, "Fallo al consultar MediaStore para cargar canciones", e)
        }

        // Strategy 2 (Fallback): If query returned 0 items (OEM ROM restriction or provider issue), query without selection
        if (audioList.isEmpty()) {
            try {
                context.contentResolver.query(collection, projection, null, null, null)?.use { cursor ->
                    parseCursor(cursor)
                }
            } catch (e: Exception) {
                AppLog.e(TAG, "Fallo en la consulta de audio sin filtro (fallback)", e)
            }
        }

        // 3. Pistas locales añadidas vía SAF (persistidas en preferencias).
        try {
            localMusicRepository.loadSafTracks().forEach { info ->
                val uri = Uri.parse(info.uriString)
                val artUri = info.artworkUriString?.let { Uri.parse(it) }
                val model = LocalMusicMapper.toMediaModel(info, uri, artUri)
                if (audioList.none { it.path == model.path || it.id == model.id }) {
                    audioList.add(model)
                }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudieron cargar las pistas locales SAF (${e.javaClass.simpleName})")
        }

        audioList.distinctBy { it.path }
    }

    suspend fun loadVideoFiles(): List<MediaModel> = withContext(Dispatchers.IO) {
        val videoList = mutableListOf<MediaModel>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.SIZE
        )

        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"
        val vaultManager = VaultManager(context)

        try {
            context.contentResolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
                val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)

                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else 0L
                    if (id == 0L) continue

                    val title = if (titleCol >= 0) cursor.getString(titleCol) ?: "Video" else "Video"
                    val duration = if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                    val data = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L

                    // 1. Skip if empty, inside vault, or marked as hidden
                    if (data.isBlank() || vaultManager.isPathHidden(data)) {
                        continue
                    }

                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val file = File(data)
                    val isReadable = try {
                        if (file.exists() && file.length() > 0L) {
                            true
                        } else {
                            context.contentResolver.openAssetFileDescriptor(contentUri, "r")?.use { true } ?: false
                        }
                    } catch (_: Exception) { false }

                    if (!isReadable) {
                        continue
                    }

                    val folderName = try {
                        file.parentFile?.name ?: "Videos"
                    } catch (e: Exception) {
                        "Videos"
                    }

                    videoList.add(
                        MediaModel(
                            id = id,
                            title = title,
                            artist = folderName,
                            album = "Videos",
                            duration = duration,
                            uri = contentUri,
                            artworkUri = contentUri,
                            isVideo = true,
                            folderName = folderName,
                            path = data,
                            size = size
                        )
                    )
                }
            }
        } catch (e: Exception) {
            AppLog.e(TAG, "Fallo al consultar MediaStore para cargar videos", e)
        }

        videoList
    }

    suspend fun loadPhotoFiles(): List<MediaModel> = withContext(Dispatchers.IO) {
        val photoList = mutableListOf<MediaModel>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.SIZE
        )

        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        val vaultManager = VaultManager(context)

        try {
            context.contentResolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)

                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else 0L
                    if (id == 0L) continue

                    val title = if (titleCol >= 0) cursor.getString(titleCol) ?: "Foto" else "Foto"
                    val data = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L

                    if (data.isBlank() || vaultManager.isPathHidden(data)) {
                        continue
                    }

                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val file = File(data)
                    val isReadable = try {
                        if (file.exists() && file.length() > 0L) {
                            true
                        } else {
                            context.contentResolver.openAssetFileDescriptor(contentUri, "r")?.use { true } ?: false
                        }
                    } catch (_: Exception) { false }

                    if (!isReadable) {
                        continue
                    }

                    val folderName = try {
                        file.parentFile?.name ?: "Fotos"
                    } catch (_: Exception) {
                        "Fotos"
                    }

                    photoList.add(
                        MediaModel(
                            id = id,
                            title = title,
                            artist = folderName,
                            album = "Fotos",
                            duration = 0L,
                            uri = contentUri,
                            artworkUri = contentUri,
                            isVideo = false,
                            folderName = folderName,
                            path = data,
                            size = size
                        )
                    )
                }
            }
        } catch (e: Exception) {
            AppLog.e(TAG, "Fallo al consultar MediaStore para cargar fotos", e)
        }

        photoList
    }

    val favoritesManager = FavoritesManager(context)

    suspend fun deleteAudioFile(song: MediaModel): Boolean = withContext(Dispatchers.IO) {
        var fileDeleted = false
        var resolverDeleted = false

        // 1. Try physical file deletion
        try {
            if (song.path.isNotEmpty()) {
                val file = File(song.path)
                if (file.exists()) {
                    fileDeleted = file.delete()
                }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Fallo al eliminar el archivo físico del audio", e)
        }

        // 2. Try MediaStore content resolver deletion
        try {
            val rows = context.contentResolver.delete(song.uri, null, null)
            if (rows > 0) resolverDeleted = true
        } catch (e: Exception) {
            // Ignored if handled via MediaStore.createDeleteRequest
        }

        // 3. Scan file path to synchronize MediaStore
        try {
            if (song.path.isNotEmpty()) {
                android.media.MediaScannerConnection.scanFile(
                    context,
                    arrayOf(song.path),
                    null,
                    null
                )
            }
        } catch (e: Exception) {
            AppLog.d(TAG, "No se pudo reescanear la ruta en MediaStore tras borrar", e)
        }

        // 4. Clean local artwork cache
        cleanupSongCache(song)

        fileDeleted || resolverDeleted
    }

    fun cleanupSongCache(song: MediaModel) {
        try {
            val coverById = File(context.filesDir, "covers/${song.id}.jpg")
            if (coverById.exists()) coverById.delete()
        } catch (e: Exception) {
            AppLog.d(TAG, "No se pudo limpiar la caché de carátula de la canción", e)
        }
    }

    suspend fun rescanDownloadDirectories() = withContext(Dispatchers.IO) {
        try {
            val pathsToScan = mutableListOf<String>()
            val extStorage = android.os.Environment.getExternalStorageDirectory()
            val candidateDirs = listOf(
                File(extStorage, "Music/DaVEPlayer"),
                File(extStorage, "Movies/DaVEPlayer"),
                File(extStorage, "Download/DaVEPlayer"),
                File(extStorage, "Download"),
                File(extStorage, "Download/Snaptube"),
                File(extStorage, "snaptube/download"),
                File(extStorage, "Music"),
                File(extStorage, "Music/Snaptube"),
                File(extStorage, "Movies"),
                File(extStorage, "DCIM/Camera"),
                File(extStorage, "WhatsApp/Media/WhatsApp Audio"),
                File(extStorage, "WhatsApp/Media/WhatsApp Video"),
                File(extStorage, "Telegram/Telegram Audio"),
                File(extStorage, "Telegram/Telegram Video")
            )
            val supportedExtensions = setOf(
                "mp3", "m4a", "flac", "wav", "aac", "opus", "ogg",
                "mp4", "mkv", "webm", "avi", "3gp", "mov"
            )
            for (dir in candidateDirs) {
                if (dir.exists() && dir.isDirectory) {
                    dir.listFiles()?.forEach { file ->
                        if (file.isFile && file.extension.lowercase() in supportedExtensions) {
                            pathsToScan.add(file.absolutePath)
                        }
                    }
                }
            }
            if (pathsToScan.isNotEmpty()) {
                android.media.MediaScannerConnection.scanFile(
                    context,
                    pathsToScan.toTypedArray(),
                    null,
                    null
                )
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo reescanear las carpetas de descargas", e)
        }
    }
}

