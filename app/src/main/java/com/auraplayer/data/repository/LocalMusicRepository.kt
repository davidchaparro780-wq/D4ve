package com.auraplayer.data.repository

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.model.TrackMetadata
import com.auraplayer.util.AppLog
import org.json.JSONArray

/**
 * Metadatos crudos de una pista local (MediaStore o SAF).
 * Modelo puro para poder testear el mapeo a [TrackMetadata]/[MediaModel] en JVM.
 */
data class LocalTrackInfo(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uriString: String,
    val path: String = "",
    val size: Long = 0L,
    val dateAddedSec: Long = 0L,
    val format: String = "mp3",
    val artworkUriString: String? = null,
    val fromSaf: Boolean = false,
    /** Nombre original del archivo (sobre todo para pistas SAF, que no tienen ruta física). */
    val displayName: String = "",
)

/**
 * Lógica pura de la fuente "Música local"/"Dispositivo".
 *
 * - Formatos soportados: mp3, flac, m4a, ogg y wav.
 * - Mapea a [TrackMetadata] con `realSourceName = "local"`, `isDownloadable = true`
 *   y URI local reproducible por Media3.
 */
object LocalMusicMapper {
    val SUPPORTED_EXTENSIONS = setOf("mp3", "flac", "m4a", "ogg", "wav")
    const val SOURCE_LABEL = "Música local"
    const val REAL_SOURCE = "local"
    const val DISPLAY_SOURCE_ALT = "Dispositivo"

    fun extensionOf(nameOrPath: String): String {
        val clean = nameOrPath.substringBefore('?').substringBefore('#').trim()
        val ext = clean.substringAfterLast('.', "").lowercase()
        return if (ext in SUPPORTED_EXTENSIONS) ext else if (ext.isBlank()) "mp3" else ext
    }

    fun isSupportedFile(nameOrPath: String): Boolean {
        val clean = nameOrPath.substringBefore('?').substringBefore('#').trim()
        val ext = clean.substringAfterLast('.', "").lowercase()
        return ext in SUPPORTED_EXTENSIONS
    }

    fun formatFromMimeType(mime: String?): String? = when (mime?.lowercase()?.substringBefore(';')?.trim()) {
        "audio/mpeg", "audio/mp3" -> "mp3"
        "audio/flac", "audio/x-flac" -> "flac"
        "audio/mp4", "audio/m4a", "audio/x-m4a", "audio/aac" -> "m4a"
        "audio/ogg", "audio/vorbis", "audio/opus" -> "ogg"
        "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
        else -> null
    }

    fun cleanText(raw: String?, fallback: String): String {
        val value = raw?.trim().orEmpty()
        if (value.isBlank() || value.equals("<unknown>", ignoreCase = true) ||
            value.equals("unknown", ignoreCase = true) ||
            value.startsWith("Unknown ", ignoreCase = true)
        ) {
            return fallback
        }
        return value.replace('_', ' ').replace(Regex("\\s+"), " ").trim()
    }

    fun fileNameWithoutExtension(pathOrName: String): String {
        val name = pathOrName.substringAfterLast('/').substringAfterLast('\\')
        val noQuery = name.substringBefore('?').substringBefore('#')
        val dot = noQuery.lastIndexOf('.')
        return if (dot > 0) noQuery.substring(0, dot) else noQuery
    }

    /** Separa "Artista - Título" del nombre de archivo si existe. */
    fun splitArtistTitle(fileName: String): Pair<String, String>? {
        val base = fileNameWithoutExtension(fileName)
        val idx = base.indexOf(" - ")
        if (idx <= 0 || idx >= base.length - 3) return null
        val artist = base.substring(0, idx).trim()
        val title = base.substring(idx + 3).trim()
        if (artist.isBlank() || title.isBlank()) return null
        return artist to title
    }

    fun displayTitle(rawTitle: String?, fileName: String): String {
        val fallback = splitArtistTitle(fileName)?.second ?: fileNameWithoutExtension(fileName).ifBlank { "Pista local" }
        return cleanText(rawTitle, fallback)
    }

    fun displayArtist(rawArtist: String?, fileName: String): String {
        val fallback = splitArtistTitle(fileName)?.first ?: "Artista desconocido"
        return cleanText(rawArtist, fallback)
    }

    fun displayAlbum(rawAlbum: String?): String = cleanText(rawAlbum, "Álbum desconocido")

    fun estimatedBitrateKbps(sizeBytes: Long, durationMs: Long): Int {
        if (sizeBytes <= 0L || durationMs <= 0L) return 0
        val seconds = (durationMs / 1000L).coerceAtLeast(1L)
        return ((sizeBytes * 8L) / seconds / 1000L).toInt().coerceAtLeast(0)
    }

