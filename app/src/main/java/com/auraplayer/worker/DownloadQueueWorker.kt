package com.auraplayer.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.auraplayer.data.repository.DownloadEngine
import com.auraplayer.util.AppLog

/**
 * Worker durable de la cola de descargas: si el proceso muere durante una
 * descarga, WorkManager relanza el procesamiento de la cola persistida y
 * reanuda los `.part` existentes con HTTP Range.
 */
class DownloadQueueWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val engine = DownloadEngine.getInstance(applicationContext)
            engine.processPendingQueue()
            if (engine.hasPendingQueueTracks()) {
                // Quedan pistas activas o pendientes: reintentar más tarde para
                // sobrevivir a una muerte del proceso a mitad de la descarga.
                Result.retry()
            } else {
                Result.success()
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Cola durable de descargas interrumpida, se reintentará: ${e.message}", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "DownloadQueueWorker"
        private const val WORK_NAME = "dave_durable_download_queue"

        fun enqueue(context: Context) {
            val wifiOnly = try {
                com.auraplayer.data.repository.SettingsManager.getInstance(context.applicationContext).downloadWifiOnly
            } catch (_: Throwable) {
                false
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<DownloadQueueWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}
