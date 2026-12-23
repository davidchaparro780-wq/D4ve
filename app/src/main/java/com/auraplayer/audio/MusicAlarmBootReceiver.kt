package com.auraplayer.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.auraplayer.util.AppLog

private const val BOOT_TAG = "MusicAlarmBootReceiver"

/**
 * Reprograma las alarmas musicales persistentes cuando el dispositivo se
 * reinicia, cambia la hora del sistema, cambia la zona horaria o se actualiza
 * la app. Las alarmas son diarias y AlarmManager pierde sus registros en esos
 * eventos, por lo que hay que volver a programar cada alarma habilitada.
 */
class MusicAlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                try {
                    val appContext = context.applicationContext ?: context
                    MusicAlarmManager(appContext).rescheduleAllAlarms()
                    AppLog.i(
                        BOOT_TAG,
                        "Alarmas musicales reprogramadas tras ${intent.action}"
                    )
                } catch (e: Exception) {
                    AppLog.e(
                        BOOT_TAG,
                        "No se pudieron reprogramar las alarmas musicales",
                        e
                    )
                }
            }
        }
    }
}
