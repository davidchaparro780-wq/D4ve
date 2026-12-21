package com.auraplayer.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.auraplayer.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class UpdateInfo(
    val versionName: String,
    val changelog: String,
    val downloadUrl: String,
    val fileSizeMb: Double,
    val versionCode: Long = 0L,
    /** SHA-256 hex opcional publicado por version.json o el digest del release de GitHub. */
    val sha256: String = ""
)

/**
 * Selecciona exclusivamente el APK de release de una lista de assets (nombre, url).
 * Nunca elige app-debug.apk ni artefactos de depuración.
 */
fun selectReleaseApkAsset(assets: List<Pair<String, String>>): Pair<String, String>? {
    if (assets.isEmpty()) return null
    fun isDebug(name: String) = name.contains("debug", ignoreCase = true)
    return assets.firstOrNull { (name, url) ->
        url.isNotBlank() && name.equals("app-release.apk", ignoreCase = true)
    } ?: assets.firstOrNull { (name, url) ->
        url.isNotBlank() && !isDebug(name) &&
            name.endsWith("-release.apk", ignoreCase = true)
    }
}

/** True si la URL apunta a un APK de release (nunca debug). */
fun isReleaseApkUrl(url: String): Boolean {
    if (url.isBlank()) return false
    val path = runCatching { URL(url).path }.getOrNull() ?: return false
    val fileName = path.substringAfterLast('/').substringBefore('?').substringBefore('#')
    if (!fileName.endsWith(".apk", ignoreCase = true)) return false
    if (fileName.contains("debug", ignoreCase = true)) return false
    return fileName.equals("app-release.apk", ignoreCase = true) ||
        fileName.endsWith("-release.apk", ignoreCase = true) ||
        fileName.contains("release", ignoreCase = true)
}

/** Normaliza un digest "sha256:<hex>" o hex puro a 64 caracteres en minúsculas. */
fun normalizeSha256(raw: String?): String? {
    val value = raw?.trim()?.removePrefix("sha256:")?.removePrefix("SHA256:")?.trim()
        ?.lowercase() ?: return null
    return value.takeIf { it.length == 64 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' } }
}

fun sha256BytesHex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

fun sha256FileHex(file: File): String? = try {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
    }
    digest.digest().joinToString("") { "%02x".format(it) }
} catch (_: Exception) {
    null
}

private const val APK_SIG_BLOCK_MAGIC = "APK Sig Block 42"
private const val APK_SIG_SCHEME_V2_ID = 0x7109871aL
private const val APK_SIG_SCHEME_V3_ID = 0xf05368c0L
private const val APK_SIG_SCHEME_V31_ID = 0x1b93ad61L
private const val ZIP_EOCD_SIGNATURE = 0x06054b50L
private const val ZIP_EOCD_MIN_SIZE = 22
private const val ZIP_EOCD_MAX_SEARCH = 65_535 + ZIP_EOCD_MIN_SIZE

private fun readU16LE(bytes: ByteArray, offset: Int): Int =
    (bytes[offset].toInt() and 0xff) or ((bytes[offset + 1].toInt() and 0xff) shl 8)

private fun readU32LE(bytes: ByteArray, offset: Int): Long =
    (bytes[offset].toLong() and 0xff) or
        ((bytes[offset + 1].toLong() and 0xff) shl 8) or
        ((bytes[offset + 2].toLong() and 0xff) shl 16) or
        ((bytes[offset + 3].toLong() and 0xff) shl 24)

/** Lee un uint64 LE. Devuelve -1 si excede Long.MAX_VALUE. */
private fun readU64LE(bytes: ByteArray, offset: Int): Long {
    val low = readU32LE(bytes, offset)
    val high = readU32LE(bytes, offset + 4)
    if (high > 0x7fffffffL) return -1L
    return (high shl 32) or low
}

/** Devuelve el SHA-256 del primer certificado X.509 del signedData de un firmante. */
private fun firstCertificateDigest(bytes: ByteArray, dataStart: Int, dataEnd: Int): String? {
    var pos = dataStart
    if (pos + 4 > dataEnd) return null
    val digestsLen = readU32LE(bytes, pos)
    if (digestsLen < 0 || digestsLen > (dataEnd - pos - 4).toLong()) return null
    pos += 4 + digestsLen.toInt()
    if (pos + 4 > dataEnd) return null
    val certsLen = readU32LE(bytes, pos)
    if (certsLen < 4 || certsLen > (dataEnd - pos - 4).toLong()) return null
    pos += 4
    val certsEnd = pos + certsLen.toInt()
    val certLen = readU32LE(bytes, pos)
    if (certLen <= 0 || certLen > (certsEnd - pos - 4).toLong()) return null
    val certStart = pos + 4
    val certEnd = certStart + certLen.toInt()
    return sha256BytesHex(bytes.copyOfRange(certStart, certEnd))
}

