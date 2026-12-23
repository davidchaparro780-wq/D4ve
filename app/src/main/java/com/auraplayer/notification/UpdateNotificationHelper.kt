package com.auraplayer.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.auraplayer.MainActivity
import com.auraplayer.data.repository.SettingsManager
import com.auraplayer.data.repository.UpdateInfo
import com.auraplayer.data.repository.isReleaseApkUrl
import com.auraplayer.util.AppLog

object UpdateNotificationHelper {

    private const val TAG = "UpdateNotificationHelper"

    const val CHANNEL_ID = "dave_updates_channel"
    const val NOTIFICATION_ID = 2026
    private const val PENDING_UPDATE_PREFS = "dave_pending_update"

    /**
     * Guarda la actualización en almacenamiento privado de la app. La actividad lee
     * este registro en lugar de confiar en extras de un Intent público que otra app
     * podría falsificar para mostrar un diálogo de actualización con URL arbitraria.
     */
    fun storePendingUpdate(context: Context, updateInfo: UpdateInfo) {
        if (updateInfo.versionName.isBlank() || updateInfo.downloadUrl.isBlank()) return
        if (!updateInfo.downloadUrl.startsWith("https://") || !isReleaseApkUrl(updateInfo.downloadUrl)) return
        try {
            context.applicationContext
                .getSharedPreferences(PENDING_UPDATE_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString("versionName", updateInfo.versionName)
                .putString("changelog", updateInfo.changelog)
                .putString("downloadUrl", updateInfo.downloadUrl)
                .putString("fileSizeMb", updateInfo.fileSizeMb.toString())
                .putLong("versionCode", updateInfo.versionCode)
                .putString("sha256", updateInfo.sha256)
                .commit()
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo guardar la actualización pendiente", e)
        }
    }

    /** Consume la actualización pendiente guardada internamente (o null si no es válida). */
    fun consumePendingUpdate(context: Context): UpdateInfo? {
        return try {
            val prefs = context.applicationContext
                .getSharedPreferences(PENDING_UPDATE_PREFS, Context.MODE_PRIVATE)
            val versionName = prefs.getString("versionName", null).orEmpty()
            val changelog = prefs.getString("changelog", "").orEmpty()
            val downloadUrl = prefs.getString("downloadUrl", null).orEmpty()
            val fileSizeMb = prefs.getString("fileSizeMb", "0")?.toDoubleOrNull() ?: 0.0
            val versionCode = prefs.getLong("versionCode", 0L)
            val sha256 = prefs.getString("sha256", "").orEmpty()
            prefs.edit().clear().commit()
            if (versionName.isBlank() || downloadUrl.isBlank()) return null
            if (!downloadUrl.startsWith("https://") || !isReleaseApkUrl(downloadUrl)) return null
            UpdateInfo(versionName, changelog, downloadUrl, fileSizeMb, versionCode, sha256)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo leer la actualización pendiente", e)
            null
        }
    }

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Actualizaciones de DaVE"
            val descriptionText = "Notificaciones automáticas cuando haya nuevas versiones y mejoras de DaVE Player"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 150, 250)
                enableLights(true)
                try {
                    val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    setSound(
                        defaultSoundUri,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                } catch (e: Exception) {
                    AppLog.d(TAG, "No se pudo configurar el sonido del canal de avisos", e)
                }
            }
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun showUpdateNotification(context: Context, updateInfo: UpdateInfo) {
        val settings = SettingsManager.getInstance(context)
        if (!settings.notifyUpdates) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
        }

        createNotificationChannel(context)
        storePendingUpdate(context, updateInfo)

        val intent = Intent(context, MainActivity::class.java).apply {
            action = "ACTION_SHOW_UPDATE"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val actionIntent = Intent(context, MainActivity::class.java).apply {
            action = "ACTION_SHOW_UPDATE"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val actionPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID + 1,
            actionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("¡Nueva versión de DaVE Player ${updateInfo.versionName}!")
            .setContentText("Toca para actualizar e instalar las últimas funciones.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("¡DaVE Player ${updateInfo.versionName} disponible!\n\n${updateInfo.changelog}\n\n Tamaño: ~${updateInfo.fileSizeMb} MB\n Toca aquí para instalar.")
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(
                android.R.drawable.stat_sys_download,
                "ACTUALIZAR AHORA",
                actionPendingIntent
            )
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            AppLog.w(TAG, "No se pudo mostrar la notificación de actualización", e)
        }
    }

    /** Muestra el progreso de descarga en la barra de estado aunque la app pase a segundo plano. */
    fun showDownloadProgress(context: Context, updateInfo: UpdateInfo, progress: Int) {
        val settings = SettingsManager.getInstance(context)
        if (!settings.notifyUpdates) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
        }

        createNotificationChannel(context)
        storePendingUpdate(context, updateInfo)
        val safeProgress = progress.coerceIn(0, 100)
        val intent = Intent(context, MainActivity::class.java).apply {
            action = "ACTION_SHOW_UPDATE"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Descargando DaVE Player ${updateInfo.versionName}")
            .setContentText("$safeProgress% · La descarga continúa en segundo plano")
            .setProgress(100, safeProgress, safeProgress == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            AppLog.w(TAG, "No se pudo mostrar el progreso de descarga", e)
        }
    }

    fun cancelNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        } catch (e: SecurityException) {
            AppLog.w(TAG, "No se pudo cancelar la notificación de actualización", e)
        }
    }
}
