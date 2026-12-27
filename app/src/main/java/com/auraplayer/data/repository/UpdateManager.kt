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
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

data class UpdateInfo(
    val versionName: String,
    val changelog: String,
    val downloadUrl: String,
    val fileSizeMb: Double,
    val versionCode: Long = 0L,
    /** SHA-256 hex opcional publicado por version.json o el digest del release de GitHub. */
    val sha256: String = "",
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
        fileName.endsWith("-release.apk", ignoreCase = true)
}

/** Hosts HTTPS oficiales desde los que el actualizador puede descargar APKs. */
private val TRUSTED_UPDATE_HOSTS =
    setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "raw.githubusercontent.com",
        "davidchaparro780-wq.github.io",
    )

/**
 * True si la URL usa HTTPS en un host confiable del proyecto, sin credenciales
 * embebidas ni puerto no estándar. Se aplica a la URL inicial y a cada redirección.
 */
fun isTrustedUpdateHost(url: String): Boolean {
    val parsed = runCatching { URL(url) }.getOrNull() ?: return false
    if (!parsed.protocol.equals("https", ignoreCase = true)) return false
    if (!parsed.userInfo.isNullOrEmpty()) return false
    if (parsed.port != -1 && parsed.port != 443) return false
    return parsed.host?.lowercase() in TRUSTED_UPDATE_HOSTS
}

/** URL de descarga segura: APK de release + HTTPS + host confiable del proyecto. */
fun isSafeUpdateDownloadUrl(url: String): Boolean = isReleaseApkUrl(url) && isTrustedUpdateHost(url)

const val RAW_GITHUB_VERSION_JSON = "https://raw.githubusercontent.com/davidchaparro780-wq/D4ve/main/version.json"
const val GITHUB_PAGES_VERSION_JSON = "https://davidchaparro780-wq.github.io/D4ve/version.json"
const val RELEASE_VERSION_JSON = "https://github.com/davidchaparro780-wq/D4ve/releases/latest/download/version.json"
const val LEGACY_RAW_VERSION_JSON = "https://raw.githubusercontent.com/davidchaparro780-wq/AuraPlayer/main/version.json"

/** Orden de mirrors de version.json: raw GitHub, GitHub Pages, asset del release y repo legado. */
fun updaterVersionJsonUrls(
    rawUrl: String = RAW_GITHUB_VERSION_JSON,
    pagesUrl: String = GITHUB_PAGES_VERSION_JSON,
    releaseAssetUrl: String = RELEASE_VERSION_JSON,
    legacyRawUrl: String = LEGACY_RAW_VERSION_JSON,
): List<String> =
    listOf(rawUrl, pagesUrl, releaseAssetUrl, legacyRawUrl)
        .filter { it.isNotBlank() }
        .distinct()

/** Detecta rate-limit de la API de GitHub (HTTP 403 con remaining=0 / Retry-After, o HTTP 429). */
fun isGitHubRateLimited(
    statusCode: Int,
    remaining: String?,
    retryAfter: String?,
): Boolean =
    statusCode == 429 ||
        (statusCode == 403 && (remaining?.trim() == "0" || !retryAfter.isNullOrBlank()))

/** Siguiente mirror no intentado (para reintentar version.json tras un rate-limit de la API). */
fun nextUntriedMirror(
    mirrors: List<String>,
    attempted: Set<String>,
): String? = mirrors.firstOrNull { it.isNotBlank() && it !in attempted }

data class VersionJsonPayload(
    val versionName: String,
    val versionCode: Long,
    val changelog: String,
    val downloadUrl: String,
    val fileSizeMb: Double,
    val sha256: String,
    val signature: String = "",
)

/** Parsea version.json de forma pura; devuelve null si no es JSON válido o no trae versión. */
fun parseVersionJsonPayload(raw: String?): VersionJsonPayload? {
    if (raw.isNullOrBlank()) return null
    return try {
        val root = JSONObject(raw)
        val versionName = root.optString("versionName", "").removePrefix("v").trim()
        if (versionName.isBlank()) return null
        val rawSha = root.optString("sha256", "").trim()
        val sha256 = if (rawSha.isEmpty()) "" else (normalizeSha256(rawSha) ?: return null)
        val changelog =
            root.optString("changelog", "Nueva versión de DaVE disponible con mejoras y optimizaciones.")
                .replace("\\n", "\n")
        VersionJsonPayload(
            versionName = versionName,
            versionCode = root.optLong("versionCode", 0L),
            changelog = changelog,
            downloadUrl = root.optString("downloadUrl", "").trim(),
            fileSizeMb = root.optDouble("fileSizeMb", 24.5),
            sha256 = sha256,
            signature = root.optString("signature", "").trim(),
        )
    } catch (_: Exception) {
        null
    }
}