/**
 * Extrae los SHA-256 de los certificados firmantes de un bloque APK Signature Scheme v2/v3.
 * Se usa como respaldo cuando PackageManager.getPackageArchiveInfo no rellena signingInfo
 * ni signatures para el APK en almacenamiento externo (ocurre en algunos dispositivos).
 */
private fun parseSignerDigestsFromSchemeBlock(
    bytes: ByteArray,
    blockStart: Int,
    blockLength: Int
): Set<String> {
    val blockEnd = blockStart + blockLength
    if (blockStart < 0 || blockLength < 4 || blockEnd > bytes.size) return emptySet()
    val signersLen = readU32LE(bytes, blockStart)
    if (signersLen < 0 || signersLen > (blockEnd - blockStart - 4).toLong()) return emptySet()
    val signersEnd = blockStart + 4 + signersLen.toInt()
    val digests = mutableSetOf<String>()
    var pos = blockStart + 4
    while (pos + 4 <= signersEnd) {
        val signerLen = readU32LE(bytes, pos)
        pos += 4
        if (signerLen < 4 || signerLen > (signersEnd - pos).toLong()) break
        val signerEnd = pos + signerLen.toInt()
        val signedDataLen = readU32LE(bytes, pos)
        val signedDataStart = pos + 4
        if (signedDataLen > 0 && signedDataLen <= (signerEnd - signedDataStart).toLong()) {
            firstCertificateDigest(bytes, signedDataStart, signedDataStart + signedDataLen.toInt())
                ?.let { digests += it }
        }
        pos = signerEnd
    }
    return digests
}

/** SHA-256 de los certificados firmantes leídos directamente del APK Signing Block. */
internal fun extractApkSignerCertDigests(apkFile: File): Set<String> = try {
    RandomAccessFile(apkFile, "r").use { raf ->
        val fileLength = raf.length()
        if (fileLength < 32L) emptySet() else {
            val searchLen = minOf(fileLength, ZIP_EOCD_MAX_SEARCH.toLong()).toInt()
            val tail = ByteArray(searchLen)
            raf.seek(fileLength - searchLen)
            raf.readFully(tail)
            var eocd = -1
            var i = searchLen - ZIP_EOCD_MIN_SIZE
            while (i >= 0) {
                if (readU32LE(tail, i) == ZIP_EOCD_SIGNATURE) {
                    val commentLen = readU16LE(tail, i + 20)
                    if (i + ZIP_EOCD_MIN_SIZE + commentLen == searchLen) {
                        eocd = i
                        break
                    }
                }
                i--
            }
            if (eocd < 0) emptySet() else {
                val cdOffset = readU32LE(tail, eocd + 16)
                if (cdOffset < 32L || cdOffset > fileLength) emptySet() else {
                    val footer = ByteArray(24)
                    raf.seek(cdOffset - 24)
                    raf.readFully(footer)
                    val magic = String(footer, 8, 16, Charsets.US_ASCII)
                    val footerSize = readU64LE(footer, 0)
                    if (magic != APK_SIG_BLOCK_MAGIC || footerSize < 24L || footerSize > cdOffset - 8L) {
                        emptySet()
                    } else {
                        val totalSize = footerSize + 8L
                        val blockStart = cdOffset - totalSize
                        val header = ByteArray(8)
                        raf.seek(blockStart)
                        raf.readFully(header)
                        if (readU64LE(header, 0) != footerSize) emptySet() else {
                            val pairsLen = (totalSize - 32L).toInt()
                            if (pairsLen < 12 || pairsLen > 64 * 1024 * 1024) emptySet() else {
                                val pairs = ByteArray(pairsLen)
                                raf.seek(blockStart + 8)
                                raf.readFully(pairs)
                                var pos = 0
                                val digests = mutableSetOf<String>()
                                while (pos + 12 <= pairs.size) {
                                    val pairSize = readU64LE(pairs, pos)
                                    if (pairSize < 4L || pairSize > (pairs.size - pos - 8).toLong()) break
                                    val id = readU32LE(pairs, pos + 8)
                                    val valueStart = pos + 12
                                    val valueLen = (pairSize - 4L).toInt()
                                    if (id == APK_SIG_SCHEME_V2_ID || id == APK_SIG_SCHEME_V3_ID || id == APK_SIG_SCHEME_V31_ID) {
                                        digests += parseSignerDigestsFromSchemeBlock(pairs, valueStart, valueLen)
                                    }
                                    pos = valueStart + valueLen
                                }
                                digests
                            }
                        }
                    }
                }
            }
        }
    }
} catch (_: Exception) {
    emptySet()
}

