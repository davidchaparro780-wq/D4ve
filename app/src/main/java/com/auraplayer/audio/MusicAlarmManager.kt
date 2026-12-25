package com.auraplayer.audio

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.auraplayer.data.model.MediaIdentity
import com.auraplayer.data.repository.QueueStore
import com.auraplayer.service.PlaybackService
import com.auraplayer.util.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

private const val TAG = "MusicAlarmManager"
private const val PREFS_NAME = "dave_alarms"
private const val KEY_ALARMS_JSON = "alarms_json"
private const val KEY_ALARM_COUNT = "alarm_count"
private const val KEY_ALARM_PREFIX = "alarm_"
private const val DEFAULT_ALARM_LABEL = "Alarma DaVE"
private const val EXTRA_ALARM_ID = "alarm_id"
private const val EXTRA_ALARM_LABEL = "alarm_label"
private const val EXTRA_ALARM_HOUR = "alarm_hour"
private const val EXTRA_ALARM_MINUTE = "alarm_minute"

data class MusicAlarm(
    val id: Int = 0,
    val hour: Int,
    val minute: Int,
    val label: String = "Alarma DaVE",
    val isEnabled: Boolean = true
)

class MusicAlarmManager(private val context: Context) {

    private val appContext: Context = context.applicationContext ?: context
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _alarms = MutableStateFlow<List<MusicAlarm>>(emptyList())
    val alarms: StateFlow<List<MusicAlarm>> = _alarms.asStateFlow()

    private var lastGeneratedAlarmId = 0

    init {
        loadAlarms()
    }

    /** Genera un id positivo único que evita colisiones incluso dentro del mismo milisegundo. */
    fun nextAlarmId(): Int {
        val used = _alarms.value.mapTo(mutableSetOf()) { it.id }
        val minNext = if (lastGeneratedAlarmId >= Int.MAX_VALUE) 1 else lastGeneratedAlarmId + 1
        var candidate = maxOf((System.currentTimeMillis() and 0x7FFFFFFFL).toInt(), minNext)
        if (candidate <= 0) candidate = 1
        while (candidate in used) {
            candidate = (candidate + 1) and 0x7FFFFFFF
            if (candidate <= 0) candidate = 1
        }
        lastGeneratedAlarmId = candidate
        return candidate
    }

    fun setAlarm(alarm: MusicAlarm) {
        val normalized = alarm.copy(
            id = if (alarm.id <= 0) nextAlarmId() else alarm.id,
            hour = alarm.hour.coerceIn(0, 23),
            minute = alarm.minute.coerceIn(0, 59),
            label = alarm.label.ifBlank { DEFAULT_ALARM_LABEL }
        )

        val updated = _alarms.value.filter { it.id != normalized.id }.toMutableList()
        updated.add(normalized)
        _alarms.value = updated
        persistAlarms(updated)

        if (normalized.isEnabled) {
            scheduleAlarmInternal(
                normalized,
                nextTriggerTimeMillis(normalized.hour, normalized.minute)
            )
        } else {
            cancelPendingIntent(normalized.id)
        }
    }

    fun cancelAlarm(alarmId: Int) {
        cancelPendingIntent(alarmId)
        val updated = _alarms.value.filter { it.id != alarmId }
        _alarms.value = updated
        persistAlarms(updated)
    }

    /**
     * Reprograma la siguiente ocurrencia diaria de una alarma concreta.
     * Se suma un margen de 1 s para que una alarma disparada justo a su hora
     * (o ligeramente antes por redondeos del sistema) pase siempre al día siguiente.
     */
    fun scheduleNextOccurrence(alarm: MusicAlarm) {
        if (!alarm.isEnabled) return
        scheduleAlarmInternal(
            alarm,
            nextTriggerTimeMillis(
                hour = alarm.hour,
                minute = alarm.minute,
                nowMillis = System.currentTimeMillis() + 1000L
            )
        )
    }

    /** Reprograma todas las alarmas persistentes (reinicio, cambio de hora/zona, actualización). */
    fun rescheduleAllAlarms() {
        val stored = readAlarmsFromPrefs()
        _alarms.value = stored
        stored.forEach { alarm ->
            if (alarm.isEnabled) {
                scheduleAlarmInternal(
                    alarm,
                    nextTriggerTimeMillis(alarm.hour, alarm.minute)
                )
            } else {
                cancelPendingIntent(alarm.id)
            }
        }
    }

