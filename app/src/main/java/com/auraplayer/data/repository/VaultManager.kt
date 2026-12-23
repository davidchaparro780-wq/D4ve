package com.auraplayer.data.repository

import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class VaultItem(
    val id: String,
    val file: File,
    val name: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val dateAdded: Long
)

class VaultManager(private val context: Context) {

    companion object {
        private const val TAG = "VaultManager"
        // Serialize listing, migration, writes and rollback across screens.
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        private val vaultIo = Dispatchers.IO.limitedParallelism(1)
    }

    private val prefs = context.getSharedPreferences("dave_vault_prefs", Context.MODE_PRIVATE)
    private val legacyPrefs = context.getSharedPreferences("aura_vault_prefs", Context.MODE_PRIVATE)
    private val pinKey = "vault_pin_hash"
    private val hiddenPathsKey = "hidden_media_paths"
    private val biometricEnabledKey = "vault_biometric_enabled"
    private val decoyPinKey = "vault_decoy_pin"

    // Primary internal vault directory
    private val vaultDir: File by lazy {
        File(context.filesDir, ".secure_vault").apply {
            if (!exists()) mkdirs()
            ensureNoMedia(this)
        }
    }

    private val videoVaultDir: File by lazy {
        File(vaultDir, "videos").apply {
            if (!exists()) mkdirs()
            ensureNoMedia(this)
        }
    }

    private val photoVaultDir: File by lazy {
        File(vaultDir, "photos").apply {
            if (!exists()) mkdirs()
            ensureNoMedia(this)
        }
    }

    private data class LegacyVaultDir(val dir: File, val isVideo: Boolean)

    // Legacy external/persistent mirrors: read-only locations migrated into internal storage.
    private val legacyVaultDirs: List<LegacyVaultDir> by lazy {
        val result = mutableListOf<LegacyVaultDir>()
        val seen = hashSetOf<String>()
        fun add(base: File?, relative: String, isVideo: Boolean) {
            if (base == null) return
            val dir = File(base, relative)
            val key = try {
                dir.canonicalPath
            } catch (e: Exception) {
                dir.absolutePath
            }
            if (seen.add(key)) result.add(LegacyVaultDir(dir, isVideo))
        }
        try {
            val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            add(docsDir, ".dave_vault/videos", true)
            add(docsDir, ".dave_vault/photos", false)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudieron localizar los directorios legacy de Documents", e)
        }
        try {
            val appExternalDir = context.getExternalFilesDir(null)
            add(appExternalDir, ".secure_vault/videos", true)
            add(appExternalDir, ".secure_vault/photos", false)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo localizar el vault externo legacy de la app", e)
        }
        try {
            val rootDir = Environment.getExternalStorageDirectory()
            add(rootDir, ".dave_vault/videos", true)
            add(rootDir, ".dave_vault/photos", false)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo localizar el vault legacy de la raíz externa", e)
        }
        result
    }

    init {
        migrateLegacyPrefs()
        ensureNoMedia(vaultDir)
    }

    private fun migrateLegacyPrefs() {
        try {
            if (!prefs.contains(pinKey) && legacyPrefs.contains(pinKey)) {
                val legacyPin = legacyPrefs.getString(pinKey, null)
                if (!legacyPin.isNullOrBlank()) {
                    prefs.edit().putString(pinKey, legacyPin).apply()
                }
            }
            if (!prefs.contains(hiddenPathsKey) && legacyPrefs.contains(hiddenPathsKey)) {
                val legacyPaths = legacyPrefs.getStringSet(hiddenPathsKey, null)
                if (legacyPaths != null) {
                    prefs.edit().putStringSet(hiddenPathsKey, legacyPaths).apply()
                }
            }
            if (!prefs.contains(decoyPinKey) && legacyPrefs.contains(decoyPinKey)) {
                val legacyDecoy = legacyPrefs.getString(decoyPinKey, null)
                if (!legacyDecoy.isNullOrBlank()) {
                    prefs.edit().putString(decoyPinKey, legacyDecoy).apply()
                }
            }
        } catch (e: Exception) {
            AppLog.e(TAG, "Fallo al migrar las preferencias legacy del vault", e)
        }
    }