    fun isLocalTrack(song: MediaModel): Boolean =
        song.realSourceName.equals(REAL_SOURCE, ignoreCase = true) ||
            song.source.contains("música local", ignoreCase = true) ||
            song.source.contains("musica local", ignoreCase = true) ||
            song.source.contains("dispositivo", ignoreCase = true)

    /** ID numérico estable y positivo para una URI SAF (sin colisionar con IDs MediaStore). */
    fun stableIdForUri(uriString: String): Long {
        var hash = -0x340d631b7bdddcdbL // FNV-1a offset basis
        for (ch in "local:$uriString") {
            hash = hash xor ch.code.toLong()
            hash *= 0x100000001b3L
        }
        val positive = hash and 0x3FFFFFFFFFFFFFFFL
        return positive or 0x4000000000000000L
    }

    fun toTrackMetadata(info: LocalTrackInfo): TrackMetadata = TrackMetadata(
        id = info.id.toString(),
        title = info.title,
        artist = info.artist,
        album = info.album,
        source = SOURCE_LABEL,
        realSourceName = REAL_SOURCE,
        bitrateKbps = estimatedBitrateKbps(info.size, info.durationMs),
        format = info.format.ifBlank { "mp3" },
        isPreview = false,
        isDownloadable = true,
        rawTrackId = "",
        streamUrl = info.uriString,
        durationMs = info.durationMs.coerceAtLeast(0L),
        artworkUrl = info.artworkUriString
    )

    fun toMediaModel(info: LocalTrackInfo, uri: Uri, artworkUri: Uri?): MediaModel = MediaModel(
        id = info.id,
        title = info.title,
        artist = info.artist,
        album = info.album,
        duration = info.durationMs.coerceAtLeast(0L),
        uri = uri,
        artworkUri = artworkUri,
        isVideo = false,
        folderName = if (info.fromSaf) "Selección local" else "Música local",
        path = info.path.ifBlank { info.uriString },
        size = info.size,
        dateAdded = info.dateAddedSec,
        source = SOURCE_LABEL,
        realSourceName = REAL_SOURCE,
        bitrateKbps = estimatedBitrateKbps(info.size, info.durationMs),
        audioFormat = info.format.ifBlank { "mp3" },
        isPreview = false,
        isDownloadable = true,
        rawTrackId = "",
        streamUrl = info.uriString
    )
}

/**
 * Repositorio de música local:
 * - MediaStore (Android 10+ / legacy) para la biblioteca general.
 * - SAF (`OpenMultipleDocuments`) como alternativa cuando el permiso está denegado
 *   o para añadir archivos concretos. Las URIs se persisten en preferencias.
 * - Lectura de título/artista/álbum/duración y carátula embebida con
 *   [MediaMetadataRetriever].
 */
class LocalMusicRepository(private val context: Context) {

    companion object {
        private const val TAG = "LocalMusicRepository"
        private const val PREFS_NAME = "dave_local_music_prefs"
        private const val KEY_SAF_URIS = "saf_uris"
        private const val ART_DIR = "local_art"
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun safUris(): List<String> {
        val raw = prefs.getString(KEY_SAF_URIS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i, "").trim()
                    if (value.isNotBlank()) add(value)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun hasSafUris(): Boolean = safUris().isNotEmpty()

    fun addSafUris(uris: Collection<String>): Int {
        val current = safUris().toMutableList()
        var added = 0
        uris.forEach { raw ->
            val clean = raw.trim()
            if (clean.isNotBlank() && clean !in current) {
                current.add(clean)
                added++
            }
        }
        if (added > 0) {
            prefs.edit().putString(KEY_SAF_URIS, JSONArray(current).toString()).apply()
        }
        return added
    }

    fun removeSafUri(uriString: String) {
        val next = safUris().filterNot { it == uriString }
        prefs.edit().putString(KEY_SAF_URIS, JSONArray(next).toString()).apply()
    }

    fun loadSafTracks(): List<LocalTrackInfo> {
        val result = mutableListOf<LocalTrackInfo>()
        safUris().forEach { uriString ->
            try {
                readSafTrack(uriString)?.let { result.add(it) }
            } catch (e: SecurityException) {
                AppLog.w(TAG, "Permiso SAF revocado para una pista local; se omite")
            } catch (e: Exception) {
                AppLog.w(TAG, "No se pudo leer una pista SAF (${e.javaClass.simpleName})")
            }
        }
        return result
    }

    private fun displayNameFor(uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            } ?: uri.lastPathSegment ?: "pista_local"
        } catch (_: Exception) {
            uri.lastPathSegment ?: "pista_local"
        }
    }