    private fun scheduleAlarmInternal(alarm: MusicAlarm, triggerAtMillis: Long) {
        val intent = Intent(appContext, MusicAlarmReceiver::class.java).apply {
            putExtra(EXTRA_ALARM_ID, alarm.id)
            putExtra(EXTRA_ALARM_LABEL, alarm.label)
            putExtra(EXTRA_ALARM_HOUR, alarm.hour)
            putExtra(EXTRA_ALARM_MINUTE, alarm.minute)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            alarm.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }

            if (canScheduleExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } catch (e: SecurityException) {
            AppLog.w(TAG, "Permiso de alarma exacta no disponible, usando fallback", e)
            try {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } catch (fallbackError: Exception) {
                AppLog.w(
                    TAG,
                    "No se pudo programar la alarma con permiso reducido; usando alarma no exacta",
                    fallbackError
                )
                try {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                } catch (setError: Exception) {
                    AppLog.e(TAG, "No se pudo programar la alarma musical", setError)
                }
            }
        } catch (e: Exception) {
            AppLog.e(TAG, "Error programando alarma musical", e)
            try {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } catch (setError: Exception) {
                AppLog.e(TAG, "No se pudo programar la alarma musical tras el error", setError)
            }
        }
    }

    private fun cancelPendingIntent(alarmId: Int) {
        val intent = Intent(appContext, MusicAlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            alarmId,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun persistAlarms(alarms: List<MusicAlarm>) {
        try {
            val array = JSONArray()
            alarms.forEach { alarm ->
                array.put(
                    JSONObject().apply {
                        put("id", alarm.id)
                        put("hour", alarm.hour)
                        put("minute", alarm.minute)
                        put("label", alarm.label)
                        put("enabled", alarm.isEnabled)
                    }
                )
            }
            val editor = prefs.edit()
                .putString(KEY_ALARMS_JSON, array.toString())
                .putInt(KEY_ALARM_COUNT, alarms.size)
            prefs.all.keys
                .filter { key ->
                    key.startsWith(KEY_ALARM_PREFIX) &&
                        key.removePrefix(KEY_ALARM_PREFIX).toIntOrNull() != null
                }
                .forEach { legacyKey -> editor.remove(legacyKey) }
            editor.apply()
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudieron guardar las alarmas musicales", e)
        }
    }

    private fun loadAlarms() {
        _alarms.value = readAlarmsFromPrefs()
    }

    private fun readAlarmsFromPrefs(): List<MusicAlarm> {
        val rawJson = prefs.getString(KEY_ALARMS_JSON, null)
        if (rawJson != null) {
            val parsed = parseAlarmsJson(rawJson)
            if (prefs.getInt(KEY_ALARM_COUNT, -1) != parsed.size) {
                prefs.edit().putInt(KEY_ALARM_COUNT, parsed.size).apply()
            }
            return parsed
        }

        val migrated = migrateLegacyAlarms()
        persistAlarms(migrated)
        return migrated
    }

    private fun parseAlarmsJson(raw: String): List<MusicAlarm> {
        return try {
            val array = JSONArray(raw)
            val result = mutableListOf<MusicAlarm>()
            val seenIds = mutableSetOf<Int>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optInt("id", -1)
                if (id < 0 || !seenIds.add(id)) continue
                val hour = obj.optInt("hour", 0).coerceIn(0, 23)
                val minute = obj.optInt("minute", 0).coerceIn(0, 59)
                val label = obj.optString("label", DEFAULT_ALARM_LABEL)
                    .takeIf { it.isNotBlank() } ?: DEFAULT_ALARM_LABEL
                result.add(
                    MusicAlarm(
                        id = id,
                        hour = hour,
                        minute = minute,
                        label = label,
                        isEnabled = obj.optBoolean("enabled", true)
                    )
                )
            }
            result
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudieron leer las alarmas musicales guardadas", e)
            emptyList()
        }
    }

    /**
     * Migra el esquema antiguo `alarm_<id> = "hora:minuto:etiqueta"`.
     * Se recorren las claves reales en lugar de asumir `0 until alarm_count`,
     * porque los ids antiguos eran timestamps y no índices consecutivos.
     */
    private fun migrateLegacyAlarms(): List<MusicAlarm> {
        val result = mutableListOf<MusicAlarm>()
        prefs.all.forEach { (key, value) ->
            if (!key.startsWith(KEY_ALARM_PREFIX)) return@forEach
            val id = key.removePrefix(KEY_ALARM_PREFIX).toIntOrNull() ?: return@forEach
            if (id < 0) return@forEach
            val raw = value as? String ?: return@forEach
            val parts = raw.split(":", limit = 3)
            if (parts.size < 2) return@forEach
            val hour = parts[0].toIntOrNull() ?: return@forEach
            val minute = parts[1].toIntOrNull() ?: return@forEach
            val label = parts.getOrNull(2)?.takeIf { it.isNotBlank() } ?: DEFAULT_ALARM_LABEL
            result.add(
                MusicAlarm(
                    id = id,
                    hour = hour.coerceIn(0, 23),
                    minute = minute.coerceIn(0, 59),
                    label = label
                )
            )
        }
        return result.distinctBy { it.id }.sortedBy { it.id }
    }

    fun formatTime(hour: Int, minute: Int): String =
        String.format(Locale.US, "%02d:%02d", hour, minute)

    companion object {
        fun nextTriggerTimeMillis(
            hour: Int,
            minute: Int,
            nowMillis: Long = System.currentTimeMillis()
        ): Long {
            val calendar = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                set(Calendar.MINUTE, minute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= nowMillis) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            return calendar.timeInMillis
        }
    }
}

class MusicAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext ?: context
        val alarmId = intent.getIntExtra(EXTRA_ALARM_ID, Int.MIN_VALUE)
        val alarmLabel = intent.getStringExtra(EXTRA_ALARM_LABEL)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_ALARM_LABEL

