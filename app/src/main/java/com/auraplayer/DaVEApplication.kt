package com.auraplayer

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.auraplayer.notification.UpdateNotificationHelper
import com.auraplayer.util.AudioArtworkFetcher
import com.auraplayer.worker.UpdateWorker
import java.io.File

class DaVEApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        com.auraplayer.util.AppCheckInitializer.install(this)
        com.auraplayer.data.repository.SourceChainConfig.attach(this)
        com.auraplayer.data.repository.NetworkScope.provider = {
            try {
                val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
                when {
                    caps == null -> "default"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
                    else -> "default"
                }
            } catch (_: Throwable) {
                "default"
            }
        }
        com.auraplayer.ui.motion.MotionPreferences.initialize(this)
        com.auraplayer.diagnostics.Diagnostics.install(this)
        try {
            // Crear canal de notificación de actualizaciones
            UpdateNotificationHelper.createNotificationChannel(this)
            // Iniciar detector periódico en segundo plano
            UpdateWorker.enqueuePeriodicWork(this)
        } catch (_: Throwable) {}
        try {
            val settings = com.auraplayer.data.repository.SettingsManager.getInstance(this)
            if (settings.autoBackupEnabled) {
                com.auraplayer.worker.AutoBackupWorker.schedule(this)
            }
            if (settings.autoCleanCacheEnabled) {
                val limitMb = settings.cacheLimitMb
                val appContext = applicationContext
                Thread({
                    try {
                        if (com.auraplayer.util.CacheMaintenance.shouldRunAutoClean(appContext, limitMb)) {
                            val freed = com.auraplayer.util.CacheMaintenance.cleanCache(appContext)
                            com.auraplayer.util.AppLog.i("DaVEApplication", "Caché limpiada automáticamente: ${com.auraplayer.util.CacheMaintenance.formatBytes(freed)}")
                        }
                    } catch (e: Exception) {
                        com.auraplayer.util.AppLog.w("DaVEApplication", "No se pudo limpiar la caché automáticamente", e)
                    }
                }, "dave-cache-clean").start()
            }
        } catch (_: Throwable) {}
    }

    override fun newImageLoader(): ImageLoader {
        return try {
            val cacheDirectory = File(cacheDir, "image_cache").apply {
                if (!exists()) mkdirs()
            }
            ImageLoader.Builder(this)
                .components {
                    try {
                        add(AudioArtworkFetcher.Factory(this@DaVEApplication))
                    } catch (_: Throwable) {}
                }
                .memoryCache {
                    MemoryCache.Builder(this)
                        .maxSizePercent(0.20)
                        .strongReferencesEnabled(true)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(cacheDirectory)
                        .maxSizeBytes(60L * 1024L * 1024L) // 60 MB seguro sin llamadas a StatFs que puedan fallar
                        .build()
                }
                .crossfade(true)
                .respectCacheHeaders(false)
                .build()
        } catch (_: Throwable) {
            // Fallback seguro: ImageLoader básico de Coil sin riesgo de cierre
            ImageLoader.Builder(this)
                .crossfade(true)
                .build()
        }
    }
}
