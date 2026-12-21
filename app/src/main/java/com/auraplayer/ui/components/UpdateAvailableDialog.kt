package com.auraplayer.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.auraplayer.data.repository.UpdateInfo
import com.auraplayer.data.repository.UpdateManager
import com.auraplayer.notification.UpdateNotificationHelper
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Diálogo de actualización in-app compartido por la pantalla principal y la pantalla
 * de cuenta inhabilitada. La verificación del APK descargado se ejecuta en E/S y se
 * cachea por versión para no bloquear el hilo principal en cada recomposición.
 */
@Composable
fun UpdateAvailableDialog(
    updateManager: UpdateManager,
    updateInfo: UpdateInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isDownloading by remember(updateInfo) { mutableStateOf(false) }
    var isInstalling by remember(updateInfo) { mutableStateOf(false) }
    var progress by remember(updateInfo) { mutableIntStateOf(0) }
    var error by remember(updateInfo) { mutableStateOf("") }
    var alreadyDownloaded by remember(updateInfo) { mutableStateOf<File?>(null) }
    var checkingDownloaded by remember(updateInfo) { mutableStateOf(true) }

    suspend fun findCachedApk(): File? = withContext(Dispatchers.IO) {
        val apk = updateManager.getDownloadedApkFile(updateInfo)
        apk.takeIf { updateManager.isApkValidAndNewer(it, updateInfo.versionCode, updateInfo.sha256) }
    }

    LaunchedEffect(updateInfo) {
        checkingDownloaded = true
        alreadyDownloaded = findCachedApk()
        checkingDownloaded = false
    }

    AlertDialog(
        onDismissRequest = { if (!isDownloading && !isInstalling) onDismiss() },
        title = {
            Text("🚀 Nueva versión disponible", fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                Text(
                    text = "DaVE ${updateInfo.versionName} (${updateInfo.fileSizeMb} MB)",
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = updateInfo.changelog.ifBlank { "Novedades, optimizaciones de velocidad y nuevas funciones." },
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(14.dp))
                if (isDownloading) {
                    Text(
                        "Descargando actualización: $progress%",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (isInstalling) {
                    Text(
                        "Verificando APK…",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (error.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        confirmButton = {
            if (!isDownloading && !isInstalling) {
                Button(
                    enabled = !checkingDownloaded,
                    onClick = {
                        val cached = alreadyDownloaded
                        if (cached != null) {
                            error = ""
                            isInstalling = true
                            scope.launch {
                                val installedFromCache = updateManager.installApk(cached)
                                isInstalling = false
                                if (installedFromCache) {
                                    UpdateNotificationHelper.cancelNotification(context)
                                    onDismiss()
                                } else {
                                    val stillValid = withContext(Dispatchers.IO) {
                                        updateManager.isApkValidAndNewer(cached)
                                    }
                                    if (!stillValid) alreadyDownloaded = null
                                    error = if (stillValid) {
                                        "Activa 'Permitir desde esta fuente' y pulsa de nuevo 'Instalar APK'."
                                    } else {
                                        "El archivo guardado ya no es válido. Pulsa de nuevo para descargarlo."
                                    }
                                }
                            }
                        } else {
                            error = ""
                            progress = 0
                            isDownloading = true
                            UpdateNotificationHelper.showDownloadProgress(context, updateInfo, 0)
                            scope.launch {
                                updateManager.downloadAndInstall(
                                    updateInfo = updateInfo,
                                    onProgress = { value ->
                                        progress = value
                                        UpdateNotificationHelper.showDownloadProgress(context, updateInfo, value)
                                    },
                                    onSuccess = {
                                        isDownloading = false
                                        UpdateNotificationHelper.cancelNotification(context)
                                        onDismiss()
                                    },
                                    onError = { err ->
                                        isDownloading = false
                                        error = err
                                        UpdateNotificationHelper.showUpdateNotification(context, updateInfo)
                                        scope.launch {
                                            val cachedAfterError = findCachedApk()
                                            if (cachedAfterError != null) alreadyDownloaded = cachedAfterError
                                        }
                                    }
                                )
                            }
                        }
                    }
                ) {
                    Text(
                        when {
                            checkingDownloaded -> "Comprobando…"
                            alreadyDownloaded != null -> "Instalar APK"
                            else -> "Actualizar Ahora"
                        }
                    )
                }
            }
        },
        dismissButton = {
            if (!isDownloading && !isInstalling) {
                Row {
                    TextButton(onClick = {
                        try {
                            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(updateInfo.downloadUrl))
                            context.startActivity(browserIntent)
                        } catch (e: Exception) {
                            AppLog.w("UpdateDialog", "No se pudo abrir el navegador para descargar la actualización", e)
                        }
                    }) {
                        Text("Navegador")
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Más tarde")
                    }
                }
            }
        }
    )
}