    private fun ensureNoMedia(dir: File) {
        try {
            if (!dir.exists()) dir.mkdirs()
            val noMedia = File(dir, ".nomedia")
            if (!noMedia.exists()) noMedia.createNewFile()
        } catch (e: Exception) {
            AppLog.d(TAG, "No se pudo crear el archivo .nomedia", e)
        }
    }

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    fun openAllFilesAccessSettings(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${ctx.packageName}")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                ctx.startActivity(intent)
            } catch (e: Exception) {
                AppLog.w(TAG, "Fallo al abrir los ajustes de todos los archivos", e)
                val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                ctx.startActivity(intent)
            }
        }
    }

    var isDecoyMode: Boolean = false
        private set

    fun isBiometricEnabled(): Boolean {
        return prefs.getBoolean(biometricEnabledKey, true)
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(biometricEnabledKey, enabled).apply()
    }

    fun lock() {
        isDecoyMode = false
    }

    fun unlockWithBiometrics() {
        isDecoyMode = false
    }

    fun isPinSet(): Boolean {
        return prefs.contains(pinKey) && !prefs.getString(pinKey, null).isNullOrBlank()
    }

    fun setPin(pin: String) {
        val hash = VaultPinCrypto.hashPin(pin)
        prefs.edit().putString(pinKey, hash).apply()
    }

    fun isDecoyPinConfigured(): Boolean {
        return !prefs.getString(decoyPinKey, null).isNullOrBlank()
    }

    fun setDecoyPin(pin: String) {
        if (pin.isBlank()) {
            clearDecoyPin()
            return
        }
        prefs.edit().putString(decoyPinKey, VaultPinCrypto.hashPin(pin)).apply()
    }

    fun clearDecoyPin() {
        prefs.edit().remove(decoyPinKey).apply()
        isDecoyMode = false
    }

    fun verifyPin(pin: String): Boolean {
        // 1. Check real PIN first to avoid false decoy mode if real PIN matches decoy
        val stored = prefs.getString(pinKey, null)
        if (!stored.isNullOrBlank() && VaultPinCrypto.verifyPin(pin, stored)) {
            if (VaultPinCrypto.needsUpgrade(stored)) {
                prefs.edit().putString(pinKey, VaultPinCrypto.hashPin(pin)).apply()
            }
            isDecoyMode = false
            return true
        }

        // 2. Only an explicitly configured decoy PIN can unlock decoy mode
        val configuredDecoy = prefs.getString(decoyPinKey, null)
        if (!configuredDecoy.isNullOrBlank() && VaultPinCrypto.verifyDecoyPin(pin, configuredDecoy)) {
            if (VaultPinCrypto.needsUpgrade(configuredDecoy)) {
                prefs.edit().putString(decoyPinKey, VaultPinCrypto.hashPin(pin)).apply()
            }
            isDecoyMode = true
            return true
        }

        return false
    }

    fun resetPin() {
        prefs.edit().remove(pinKey).apply()
        isDecoyMode = false
    }

    fun markPathAsHidden(path: String?) {
        if (path.isNullOrBlank()) return
        val current = prefs.getStringSet(hiddenPathsKey, emptySet())?.toMutableSet() ?: mutableSetOf()
        current.add(path)
        prefs.edit().putStringSet(hiddenPathsKey, current).apply()
    }

    fun unmarkPathAsHidden(path: String?) {
        if (path.isNullOrBlank()) return
        val current = prefs.getStringSet(hiddenPathsKey, emptySet())?.toMutableSet() ?: mutableSetOf()
        current.remove(path)
        prefs.edit().putStringSet(hiddenPathsKey, current).apply()
    }

    fun isPathHidden(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return VaultFiles.hidden(path, prefs.getStringSet(hiddenPathsKey, emptySet()).orEmpty())
    }

    private fun clearSource(file: File, isVideo: Boolean) {
        val key = "source_$isVideo:${file.name}"
        unmarkPathAsHidden(prefs.getString(key, null))
        prefs.edit().remove(key).remove("mirror_$isVideo:${file.name}").apply()
    }

    fun resolveRealPathFromUri(uri: Uri?): String? {
        if (uri == null) return null
        try {
            if (uri.scheme == "file") return uri.path

            // 1. Direct DATA column lookup
            try {
                val projection = arrayOf(MediaStore.MediaColumns.DATA)
                context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                        if (idx != -1) {
                            val path = cursor.getString(idx)
                            if (!path.isNullOrBlank() && File(path).exists()) return path
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.w(TAG, "Fallo al consultar la columna DATA del MediaStore", e)
            }

            // 2. DocumentsContract parsing (e.g., com.android.providers.media.documents)
            try {
                if (DocumentsContract.isDocumentUri(context, uri)) {
                    val docId = DocumentsContract.getDocumentId(uri)
                    if (docId.startsWith("raw:")) {
                        val rawPath = docId.removePrefix("raw:")
                        if (File(rawPath).exists()) return rawPath
                    }
                    val idPart = if (docId.contains(":")) docId.split(":")[1] else docId
                    val idLong = idPart.toLongOrNull()
                    if (idLong != null) {
                        val isVideo = docId.startsWith("video")
                        val baseUri = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                        context.contentResolver.query(
                            baseUri,
                            arrayOf(MediaStore.MediaColumns.DATA),
                            "${MediaStore.MediaColumns._ID} = ?",
                            arrayOf(idLong.toString()),
                            null
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                                if (idx != -1) {
                                    val path = cursor.getString(idx)
                                    if (!path.isNullOrBlank() && File(path).exists()) return path
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.w(TAG, "Fallo al interpretar el URI de documento", e)
            }

            // 3. Fallback for PhotoPicker: query MediaStore by Display Name and Size
            try {
                var displayName: String? = null
                var fileSize: Long = -1L
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0) fileSize = cursor.getLong(sizeIdx)
                    }
                }

                if (!displayName.isNullOrBlank()) {
                    for (baseUri in listOf(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)) {
                        val selection = if (fileSize > 0L) {
                            "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.SIZE} = ?"
                        } else {
                            "${MediaStore.MediaColumns.DISPLAY_NAME} = ?"
                        }
                        val args = if (fileSize > 0L) arrayOf(displayName!!, fileSize.toString()) else arrayOf(displayName!!)
                        context.contentResolver.query(
                            baseUri,
                            arrayOf(MediaStore.MediaColumns.DATA),
                            selection,
                            args,
                            null
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                                if (idx != -1) {
                                    val path = cursor.getString(idx)
                                    if (!path.isNullOrBlank() && File(path).exists()) return path
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.d(TAG, "Fallo al buscar el archivo por nombre y tamaño", e)
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo resolver la ruta real del URI", e)
        }
        return null
    }

    fun resolveFileNameFromUri(uri: Uri?): String? {
        if (uri == null) return null
        try {
            if (uri.scheme == "file") {
                return File(uri.path ?: "").name
            }
            val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx != -1) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo resolver el nombre del archivo del URI", e)
        }
        return uri.lastPathSegment?.substringAfterLast("/")
    }

    private fun legacyDirsFor(isVideo: Boolean): List<File> =
        legacyVaultDirs.filter { it.isVideo == isVideo }.map { it.dir }

    private fun migrateLegacyVaultsLocked() {
        for (legacy in legacyVaultDirs) {
            try {
                val dir = legacy.dir
                if (!dir.exists() || !dir.isDirectory) continue
                val files = dir.listFiles()
                    ?.filter { it.isFile && it.name != ".nomedia" && it.length() > 0L }
                    ?: continue
                if (files.isEmpty()) continue
                val targetDir = if (legacy.isVideo) videoVaultDir else photoVaultDir
                for (source in files) {
                    val migrated = VaultFiles.migrateVerified(source, targetDir)
                    if (migrated == null) {
                        AppLog.w(TAG, "No se pudo migrar ${source.name} al almacenamiento interno; se conserva el original")
                    }
                }
            } catch (e: Exception) {
                AppLog.e(TAG, "Fallo al migrar el vault legacy al almacenamiento interno", e)
            }
        }
    }

    private fun deleteLegacyCopies(name: String, isVideo: Boolean) {
        for (dir in legacyDirsFor(isVideo)) {
            try {
                val copy = File(dir, name)
                if (copy.exists()) copy.delete()
            } catch (e: Exception) {
                AppLog.w(TAG, "Fallo al eliminar la copia legacy del vault", e)
            }
        }
    }

    suspend fun getVaultItems(): List<VaultItem> = withContext(vaultIo) {
        if (isDecoyMode) {
            return@withContext emptyList<VaultItem>()
        }
        val itemsMap = mutableMapOf<String, VaultItem>()

        // Move any existing external/persistent vault copies into private internal storage first.
        migrateLegacyVaultsLocked()

        val candidateDirs = listOf(
            videoVaultDir to true,
            photoVaultDir to false
        )

        for ((dir, isVideo) in candidateDirs) {
            try {
                if (dir.exists()) {
                    dir.listFiles()?.filter { it.isFile && it.name != ".nomedia" && it.length() > 0 }?.forEach { f ->
                        val dedupeKey = "${if (isVideo) "v_" else "p_"}${f.name.lowercase().trim()}"
                        if (!itemsMap.containsKey(dedupeKey)) {
                            itemsMap[dedupeKey] = VaultItem(
                                id = f.name,
                                file = f,
                                name = f.nameWithoutExtension,
                                isVideo = isVideo,
                                sizeBytes = f.length(),
                                dateAdded = f.lastModified()
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.e(TAG, "Fallo al listar el directorio del vault", e)
            }
        }

        // Read-only fallback: if migration failed, keep legacy files visible and untouched.
        for (legacy in legacyVaultDirs) {
            try {
                if (legacy.dir.exists()) {
                    legacy.dir.listFiles()?.filter { it.isFile && it.name != ".nomedia" && it.length() > 0 }?.forEach { f ->
                        val dedupeKey = "${if (legacy.isVideo) "v_" else "p_"}${f.name.lowercase().trim()}"
                        if (!itemsMap.containsKey(dedupeKey)) {
                            itemsMap[dedupeKey] = VaultItem(
                                id = f.name,
                                file = f,
                                name = f.nameWithoutExtension,
                                isVideo = legacy.isVideo,
                                sizeBytes = f.length(),
                                dateAdded = f.lastModified()
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.e(TAG, "Fallo al listar el vault legacy", e)
            }
        }

        itemsMap.values.sortedByDescending { it.dateAdded }
    }

    suspend fun copyMediaToVault(
        sourcePath: String? = null,
        sourceUri: Uri? = null,
        isVideo: Boolean,
        customName: String? = null
    ): File? = withContext(vaultIo) {
        try {
            val targetDir = if (isVideo) videoVaultDir else photoVaultDir

            // Determine original file name and extension
            var originalFileName: String? = null
            if (!sourcePath.isNullOrBlank()) {
                originalFileName = File(sourcePath).name
            } else if (sourceUri != null) {
                originalFileName = resolveFileNameFromUri(sourceUri)
            }

            val ext = if (originalFileName != null && originalFileName.contains(".")) {
                "." + originalFileName.substringAfterLast(".")
            } else if (sourcePath != null && sourcePath.contains(".")) {
                "." + sourcePath.substringAfterLast(".")
            } else if (isVideo) ".mp4" else ".jpg"

            val rawBaseName = customName
                ?: (originalFileName?.substringBeforeLast(".")?.takeIf { it.isNotBlank() })
                ?: "hidden_${System.currentTimeMillis()}"

            // Clean characters for safe filename
            val safeBaseName = rawBaseName.replace(Regex("[\\\\/:*?\"<>|]"), "_")

            var realSourcePath = sourcePath
            if (realSourcePath.isNullOrBlank() && sourceUri != null) {
                realSourcePath = resolveRealPathFromUri(sourceUri)
            }
            val sourceSize = if (!realSourcePath.isNullOrBlank()) File(realSourcePath).length() else 0L

            migrateLegacyVaultsLocked()
            val targetFile = VaultFiles.reserve(targetDir, "$safeBaseName$ext", legacyDirsFor(isVideo))
            val source = realSourcePath?.let { File(it) }
            VaultFiles.writeReserved(targetFile, sourceSize) {
                if (source != null && source.exists()) source.inputStream()
                else checkNotNull(context.contentResolver.openInputStream(checkNotNull(sourceUri)))
            }
            prefs.edit()
                .remove("mirror_$isVideo:${targetFile.name}")
                .putString("source_$isVideo:${targetFile.name}", realSourcePath)
                .apply()
            markPathAsHidden(realSourcePath)
            targetFile
        } catch (e: Exception) {
            AppLog.e(TAG, "Fallo al mover el archivo al vault", e)
            null
        }
    }

    suspend fun cleanVaultFile(file: File?) = withContext(vaultIo) {
        try {
            if (file == null) return@withContext
            val video = file.parentFile == videoVaultDir
            val owned = prefs.getBoolean("mirror_$video:${file.name}", false)
            val legacyMirror = if (owned) {
                legacyDirsFor(video)
                    .map { File(it, file.name) }
                    .firstOrNull { it.exists() && it.absolutePath != file.absolutePath }
            } else {
                null
            }
            try {
                VaultFiles.cancelImport(file, legacyMirror)
            } finally {
                clearSource(file, video)
            }
        } catch (e: Exception) {
            AppLog.d(TAG, "No se pudo limpiar el archivo del vault", e)
        }
    }

    fun isCanonicalExternalMediaUri(uri: Uri?): Boolean {
        if (uri == null) return false
        val s = uri.toString()
        return (s.contains("/video/media/") || s.contains("/images/media/") || s.contains("/media/external/")) && s.startsWith("content://media/")
    }

    fun resolveCanonicalMediaStoreUri(
        ctx: Context,
        uri: Uri?,
        filePath: String?,
        isVideo: Boolean
    ): Uri? {
        val baseUri = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        // 1. Direct external media URI
        if (uri != null && isCanonicalExternalMediaUri(uri)) {
            return uri
        }

        // 2. DocumentsContract URI (e.g., com.android.providers.media.documents/document/video:1234)
        if (uri != null) {
            try {
                if (DocumentsContract.isDocumentUri(ctx, uri)) {
                    val docId = DocumentsContract.getDocumentId(uri)
                    val idPart = if (docId.contains(":")) docId.split(":")[1] else docId
                    val idLong = idPart.toLongOrNull()
                    if (idLong != null) {
                        return ContentUris.withAppendedId(baseUri, idLong)
                    }
                }
            } catch (e: Exception) {
                AppLog.d(TAG, "Fallo al interpretar el documento de MediaStore", e)
            }
        }

        // 3. Query MediaStore by physical file path
        val path = filePath ?: resolveRealPathFromUri(uri)
        if (!path.isNullOrBlank()) {
            try {
                ctx.contentResolver.query(
                    baseUri,
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DATA} = ?",
                    arrayOf(path),
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                        if (idCol >= 0) {
                            val id = cursor.getLong(idCol)
                            return ContentUris.withAppendedId(baseUri, id)
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.d(TAG, "Fallo al buscar el ID de MediaStore por ruta", e)
            }

            try {
                val f = File(path)
                val fname = f.name
                val fsize = f.length()
                if (fname.isNotBlank()) {
                    val sel = if (fsize > 0L) "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.SIZE} = ?" else "${MediaStore.MediaColumns.DISPLAY_NAME} = ?"
                    val args = if (fsize > 0L) arrayOf(fname, fsize.toString()) else arrayOf(fname)
                    ctx.contentResolver.query(
                        baseUri,
                        arrayOf(MediaStore.MediaColumns._ID),
                        sel,
                        args,
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                            if (idCol >= 0) {
                                val id = cursor.getLong(idCol)
                                return ContentUris.withAppendedId(baseUri, id)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.d(TAG, "Fallo al buscar el ID de MediaStore por nombre", e)
            }
        }

        // 4. Query MediaStore by Display Name and Size (supports Android 13+ PhotoPicker URIs)
        if (uri != null) {
            try {
                var displayName: String? = null
                var fileSize: Long = -1L
                ctx.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0) fileSize = cursor.getLong(sizeIdx)
                    }
                }

                if (!displayName.isNullOrBlank()) {
                    val selection = if (fileSize > 0L) {
                        "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.SIZE} = ?"
                    } else {
                        "${MediaStore.MediaColumns.DISPLAY_NAME} = ?"
                    }
                    val args = if (fileSize > 0L) arrayOf(displayName!!, fileSize.toString()) else arrayOf(displayName!!)
                    ctx.contentResolver.query(
                        baseUri,
                        arrayOf(MediaStore.MediaColumns._ID),
                        selection,
                        args,
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                            if (idCol >= 0) {
                                val id = cursor.getLong(idCol)
                                return ContentUris.withAppendedId(baseUri, id)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.d(TAG, "Fallo al consultar el nombre y tamaño del archivo", e)
            }
        }

        return uri
    }

    fun deleteOriginalMedia(
        ctx: Context,
        filePath: String?,
        uri: Uri?,
        isVideo: Boolean
    ): Boolean {
        var physicallyDeleted = false
        val baseUri = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        val resolvedPath = filePath ?: resolveRealPathFromUri(uri)
        val canonicalUri = resolveCanonicalMediaStoreUri(ctx, uri, resolvedPath, isVideo)

        // 1. If we have the absolute path, attempt physical file deletion (works with MANAGE_EXTERNAL_STORAGE)
        if (!resolvedPath.isNullOrBlank()) {
            val file = File(resolvedPath)
            if (file.exists()) {
                try {
                    physicallyDeleted = file.delete()
                } catch (e: Exception) {
                    AppLog.e(TAG, "Fallo al borrar el archivo original de la galería", e)
                }
            } else {
                physicallyDeleted = true
            }
        }

        // 2. Direct ContentResolver delete on canonical MediaStore URI
        if (canonicalUri != null && isCanonicalExternalMediaUri(canonicalUri)) {
            try {
                val count = ctx.contentResolver.delete(canonicalUri, null, null)
                if (count > 0) physicallyDeleted = true
            } catch (e: Exception) {
                AppLog.e(TAG, "Fallo al borrar el original vía ContentResolver", e)
            }
        }

        // 3. Direct path delete in MediaStore
        if (!resolvedPath.isNullOrBlank()) {
            try {
                val count = ctx.contentResolver.delete(baseUri, "${MediaStore.MediaColumns.DATA} = ?", arrayOf(resolvedPath))
                if (count > 0) physicallyDeleted = true
            } catch (e: Exception) {
                AppLog.e(TAG, "Fallo al borrar el original por ruta en MediaStore", e)
            }

            // 4. Force MediaScanner to update gallery
            try {
                MediaScannerConnection.scanFile(ctx, arrayOf(resolvedPath), null, null)
            } catch (e: Exception) {
                AppLog.w(TAG, "Fallo al refrescar la galería tras borrar el original", e)
            }
        }

        // Check if file is actually gone
        if (!resolvedPath.isNullOrBlank()) {
            if (!File(resolvedPath).exists()) {
                physicallyDeleted = true
            }
        }

        return physicallyDeleted
    }

    fun getDeleteRequestPendingIntent(
        ctx: Context,
        uri: Uri?,
        filePath: String?,
        isVideo: Boolean
    ): PendingIntent? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val canonicalUri = resolveCanonicalMediaStoreUri(ctx, uri, filePath, isVideo)
            if (canonicalUri != null && isCanonicalExternalMediaUri(canonicalUri)) {
                return try {
                    MediaStore.createDeleteRequest(ctx.contentResolver, listOf(canonicalUri))
                } catch (e: Exception) {
                    AppLog.e(TAG, "Fallo al crear la petición de borrado", e)
                    null
                }
            }
        }
        return null
    }

    fun getMultipleDeleteRequestPendingIntent(
        ctx: Context,
        items: List<Pair<Uri?, String?>>,
        isVideo: Boolean
    ): PendingIntent? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val canonicalUris = items.mapNotNull { resolveCanonicalMediaStoreUri(ctx, it.first, it.second, isVideo) }
                .filter { isCanonicalExternalMediaUri(it) }
            if (canonicalUris.isNotEmpty()) {
                return try {
                    MediaStore.createDeleteRequest(ctx.contentResolver, canonicalUris)
                } catch (e: Exception) {
                    AppLog.e(TAG, "Fallo al crear la petición de borrado múltiple", e)
                    null
                }
            }
        }
        return null
    }

    suspend fun hideMediaFromUri(uri: Uri, isVideo: Boolean, customName: String? = null): Boolean = withContext(Dispatchers.IO) {
        val vaultFile = copyMediaToVault(sourceUri = uri, isVideo = isVideo, customName = customName)
            ?: return@withContext false

        val deleted = deleteOriginalMedia(context, filePath = null, uri = uri, isVideo = isVideo)
        if (!deleted && !hasAllFilesAccess()) {
            // Direct delete didn't work without permissions; return false so UI prompts delete intent
            return@withContext false
        }
        deleted
    }

    suspend fun hideMediaFile(sourcePath: String, isVideo: Boolean, sourceUri: Uri? = null): Boolean = withContext(Dispatchers.IO) {
        val vaultFile = copyMediaToVault(sourcePath = sourcePath, sourceUri = sourceUri, isVideo = isVideo)
            ?: return@withContext false

        val deleted = deleteOriginalMedia(context, filePath = sourcePath, uri = sourceUri, isVideo = isVideo)
        deleted
    }

    suspend fun restoreMedia(item: VaultItem): Boolean = withContext(vaultIo) {
        try {
            var restoredSuccessfully = false
            var restoredFilePath: String? = null

            // 1. Try direct file write if hasAllFilesAccess or legacy storage
            try {
                val publicDir = if (item.isVideo) {
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                } else {
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                }
                if (!publicDir.exists()) publicDir.mkdirs()

                val destFile = VaultFiles.reserve(publicDir, item.file.name)
                VaultFiles.writeReserved(destFile, item.file.length()) { item.file.inputStream() }
                restoredSuccessfully = true
                restoredFilePath = destFile.absolutePath
            } catch (e: Exception) {
                AppLog.d(TAG, "Direct file restore failed, falling back to MediaStore insert", e)
            }

            // 2. Scoped Storage fallback via MediaStore insert
            if (!restoredSuccessfully) {
                try {
                    val contentValues = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, item.file.name)
                        val mimeType = if (item.isVideo) "video/*" else "image/*"
                        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(
                                MediaStore.MediaColumns.RELATIVE_PATH,
                                if (item.isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                            )
                            put(MediaStore.MediaColumns.IS_PENDING, 1)
                        }
                    }
                    val targetCollection = if (item.isVideo) {
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    } else {
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    }
                    val insertedUri = context.contentResolver.insert(targetCollection, contentValues)
                    if (insertedUri != null) {
                        val resolver = context.contentResolver
                        VaultFiles.publish(item.file,
                            open = { resolver.openOutputStream(insertedUri) },
                            publish = {
                                Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                                    resolver.update(insertedUri, ContentValues().apply {
                                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                                    }, null, null) == 1
                            },
                            rollback = { resolver.delete(insertedUri, null, null) }
                        )
                        restoredSuccessfully = true
                    }
                } catch (e: Exception) {
                    AppLog.e(TAG, "MediaStore fallback restore failed", e)
                }
            }

            if (restoredSuccessfully) {
                item.file.delete()
                deleteLegacyCopies(item.file.name, item.isVideo)

                if (restoredFilePath != null) {
                    MediaScannerConnection.scanFile(context, arrayOf(restoredFilePath), null, null)
                }
                clearSource(item.file, item.isVideo)
                true
            } else {
                false
            }
        } catch (e: Exception) {
            AppLog.e(TAG, "Fallo al restaurar el archivo desde el vault", e)
            false
        }
    }

    suspend fun deletePermanently(item: VaultItem): Boolean = withContext(vaultIo) {
        try {
            clearSource(item.file, item.isVideo)
            item.file.delete()
            deleteLegacyCopies(item.file.name, item.isVideo)
            true
        } catch (e: Exception) {
            AppLog.e(TAG, "Fallo al eliminar el archivo del vault", e)
            false
        }
    }
}