/** True si el payload de version.json anuncia una versión más reciente que la instalada. */
fun isVersionJsonNewer(
    payload: VersionJsonPayload,
    currentVersionName: String,
    currentVersionCode: Long,
): Boolean =
    (payload.versionCode > 0L && payload.versionCode > currentVersionCode) ||
        isVersionNewer(payload.versionName, currentVersionName.removePrefix("v").trim())

/** Normaliza un digest "sha256:<hex>" o hex puro a 64 caracteres en minúsculas. */
fun normalizeSha256(raw: String?): String? {
    val value =
        raw?.trim()?.removePrefix("sha256:")?.removePrefix("SHA256:")?.trim()
            ?.lowercase() ?: return null
    return value.takeIf { it.length == 64 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' } }
}

/**
 * Clave pública ECDSA P-256 (X.509/SPKI en Base64) que firma version.json.
 * La privada vive únicamente en el secreto UPDATE_MANIFEST_PRIVATE_KEY de GitHub Actions
 * y no se comparte con la keystore Android. El script scripts/update-manifest-public.pem
 * debe contener exactamente esta misma clave.
 */
const val UPDATE_MANIFEST_PUBLIC_KEY_SPKI_BASE64 =
    "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEUajQRkzqcDlk+mJUZi7WtF9nM6uK" +
        "EF0UIMxjhSwg/eMIfYB0I8CPIBo4xXu7nh2UZ0yULcONwTDiv8J7L2eR4w=="

/** Campos canónicos de version.json cubiertos por la firma del manifiesto. */
fun updateManifestSigningBytes(
    versionCode: Long,
    versionName: String,
    downloadUrl: String,
    sha256: String,
): ByteArray {
    val normalizedSha = normalizeSha256(sha256) ?: ""
    return (
        "dave-update-manifest-v1\n" +
            "$versionCode\n" +
            "${versionName.trim().removePrefix("v").trim()}\n" +
            "${downloadUrl.trim()}\n" +
            "$normalizedSha\n"
    ).toByteArray(Charsets.UTF_8)
}

/** Verifica la firma ECDSA SHA-256 (DER Base64) del manifiesto con la clave pública fijada. */
fun verifyUpdateManifestSignature(
    payload: VersionJsonPayload,
    publicKeySpkiBase64: String = UPDATE_MANIFEST_PUBLIC_KEY_SPKI_BASE64,
): Boolean {
    val sha = normalizeSha256(payload.sha256)
    return if (sha == null || payload.signature.isBlank()) {
        false
    } else {
        try {
            val keyBytes = Base64.getDecoder().decode(publicKeySpkiBase64.trim())
            val sigBytes = Base64.getDecoder().decode(payload.signature.trim())
            val publicKey =
                KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(keyBytes))
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(publicKey)
                update(
                    updateManifestSigningBytes(
                        versionCode = payload.versionCode,
                        versionName = payload.versionName,
                        downloadUrl = payload.downloadUrl,
                        sha256 = sha,
                    ),
                )
                verify(sigBytes)
            }
        } catch (_: Exception) {
            false
        }
    }
}

/** Motivo por el que un manifiesto no es confiable, o null si supera todas las validaciones. */
fun updateManifestRejectionReason(
    payload: VersionJsonPayload,
    publicKeySpkiBase64: String = UPDATE_MANIFEST_PUBLIC_KEY_SPKI_BASE64,
): String? =
    when {
        payload.sha256.isBlank() ->
            "version.json sin SHA-256 del APK; se ignora por seguridad"
        !verifyUpdateManifestSignature(payload, publicKeySpkiBase64) ->
            "version.json sin firma de manifiesto válida; se ignora por seguridad"
        payload.downloadUrl.isBlank() ->
            "version.json sin URL de descarga; se ignora por seguridad"
        !isSafeUpdateDownloadUrl(payload.downloadUrl) ->
            "version.json apunta a un APK que no es de release o usa un host no confiable; se ignora por seguridad"
        else -> null
    }

/**
 * Huella SHA-256 del certificado de la keystore permanente de DaVE (app/dave.keystore).
 * Fijarla en código evita instalar un APK firmado con otra clave incluso si la app
 * instalada fue modificada o reemplazada.
 */
