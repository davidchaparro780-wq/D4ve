package com.auraplayer.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.auraplayer.data.repository.SettingsManager
import com.auraplayer.util.AppLog
import com.auraplayer.util.AutoBackup
import java.util.concurrent.TimeUnit

/** Copia de seguridad local automática (semanal) con rotación de las 3 últimas. */
class AutoBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val settings = SettingsManager.getInstance(applicationContext)
            if (!settings.autoBackupEnabled) return Result.success()
            val result = AutoBackup.runBackup(applicationContext)
            if (result.isSuccess) Result.success() else Result.retry()
        } catch (e: Exception) {
            AppLog.w(TAG, "Copia de seguridad automática interrumpida", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "AutoBackupWorker"
        private const val WORK_NAME = "dave_periodic_auto_backup"

        fun schedule(context: Context) {
            try {
                val constraints = Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .build()
                val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(7, TimeUnit.DAYS)
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
            } catch (e: Exception) {
                AppLog.w(TAG, "No se pudo programar la copia automática", e)
            }
        }

        fun cancel(context: Context) {
            try {
                WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            } catch (e: Exception) {
                AppLog.w(TAG, "No se pudo cancelar la copia automática", e)
            }
        }
    }
}