    private fun sizeFor(uri: Uri): Long =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && c.moveToFirst() && !c.isNull(idx)) c.getLong(idx) else 0L
            } ?: 0L
        }.getOrDefault(0L)

    fun readSafTrack(uriString: String): LocalTrackInfo? {
        val uri = Uri.parse(uriString)
        val displayName = displayNameFor(uri)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
            val ext = displayName.substringAfterLast('.', "").lowercase().takeIf { it in LocalMusicMapper.SUPPORTED_EXTENSIONS }
                ?: LocalMusicMapper.formatFromMimeType(mime)
                ?: return null
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            if (hasAudio == "no") return null
            val rawTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val rawArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            val rawAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val id = LocalMusicMapper.stableIdForUri(uriString)
            val artUri = saveEmbeddedArt(id, retriever.embeddedPicture)
            return LocalTrackInfo(
                id = id,
                title = LocalMusicMapper.displayTitle(rawTitle, displayName),
                artist = LocalMusicMapper.displayArtist(rawArtist, displayName),
                album = LocalMusicMapper.displayAlbum(rawAlbum),
                durationMs = duration.coerceAtLeast(0L),
                uriString = uriString,
                path = uriString,
                size = sizeFor(uri),
                dateAddedSec = System.currentTimeMillis() / 1000L,
                format = ext,
                artworkUriString = artUri?.toString(),
                fromSaf = true,
                displayName = displayName,
            )
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    /** Extrae la carátula embebida de una pista (MediaStore o SAF) y la guarda en disco. */
    fun extractEmbeddedArtUri(songId: Long, uriString: String): Uri? {
        return try {
            val existing = artFile(songId)
            if (existing.exists() && existing.length() > 0L) return Uri.fromFile(existing)
            val retriever = MediaMetadataRetriever()
            try {
                val uri = Uri.parse(uriString)
                if (uriString.startsWith("content://")) {
                    retriever.setDataSource(context, uri)
                } else {
                    retriever.setDataSource(uriString)
                }
                saveEmbeddedArt(songId, retriever.embeddedPicture)
            } finally {
                try { retriever.release() } catch (_: Exception) {}
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun artFile(songId: Long) = java.io.File(context.filesDir, "$ART_DIR/local_$songId.jpg")

    private fun saveEmbeddedArt(songId: Long, bytes: ByteArray?): Uri? {
        if (bytes == null || bytes.isEmpty()) return null
        return try {
            val file = artFile(songId)
            file.parentFile?.mkdirs()
            if (!file.exists() || file.length().toInt() != bytes.size) {
                file.writeBytes(bytes)
            }
            Uri.fromFile(file)
        } catch (_: Exception) {
            null
        }
    }

    /** Consulta MediaStore para pistas locales soportadas (mp3/flac/m4a/ogg/wav). */
    fun queryMediaStoreLocalTracks(): List<LocalTrackInfo> {
        val result = mutableListOf<LocalTrackInfo>()
        val collection = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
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
            MediaStore.Audio.Media.DATE_ADDED
        )
        try {
            context.contentResolver.query(
                collection,
                projection,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else 0L
                    if (id <= 0L) continue
                    val data = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                    if (!LocalMusicMapper.isSupportedFile(data)) continue
                    val duration = if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                    if (duration in 1..2000L) continue
                    val title = if (titleCol >= 0) cursor.getString(titleCol) else null
                    val artist = if (artistCol >= 0) cursor.getString(artistCol) else null
                    val album = if (albumCol >= 0) cursor.getString(albumCol) else null
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val date = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                    val uri = ContentUris.withAppendedId(collection, id).toString()
                    result.add(
                        LocalTrackInfo(
                            id = id,
                            title = LocalMusicMapper.displayTitle(title, data),
                            artist = LocalMusicMapper.displayArtist(artist, data),
                            album = LocalMusicMapper.displayAlbum(album),
                            durationMs = duration.coerceAtLeast(0L),
                            uriString = uri,
                            path = data,
                            size = size,
                            dateAddedSec = date,
                            format = LocalMusicMapper.extensionOf(data),
                            artworkUriString = extractEmbeddedArtUri(id, uri)?.toString(),
                            fromSaf = false
                        )
                    )
                }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo consultar MediaStore para música local (${e.javaClass.simpleName})")
        }
        return result
    }
}
