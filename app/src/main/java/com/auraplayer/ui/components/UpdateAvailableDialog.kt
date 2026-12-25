package com.auraplayer.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.auraplayer.data.repository.SettingsManager
import com.auraplayer.data.repository.UpdateDownloadPolicy
import com.auraplayer.data.repository.UpdateDownloadStats
import com.auraplayer.data.repository.UpdateInfo
import com.auraplayer.data.repository.UpdateManager
import com.auraplayer.notification.UpdateNotificationHelper
import com.auraplayer.util.AppLog
import com.auraplayer.util.NetworkStateLogic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    val settings = remember { SettingsManager.getInstance(context) }

    var isDownloading by remember(updateInfo) { mutableStateOf(false) }
    var isInstalling by remember(updateInfo) { mutableStateOf(false) }
    var progress by remember(updateInfo) { mutableIntStateOf(0) }
    var downloadStats by remember(updateInfo) { mutableStateOf<UpdateDownloadStats?>(null) }
    var error by remember(updateInfo) { mutableStateOf("") }
    var alreadyDownloaded by remember(updateInfo) { mutableStateOf<File?>(null) }
    var checkingDownloaded by remember(updateInfo) { mutableStateOf(true) }
    var canInstall by remember(updateInfo) { mutableStateOf(updateManager.canInstallPackages()) }
    var onWifi by remember(updateInfo) { mutableStateOf(NetworkStateLogic.isOnWifi(context)) }
    var downloadJob by remember(updateInfo) { mutableStateOf<Job?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    suspend fun findCachedApk(): File? = withContext(Dispatchers.IO) {
        val apk = updateManager.getDownloadedApkFile(updateInfo)
        apk.takeIf { updateManager.isApkValidAndNewer(it, updateInfo.versionCode, updateInfo.sha256) }
    }

    LaunchedEffect(updateInfo) {
        checkingDownloaded = true
        alreadyDownloaded = findCachedApk()
        canInstall = updateManager.canInstallPackages()
        onWifi = NetworkStateLogic.isOnWifi(context)
        checkingDownloaded = false
    }

    // Al volver de los ajustes de Android refrescamos permiso y red sin reabrir el diálogo.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canInstall = updateManager.canInstallPackages()
                onWifi = NetworkStateLogic.isOnWifi(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Si la opción "solo Wi-Fi" está activa y se pierde la red Wi-Fi, pausa la descarga
    // conservando el .tmp parcial para reanudarla cuando vuelva la cobertura.
    LaunchedEffect(isDownloading, settings.updateWifiOnly) {
        if (!isDownloading) return@LaunchedEffect
        while (true) {
            delay(1000L)
            val wifi = NetworkStateLogic.isOnWifi(context)
            onWifi = wifi
            if (settings.updateWifiOnly && !wifi) {
                downloadJob?.cancel()
                downloadJob = null
                isDownloading = false
                progress = 0
                downloadStats = null
                error = "Descarga detenida al perder la conexión Wi-Fi. El archivo parcial se conserva para reanudarla."
                UpdateNotificationHelper.showUpdateNotification(context, updateInfo)
                break
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isDownloading && !isInstalling) onDismiss() },
        title = {
            Text(
                text = "Nueva versión disponible",
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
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
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(enabled = !isDownloading && !isInstalling) {
                            settings.updateUpdateWifiOnly(!settings.updateWifiOnly)
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = settings.updateWifiOnly,
                        enabled = !isDownloading && !isInstalling,
                        onCheckedChange = { settings.updateUpdateWifiOnly(it) }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Descargar solo por Wi-Fi",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (onWifi) {
                                "Wi-Fi conectado"
                            } else if (settings.updateWifiOnly) {
                                "Sin Wi-Fi: la descarga esperará una red Wi-Fi"
                            } else {
                                "Sin Wi-Fi: se usará la conexión móvil disponible"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (settings.updateWifiOnly && !onWifi) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                if (!canInstall && !isDownloading && !isInstalling) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Para instalar la actualización Android pide un permiso especial:\n" +
                            "1. Toca \"Abrir ajustes\".\n" +
                            "2. Activa \"Permitir desde esta fuente\" para DaVE.\n" +
                            "3. Vuelve a esta pantalla y pulsa Instalar APK.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            if (!updateManager.openInstallPermissionSettings()) {
                                error = "No se pudo abrir los ajustes de permisos. Actívalo manualmente en Ajustes de Android > Aplicaciones > DaVE > Instalar apps desconocidas."
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Abrir ajustes de permiso")
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                if (isDownloading) {
                    Text(
                        "Descargando actualización: $progress%",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    val stats = downloadStats
                    val detail = stats?.let { s ->
                        listOfNotNull(
                            s.speedText().takeIf { it.isNotBlank() }?.let { "Velocidad $it" },
                            s.etaText().takeIf { it.isNotBlank() }?.let { "Restan $it" }
                        ).joinToString(" · ")
                    }.orEmpty()
                    if (detail.isNotBlank()) {
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    Text(
                        text = "Puedes reintentar la descarga o instalación sin cerrar este diálogo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            val wifi = NetworkStateLogic.isOnWifi(context)
                            onWifi = wifi
                            if (UpdateDownloadPolicy.isWifiOnlyBlocked(settings.updateWifiOnly, wifi)) {
                                error = UpdateDownloadPolicy.blockedMessage()
                            } else {
                                error = ""
                                progress = 0
                                downloadStats = null
                                isDownloading = true
                                UpdateNotificationHelper.showDownloadProgress(context, updateInfo, 0)
                                val job = scope.launch {
                                    try {
                                        updateManager.downloadAndInstall(
                                            updateInfo = updateInfo,
                                            onProgress = { value ->
                                                progress = value
                                                UpdateNotificationHelper.showDownloadProgress(context, updateInfo, value)
                                            },
                                            onSuccess = {
                                                downloadJob = null
                                                isDownloading = false
                                                downloadStats = null
                                                UpdateNotificationHelper.cancelNotification(context)
                                                onDismiss()
                                            },
                                            onError = { err ->
                                                downloadJob = null
                                                isDownloading = false
                                                downloadStats = null
                                                error = err
                                                UpdateNotificationHelper.showUpdateNotification(context, updateInfo)
                                                scope.launch {
                                                    val cachedAfterError = findCachedApk()
                                                    if (cachedAfterError != null) alreadyDownloaded = cachedAfterError
                                                }
                                            },
                                            onStats = { stats -> downloadStats = stats }
                                        )
                                    } catch (_: CancellationException) {
                                        // Cancelación manual: el botón ya actualizó el estado y conserva el .tmp para reanudar.
                                    }
                                }
                                downloadJob = job
                            }
                        }
                    }
                ) {
                    Text(
                        when {
                            checkingDownloaded -> "Comprobando…"
                            error.isNotBlank() && alreadyDownloaded == null -> "Reintentar"
                            alreadyDownloaded != null && !canInstall -> "Activar permiso e instalar"
                            alreadyDownloaded != null -> "Instalar APK"
                            else -> "Actualizar Ahora"
                        }
                    )
                }
            }
        },
        dismissButton = {
            if (isDownloading) {
                TextButton(onClick = {
                    downloadJob?.cancel()
                    downloadJob = null
                    isDownloading = false
                    progress = 0
                    downloadStats = null
                    error = "Descarga cancelada. El archivo parcial se conserva para reanudarla cuando quieras."
                    UpdateNotificationHelper.showUpdateNotification(context, updateInfo)
                }) {
                    Text("Cancelar descarga")
                }
            } else if (!isInstalling) {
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