/**
 * Comparación semántica de versiones "X.Y.Z" (ignora prefijo 'v' y sufijos no numéricos).
 * Función de nivel superior para poder testearla sin un Context de Android.
 */
fun isVersionNewer(remote: String, current: String): Boolean {
    if (remote.isBlank() || current.isBlank()) return false
    // Trunca sufijos de pre-release ("-beta", "-rc2") para que "4.9.66-beta" compare como "4.9.66"
    val cleanRemote = remote.removePrefix("v").trim().substringBefore("-")
    val cleanCurrent = current.removePrefix("v").trim().substringBefore("-")
    val remoteParts = cleanRemote.split(".").mapNotNull { it.replace(Regex("[^0-9]"), "").toIntOrNull() }
    val currentParts = cleanCurrent.split(".").mapNotNull { it.replace(Regex("[^0-9]"), "").toIntOrNull() }

    val length = maxOf(remoteParts.size, currentParts.size)
    for (i in 0 until length) {
        val r = remoteParts.getOrElse(i) { 0 }
        val c = currentParts.getOrElse(i) { 0 }
        if (r > c) return true
        if (r < c) return false
    }
    return false
}

class UpdateManager(private val context: Context) {

    private val rawVersionJson = "https://raw.githubusercontent.com/davidchaparro780-wq/D4ve/main/version.json"
    private val rawVersionJsonFallback = "https://raw.githubusercontent.com/davidchaparro780-wq/AuraPlayer/main/version.json"
    private val repoReleasesApi = "https://api.github.com/repos/davidchaparro780-wq/D4ve/releases/latest"
    private val tag = "UpdateManager"