const val RELEASE_SIGNING_CERT_SHA256 =
    "110cd41e39fd3e3c66f225e8896a335c8945caacc021f14001bc21d4b5018634"

internal const val DOWNLOAD_MAX_ATTEMPTS = 3

/**
 * Acepta únicamente un APK cuyo certificado firmante coincida con el de la app
 * instalada y además contenga la huella permanente de DaVE.
 */
internal fun isTrustedUpdateApkSignature(
    apkSigners: Set<String>,
    installedSigners: Set<String>,
    pinnedSha256: String = RELEASE_SIGNING_CERT_SHA256,
): Boolean {
    if (apkSigners.isEmpty() || installedSigners.isEmpty()) return false
    val normalizedApk = apkSigners.map { it.lowercase() }.toSet()
    val normalizedInstalled = installedSigners.map { it.lowercase() }.toSet()
    return normalizedApk == normalizedInstalled && normalizedApk.contains(pinnedSha256.lowercase())
}

/**
 * Archivos de actualizaciones anteriores que se pueden borrar sin tocar el APK
 * objetivo ni su descarga temporal en curso.
 */
internal fun oldUpdateFilesToDelete(
    files: List<File>,
    keepFiles: Set<File>,
): List<File> {
    val keepPaths = keepFiles.map { it.absolutePath }.toSet()
    return files.filter { file ->
        file.isFile &&
            file.name.startsWith("DaVE-update-") &&
            (file.name.endsWith(".apk") || file.name.endsWith(".apk.tmp")) &&
            file.absolutePath !in keepPaths
    }
}

/**
 * Elige el par APK + .tmp de la actualización más reciente (por última modificación)
 * para conservarlo mientras se eliminan las versiones antiguas al estar al día.
 */
internal fun keepFilesForNewestUpdate(files: List<File>): Set<File> {
    val candidates = oldUpdateFilesToDelete(files, emptySet())
    val newest = candidates.maxByOrNull { it.lastModified() } ?: return emptySet()
    val baseName = newest.name.removeSuffix(".tmp")
    val parent = newest.parentFile
    return setOf(File(parent, baseName), File(parent, "$baseName.tmp"))
}

internal data class ContentRangeInfo(val start: Long, val end: Long, val total: Long?)

/** Parsea `Content-Range: bytes inicio-fin/total` (total puede ser `*`). */
internal fun parseContentRange(header: String?): ContentRangeInfo? {
    val match =
        Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE)
            .find(header?.trim().orEmpty()) ?: return null
    val start = match.groupValues[1].toLongOrNull() ?: return null
    val end = match.groupValues[2].toLongOrNull() ?: return null
    if (end < start) return null
    val total = match.groupValues[3].takeIf { it != "*" }?.toLongOrNull()
    if (total != null && total <= end) return null
    return ContentRangeInfo(start, end, total)
}

private class DownloadHttpException(
    val statusCode: Int,
    message: String,
) : IOException(message) {
    val retryable: Boolean
        get() = statusCode == 408 || statusCode == 429 || statusCode >= 500
}

fun sha256BytesHex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