        // Primero se reprograma la siguiente ocurrencia diaria para no perder la repetición
        // aunque falle la notificación o el arranque de la reproducción.
        rescheduleNextDailyAlarm(appContext, alarmId)

        val channelId = "dave_alarm_channel"
        val notificationManager =
            appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && notificationManager != null) {
            val channel = NotificationChannel(
                channelId,
                "Alarmas DaVE Player",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notificaciones de alarma musical"
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val safeAlarmId = alarmId.takeIf { it != Int.MIN_VALUE } ?: 0
        val launchIntent = Intent(appContext, com.auraplayer.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("alarm_wake", true)
            putExtra("alarm_label", alarmLabel)
        }

        val pendingIntent = PendingIntent.getActivity(
            appContext,
            safeAlarmId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(alarmLabel)
            .setContentText("¡Hora de despertar! Toca para abrir tu música en DaVE Player.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .build()

        try {
            notificationManager?.notify(1001 + (safeAlarmId and 0xFFFF), notification)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo emitir la notificación de alarma", e)
        }

        // Reproducir suavemente si el reproductor está activo; si no, arrancarlo de forma robusta.
        try {
            val activePlayer = PlaybackService.activePlayer
            if (activePlayer != null) {
                if (!activePlayer.isPlaying) {
                    activePlayer.play()
                }
            } else {
                startPlaybackThroughPlaybackService(appContext, goAsync())
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "La alarma no pudo iniciar la reproducción automática", e)
        }

        try {
            appContext.startActivity(launchIntent)
        } catch (e: Exception) {
            AppLog.w(TAG, "La alarma no pudo abrir la app al sonar", e)
        }
    }

    private fun rescheduleNextDailyAlarm(appContext: Context, alarmId: Int) {
        if (alarmId == Int.MIN_VALUE) {
            AppLog.w(TAG, "Alarma sin id; no se puede reprogramar la siguiente ocurrencia")
            return
        }
        try {
            val manager = MusicAlarmManager(appContext)
            val stored = manager.alarms.value.firstOrNull { it.id == alarmId }
            if (stored == null) {
                AppLog.w(TAG, "Alarma $alarmId no encontrada en persistencia; no se reprograma")
                return
            }
            if (!stored.isEnabled) return
            manager.scheduleNextOccurrence(stored)
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo reprogramar la siguiente ocurrencia de la alarma $alarmId", e)
        }
    }
}

/**
 * Estrategia de arranque en segundo plano (Android 13+):
 * PlaybackService es un MediaLibraryService de Media3. Llamar directamente a
 * startForegroundService sin reproducción activa puede lanzar
 * ForegroundServiceDidNotStartInTimeException porque el servicio no invoca
 * startForeground hasta que Media3 prepara la notificación de reproducción.
 * En su lugar se conecta un MediaController explícito por SessionToken: Media3
 * crea/vincula el servicio, restaura la cola persistida si está vacía y, al
 * llamar a play(), Media3 gestiona la notificación y el foreground con el tipo
 * mediaPlayback ya declarado en el manifest. La alarma exacta que dispara este
 * BroadcastReceiver está exenta de las restricciones de inicio de FGS en
 * Android 12+, y la notificación con fullScreenIntent queda como respaldo
 * visual para abrir la app.
 */
@OptIn(UnstableApi::class)
private fun startPlaybackThroughPlaybackService(
    appContext: Context,
    pendingResult: BroadcastReceiver.PendingResult?
) {
    val handler = Handler(Looper.getMainLooper())
    var completed = false

    fun complete() {
        if (completed) return
        completed = true
        try {
            pendingResult?.finish()
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo finalizar el goAsync de la alarma", e)
        }
    }

    val timeoutRunnable = Runnable {
        AppLog.w(TAG, "Tiempo de espera agotado conectando PlaybackService para la alarma")
        complete()
    }
    handler.postDelayed(timeoutRunnable, 8000L)

    try {
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java)
        )
        val controllerFuture = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture.addListener({
            try {
                val controller = controllerFuture.get()
                if (controller.mediaItemCount == 0) {
                    restoreSavedQueueForAlarm(appContext, controller)
                }
                if (controller.mediaItemCount > 0) {
                    controller.prepare()
                    controller.play()
                    AppLog.i(TAG, "Reproducción de alarma iniciada mediante PlaybackService")
                } else {
                    AppLog.w(TAG, "No hay una cola guardada para reproducir la alarma")
                }
                handler.postDelayed({
                    try {
                        controller.release()
                    } catch (e: Exception) {
                        AppLog.w(TAG, "No se pudo liberar el MediaController de la alarma", e)
                    }
                }, 15000L)
            } catch (e: Exception) {
                AppLog.w(TAG, "No se pudo conectar con PlaybackService para la alarma", e)
            } finally {
                handler.removeCallbacks(timeoutRunnable)
                complete()
            }
        }, ContextCompat.getMainExecutor(appContext))
    } catch (e: Exception) {
        AppLog.w(TAG, "No se pudo solicitar la reproducción de la alarma", e)
        handler.removeCallbacks(timeoutRunnable)
        complete()
    }
}

@OptIn(UnstableApi::class)
private fun restoreSavedQueueForAlarm(appContext: Context, controller: MediaController) {
    val saved = QueueStore(appContext).load() ?: return
    val entries = saved.entries.filter { it.uri.isNotBlank() }
    if (entries.isEmpty()) return

    val items = entries.map { entry ->
        val extras = Bundle().apply {
            putLong("duration_ms", entry.durationMs)
            if (entry.id != 0L && entry.id < 0L) {
                putLong("online_id", entry.id)
            }
        }
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(entry.title)
            .setArtist(entry.artist)
            .setAlbumTitle(entry.album)
            .setExtras(extras)
        if (!entry.artworkUri.isNullOrBlank()) {
            metadataBuilder.setArtworkUri(Uri.parse(entry.artworkUri))
        }
        val mediaId = if (entry.id != 0L) {
            MediaIdentity.mediaItemId(entry.id)
        } else {
            "queue_${entry.uri.hashCode()}"
        }
        MediaItem.Builder()
            .setUri(Uri.parse(entry.uri))
            .setMediaId(mediaId)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }
    val startIndex = saved.currentIndex.coerceIn(0, items.lastIndex)
    controller.setMediaItems(items, startIndex, 0L)
}
