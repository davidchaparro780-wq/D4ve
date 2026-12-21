package com.auraplayer.util

import android.content.Context
import com.auraplayer.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/** Proveedor de App Check según el tipo de compilación. */
enum class AppCheckProviderMode { PLAY_INTEGRITY, DEBUG }

/** En release siempre Play Integrity; en debug se usa el proveedor de depuración. */
internal fun appCheckProviderMode(isDebug: Boolean): AppCheckProviderMode =
    if (isDebug) AppCheckProviderMode.DEBUG else AppCheckProviderMode.PLAY_INTEGRITY

/**
 * Inicializa Firebase App Check antes de usar Firestore/Auth.
 *
 * - Release: Play Integrity (requiere registrar la huella SHA-256 de la keystore en
 *   Firebase Console → App Check y activar Play Integrity para la app Android).
 * - Debug: proveedor de depuración; el token debe registrarse en Firebase Console si
 *   App Check está en modo aplicado (enforcement).
 *
 * Cualquier fallo se registra y se ignora para no impedir el arranque de la app.
 */
object AppCheckInitializer {
    private const val TAG = "AppCheck"

    fun install(context: Context, isDebug: Boolean = BuildConfig.DEBUG) {
        try {
            val appContext = context.applicationContext
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            val appCheck = FirebaseAppCheck.getInstance()
            when (appCheckProviderMode(isDebug)) {
                AppCheckProviderMode.PLAY_INTEGRITY -> {
                    appCheck.installAppCheckProviderFactory(
                        PlayIntegrityAppCheckProviderFactory.getInstance(),
                        /* isTokenAutoRefreshEnabled = */ true
                    )
                }
                AppCheckProviderMode.DEBUG -> {
                    installDebugAppCheckProvider(appCheck)
                }
            }
            AppLog.d(TAG, "App Check inicializado (${appCheckProviderMode(isDebug).name})")
        } catch (t: Throwable) {
            AppLog.w(TAG, "No se pudo inicializar App Check: ${t.javaClass.simpleName}")
        }
    }
}