    val currentVersionCode: Long
        get() = try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode.toLong()
            }
        } catch (_: Exception) {
            86L
        }

    val currentVersionName: String
        get() = try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pInfo.versionName ?: "4.0.0"
        } catch (_: Exception) {
            "4.0.0"
        }

    /**
     * Comprueba si hay una nueva versión disponible.
     * Consulta version.json (en D4ve o AuraPlayer) y como fallback la API de GitHub Releases.
     */
    suspend fun checkForUpdate(): UpdateInfo? = withContext(Dispatchers.IO) {
        val currentVersion = currentVersionName.removePrefix("v").trim()

        // 1. Consulta directa a version.json
        val jsonUrls = listOf(rawVersionJson, rawVersionJsonFallback)
        for (jsonUrl in jsonUrls) {
            try {
                val url = URL(jsonUrl)
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "DaVE-App/$currentVersionName")
                }
                if (conn.responseCode == 200) {
                    val jsonStr = conn.inputStream.bufferedReader().use { it.readText() }
                    val root = JSONObject(jsonStr)
                    val remoteVersion = root.optString("versionName", "").removePrefix("v").trim()
                    val remoteVersionCode = root.optLong("versionCode", 0L)
                    val changelog = root.optString("changelog", "Nueva versión de DaVE disponible con mejoras y optimizaciones.")
                    val downloadUrl = root.optString("downloadUrl", "")
                    val fileSizeMb = root.optDouble("fileSizeMb", 24.5)
                    val sha256 = normalizeSha256(root.optString("sha256", ""))

                    AppLog.d(tag, "version.json: Remota $remoteVersion (cód. $remoteVersionCode) vs Actual $currentVersion (cód. $currentVersionCode)")

                    val isNewer = (remoteVersionCode > 0 && remoteVersionCode > currentVersionCode) || isVersionNewer(remoteVersion, currentVersion)
                    if (isNewer && downloadUrl.isNotBlank() && !isReleaseApkUrl(downloadUrl)) {
                        AppLog.w(tag, "version.json apunta a un APK que no es de release; se ignora por seguridad")
                    } else if (isNewer && downloadUrl.isNotBlank()) {
                        if (isDownloadUrlReachable(downloadUrl)) {
                            val info = UpdateInfo(
                                versionName = "v$remoteVersion",
                                changelog = changelog,
                                downloadUrl = downloadUrl,
                                fileSizeMb = fileSizeMb,
                                versionCode = remoteVersionCode,
                                sha256 = sha256.orEmpty()
                            )
                            com.auraplayer.notification.UpdateNotificationHelper.showUpdateNotification(context, info)
                            return@withContext info
                        }
                        AppLog.w(tag, "version.json anuncia v$remoteVersion pero el APK no está publicado todavía; se omite la actualización")
                    }
                }
            } catch (e: Exception) {
                AppLog.w(tag, "Fallo al comprobar $jsonUrl: ${e.message}")
            }
        }

        // 2. Fallback a GitHub Releases API
        try {
            val url = URL(repoReleasesApi)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 10000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "DaVE-App/$currentVersionName")
                setRequestProperty("Accept", "application/vnd.github.v3+json")
            }

            if (conn.responseCode == 200) {
                val jsonStr = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(jsonStr)
                val rawTagName = root.optString("tag_name", "")
                val remoteVersion = rawTagName.removePrefix("v").trim()
                val body = root.optString("body", "Mejoras de rendimiento y nuevas funciones.")

                if (isVersionNewer(remoteVersion, currentVersion)) {
                    val assets = root.optJSONArray("assets")
                    val candidates = mutableListOf<Pair<String, String>>()
                    var apkSize = 0L
                    var apkSha = ""

                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.getJSONObject(i)
                            val name = asset.optString("name", "")
                            val url = asset.optString("browser_download_url", "")
                            if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                                candidates += name to url
                            }
                        }
                        // Elige solo app-release.apk; nunca app-debug.apk.
                        val chosen = selectReleaseApkAsset(candidates)
                        if (chosen != null) {
                            for (i in 0 until assets.length()) {
                                val asset = assets.getJSONObject(i)
                                if (asset.optString("browser_download_url", "") == chosen.second) {
                                    apkSize = asset.optLong("size", 0L)
                                    apkSha = normalizeSha256(asset.optString("digest", "")).orEmpty()
                                    break
                                }
                            }
                        }
                    }
                    val apkUrl = selectReleaseApkAsset(candidates)?.second.orEmpty()

                    if (apkUrl.isNotBlank()) {
                        val info = UpdateInfo(
                            versionName = rawTagName,
                            changelog = body,
                            downloadUrl = apkUrl,
                            // Cálculo aritmético directo: sin formateo de texto no hay riesgo de locale con coma decimal
                            fileSizeMb = Math.round(apkSize / (1024.0 * 1024.0) * 10.0) / 10.0,
                            sha256 = apkSha
                        )
                        com.auraplayer.notification.UpdateNotificationHelper.showUpdateNotification(context, info)
                        return@withContext info
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.e(tag, "Error al comprobar en GitHub Releases: ${e.message}", e)
        }

        null
    }

    /**
     * Retorna la ruta al archivo APK descargado para la versión dada.
     */
    fun getDownloadedApkFile(updateInfo: UpdateInfo): File {
        val downloadDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir
        return File(downloadDir, "DaVE-update-${updateInfo.versionName}.apk")
    }

    @Suppress("DEPRECATION")
    private fun archivePackageInfo(apkFile: File): PackageInfo? {
        // Pedimos ambos flags: en algunos Android getPackageArchiveInfo solo rellena
        // signatures (legacy) y deja signingInfo en null.
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        } else {
            PackageManager.GET_SIGNATURES
        }
        return try {
            context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } catch (e: Exception) {
            AppLog.w(tag, "No se pudo leer el APK de actualización: ${e.message}", e)
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun signerDigests(info: PackageInfo?): Set<String> {
        if (info == null) return emptySet()
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signers = info.signingInfo?.apkContentsSigners
                val digests = signers?.mapNotNull { sig ->
                    sig?.toByteArray()?.let { sha256BytesHex(it) }
                }?.toSet().orEmpty()
                if (digests.isNotEmpty()) return digests
            }
            // Respaldo legacy: también cubre APKs donde signingInfo viene null.
            info.signatures?.mapNotNull { sig ->
                sig?.toByteArray()?.let { sha256BytesHex(it) }
            }?.toSet().orEmpty()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun apkSignerDigests(apkFile: File, info: PackageInfo?): Set<String> {
        val fromPackageManager = signerDigests(info)
        if (fromPackageManager.isNotEmpty()) return fromPackageManager
        // Último respaldo: leer el APK Signing Block (v2/v3) directamente.
        return extractApkSignerCertDigests(apkFile)
    }

    @Suppress("DEPRECATION")
    private fun installedPackageInfo(): PackageInfo? = try {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        context.packageManager.getPackageInfo(context.packageName, flags)
    } catch (_: Exception) {
        null
    }

    /**
     * Verifica integralidad, package, versionCode, firma (igual a la app instalada) y
     * hash SHA-256 opcional. Evita instalar APKs de depuración, de otro paquete o firmados
     * con otra clave.
     */
    fun isApkValidAndNewer(
        apkFile: File,
        expectedVersionCode: Long = 0L,
        expectedSha256: String = ""
    ): Boolean {
        if (!apkFile.exists() || apkFile.length() < 5_000_000L) return false
        return try {
            val expectedHash = normalizeSha256(expectedSha256)
            if (expectedHash != null) {
                val actualHash = sha256FileHex(apkFile) ?: return false
                if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                    AppLog.w(tag, "APK de actualización rechazado: SHA-256 no coincide")
                    return false
                }
            }
            val pInfo = archivePackageInfo(apkFile)
            if (pInfo == null) {
                AppLog.w(tag, "APK de actualización rechazado: no se pudo leer el paquete")
                return false
            }
            if (pInfo.packageName != context.packageName) {
                AppLog.w(tag, "APK de actualización rechazado: paquete ${pInfo.packageName}")
                return false
            }
            val apkVerCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode.toLong()
            }
            if (expectedVersionCode > 0L && apkVerCode != expectedVersionCode) {
                AppLog.w(tag, "APK de actualización rechazado: versión $apkVerCode != $expectedVersionCode")
                return false
            }
            if (apkVerCode <= currentVersionCode) {
                AppLog.w(tag, "APK de actualización rechazado: versión $apkVerCode no supera la instalada $currentVersionCode")
                return false
            }
            val apkSigners = apkSignerDigests(apkFile, pInfo)
            val installedSigners = signerDigests(installedPackageInfo())
            val signatureOk = apkSigners.isNotEmpty() && installedSigners.isNotEmpty() && apkSigners == installedSigners
            if (!signatureOk) {
                AppLog.w(tag, "APK de actualización rechazado: firma no coincide con DaVE instalada")
            }
            signatureOk
        } catch (e: Exception) {
            AppLog.w(tag, "APK de actualización rechazado: ${e.message}", e)
            false
        }
    }

    /**
     * Descarga atómicamente el APK (usando un .tmp temporal) y lanza la instalación al finalizar.
     */
    suspend fun downloadAndInstall(
        updateInfo: UpdateInfo,
        onProgress: (Int) -> Unit,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val targetFile = getDownloadedApkFile(updateInfo)
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")

        try {
            // Si ya existe un APK válido y más nuevo que el actual, instalar directamente
            if (isApkValidAndNewer(targetFile, updateInfo.versionCode, updateInfo.sha256)) {
                targetFile.setReadable(true, false)
                withContext(Dispatchers.Main) {
                    onProgress(100)
                    installApk(targetFile)
                    onSuccess()
                }
                return@withContext
            } else if (targetFile.exists()) {
                // El archivo existente es viejo o corrupto: eliminar para re-descargar
                targetFile.delete()
            }

            if (tempFile.exists()) {
                tempFile.delete()
            }

            var currentUrl = updateInfo.downloadUrl
            var conn: HttpURLConnection
            var redirects = 0

            // Seguir redirecciones de CDN (GitHub Releases -> AWS S3)
            while (true) {
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 25000
                    readTimeout = 45000
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) DaVE-Updater")
                    setRequestProperty("Accept-Encoding", "identity") // Evita compresión para Content-Length exacto
                }
                val code = conn.responseCode
                if (code in 301..308 && redirects < 8) {
                    val loc = conn.getHeaderField("Location")
                    if (!loc.isNullOrBlank()) {
                        conn.disconnect()
                        currentUrl = loc
                        redirects++
                        continue
                    }
                }
                break
            }

            if (conn.responseCode !in 200..299) {
                withContext(Dispatchers.Main) {
                    onError("El servidor respondió con error ${conn.responseCode}. Intenta descargar desde el navegador.")
                }
                return@withContext
            }

            val totalLength = conn.contentLength.let {
                if (it > 0) it.toLong() else (updateInfo.fileSizeMb * 1024 * 1024).toLong()
            }

            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var bytesRead: Int
                    var totalDownloaded = 0L

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        currentCoroutineContext().ensureActive()
                        output.write(buffer, 0, bytesRead)
                        totalDownloaded += bytesRead
                        if (totalLength > 0L) {
                            val progress = ((totalDownloaded * 100) / totalLength).toInt().coerceIn(1, 99)
                            withContext(Dispatchers.Main) {
                                onProgress(progress)
                            }
                        }
                    }
                    output.flush()
                }
            }

            // Validar integralidad, package, versionCode, firma y hash antes de instalar.
            tempFile.setReadable(true, false)
            if (!isApkValidAndNewer(tempFile, updateInfo.versionCode, updateInfo.sha256)) {
                tempFile.delete()
                withContext(Dispatchers.Main) {
                    onError("El archivo de actualización no superó la verificación de seguridad (paquete, versión, firma o hash). Descárgalo manualmente desde el navegador.")
                }
                return@withContext
            }

            // Renombrar atómicamente a targetFile
            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.delete()
                withContext(Dispatchers.Main) {
                    onError("No se pudo guardar el archivo de actualización.")
                }
                return@withContext
            }
            targetFile.setReadable(true, false)

            // Abrir instalador de Android en hilo principal
            withContext(Dispatchers.Main) {
                onProgress(100)
                installApk(targetFile)
                onSuccess()
            }

        } catch (e: CancellationException) {
            if (tempFile.exists()) tempFile.delete()
            throw e
        } catch (e: Exception) {
            AppLog.e(tag, "Error al descargar la actualización: ${e.message}", e)
            if (tempFile.exists()) tempFile.delete()
            withContext(Dispatchers.Main) {
                onError("Error de conexión al descargar: ${e.localizedMessage}. Usa el botón 'Navegador' para descargarla directamente.")
            }
        }
    }

    /**
     * Lanza el instalador oficial de Android mediante FileProvider.
     */
    fun installApk(apkFile: File) {
        try {
            if (!isApkValidAndNewer(apkFile)) {
                Toast.makeText(context, "El archivo de actualización no es válido o no coincide con la firma de DaVE", Toast.LENGTH_LONG).show()
                return
            }

            apkFile.setReadable(true, false)

            // Verificación de permiso en Android 8.0+
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    Toast.makeText(
                        context,
                        "Por favor activa 'Permitir desde esta fuente' para instalar la actualización de DaVE",
                        Toast.LENGTH_LONG
                    ).show()
                    val manageIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(manageIntent)
                    return
                }
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            // Conceder permisos explícitos al instalador de paquetes
            val resInfoList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.queryIntentActivities(
                    installIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.queryIntentActivities(
                    installIntent,
                    PackageManager.MATCH_DEFAULT_ONLY
                )
            }

            for (resolveInfo in resInfoList) {
                val pkgName = resolveInfo.activityInfo.packageName
                try {
                    context.grantUriPermission(pkgName, apkUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (e: Exception) {
                    AppLog.d(tag, "No se pudo otorgar permiso de URI a $pkgName", e)
                }
            }

            context.startActivity(installIntent)

        } catch (e: Exception) {
            AppLog.e(tag, "Error al abrir el instalador: ${e.message}", e)
            Toast.makeText(
                context,
                "No se pudo abrir el instalador del sistema: ${e.localizedMessage}",
                Toast.LENGTH_LONG
            ).show()

            // Fallback directo: abrir navegador si falla el instalador nativo
            try {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/davidchaparro780-wq/D4ve/releases/latest"))
                browserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(browserIntent)
            } catch (_: Exception) {}
        }
    }

    /**
     * Verifica que la URL del APK responde correctamente (sigue redirecciones) antes de
     * ofrecer la actualización, para no avisar de versiones cuyo archivo aún no existe.
     */
    private fun isDownloadUrlReachable(url: String): Boolean {
        return try {
            var currentUrl = url
            var attempts = 0
            var reachable = false
            while (attempts < 6) {
                attempts++
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) DaVE-Updater")
                    setRequestProperty("Range", "bytes=0-0")
                }
                val code = conn.responseCode
                val location = if (code in 301..308) conn.getHeaderField("Location") else null
                conn.disconnect()
                if (code in 200..299) {
                    reachable = true
                    break
                }
                if (!location.isNullOrBlank()) {
                    currentUrl = location
                    continue
                }
                break
            }
            reachable
        } catch (e: Exception) {
            AppLog.w(tag, "No se pudo verificar la URL de actualización: ${e.message}")
            false
        }
    }
}
