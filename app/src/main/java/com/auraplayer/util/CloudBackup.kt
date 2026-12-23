package com.auraplayer.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.auraplayer.data.repository.BackupCodec
import com.auraplayer.data.repository.BackupManager
import com.auraplayer.data.repository.BackupSummary
import com.auraplayer.data.repository.SettingsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Copia de seguridad en la nube del usuario mediante SAF (p. ej. una carpeta de
 * Google Drive elegida con el selector del sistema). No requiere cuentas propias
 * ni tokens: la app escribe JSON en la carpeta autorizada y rota las últimas copias.
 */
object CloudBackup {
    private const val TAG = "CloudBackup"

    fun getTreeUri(context: Context): Uri? {
        val raw = SettingsManager.getInstance(context).cloudBackupTreeUri
        if (raw.isBlank()) return null
        return runCatching { Uri.parse(raw) }.getOrNull()
    }

    fun setTreeUri(context: Context, uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo persistir el permiso de la carpeta en la nube", e)
        }
        SettingsManager.getInstance(context).updateCloudBackupTreeUri(uri.toString())
    }

    fun clearTreeUri(context: Context) {
        SettingsManager.getInstance(context).updateCloudBackupTreeUri("")
    }

    fun folderName(context: Context): String? {
        val uri = getTreeUri(context) ?: return null
        return try {
            DocumentFile.fromTreeUri(context, uri)?.name?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment
        } catch (_: Throwable) {
            uri.lastPathSegment
        }
    }

    private fun openFolder(context: Context): DocumentFile? {
        val uri = getTreeUri(context) ?: return null
        val folder = DocumentFile.fromTreeUri(context, uri) ?: return null
        return folder.takeIf { it.exists() && it.isDirectory && it.canWrite() }
    }

    fun latestBackupName(context: Context): String? {
        val folder = openFolder(context) ?: return null
        return folder.listFiles()
            .mapNotNull { it.name }
            .filter { CloudBackupLogic.isBackupName(it) }
            .maxOrNull()
    }

    /** Sube una copia ya serializada (usada también por la copia automática semanal). */
    fun uploadContent(context: Context, content: String, stamp: String? = null): Result<String> {
        return try {
            val folder = openFolder(context) ?: return Result.failure(IllegalStateException("Elige una carpeta de nube válida en Ajustes"))
            val finalStamp = stamp ?: SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val name = CloudBackupLogic.backupFileName(finalStamp)
            // Si ya existe una copia con ese nombre (mismo segundo), la reemplazamos.
            folder.listFiles().firstOrNull { it.name == name }?.delete()
            val doc = folder.createFile("application/json", name)
                ?: return Result.failure(IllegalStateException("No se pudo crear el archivo en la carpeta elegida"))
            context.contentResolver.openOutputStream(doc.uri, "wt")?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            } ?: return Result.failure(IllegalStateException("No se pudo abrir el archivo de destino"))
            val names = folder.listFiles().mapNotNull { it.name }
            CloudBackupLogic.namesToPrune(names, CloudBackupLogic.KEEP).forEach { old ->
                folder.listFiles().firstOrNull { it.name == old }?.delete()
            }
            AppLog.i(TAG, "Copia en nube guardada: $name")
            Result.success(name)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo guardar la copia en la nube", e)
            Result.failure(e)
        }
    }

    suspend fun uploadCurrent(context: Context, backupManager: BackupManager): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val snapshot = backupManager.buildSnapshot()
                val content = BackupCodec.encode(snapshot)
                uploadContent(context, content)
            } catch (e: Exception) {
                AppLog.w(TAG, "No se pudo preparar la copia para la nube", e)
                Result.failure(e)
            }
        }

    suspend fun restoreLatest(context: Context, backupManager: BackupManager): Result<BackupSummary> =
        withContext(Dispatchers.IO) {
            try {
                val folder = openFolder(context)
                    ?: return@withContext Result.failure(IllegalStateException("Elige una carpeta de nube válida en Ajustes"))
                val latest = folder.listFiles()
                    .filter { CloudBackupLogic.isBackupName(it.name.orEmpty()) }
                    .maxByOrNull { it.name.orEmpty() }
                    ?: return@withContext Result.failure(IllegalStateException("No hay copias en la carpeta de nube"))
                if (latest.length() > BackupCodec.MAX_BACKUP_FILE_BYTES) {
                    return@withContext Result.failure(
                        IllegalArgumentException("La copia en la nube supera el tamaño máximo permitido")
                    )
                }
                val bytes = context.contentResolver.openInputStream(latest.uri)?.use { input ->
                    BackupCodec.readBytesLimited(input, BackupCodec.MAX_BACKUP_FILE_BYTES)
                } ?: return@withContext Result.failure(IllegalStateException("No se pudo leer la copia de nube"))
                backupManager.importBackupBytes(bytes)
            } catch (e: Exception) {
                AppLog.w(TAG, "No se pudo restaurar desde la nube", e)
                Result.failure(e)
            }
        }
}
