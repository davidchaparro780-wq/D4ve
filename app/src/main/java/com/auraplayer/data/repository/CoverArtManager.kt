package com.auraplayer.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import coil.annotation.ExperimentalCoilApi
import com.auraplayer.data.model.MediaModel
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class CoverArtManager(private val context: Context) {

    companion object {
        private const val TAG = "CoverArtManager"
        private const val MAX_COVER_BYTES = 10 * 1024 * 1024
        private const val MAX_COVER_DIMENSION = 16_384
        private const val MAX_COVER_PIXELS = 100_000_000L
        private const val STREAM_BUFFER_BYTES = 8 * 1024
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
            if (cachedFile != null && isValidCoverFile(cachedFile) && cachedFile.length() <= MAX_COVER_BYTES) {
                if (!isValidCoverFile(targetFile)) {
                    cachedFile.copyTo(targetFile, overwrite = true)
                }
                if (isValidCoverFile(targetFile) && isValidImageFile(targetFile)) {
                    return finalizeFetchedCover(
                        targetFile = targetFile,
                        id = media.id,
                        artist = media.artist,
                        title = media.title,
                        sourcePath = media.path
                    )
                }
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
                                    val file = File(coversDir, item)
                                    if (isValidCoverFile(file)) {
                                        knownCoverFiles.add(item)
                                    }
                                }
                            }
                        }
                    } catch (_: Throwable) {}
                    isFilesLoaded = true
                }
            }
        }
    }

    private fun isValidCoverFile(file: File): Boolean = try {
        file.isFile && file.exists() && file.length() > 0L
    } catch (_: Throwable) {
        false
    }

    private fun validatedFileUri(file: File): Uri? {
        if (!isValidCoverFile(file)) return null
        return try {
            Uri.fromFile(file)
        } catch (_: Throwable) {
            null
        }
    }

    private fun resolveIndexedFile(cacheKey: String, fileName: String): Uri? {
        if (fileName.isBlank() || fileName == "." || fileName == ".." ||
            fileName.contains('/') || fileName.contains('\\')
        ) {
            return null
        }
        val file = File(coversDir, fileName)
        if (!isValidCoverFile(file)) {
            synchronized(knownCoverFiles) { knownCoverFiles.remove(fileName) }
            return null
        }
        ensureKnownFilesLoaded()
        synchronized(knownCoverFiles) { knownCoverFiles.add(fileName) }
        val uri = validatedFileUri(file) ?: return null
        localCoverCache[cacheKey] = uri
        return uri
    }

    private fun resolvePrefsAlias(cacheKey: String, prefKey: String): Uri? {
        val savedPath = try {
            prefs.getString(prefKey, null)
        } catch (_: Throwable) {
            null
        } ?: return null
        val file = File(savedPath)
        val uri = validatedFileUri(file) ?: return null
        localCoverCache[cacheKey] = uri
        return uri
    }

    private fun registerStoredCoverFile(file: File): Boolean {
        ensureKnownFilesLoaded()
        val valid = isValidCoverFile(file)
        synchronized(knownCoverFiles) {
            if (valid) {
                knownCoverFiles.add(file.name)
            } else {
                knownCoverFiles.remove(file.name)
            }
        }
        return valid
    }

    private fun invalidateCoverCache(
        id: Long? = null,
        fileNames: Collection<String> = emptyList(),
        paths: Collection<String> = emptyList(),
        keyFragments: Collection<String> = emptyList()
    ) {
        val normalizedPaths = paths.filter { it.isNotBlank() }.map { File(it).absolutePath }.toSet()
        val names = fileNames.filter { it.isNotBlank() }.map { File(it).name }.toSet()
        val fragments = keyFragments.filter { it.isNotBlank() }
        val keysToRemove = mutableListOf<String>()
        for ((key, uri) in localCoverCache) {
            val uriPath = uri.path?.let { path ->
                try { File(path).absolutePath } catch (_: Exception) { path }
            }
            val uriName = uriPath?.let { File(it).name }
            val matches = (id != null && key.startsWith("${id}_")) ||
                (uriPath != null && normalizedPaths.contains(uriPath)) ||
                (uriName != null && names.contains(uriName)) ||
                normalizedPaths.any { key.contains(it) } ||
                fragments.any { key.contains(it) }
            if (matches) {
                keysToRemove.add(key)
            }
        }
        keysToRemove.forEach { localCoverCache.remove(it) }
    }

    private fun applyCoverAliases(
        file: File,
        id: Long? = null,
        title: String? = null,
        artist: String? = null,
        fileName: String? = null,
        sourcePath: String? = null
    ) {
        val savedPath = file.absolutePath
        val editor = prefs.edit()
        if (id != null) {
            editor.putString("cover_id_$id", savedPath)
        }
        if (!title.isNullOrBlank()) {
            val rawClean = cleanSearchTerm(title).lowercase().trim().replace(Regex("[^a-z0-9]"), "")
            if (rawClean.isNotBlank()) {
                editor.putString("cover_raw_$rawClean", savedPath)
            }
            if (!artist.isNullOrBlank()) {
                val cleanKey = sanitize("${artist}_$title")
                if (cleanKey.isNotBlank()) {
                    editor.putString("cover_name_$cleanKey", savedPath)
                }
                val searchKey = cleanSearchTerm("$artist $title").lowercase().trim()
                if (searchKey.isNotBlank()) {
                    editor.putString("cover_term_$searchKey", savedPath)
                }
            }
            val cleanTitleKey = sanitize(title)
            if (cleanTitleKey.isNotBlank()) {
                editor.putString("cover_title_$cleanTitleKey", savedPath)
            }
        }
        val fileKey = when {
            !fileName.isNullOrBlank() -> fileName.substringBeforeLast(".")
            !sourcePath.isNullOrBlank() -> File(sourcePath).nameWithoutExtension
            else -> ""
        }
        if (fileKey.isNotBlank()) {
            editor.putString("cover_file_${fileKey.lowercase().trim()}", savedPath)
        }
        editor.apply()
    }

    private fun registerStoredCover(
        file: File,
        id: Long? = null,
        title: String? = null,
        artist: String? = null,
        fileName: String? = null,
        sourcePath: String? = null,
        extraInvalidatedNames: Collection<String> = emptyList()
    ): Boolean {
        if (!registerStoredCoverFile(file)) return false
        applyCoverAliases(file, id, title, artist, fileName, sourcePath)
        val names = mutableListOf(file.name)
        names.addAll(extraInvalidatedNames)
        if (!title.isNullOrBlank()) {
            val cleanTitle = sanitize(title)
            if (cleanTitle.isNotBlank()) names.add("$cleanTitle.jpg")
        }
        if (!artist.isNullOrBlank() && !title.isNullOrBlank()) {
            val cleanKey = sanitize("${artist}_$title")
            if (cleanKey.isNotBlank()) names.add("$cleanKey.jpg")
        }
        val paths = mutableListOf(file.absolutePath)
        if (!sourcePath.isNullOrBlank()) paths.add(sourcePath)
        invalidateCoverCache(
            id = id,
            fileNames = names,
            paths = paths,
            keyFragments = listOfNotNull(title, artist).filter { it.isNotBlank() }
        )
        return true
    }

    private fun writeCoverBytesAtomically(targetFile: File, bytes: ByteArray): Boolean {
        val parent = targetFile.parentFile
        return try {
            if (parent != null && !parent.exists()) parent.mkdirs()
            val tempFile = File(targetFile.parentFile, "${targetFile.name}.${System.nanoTime()}.tmp")
            try {
                FileOutputStream(tempFile).use { it.write(bytes) }
                if (!isValidCoverFile(tempFile)) return false
                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
                isValidCoverFile(targetFile)
            } finally {
                try { if (tempFile.exists()) tempFile.delete() } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun deleteCoverFilesAndRegistry(
        id: Long? = null,
        artist: String? = null,
        title: String? = null,
        path: String? = null,
        extraFiles: Collection<File> = emptyList()
    ): Set<String> {
        ensureKnownFilesLoaded()
        val candidateFiles = LinkedHashSet<File>()
        if (id != null) {
            candidateFiles.add(File(coversDir, "$id.jpg"))
            val prefIdPath = try { prefs.getString("cover_id_$id", null) } catch (_: Throwable) { null }
            if (!prefIdPath.isNullOrBlank()) {
                val prefFile = File(prefIdPath)
                if (prefFile.parentFile?.absolutePath == coversDir.absolutePath) {
                    candidateFiles.add(prefFile)
                }
            }
        }
        if (!artist.isNullOrBlank() && !title.isNullOrBlank()) {
            candidateFiles.add(File(coversDir, "${sanitize("${artist}_$title")}.jpg"))
        }
        if (!title.isNullOrBlank()) {
            val cleanTitle = sanitize(title)
            if (cleanTitle.isNotBlank()) {
                candidateFiles.add(File(coversDir, "$cleanTitle.jpg"))
            }
            val rawClean = cleanSearchTerm(title).lowercase().trim().replace(Regex("[^a-z0-9]"), "")
            if (rawClean.isNotBlank()) {
                candidateFiles.add(File(coversDir, "raw_$rawClean.jpg"))
            }
        }
        if (!path.isNullOrBlank()) {
            val nameNoExt = File(path).nameWithoutExtension
            if (nameNoExt.isNotBlank()) {
                candidateFiles.add(File(coversDir, "$nameNoExt.jpg"))
                val sanitizedName = sanitize(nameNoExt)
                if (sanitizedName.isNotBlank() && sanitizedName != nameNoExt) {
                    candidateFiles.add(File(coversDir, "$sanitizedName.jpg"))
                }
            }
        }
        candidateFiles.addAll(extraFiles)

        val candidatePaths = candidateFiles.map { it.absolutePath }.toSet()
        for (file in candidateFiles) {
            try {
                if (file.exists() && file.isFile) file.delete()
            } catch (_: Exception) {}
            synchronized(knownCoverFiles) {
                if (!file.exists()) knownCoverFiles.remove(file.name)
            }
        }

        val keysToRemove = mutableSetOf<String>()
        if (id != null) keysToRemove.add("cover_id_$id")
        if (!path.isNullOrBlank()) {
            val nameNoExt = File(path).nameWithoutExtension
            if (nameNoExt.isNotBlank()) {
                keysToRemove.add("cover_file_${nameNoExt.lowercase().trim()}")
            }
        }
        if (!artist.isNullOrBlank() && !title.isNullOrBlank()) {
            keysToRemove.add("cover_name_${sanitize("${artist}_$title")}")
            val searchKey = cleanSearchTerm("$artist $title").lowercase().trim()
            if (searchKey.isNotBlank()) keysToRemove.add("cover_term_$searchKey")
        }
        if (!title.isNullOrBlank()) {
            val rawClean = cleanSearchTerm(title).lowercase().trim().replace(Regex("[^a-z0-9]"), "")
            if (rawClean.isNotBlank()) keysToRemove.add("cover_raw_$rawClean")
            val cleanTitle = sanitize(title)
            if (cleanTitle.isNotBlank()) keysToRemove.add("cover_title_$cleanTitle")
        }
        val editor = prefs.edit()
        for (key in keysToRemove) editor.remove(key)
        try {
            prefs.all?.forEach { (key, value) ->
                if (value is String && candidatePaths.contains(value)) {
                    editor.remove(key)
                }
            }
        } catch (_: Throwable) {}
        editor.apply()

        val invalidationPaths = candidatePaths.toMutableList()
        if (!path.isNullOrBlank()) invalidationPaths.add(path)
        invalidateCoverCache(
            id = id,
            fileNames = candidateFiles.map { it.name },
            paths = invalidationPaths,
            keyFragments = listOfNotNull(title, artist).filter { it.isNotBlank() }
        )
        return candidatePaths
    }

    private fun buildCacheBustedFileUri(file: File): Uri? {
        if (!isValidCoverFile(file)) return null
        return try {
            Uri.parse("file://${file.absolutePath}?t=${System.currentTimeMillis()}")
        } catch (_: Throwable) {
            null
        }
    }

    private fun finalizeFetchedCover(
        targetFile: File,
        id: Long,
        artist: String?,
        title: String?,
        sourcePath: String? = null
    ): Uri? {
        if (!isValidCoverFile(targetFile)) return null
        registerStoredCover(
            file = targetFile,
            id = id,
            title = title,
            artist = artist,
            sourcePath = sourcePath
        )
        try { coil.Coil.imageLoader(context).memoryCache?.clear() } catch (_: Throwable) {}
        return buildCacheBustedFileUri(targetFile)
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
            if (coverBytes.isEmpty() || coverBytes.size > MAX_COVER_BYTES) {
                AppLog.w(TAG, "Carátula rechazada por tamaño inválido: ${coverBytes.size} bytes")
                return
            }
            if (!coversDir.exists()) coversDir.mkdirs()
            val cleanKey = sanitize("${artist}_${title}")
            val namedFile = File(coversDir, "$cleanKey.jpg")
            if (!writeCoverBytesAtomically(namedFile, coverBytes)) {
                AppLog.w(TAG, "No se pudo escribir la carátula en disco")
                return
            }

            // Enlazar alias y claves en SharedPreferences apuntando al archivo único para ahorrar almacenamiento
            registerStoredCover(
                file = namedFile,
                title = title,
                artist = artist,
                fileName = fileName
            )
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
        if (cached != null) {
            val cachedFile = cached.path?.let { File(it) }
            if (cachedFile != null && isValidCoverFile(cachedFile)) return cached
            localCoverCache.remove(cacheKey)
        }

        ensureKnownFilesLoaded()

        if (id > 0) {
            resolveIndexedFile(cacheKey, "$id.jpg")?.let { return it }
            resolvePrefsAlias(cacheKey, "cover_id_$id")?.let { return it }
        }

        // 1. Check by file path / name if available
        if (!path.isNullOrBlank()) {
            val file = File(path)
            val nameNoExt = file.nameWithoutExtension
            if (nameNoExt.isNotBlank()) {
                resolvePrefsAlias(cacheKey, "cover_file_${nameNoExt.lowercase().trim()}")?.let { return it }
                val directName = "$nameNoExt.jpg"
                resolveIndexedFile(cacheKey, directName)?.let { return it }
                val sanitizedName = sanitize(nameNoExt)
                if (sanitizedName.isNotBlank() && sanitizedName != nameNoExt) {
                    resolveIndexedFile(cacheKey, "$sanitizedName.jpg")?.let { return it }
                }
            }
        }

        // 2. Check by exact artist + title
        val cleanKey = sanitize("${artist}_${title}")
        if (cleanKey.isNotBlank()) {
            resolvePrefsAlias(cacheKey, "cover_name_$cleanKey")?.let { return it }
            resolveIndexedFile(cacheKey, "$cleanKey.jpg")?.let { return it }
        }

        // 3. Check by title only
        val cleanTitleKey = sanitize(title)
        if (cleanTitleKey.isNotBlank()) {
            resolvePrefsAlias(cacheKey, "cover_title_$cleanTitleKey")?.let { return it }
            resolveIndexedFile(cacheKey, "$cleanTitleKey.jpg")?.let { return it }
        }

        // 4. Check by raw alphanumeric key
        val rawClean = cleanSearchTerm(title).lowercase().trim().replace(Regex("[^a-z0-9]"), "")
        if (rawClean.isNotBlank()) {
            resolvePrefsAlias(cacheKey, "cover_raw_$rawClean")?.let { return it }
            resolveIndexedFile(cacheKey, "raw_$rawClean.jpg")?.let { return it }
        }

        // 5. Check persistent term registry
        val searchKey = cleanSearchTerm("$artist $title").lowercase().trim()
        if (searchKey.isNotBlank()) {
            resolvePrefsAlias(cacheKey, "cover_term_$searchKey")?.let { return it }
        }

        // 6. Fast memory-only fuzzy match over knownCoverFiles set (zero disk listFiles calls!)
        try {
            val cleanWords = cleanSearchTerm(title).lowercase().split(" ").filter { it.length > 3 }
            if (cleanWords.isNotEmpty()) {
                val candidateNames = synchronized(knownCoverFiles) { knownCoverFiles.toList() }
                val staleNames = mutableListOf<String>()
                for (fName in candidateNames) {
                    val noExt = fName.substringBeforeLast(".").lowercase()
                    if (cleanWords.all { noExt.contains(it) }) {
                        val candidateFile = File(coversDir, fName)
                        if (isValidCoverFile(candidateFile)) {
                            val uri = validatedFileUri(candidateFile)
                            if (uri != null) {
                                localCoverCache[cacheKey] = uri
                                return uri
                            }
                        } else {
                            staleNames.add(fName)
                        }
                    }
                }
                if (staleNames.isNotEmpty()) {
                    synchronized(knownCoverFiles) { knownCoverFiles.removeAll(staleNames.toSet()) }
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
        val bmp: Bitmap? = com.auraplayer.util.AudioArtworkResolver.resolveBitmap(context, media.uri, media.path, 512)
        if (bmp != null) {
            try {
                val targetFile = File(coversDir, "${media.id}.jpg")
                FileOutputStream(targetFile).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                if (!isValidCoverFile(targetFile)) return null
                registerStoredCover(
                    file = targetFile,
                    id = media.id,
                    title = media.title,
                    artist = media.artist,
                    sourcePath = media.path
                )
                return validatedFileUri(targetFile)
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
                            if (downloadImageToFile(artUrl, targetFile)) {
                                finalizeFetchedCover(targetFile, id, artist, title)?.let { return it }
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
                            if (downloadImageToFile(artUrl, targetFile)) {
                                finalizeFetchedCover(targetFile, id, artist, title)?.let { return it }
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

    private fun isAcceptableImageMimeType(contentType: String?): Boolean {
        if (contentType.isNullOrBlank()) return true
        val mime = contentType.substringBefore(';').trim().lowercase()
        return mime.startsWith("image/") || mime == "application/octet-stream"
    }

    private fun readBytesLimited(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(STREAM_BUFFER_BYTES)
        var total = 0
        while (true) {
            val read = try {
                input.read(buffer)
            } catch (_: Exception) {
                return null
            }
            if (read < 0) break
            if (read == 0) continue
            if (read > maxBytes - total) return null
            total += read
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun readCoverBytesFromFile(file: File): ByteArray? {
        return try {
            if (!file.isFile || !file.exists()) return null
            val length = file.length()
            if (length <= 0L) return null
            if (length > MAX_COVER_BYTES) {
                AppLog.w(TAG, "Carátula local demasiado grande: $length bytes")
                return null
            }
            FileInputStream(file).use { input -> readBytesLimited(input, MAX_COVER_BYTES) }
        } catch (_: Exception) {
            null
        }
    }

    private fun readCoverBytesFromUri(sourceUri: Uri): ByteArray? {
        return try {
            val scheme = sourceUri.scheme
            if (scheme == "file") {
                return readCoverBytesFromFile(File(sourceUri.path ?: ""))
            }
            val path = sourceUri.path
            if (scheme == null && path?.startsWith("/") == true) {
                return readCoverBytesFromFile(File(path))
            }
            val resolver = context.contentResolver
            if (scheme == "content") {
                val mime = try { resolver.getType(sourceUri) } catch (_: Exception) { null }
                if (!isAcceptableImageMimeType(mime)) {
                    AppLog.w(TAG, "MIME no soportado para carátula: $mime")
                    return null
                }
            }
            try {
                resolver.openInputStream(sourceUri)?.use { input ->
                    readBytesLimited(input, MAX_COVER_BYTES)
                }
            } catch (se: Exception) {
                AppLog.w(TAG, "No se pudo abrir stream de sourceUri, intentando resolver path", se)
                path?.let { p ->
                    val f = File(p)
                    if (f.exists()) readCoverBytesFromFile(f) else null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun hasValidImageBounds(options: BitmapFactory.Options): Boolean {
        val width = options.outWidth
        val height = options.outHeight
        if (width <= 0 || height <= 0) return false
        if (width > MAX_COVER_DIMENSION || height > MAX_COVER_DIMENSION) return false
        if (width.toLong() * height.toLong() > MAX_COVER_PIXELS) return false
        return true
    }

    private fun readImageBounds(bytes: ByteArray): BitmapFactory.Options? {
        if (bytes.isEmpty() || bytes.size > MAX_COVER_BYTES) return null
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        return try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            if (hasValidImageBounds(options)) options else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun isValidImageFile(file: File): Boolean {
        if (!isValidCoverFile(file) || file.length() > MAX_COVER_BYTES) return false
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        return try {
            BitmapFactory.decodeFile(file.absolutePath, options)
            hasValidImageBounds(options)
        } catch (_: Throwable) {
            false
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
            val bytes = readCoverBytesFromUri(sourceUri)
            if (bytes == null || bytes.isEmpty() || bytes.size > MAX_COVER_BYTES) {
                return null
            }
            val boundsOptions = readImageBounds(bytes)
            if (boundsOptions == null) {
                AppLog.w(TAG, "Imagen de carátula inválida o con dimensiones no soportadas")
                return null
            }

            val targetFile = File(coversDir, "$id.jpg")
            val maxDim = Math.max(boundsOptions.outWidth, boundsOptions.outHeight)
            var inSampleSize = 1
            while (maxDim / (inSampleSize * 2) >= 800) {
                inSampleSize *= 2
            }

            var savedSuccessfully = false
            val tempFile = File(coversDir, "${targetFile.name}.${System.nanoTime()}.tmp")
            try {
                val decodeOptions = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
                if (bmp != null) {
                    try {
                        FileOutputStream(tempFile).use { out ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                        }
                    } finally {
                        bmp.recycle()
                    }
                    if (isValidCoverFile(tempFile)) {
                        if (targetFile.exists()) targetFile.delete()
                        if (!tempFile.renameTo(targetFile)) {
                            tempFile.copyTo(targetFile, overwrite = true)
                            tempFile.delete()
                        }
                        savedSuccessfully = isValidCoverFile(targetFile)
                    }
                }
            } catch (_: Throwable) {
            } finally {
                try { if (tempFile.exists()) tempFile.delete() } catch (_: Throwable) {}
            }

            if (!savedSuccessfully) {
                savedSuccessfully = writeCoverBytesAtomically(targetFile, bytes)
            }
            if (!savedSuccessfully || !isValidCoverFile(targetFile)) {
                return null
            }

            registerStoredCover(
                file = targetFile,
                id = id,
                title = title,
                artist = artist,
                sourcePath = path
            )

            val finalUri = validatedFileUri(targetFile) ?: return null
            try {
                val loader = coil.Coil.imageLoader(context)
                loader.memoryCache?.clear()
                loader.diskCache?.remove(finalUri.toString())
                loader.diskCache?.remove(targetFile.absolutePath)
            } catch (_: Exception) {}

            return finalUri
        } catch (e: Exception) {
            AppLog.e(TAG, "No se pudo guardar la carátula personalizada", e)
        }
        return null
    }

    @OptIn(ExperimentalCoilApi::class)
    fun removeCover(id: Long, artist: String? = null, title: String? = null, path: String? = null) {
        try {
            val affectedPaths = deleteCoverFilesAndRegistry(
                id = id,
                artist = artist,
                title = title,
                path = path
            )
            val loader = coil.Coil.imageLoader(context)
            loader.memoryCache?.clear()
            for (filePath in affectedPaths) {
                try {
                    loader.diskCache?.remove(Uri.fromFile(File(filePath)).toString())
                    loader.diskCache?.remove(filePath)
                } catch (_: Throwable) {}
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Error al eliminar carátula personalizada", e)
        }
    }

    private fun downloadImageToFile(imageUrl: String, targetFile: File): Boolean {
        var conn: HttpURLConnection? = null
        var tempFile: File? = null
        return try {
            conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
            }
            if (conn.responseCode != 200) return false
            val contentType = try { conn.contentType } catch (_: Exception) { null }
            if (!isAcceptableImageMimeType(contentType)) {
                AppLog.w(TAG, "Tipo de contenido no soportado para carátula remota: $contentType")
                return false
            }
            val contentLength = try { conn.contentLengthLong } catch (_: Exception) { -1L }
            if (contentLength > MAX_COVER_BYTES) {
                AppLog.w(TAG, "Carátula remota demasiado grande: $contentLength bytes")
                return false
            }
            val parent = targetFile.parentFile
            if (parent != null && !parent.exists()) parent.mkdirs()
            val tmp = File(parent, "${targetFile.name}.${System.nanoTime()}.tmp")
            tempFile = tmp
            var total = 0
            var tooLarge = false
            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { output ->
                    val buffer = ByteArray(STREAM_BUFFER_BYTES)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        if (read > MAX_COVER_BYTES - total) {
                            tooLarge = true
                            break
                        }
                        total += read
                        output.write(buffer, 0, read)
                    }
                }
            }
            if (tooLarge || total <= 0) {
                if (tooLarge) {
                    AppLog.w(TAG, "Carátula remota excede el límite de $MAX_COVER_BYTES bytes")
                }
                return false
            }
            if (!isValidImageFile(tmp)) {
                AppLog.w(TAG, "Carátula remota inválida o corrupta")
                return false
            }
            if (targetFile.exists()) targetFile.delete()
            if (!tmp.renameTo(targetFile)) {
                tmp.copyTo(targetFile, overwrite = true)
                tmp.delete()
            }
            tempFile = null
            isValidCoverFile(targetFile)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo descargar la carátula desde la API en línea", e)
            false
        } finally {
            try { tempFile?.delete() } catch (_: Throwable) {}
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
