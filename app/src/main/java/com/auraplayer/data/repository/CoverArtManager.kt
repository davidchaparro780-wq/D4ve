package com.auraplayer.data.repository

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import coil.annotation.ExperimentalCoilApi
import com.auraplayer.data.model.MediaModel
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class CoverArtManager(private val context: Context) {

    companion object {
        private const val TAG = "CoverArtManager"
    }

    private val coversDir = File(context.filesDir, "covers").apply {
        if (!exists()) mkdirs()
    }

    private val enrichmentRepository: TrackEnrichmentRepository by lazy {
        TrackEnrichmentRepository(context)
    }

    private fun isNetworkOnline(): Boolean = try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        val network = cm?.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (_: Exception) {
        false
    }

    private fun isDataSaverActive(): Boolean = try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        cm?.restrictBackgroundStatus == android.net.ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
    } catch (_: Exception) {
        false
    }

    /**
     * Enriquecimiento vía APIs públicas (iTunes/Deezer/MusicBrainz) con caché por fingerprint.
     * Respeta offline/Data Saver y nunca lanza excepciones hacia la reproducción.
     */
    private suspend fun enrichFromPublicApis(media: MediaModel): Uri? {
        return try {
            if (!TrackEnrichmentLogic.needsEnrichment(
                    title = media.title,
                    artist = media.artist,
                    album = media.album,
                    artworkUri = media.artworkUri?.toString(),
                    source = media.source,
                    realSourceName = media.realSourceName
                )
            ) return null
            val entry = enrichmentRepository.enrich(
                title = media.title,
                artist = media.artist,
                album = media.album,
                online = isNetworkOnline(),
                dataSaver = isDataSaverActive()
            ) ?: return null
            if (entry.negative) return null
            val cachedFile = enrichmentRepository.cachedArtworkFile(entry.fingerprint)
            val targetFile = File(coversDir, "${media.id}.jpg")
            if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 0L) {
                if (!targetFile.exists() || targetFile.length() == 0L) {
                    cachedFile.copyTo(targetFile, overwrite = true)
                }
                val cleanKey = sanitize("${media.artist}_${media.title}")
                val namedFile = File(coversDir, "$cleanKey.jpg")
                if (!namedFile.exists()) {
                    cachedFile.copyTo(namedFile, overwrite = true)
                }
                try { coil.Coil.imageLoader(context).memoryCache?.clear() } catch (_: Throwable) {}
                return Uri.parse("file://${targetFile.absolutePath}?t=${System.currentTimeMillis()}")
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    // Fast in-memory caches to avoid blocking the main UI thread with repeated disk and SharedPreferences access
    private val localCoverCache = java.util.concurrent.ConcurrentHashMap<String, Uri>()
    private val knownCoverFiles = java.util.Collections.synchronizedSet(HashSet<String>())
    @Volatile private var isFilesLoaded = false

    private fun ensureKnownFilesLoaded() {
        if (!isFilesLoaded) {
            synchronized(knownCoverFiles) {
                if (!isFilesLoaded) {
                    try {
                        coversDir.list()?.let { list ->
                            for (item in list) {
                                if (item.endsWith(".jpg", ignoreCase = true)) {
                                    knownCoverFiles.add(item)
                                }
                            }
                        }
                    } catch (_: Throwable) {}
                    isFilesLoaded = true
                }
            }
        }
    }

    /**
     * Returns a local saved cover Uri if available, otherwise null.
     */
    private val prefs = context.getSharedPreferences("dave_cover_registry", Context.MODE_PRIVATE)

    /**
     * Registers and saves cover art persistently across app restarts and rescans.
     */
    fun registerCover(title: String, artist: String, fileName: String, coverBytes: ByteArray) {
        try {
            val cleanKey = sanitize("${artist}_${title}")
            val namedFile = File(coversDir, "$cleanKey.jpg")
            FileOutputStream(namedFile).use { it.write(coverBytes) }
            val savedPath = namedFile.absolutePath
            val uri = Uri.fromFile(namedFile)

            ensureKnownFilesLoaded()
            knownCoverFiles.add("$cleanKey.jpg")
            localCoverCache[cleanKey] = uri

            // Enlazar alias y claves en SharedPreferences apuntando al archivo único para ahorrar almacenamiento
            val rawClean = cleanSearchTerm(title).lowercase().trim().replace(Regex("[^a-z0-9]"), "")
            if (rawClean.isNotBlank()) {
                prefs.edit().putString("cover_raw_$rawClean", savedPath).apply()
                knownCoverFiles.add("raw_$rawClean.jpg")
            }

            if (fileName.isNotBlank()) {
                val nameNoExt = fileName.substringBeforeLast(".")
                prefs.edit().putString("cover_file_${nameNoExt.lowercase().trim()}", savedPath).apply()
                knownCoverFiles.add("$nameNoExt.jpg")
            }

            val searchKey = cleanSearchTerm("$artist $title").lowercase().trim()
            if (searchKey.isNotBlank()) {
                prefs.edit().putString("cover_term_$searchKey", savedPath).apply()
            }
        } catch (e: Exception) {
            AppLog.e(TAG, "No se pudo guardar la carátula de forma persistente", e)
        }
    }

    /**
     * Returns a local saved cover Uri if available, otherwise null.
     */
    fun getLocalCoverUri(id: Long, artist: String, title: String, path: String? = null): Uri? {
        val cacheKey = "${id}_${artist}_${title}_${path ?: ""}"
        val cached = localCoverCache[cacheKey]
        if (cached != null) return cached

        ensureKnownFilesLoaded()

        if (id > 0) {
            val fName = "$id.jpg"
            if (knownCoverFiles.contains(fName)) {
                val uri = Uri.fromFile(File(coversDir, fName))
                localCoverCache[cacheKey] = uri
                return uri
            }
        }

        // 1. Check by file path / name if available
        if (!path.isNullOrBlank()) {
            val file = File(path)
            val nameNoExt = file.nameWithoutExtension
            val directName = "$nameNoExt.jpg"
            if (knownCoverFiles.contains(directName)) {
                val uri = Uri.fromFile(File(coversDir, directName))
                localCoverCache[cacheKey] = uri
                return uri
            }
            val sanitizedName = "${sanitize(nameNoExt)}.jpg"
            if (knownCoverFiles.contains(sanitizedName)) {
                val uri = Uri.fromFile(File(coversDir, sanitizedName))
                localCoverCache[cacheKey] = uri
                return uri
            }
            val savedPath = prefs.getString("cover_file_${nameNoExt.lowercase().trim()}", null)
            if (savedPath != null) {
                val f = File(savedPath)
                if (f.exists() && f.length() > 0) {
                    val uri = Uri.fromFile(f)
                    localCoverCache[cacheKey] = uri
                    return uri
                }
            }
        }

        // 2. Check by exact artist + title
        val cleanKey = sanitize("${artist}_${title}")
        val fileByName = "$cleanKey.jpg"
        if (knownCoverFiles.contains(fileByName)) {
            val uri = Uri.fromFile(File(coversDir, fileByName))
            localCoverCache[cacheKey] = uri
            return uri
        }

        // 3. Check by title only
        val cleanTitleKey = sanitize(title)
        val fileByTitle = "$cleanTitleKey.jpg"
        if (knownCoverFiles.contains(fileByTitle)) {
            val uri = Uri.fromFile(File(coversDir, fileByTitle))
            localCoverCache[cacheKey] = uri
            return uri
        }

        // 4. Check by raw alphanumeric key
        val rawClean = cleanSearchTerm(title).lowercase().trim().replace(Regex("[^a-z0-9]"), "")
        if (rawClean.isNotBlank()) {
            val rawName = "raw_$rawClean.jpg"
            if (knownCoverFiles.contains(rawName)) {
                val uri = Uri.fromFile(File(coversDir, rawName))
                localCoverCache[cacheKey] = uri
                return uri
            }
            val regPath = prefs.getString("cover_raw_$rawClean", null)
            if (regPath != null) {
                val f = File(regPath)
                if (f.exists() && f.length() > 0) {
                    val uri = Uri.fromFile(f)
                    localCoverCache[cacheKey] = uri
                    return uri
                }
            }
        }

        // 5. Check persistent term registry
        val searchKey = cleanSearchTerm("$artist $title").lowercase().trim()
        val regTermPath = prefs.getString("cover_term_$searchKey", null)
        if (regTermPath != null) {
            val f = File(regTermPath)
            if (f.exists() && f.length() > 0) {
                val uri = Uri.fromFile(f)
                localCoverCache[cacheKey] = uri
                return uri
            }
        }

        // 6. Fast memory-only fuzzy match over knownCoverFiles set (zero disk listFiles calls!)
        try {
            val cleanWords = cleanSearchTerm(title).lowercase().split(" ").filter { it.length > 3 }
            if (cleanWords.isNotEmpty()) {
                synchronized(knownCoverFiles) {
                    for (fName in knownCoverFiles) {
                        val noExt = fName.substringBeforeLast(".").lowercase()
                        if (cleanWords.all { noExt.contains(it) }) {
                            val uri = Uri.fromFile(File(coversDir, fName))
                            localCoverCache[cacheKey] = uri
                            return uri
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        return null
    }

    fun getLocalCoverUri(id: Long, artist: String, title: String): Uri? {
        return getLocalCoverUri(id, artist, title, null)
    }

    /**
     * Verifica si una pista ya cuenta con una carátula local guardada en disco.
     */
    fun hasLocalCover(id: Long, artist: String, title: String, path: String? = null): Boolean {
        return getLocalCoverUri(id, artist, title, path) != null
    }

    /**
     * Sincroniza y extrae todas las carátulas en segundo plano:
     * 1. Extracción local inmediata (tags ID3, loadThumbnail de Android 10+, carátulas de carpeta).
     * 2. Búsqueda remota vía iTunes y Deezer para pistas huérfanas sin carátula local.
     */
    suspend fun syncAllCoversInBackground(
        songs: List<MediaModel>,
        onCoversUpdated: suspend () -> Unit
    ) = withContext(Dispatchers.IO) {
        try {
            var updatedLocally = false

            // Fase 1: Extracción local sin red (ultra-rápida, lote controlado para proteger memoria)
            for (song in songs.take(20)) {
                val local = getLocalCoverUri(song.id, song.artist, song.title, song.path)
                if (local == null) {
                    val extracted = extractAndSaveEmbeddedArt(song)
                    if (extracted != null) {
                        updatedLocally = true
                    }
                }
            }

            if (updatedLocally) {
                onCoversUpdated()
            }
        } catch (_: Throwable) {}
    }

    /**
     * Auto-fetches and permanently saves cover art for any audio file.
     * 1. Checks embedded tags first (saves extracted bytes locally for fast access).
     * 2. If missing, queries iTunes / Apple Music online search API for high-res 600x600 artwork.
     * 3. Downloads and saves to persistent storage.
     */
    suspend fun autoFetchAndSaveCover(media: MediaModel): Uri? = withContext(Dispatchers.IO) {
        val existing = getLocalCoverUri(media.id, media.artist, media.title, media.path)
        if (existing != null) return@withContext existing

        // 1. Try extracting embedded picture / local thumbnail / folder art
        val embeddedSaved = extractAndSaveEmbeddedArt(media)
        if (embeddedSaved != null) return@withContext embeddedSaved

        // 2. Enriquecimiento con APIs públicas y caché por fingerprint (fuentes elegibles)
        val enrichedSaved = enrichFromPublicApis(media)
        if (enrichedSaved != null) return@withContext enrichedSaved

        // 3. Fallback: búsqueda online directa iTunes / Deezer
        val onlineSaved = fetchFromOnlineApi(media.title, media.artist, media.id)
        if (onlineSaved != null) return@withContext onlineSaved

        null
    }

    private fun extractAndSaveEmbeddedArt(media: MediaModel): Uri? {
        val bmp: android.graphics.Bitmap? = com.auraplayer.util.AudioArtworkResolver.resolveBitmap(context, media.uri, media.path, 512)
        if (bmp != null) {
            try {
                val targetFile = File(coversDir, "${media.id}.jpg")
                FileOutputStream(targetFile).use { out ->
                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
                }
                val cleanKey = sanitize("${media.artist}_${media.title}")
                val namedFile = File(coversDir, "$cleanKey.jpg")
                if (!namedFile.exists()) {
                    FileOutputStream(namedFile).use { out ->
                        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
                    }
                }
                return Uri.fromFile(targetFile)
            } catch (_: Exception) {}
        }
        return null
    }

    private fun fetchFromOnlineApi(title: String, artist: String, id: Long): Uri? {
        return try {
            val cleanTitle = cleanSearchTerm(title)
            val cleanArtist = if (artist.contains("unknown", ignoreCase = true) || artist.contains("desconocido", ignoreCase = true)) "" else cleanSearchTerm(artist)
            val query = "$cleanTitle $cleanArtist".trim()
            if (query.length < 2) return null

            val urlString = "https://itunes.apple.com/search?term=${URLEncoder.encode(query, "UTF-8")}&entity=song&limit=1"
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "AuraPlayer/1.0")
                }

                if (connection.responseCode == 200) {
                    val responseText = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(responseText)
                    val results = json.optJSONArray("results")
                    if (results != null && results.length() > 0) {
                        val first = results.getJSONObject(0)
                        var artUrl = first.optString("artworkUrl100")
                        if (artUrl.isNotEmpty()) {
                            // Upgrade to 600x600 high quality artwork
                            artUrl = artUrl.replace("100x100bb.jpg", "600x600bb.jpg")
                            val targetFile = File(coversDir, "$id.jpg")
                            downloadImageToFile(artUrl, targetFile)
                            if (targetFile.exists() && targetFile.length() > 0) {
                                val cleanKey = sanitize("${artist}_${title}")
                                val namedFile = File(coversDir, "$cleanKey.jpg")
                                if (!namedFile.exists()) {
                                    targetFile.copyTo(namedFile, overwrite = true)
                                }
                                try { coil.Coil.imageLoader(context).memoryCache?.clear() } catch (_: Throwable) {}
                                return Uri.parse("file://${targetFile.absolutePath}?t=${System.currentTimeMillis()}")
                            }
                        }
                    }
                }
            } finally {
                try { connection?.disconnect() } catch (_: Throwable) {}
            }

            // Fallback: Deezer API (covers Latin, Pop, Urban with 1000x1000 HD artwork)
            var dConn: HttpURLConnection? = null
            try {
                val deezerUrl = "https://api.deezer.com/search?q=${URLEncoder.encode(query, "UTF-8")}&limit=1"
                dConn = (URL(deezerUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "AuraPlayer/1.0")
                }
                if (dConn.responseCode == 200) {
                    val dText = dConn.inputStream.bufferedReader().use { it.readText() }
                    val dJson = JSONObject(dText)
                    val dData = dJson.optJSONArray("data")
                    if (dData != null && dData.length() > 0) {
                        val firstTrack = dData.getJSONObject(0)
                        val albumObj = firstTrack.optJSONObject("album")
                        val artUrl = albumObj?.optString("cover_xl")?.takeIf { it.isNotBlank() }
                            ?: albumObj?.optString("cover_big")?.takeIf { it.isNotBlank() }
                            ?: firstTrack.optJSONObject("artist")?.optString("picture_xl")
                        if (!artUrl.isNullOrEmpty()) {
                            val targetFile = File(coversDir, "$id.jpg")
                            downloadImageToFile(artUrl, targetFile)
                            if (targetFile.exists() && targetFile.length() > 0) {
                                val cleanKey = sanitize("${artist}_${title}")
                                val namedFile = File(coversDir, "$cleanKey.jpg")
                                if (!namedFile.exists()) {
                                    targetFile.copyTo(namedFile, overwrite = true)
                                }
                                try { coil.Coil.imageLoader(context).memoryCache?.clear() } catch (_: Exception) {}
                                return Uri.parse("file://${targetFile.absolutePath}?t=${System.currentTimeMillis()}")
                            }
                        }
                    }
                }
            } catch (de: Exception) {
                AppLog.d(TAG, "Deezer cover fetch fallback omitido: ${de.message}")
            } finally {
                try { dConn?.disconnect() } catch (_: Throwable) {}
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Saves a custom user-selected image from gallery persistently for this song ID.
     */
    @OptIn(ExperimentalCoilApi::class)
    fun saveCustomCoverFromUri(
        id: Long,
        sourceUri: Uri,
        title: String? = null,
        artist: String? = null,
        path: String? = null
    ): Uri? {
        try {
            val targetFile = File(coversDir, "$id.jpg")
            val bytes: ByteArray? = when (sourceUri.scheme) {
                "file" -> {
                    val f = File(sourceUri.path ?: "")
                    if (f.exists()) f.readBytes() else null
                }
                else -> {
                    if (sourceUri.scheme == null && sourceUri.path?.startsWith("/") == true) {
                        val f = File(sourceUri.path ?: "")
                        if (f.exists()) f.readBytes() else null
                    } else {
                        try {
                            context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                        } catch (se: Exception) {
                            AppLog.w(TAG, "No se pudo abrir stream de sourceUri, intentando resolver path", se)
                            sourceUri.path?.let { p ->
                                val f = File(p)
                                if (f.exists()) f.readBytes() else null
                            }
                        }
                    }
                }
            }

            if (bytes != null && bytes.isNotEmpty()) {
                var savedSuccessfully = false
                try {
                    val boundsOptions = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOptions)
                    val maxDim = Math.max(boundsOptions.outWidth, boundsOptions.outHeight)
                    var inSampleSize = 1
                    while (maxDim / (inSampleSize * 2) >= 800) {
                        inSampleSize *= 2
                    }
                    val decodeOptions = android.graphics.BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
                    val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
                    if (bmp != null) {
                        FileOutputStream(targetFile).use { out ->
                            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
                        }
                        bmp.recycle()
                        savedSuccessfully = true
                    }
                } catch (_: Throwable) {}

                if (!savedSuccessfully) {
                    FileOutputStream(targetFile).use { it.write(bytes) }
                }

                if (!title.isNullOrBlank() && !artist.isNullOrBlank()) {
                    val cleanKey = sanitize("${artist}_${title}")
                    val namedFile = File(coversDir, "$cleanKey.jpg")
                    try { targetFile.copyTo(namedFile, overwrite = true) } catch (_: Exception) {}
                    prefs.edit().putString("cover_id_$id", targetFile.absolutePath).apply()
                }

                if (!path.isNullOrBlank()) {
                    val nameNoExt = File(path).nameWithoutExtension
                    if (nameNoExt.isNotBlank()) {
                        val directFile = File(coversDir, "$nameNoExt.jpg")
                        try { targetFile.copyTo(directFile, overwrite = true) } catch (_: Exception) {}
                        prefs.edit().putString("cover_file_${nameNoExt.lowercase().trim()}", directFile.absolutePath).apply()
                    }
                }

                val finalUri = Uri.fromFile(targetFile)
                try {
                    val loader = coil.Coil.imageLoader(context)
                    loader.memoryCache?.clear()
                    loader.diskCache?.remove(finalUri.toString())
                    loader.diskCache?.remove(targetFile.absolutePath)
                } catch (_: Exception) {}

                return finalUri
            }
        } catch (e: Exception) {
            AppLog.e(TAG, "No se pudo guardar la carátula personalizada", e)
        }
        return null
    }

    @OptIn(ExperimentalCoilApi::class)
    fun removeCover(id: Long, artist: String? = null, title: String? = null, path: String? = null) {
        try {
            val targetFile = File(coversDir, "$id.jpg")
            if (targetFile.exists()) targetFile.delete()
            prefs.edit().remove("cover_id_$id").apply()

            if (!artist.isNullOrBlank() && !title.isNullOrBlank()) {
                val cleanKey = sanitize("${artist}_${title}")
                val namedFile = File(coversDir, "$cleanKey.jpg")
                if (namedFile.exists()) namedFile.delete()
            }

            if (!path.isNullOrBlank()) {
                val nameNoExt = File(path).nameWithoutExtension
                if (nameNoExt.isNotBlank()) {
                    val directFile = File(coversDir, "$nameNoExt.jpg")
                    if (directFile.exists()) directFile.delete()
                    prefs.edit().remove("cover_file_${nameNoExt.lowercase().trim()}").apply()
                }
            }

            val loader = coil.Coil.imageLoader(context)
            loader.memoryCache?.clear()
            loader.diskCache?.remove(Uri.fromFile(targetFile).toString())
            loader.diskCache?.remove(targetFile.absolutePath)
        } catch (e: Exception) {
            AppLog.w(TAG, "Error al eliminar carátula personalizada", e)
        }
    }

    private fun downloadImageToFile(imageUrl: String, targetFile: File) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
            }
            if (conn.responseCode == 200) {
                conn.inputStream.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output)
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo descargar la carátula desde la API en línea", e)
        } finally {
            try { conn?.disconnect() } catch (_: Throwable) {}
        }
    }

    private fun cleanSearchTerm(text: String): String {
        return text.replace(Regex("(?i)\\.(mp3|m4a|wav|flac|opus|ogg)"), "")
            .replace(Regex("(?i)\\(.*?(remix|feat|official|video|audio|lyric|letra|mp3).*?\\)"), "")
            .replace(Regex("(?i)\\[.*?\\]"), "")
            .replace("_", " ")
            .replace("-", " ")
            .trim()
    }

    private fun sanitize(name: String): String {
        return name.replace(Regex("[^a-zA-Z0-9_-]"), "_")
    }
}
