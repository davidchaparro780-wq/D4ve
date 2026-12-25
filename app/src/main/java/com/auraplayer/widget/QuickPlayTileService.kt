package com.auraplayer.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.auraplayer.MainActivity
import com.auraplayer.R
import com.auraplayer.audio.SleepTimerManager
import com.auraplayer.util.AppLog

/**
 * Quick Settings Tile "Hora de Muerte".
 *
 * Toggle útil y documentado: un toque inicia el Sleep Timer de 15 minutos
 * (o lo cancela si ya hay un temporizador activo). Nunca lanza excepciones si
 * el tile está bloqueado por el sistema, sin permisos o sin sesión de medios:
 * en ese caso abre la app o degrada silenciosamente.
 */
class QuickPlayTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        safeUpdateTile()
    }

    override fun onClick() {
        super.onClick()
        try {
            val action = TileStateMapper.map(
                timedDeadlineMs = SleepTimerManager.globalTimedDeadlineMs,
                endOfTrackActive = SleepTimerManager.globalEndOfTrackActive
            ).action
            val runToggle = Runnable {
                try {
                    val manager = SleepTimerManager.getInstance(applicationContext)
                    if (action == TileAction.CANCEL_SLEEP) {
                        manager.cancelTimer()
                    } else {
                        // Sin callback propio: al expirar usa el finishHandler compartido
                        // (pausa real de la reproducción) y PlaybackService aplica el corte.
                        manager.startTimer(15)
                    }
                } catch (e: Exception) {
                    AppLog.w(TAG, "No se pudo alternar el temporizador desde el tile", e)
                }
                safeUpdateTile()
            }
            if (isLocked) {
                unlockAndRun(runToggle)
            } else {
                runToggle.run()
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Tile bloqueado o no autorizado; abriendo DaVE", e)
            try {
                openApp()
            } catch (_: Exception) {
            }
        }
    }

    private fun safeUpdateTile() {
        try {
            val tile = qsTile ?: return
            val state = TileStateMapper.map(
                timedDeadlineMs = SleepTimerManager.globalTimedDeadlineMs,
                endOfTrackActive = SleepTimerManager.globalEndOfTrackActive
            )
            tile.state = if (state.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.label = state.label
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = state.subtitle
            }
            tile.icon = Icon.createWithResource(
                this,
                if (state.active) R.drawable.ic_tile_sleep_active else R.drawable.ic_tile_sleep
            )
            tile.updateTile()
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo actualizar el tile", e)
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        private const val TAG = "QuickPlayTileService"
    }
}
