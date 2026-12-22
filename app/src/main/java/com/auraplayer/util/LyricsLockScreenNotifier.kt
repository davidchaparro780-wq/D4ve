package com.auraplayer.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.auraplayer.MainActivity
import com.auraplayer.R

/**
 * Publica la letra actual en una notificación silenciosa y de baja prioridad,
 * visible en la pantalla de bloqueo (si el sistema lo permite) y en Wear OS.
 */
object LyricsLockScreenNotifier {
    const val CHANNEL_ID = "dave_lyrics_lock"
    private const val NOTIFICATION_ID = 7411

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Letra en pantalla bloqueada",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Muestra la línea actual de la letra sincronizada en la pantalla de bloqueo"
                setShowBadge(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        } catch (_: Throwable) {
        }
    }

    fun show(
        context: Context,
        songTitle: String,
        artist: String,
        currentLine: String,
        nextLine: String? = null,
        isSynced: Boolean = true
    ) {
        try {
            ensureChannel(context)
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("com.auraplayer.widget.EXTRA_OPEN_NOW_PLAYING", true)
            }
            val pending = PendingIntent.getActivity(
                context,
                7411,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val headline = if (isSynced) currentLine.ifBlank { "♪ $songTitle" } else currentLine.ifBlank { "♪ $songTitle" }
            val big = buildString {
                append(headline)
                if (!nextLine.isNullOrBlank()) append("\n").append(nextLine)
            }
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_widget_music)
                .setContentTitle(songTitle)
                .setContentText(headline)
                .setSubText(if (isSynced) "Letra sincronizada · $artist" else "Letra · $artist")
                .setStyle(NotificationCompat.BigTextStyle().bigText(big))
                .setContentIntent(pending)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setOngoing(true)
                .setShowWhen(false)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            val nm = NotificationManagerCompat.from(context)
            if (nm.areNotificationsEnabled()) {
                nm.notify(NOTIFICATION_ID, builder.build())
            }
        } catch (e: SecurityException) {
            // Sin permiso POST_NOTIFICATIONS: se ignora silenciosamente.
        } catch (e: Exception) {
            AppLog.w("LyricsLockNotifier", "No se pudo actualizar la letra en bloqueo", e)
        }
    }

    fun cancel(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        } catch (_: Throwable) {
        }
    }
}