fun sha256FileHex(file: File): String? =
    try {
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

private fun readU16LE(
    bytes: ByteArray,
    offset: Int,
): Int = (bytes[offset].toInt() and 0xff) or ((bytes[offset + 1].toInt() and 0xff) shl 8)

private fun readU32LE(
    bytes: ByteArray,
    offset: Int,
): Long =
    (bytes[offset].toLong() and 0xff) or
        ((bytes[offset + 1].toLong() and 0xff) shl 8) or
        ((bytes[offset + 2].toLong() and 0xff) shl 16) or
        ((bytes[offset + 3].toLong() and 0xff) shl 24)

/** Lee un uint64 LE. Devuelve -1 si excede Long.MAX_VALUE. */
private fun readU64LE(
    bytes: ByteArray,
    offset: Int,
): Long {
    val low = readU32LE(bytes, offset)
    val high = readU32LE(bytes, offset + 4)
    if (high > 0x7fffffffL) return -1L
    return (high shl 32) or low
}

/** Devuelve el SHA-256 del primer certificado X.509 del signedData de un firmante. */
private fun firstCertificateDigest(
    bytes: ByteArray,
    dataStart: Int,
    dataEnd: Int,
): String? {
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
    blockLength: Int,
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
internal fun extractApkSignerCertDigests(apkFile: File): Set<String> =
    try {
        RandomAccessFile(apkFile, "r").use { raf ->
            val fileLength = raf.length()
            if (fileLength < 32L) {
                emptySet()
            } else {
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
                if (eocd < 0) {
                    emptySet()
                } else {
                    val cdOffset = readU32LE(tail, eocd + 16)
                    if (cdOffset < 32L || cdOffset > fileLength) {
                        emptySet()
                    } else {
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
                            if (readU64LE(header, 0) != footerSize) {
                                emptySet()
                            } else {
                                val pairsLen = (totalSize - 32L).toInt()
                                if (pairsLen < 12 || pairsLen > 64 * 1024 * 1024) {
                                    emptySet()
                                } else {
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
fun isVersionNewer(
    remote: String,
    current: String,
): Boolean {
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
    private val rawVersionJson = RAW_GITHUB_VERSION_JSON
    private val rawVersionJsonFallback = LEGACY_RAW_VERSION_JSON

    /** Mirror GitHub Pages (docs/version.json en rama main). */
    private val pagesVersionJson = GITHUB_PAGES_VERSION_JSON

    /** Copia de version.json adjunta a cada GitHub Release (respaldo para sideload). */
    private val releaseVersionJson = RELEASE_VERSION_JSON
    private val repoReleasesApi = "https://api.github.com/repos/davidchaparro780-wq/D4ve/releases/latest"
    private val tag = "UpdateManager"

    /** Consulta un mirror de version.json y devuelve UpdateInfo si anuncia una versión más nueva y publicada. */
    private suspend fun fetchVersionJsonUpdate(
        jsonUrl: String,
        currentVersion: String,
    ): UpdateInfo? =
        withContext(Dispatchers.IO) {
            try {
                val conn =
                    (URL(jsonUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8000
                        readTimeout = 8000
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", "DaVE-App/$currentVersionName")
                    }
                val code = conn.responseCode
                if (code == 200) {
                    val jsonStr = conn.inputStream.bufferedReader().use { it.readText() }
                    val payload = parseVersionJsonPayload(jsonStr)
                    if (payload != null) {
                        AppLog.d(
                            tag,
                            "version.json: Remota ${payload.versionName} (cód. ${payload.versionCode}) vs Actual $currentVersion (cód. $currentVersionCode)",
                        )
                        val isNewer = isVersionJsonNewer(payload, currentVersion, currentVersionCode)
                        if (isNewer) {
                            val rejection = updateManifestRejectionReason(payload)
                            if (rejection != null) {
                                AppLog.w(tag, rejection)
                            } else if (isDownloadUrlReachable(payload.downloadUrl)) {
                                return@withContext UpdateInfo(
                                    versionName = "v${payload.versionName}",
                                    changelog = payload.changelog,
                                    downloadUrl = payload.downloadUrl,
                                    fileSizeMb = payload.fileSizeMb,
                                    versionCode = payload.versionCode,
                                    sha256 = payload.sha256,
                                )
                            } else {
                                AppLog.w(
                                    tag,
                                    "version.json anuncia v${payload.versionName} pero el APK no está publicado " +
                                        "todavía; se omite la actualización",
                                )
                            }
                        }
                    }
                } else {
                    AppLog.w(tag, "version.json respondió HTTP $code en $jsonUrl")
                }
            } catch (e: Exception) {
                AppLog.w(tag, "Fallo al comprobar $jsonUrl: ${e.message}")
            }
            null
        }

    val currentVersionCode: Long
        get() =
            try {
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
        get() =
            try {
                val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                pInfo.versionName ?: "4.0.0"
            } catch (_: Exception) {
                "4.0.0"
            }

    /**
     * Comprueba si hay una nueva versión disponible.
     * Consulta version.json (en D4ve o AuraPlayer) y como fallback la API de GitHub Releases.
     */
    suspend fun checkForUpdate(): UpdateInfo? =
        withContext(Dispatchers.IO) {
            // Limpia versiones antiguas aunque la app ya esté al día, conservando la más reciente.
            cleanupStaleUpdateApksKeepingLatest()
            val currentVersion = currentVersionName.removePrefix("v").trim()
            val jsonUrls =
                updaterVersionJsonUrls(
                    rawUrl = rawVersionJson,
                    pagesUrl = pagesVersionJson,
                    releaseAssetUrl = releaseVersionJson,
                    legacyRawUrl = rawVersionJsonFallback,
                )
            val triedMirrors = mutableSetOf<String>()

            // 1. Consulta directa a version.json (raw GitHub, mirror GitHub Pages, asset del release y repo legado)
            while (true) {
                val jsonUrl = nextUntriedMirror(jsonUrls, triedMirrors) ?: break
                triedMirrors += jsonUrl
                val info = fetchVersionJsonUpdate(jsonUrl, currentVersion)
                if (info != null) {
                    cleanupOldUpdateApks(updateFilesToKeep(info))
                    com.auraplayer.notification.UpdateNotificationHelper.showUpdateNotification(context, info)
                    return@withContext info
                }
            }

            // 2. Fallback a GitHub Releases API
            try {
                val url = URL(repoReleasesApi)
                val conn =
                    (url.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 10000
                        readTimeout = 10000
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", "DaVE-App/$currentVersionName")
                        setRequestProperty("Accept", "application/vnd.github.v3+json")
                    }

                val apiCode = conn.responseCode
                if (isGitHubRateLimited(apiCode, conn.getHeaderField("X-RateLimit-Remaining"), conn.getHeaderField("Retry-After"))) {
                    AppLog.w(tag, "GitHub API limitó la petición (HTTP $apiCode)")
                } else if (apiCode == 200) {
                    val jsonStr = conn.inputStream.bufferedReader().use { it.readText() }
                    val root = JSONObject(jsonStr)
                    val rawTagName = root.optString("tag_name", "")
                    val remoteVersion = rawTagName.removePrefix("v").trim()
                    val body =
                        root.optString("body", "Mejoras de rendimiento y nuevas funciones.")
                            .replace("\\n", "\n")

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

                        if (apkUrl.isNotBlank() && isSafeUpdateDownloadUrl(apkUrl)) {
                            val info =
                                UpdateInfo(
                                    versionName = rawTagName,
                                    changelog = body,
                                    downloadUrl = apkUrl,
                                    // Cálculo aritmético directo: sin formateo de texto no hay riesgo de locale con coma decimal
                                    fileSizeMb = Math.round(apkSize / (1024.0 * 1024.0) * 10.0) / 10.0,
                                    sha256 = apkSha,
                                )
                            cleanupOldUpdateApks(updateFilesToKeep(info))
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

    private fun updateDownloadDir(): File = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir

    /**
     * Retorna la ruta al archivo APK descargado para la versión dada.
     */
    fun getDownloadedApkFile(updateInfo: UpdateInfo): File = File(updateDownloadDir(), "DaVE-update-${updateInfo.versionName}.apk")

    private fun updateFilesToKeep(updateInfo: UpdateInfo): Set<File> {
        val target = getDownloadedApkFile(updateInfo)
        return setOf(target, File(target.parentFile, "${target.name}.tmp"))
    }

    /**
     * Elimina APKs de actualizaciones antiguas y descargas temporales huérfanas,
     * conservando los archivos indicados en [keepFiles].
     */
    fun cleanupOldUpdateApks(keepFiles: Set<File> = emptySet()): Int {
        val dir = updateDownloadDir()
        val toDelete = oldUpdateFilesToDelete(dir.listFiles()?.toList().orEmpty(), keepFiles)
        var deleted = 0
        for (file in toDelete) {
            if (file.delete()) deleted++
        }
        if (deleted > 0) {
            AppLog.d(tag, "APK(s) de actualización antiguos eliminados: $deleted")
        }
        return deleted
    }

    /** Deja solo el APK (y su .tmp) de la actualización más reciente en Download. */
    fun cleanupStaleUpdateApksKeepingLatest(): Int {
        val dir = updateDownloadDir()
        val files = dir.listFiles()?.toList().orEmpty()
        return cleanupOldUpdateApks(keepFilesForNewestUpdate(files))
    }

    @Suppress("DEPRECATION")
    private fun archivePackageInfo(apkFile: File): PackageInfo? {
        // Pedimos ambos flags: en algunos Android getPackageArchiveInfo solo rellena
        // signatures (legacy) y deja signingInfo en null.
        val flags =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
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
                val digests =
                    signers?.mapNotNull { sig ->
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

    private fun apkSignerDigests(
        apkFile: File,
        info: PackageInfo?,
    ): Set<String> {
        val fromPackageManager = signerDigests(info)
        if (fromPackageManager.isNotEmpty()) return fromPackageManager
        // Último respaldo: leer el APK Signing Block (v2/v3) directamente.
        return extractApkSignerCertDigests(apkFile)
    }

    @Suppress("DEPRECATION")
    private fun installedPackageInfo(): PackageInfo? =
        try {
            val flags =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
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
        expectedSha256: String = "",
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
            val apkVerCode =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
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
            val signatureOk = isTrustedUpdateApkSignature(apkSigners, installedSigners)
            if (!signatureOk) {
                val reason =
                    when {
                        apkSigners.isEmpty() -> "no se pudo leer la firma del APK"
                        installedSigners.isEmpty() -> "no se pudo leer la firma de la app instalada"
                        apkSigners.none { it.equals(RELEASE_SIGNING_CERT_SHA256, ignoreCase = true) } ->
                            "el APK no está firmado con la clave oficial permanente de DaVE"
                        else -> "la firma no coincide con DaVE instalada"
                    }
                AppLog.w(tag, "APK de actualización rechazado: $reason")
            }
            signatureOk
        } catch (e: Exception) {
            AppLog.w(tag, "APK de actualización rechazado: ${e.message}", e)
            false
        }
    }

    private suspend fun downloadAttempt(
        updateInfo: UpdateInfo,
        tempFile: File,
        onProgress: (Int) -> Unit,
        onStats: (UpdateDownloadStats) -> Unit = {},
    ) {
        var currentUrl = updateInfo.downloadUrl
        if (!isTrustedUpdateHost(currentUrl)) {
            throw IOException("URL de actualización no confiable: solo se permite HTTPS en hosts oficiales")
        }
        var redirects = 0
        val rangeStart = if (tempFile.exists()) tempFile.length() else 0L
        if (rangeStart == 0L && tempFile.exists()) tempFile.delete()

        var conn: HttpURLConnection? = null
        while (true) {
            val connection =
                (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 25000
                    readTimeout = 45000
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) DaVE-Updater")
                    setRequestProperty("Accept-Encoding", "identity")
                    if (rangeStart > 0L) setRequestProperty("Range", "bytes=$rangeStart-")
                }
            val code = connection.responseCode
            if (code in 301..308) {
                val loc = connection.getHeaderField("Location")
                connection.disconnect()
                if (loc.isNullOrBlank() || redirects >= 8) {
                    throw DownloadHttpException(code, "Redirección inválida del servidor")
                }
                val nextUrl = URL(URL(currentUrl), loc).toString()
                if (!isTrustedUpdateHost(nextUrl)) {
                    throw IOException("Redirección a un dominio no confiable: $nextUrl")
                }
                currentUrl = nextUrl
                redirects++
                continue
            }
            conn = connection
            break
        }

        val activeConn = conn ?: throw IOException("No se pudo abrir la conexión")
        try {
            val code = activeConn.responseCode
            if (code == 416 && rangeStart > 0L) {
                // El servidor rechazó el rango: descartar el parcial y reintentar desde cero.
                tempFile.delete()
                throw DownloadHttpException(code, "Rango de descarga inválido; se reiniciará")
            }
            if (code !in 200..299) {
                throw DownloadHttpException(code, "El servidor respondió con error $code")
            }

            val append = code == 206 && rangeStart > 0L
            val contentRange = if (append) parseContentRange(activeConn.getHeaderField("Content-Range")) else null
            if (append && contentRange != null && contentRange.start != rangeStart) {
                tempFile.delete()
                throw IOException("El servidor devolvió un rango inesperado; se reiniciará la descarga")
            }
            val expectedTotal =
                when {
                    append && contentRange?.total != null -> contentRange.total
                    append && activeConn.contentLengthLong > 0L -> rangeStart + activeConn.contentLengthLong
                    !append && activeConn.contentLengthLong > 0L -> activeConn.contentLengthLong
                    else -> 0L
                }
            val startOffset = if (append) rangeStart else 0L
            val speedMeter =
                DownloadSpeedMeter().apply {
                    reset(initialBytes = startOffset, nowMs = System.currentTimeMillis())
                }
            var lastStatsMs = 0L

            activeConn.inputStream.use { input ->
                FileOutputStream(tempFile, append).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var totalDownloaded = startOffset
                    var lastProgress = -1
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val bytesRead = input.read(buffer)
                        if (bytesRead == -1) break
                        if (bytesRead > 0) {
                            output.write(buffer, 0, bytesRead)
                            totalDownloaded += bytesRead
                            if (expectedTotal > 0L) {
                                val nowMs = System.currentTimeMillis()
                                val speed = speedMeter.onBytes(totalDownloaded, nowMs)
                                val progress = ((totalDownloaded * 100) / expectedTotal).toInt().coerceIn(1, 99)
                                val progressChanged = progress != lastProgress
                                if (progressChanged) {
                                    lastProgress = progress
                                    withContext(Dispatchers.Main) { onProgress(progress) }
                                }
                                if (progressChanged || nowMs - lastStatsMs >= 600L) {
                                    lastStatsMs = nowMs
                                    val stats =
                                        UpdateDownloadStats(
                                            downloadedBytes = totalDownloaded,
                                            totalBytes = expectedTotal,
                                            speedBytesPerSec = speed,
                                        )
                                    withContext(Dispatchers.Main) { onStats(stats) }
                                }
                            }
                        }
                    }
                    output.flush()
                }
            }

            val finalLength = tempFile.length()
            if (expectedTotal > 0L && finalLength != expectedTotal) {
                throw IOException("Descarga incompleta: $finalLength de $expectedTotal bytes")
            }
        } finally {
            activeConn.disconnect()
        }
    }

    /**
     * Descarga el APK con reintentos y reanudación (Range), verifica hash/paquete/versión/firma
     * en segundo plano y lanza el instalador del sistema.
     */
    suspend fun downloadAndInstall(
        updateInfo: UpdateInfo,
        onProgress: (Int) -> Unit,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit,
        onStats: (UpdateDownloadStats) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        val targetFile = getDownloadedApkFile(updateInfo)
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")

        suspend fun installVerified(file: File) {
            withContext(Dispatchers.Main) {
                onProgress(100)
                val launched = launchSystemInstaller(file)
                if (launched) {
                    onSuccess()
                } else {
                    onError(
                        "APK descargado y verificado. Si el instalador no se abrió, activa 'Permitir desde esta fuente' y pulsa de nuevo 'Instalar APK'.",
                    )
                }
            }
        }

        try {
            // Limpia versiones antiguas en Download; conserva el APK objetivo y su .tmp.
            cleanupOldUpdateApks(setOf(targetFile, tempFile))

            // Si ya existe un APK válido y más nuevo que el actual, instalar directamente.
            if (isApkValidAndNewer(targetFile, updateInfo.versionCode, updateInfo.sha256)) {
                installVerified(targetFile)
                return@withContext
            } else if (targetFile.exists()) {
                targetFile.delete()
            }

            // Si quedó una descarga temporal válida de un intento anterior, reutilizarla.
            if (tempFile.exists() && isApkValidAndNewer(tempFile, updateInfo.versionCode, updateInfo.sha256)) {
                if (targetFile.exists()) targetFile.delete()
                if (tempFile.renameTo(targetFile)) {
                    installVerified(targetFile)
                    return@withContext
                }
            }

            var lastError: Exception? = null
            for (attempt in 1..DOWNLOAD_MAX_ATTEMPTS) {
                currentCoroutineContext().ensureActive()
                val resumedFromPartial = tempFile.exists() && tempFile.length() > 0L
                try {
                    downloadAttempt(updateInfo, tempFile, onProgress, onStats)

                    // Validar integralidad, package, versionCode, firma y hash antes de instalar.
                    if (!isApkValidAndNewer(tempFile, updateInfo.versionCode, updateInfo.sha256)) {
                        tempFile.delete()
                        if (resumedFromPartial && attempt < DOWNLOAD_MAX_ATTEMPTS) {
                            AppLog.w(tag, "El APK reanudado no superó la verificación; se descargará de nuevo desde cero")
                            continue
                        }
                        withContext(Dispatchers.Main) {
                            onError(
                                "El archivo de actualización no superó la verificación de seguridad (paquete, versión, firma o hash). Descárgalo manualmente desde el navegador.",
                            )
                        }
                        return@withContext
                    }

                    // Renombrar atómicamente a targetFile.
                    if (targetFile.exists()) targetFile.delete()
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.delete()
                        withContext(Dispatchers.Main) {
                            onError("No se pudo guardar el archivo de actualización.")
                        }
                        return@withContext
                    }
                    installVerified(targetFile)
                    return@withContext
                } catch (e: CancellationException) {
                    throw e
                } catch (e: DownloadHttpException) {
                    lastError = e
                    AppLog.w(tag, "Intento $attempt/$DOWNLOAD_MAX_ATTEMPTS de descarga falló: ${e.message}")
                    if (e.statusCode == 416) {
                        if (tempFile.exists()) tempFile.delete()
                    } else if (!e.retryable) {
                        break
                    }
                } catch (e: IOException) {
                    lastError = e
                    AppLog.w(tag, "Intento $attempt/$DOWNLOAD_MAX_ATTEMPTS de descarga interrumpido: ${e.message}")
                }
                if (attempt < DOWNLOAD_MAX_ATTEMPTS) {
                    delay(1000L * attempt)
                }
            }

            val code = (lastError as? DownloadHttpException)?.statusCode
            val message =
                if (code != null) {
                    "El servidor respondió con error $code. Intenta descargar desde el navegador."
                } else {
                    "Error de conexión al descargar: ${lastError?.localizedMessage ?: "desconocido"}. Usa el botón 'Navegador' para descargarla directamente."
                }
            withContext(Dispatchers.Main) { onError(message) }
        } catch (e: CancellationException) {
            // Se conserva el .tmp parcial para reanudar en el próximo intento.
            throw e
        } catch (e: Exception) {
            AppLog.e(tag, "Error al descargar la actualización: ${e.message}", e)
            withContext(Dispatchers.Main) {
                onError("Error de conexión al descargar: ${e.localizedMessage}. Usa el botón 'Navegador' para descargarla directamente.")
            }
        }
    }

    /**
     * Verifica el APK en un hilo de E/S y lanza el instalador oficial de Android mediante FileProvider.
     * Devuelve true si consiguió abrir el instalador del sistema.
     */
    suspend fun installApk(apkFile: File): Boolean {
        return try {
            val valid = withContext(Dispatchers.IO) { isApkValidAndNewer(apkFile) }
            if (!valid) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        "El archivo de actualización no es válido o no coincide con la firma de DaVE",
                        Toast.LENGTH_LONG,
                    ).show()
                }
                return false
            }
            withContext(Dispatchers.Main) { launchSystemInstaller(apkFile) }
        } catch (e: Exception) {
            AppLog.e(tag, "Error al abrir el instalador: ${e.message}", e)
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    "No se pudo abrir el instalador del sistema: ${e.localizedMessage}",
                    Toast.LENGTH_LONG,
                ).show()
                openBrowserFallback()
            }
            false
        }
    }

    /** Indica si Android ya permite a DaVE instalar APKs desde esta fuente. */
    fun canInstallPackages(): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * Abre los ajustes del sistema para activar "Permitir apps desconocidas" de DaVE.
     * Devuelve true si se pudo abrir la pantalla de permisos.
     */
    fun openInstallPermissionSettings(): Boolean {
        return try {
            val manageIntent =
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            context.startActivity(manageIntent)
            true
        } catch (e: Exception) {
            AppLog.w(tag, "No se pudo abrir el ajuste de instalación de apps desconocidas", e)
            false
        }
    }

    /** Debe invocarse en el hilo principal. */
    private fun launchSystemInstaller(apkFile: File): Boolean {
        try {
            // Verificación de permiso de instalación de apps desconocidas (siempre en Android 8+).
            if (!canInstallPackages()) {
                Toast.makeText(
                    context,
                    "Por favor activa 'Permitir desde esta fuente' para instalar la actualización de DaVE",
                    Toast.LENGTH_LONG,
                ).show()
                openInstallPermissionSettings()
                return false
            }

            val apkUri =
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile,
                )

            val installIntent =
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }

            // Conceder permisos explícitos al instalador de paquetes
            val resInfoList =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.queryIntentActivities(
                        installIntent,
                        PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.queryIntentActivities(
                        installIntent,
                        PackageManager.MATCH_DEFAULT_ONLY,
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
            return true
        } catch (e: Exception) {
            AppLog.e(tag, "Error al abrir el instalador: ${e.message}", e)
            Toast.makeText(
                context,
                "No se pudo abrir el instalador del sistema: ${e.localizedMessage}",
                Toast.LENGTH_LONG,
            ).show()
            openBrowserFallback()
            return false
        }
    }

    private fun openBrowserFallback() {
        try {
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/davidchaparro780-wq/D4ve/releases/latest"))
            browserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(browserIntent)
        } catch (_: Exception) {
        }
    }

    /**
     * Verifica que la URL del APK responde correctamente (sigue redirecciones) antes de
     * ofrecer la actualización, para no avisar de versiones cuyo archivo aún no existe.
     */
    private fun isDownloadUrlReachable(url: String): Boolean {
        if (!isTrustedUpdateHost(url)) return false
        return try {
            var currentUrl = url
            var attempts = 0
            var reachable = false
            while (attempts < 6) {
                attempts++
                val conn =
                    (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 8000
                        readTimeout = 8000
                        instanceFollowRedirects = false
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
                    val nextUrl = URL(URL(currentUrl), location).toString()
                    if (!isTrustedUpdateHost(nextUrl)) break
                    currentUrl = nextUrl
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
