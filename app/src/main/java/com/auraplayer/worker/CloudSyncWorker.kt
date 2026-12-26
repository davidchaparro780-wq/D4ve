package com.auraplayer.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.auraplayer.audio.EqualizerManager
import com.auraplayer.data.repository.CloudSyncCoordinator
import com.auraplayer.data.repository.CloudSyncResult
import com.auraplayer.data.repository.FavoritesManager
import com.auraplayer.data.repository.FirestoreCloudSyncRemote
import com.auraplayer.data.repository.FirestoreWebLibraryUploader
import com.auraplayer.data.repository.ListeningHistoryManager
import com.auraplayer.data.repository.LocalAccountDataVault
import com.auraplayer.data.repository.LocalCloudSyncStore
import com.auraplayer.data.repository.LocalMusicRepository
import com.auraplayer.data.repository.MediaRepository
import com.auraplayer.data.repository.PlaylistManager
import com.auraplayer.data.repository.SettingsManager
import com.auraplayer.util.AppLog
import com.google.firebase.auth.FirebaseAuth

/**
 * Reintento de sincronización en segundo plano cuando el sync inicial cae por falta
 * de red. Solo actúa con una cuenta autenticada real (nunca invitados).
 */
class CloudSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null || user.isAnonymous || user.uid.isBlank()) return Result.success()
        // Fail-closed: solo sincronizar si el servidor confirma ALLOWED y no hay bloqueo local.
        if (com.auraplayer.data.repository.AccountLockStore(applicationContext).lockedAccount() != null) {
            return Result.success()
        }
        val accountState = com.auraplayer.data.repository.AccountDirectoryRepository().status(user.uid)
        if (accountState != com.auraplayer.data.repository.AccountGateResult.ALLOWED) {
            AppLog.w(TAG, "Sincronización omitida: estado de cuenta ${accountState.name}")
            return Result.success()
        }
        return try {
            val app = applicationContext
            val favorites = FavoritesManager(app)
            val playlists = PlaylistManager(app)
            val settings = SettingsManager.getInstance(app)
            EqualizerManager.instance.initPrefs(app)
            val history = ListeningHistoryManager(app)
            // Metadatos de pistas para no perder títulos/artistas de playlists al fusionar.
            val audioFiles = runCatching { MediaRepository(app).loadAudioFiles() }.getOrDefault(emptyList())
            val songsById = audioFiles.associateBy { it.id }
            val localStore = LocalCloudSyncStore(
                favoritesManager = favorites,
                playlistManager = playlists,
                settingsManager = settings,
                equalizerManager = EqualizerManager.instance,
                historyManager = history,
                trackMetaProvider = { id ->
                    songsById[id]?.let { s ->
                        com.auraplayer.data.repository.SyncTrackMeta(
                            id = s.id,
                            title = s.title,
                            artist = s.artist,
                            album = s.album,
                            durationMs = s.duration
                        )
                    }
                }
            )
            val scope = LocalAccountDataVault.scopeKey(user.uid, isGuest = false)
            val vault = LocalAccountDataVault(app, localStore)
            vault.switchTo(scope)
            val coordinator = CloudSyncCoordinator(FirestoreCloudSyncRemote(), localStore)
            val result = coordinator.sync(user.uid, isGuest = false)
            // La lista de música local también se publica para el reproductor web de PC.
            FirestoreWebLibraryUploader().syncLocalLibrary(user.uid, audioFiles, LocalMusicRepository(app))
            when (result) {
                is CloudSyncResult.Synced -> Result.success()
                is CloudSyncResult.GuestLocalOnly -> Result.success()
                is CloudSyncResult.OfflineFallback -> {
                    AppLog.w(TAG, "Reintento de sync diferido (${result.cause})")
                    if (runAttemptCount < 5) Result.retry() else Result.success()
                }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo ejecutar el reintento de sync: ${e.javaClass.simpleName}")
            if (runAttemptCount < 5) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val TAG = "CloudSyncWorker"
        private const val WORK_NAME = "dave_cloud_sync_retry"

        fun enqueue(context: Context) {
            try {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val request = OneTimeWorkRequestBuilder<CloudSyncWorker>()
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            } catch (e: Exception) {
                AppLog.w(TAG, "No se pudo programar el reintento de sync", e)
            }
        }
    }
}
