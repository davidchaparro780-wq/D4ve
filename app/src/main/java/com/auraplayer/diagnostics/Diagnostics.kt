package com.auraplayer.diagnostics

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import com.auraplayer.BuildConfig
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

object Diagnostics {
    val trail = Trail()
    lateinit var history: CrashHistory
        private set

    fun install(app: Application) {
        history = CrashHistory(File(app.noBackupFilesDir, "crash-history"))
        val previous = Thread.getDefaultUncaughtExceptionHandler() ?: return
        val saving = AtomicBoolean()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                if (saving.compareAndSet(false, true)) {
                    val ram = runCatching {
                        val info = ActivityManager.MemoryInfo()
                        app.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
                        "${info.availMem / 1048576} MiB"
                    }.getOrDefault("desconocida")
                    history.save(buildString {
                        appendLine("DaVE ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                        appendLine("${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                        appendLine("RAM disponible · $ram")
                        appendLine(trail.describe())
                        append(safeTrace(error))
                    })
                }
            } catch (_: Throwable) {
                // Disk or memory may be exhausted. Always hand the original crash to Android.
            } finally {
                previous.uncaughtException(thread, error)
            }
        }
    }
}
