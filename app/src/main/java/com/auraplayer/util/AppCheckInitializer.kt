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
 * Política de App Check para la distribución gratuita por GitHub Releases (sideload).
 *
 * El cliente no puede aplicar enforcement (eso se configura solo en Firebase Console),
 * pero esta política deja fijado que la app debe permanecer en modo Supervisión
 * (Monitor): App Check nunca debe bloquear Firestore/Auth ni impedir el uso de APKs
 * instalados fuera de Google Play (release sideload) ni de builds debug.
 */
object AppCheckPolicy {
    /** Modo exigido en Firebase Console: Supervisión (Monitor), nunca Aplicar (Enforce). */
    const val ENFORCEMENT_MODE = "MONITOR"
    /** App Check no bloquea APKs sideloaded ni builds debug. */
    const val BLOCKS_SIDELOADED_APKS = false
    /** Renovación automática de tokens solo para métricas de supervisión. */
    const val TOKEN_AUTO_REFRESH = true
}

/** True si el dispositivo tiene Google Play Store (necesario para Play Integrity). */
internal fun isPlayStoreAvailable(context: Context): Boolean = try {
    context.packageManager.getPackageInfo("com.android.vending", 0)
    true
} catch (_: Exception) {
    false
}

/**
 * En debug siempre se instala el proveedor de depuración. En release solo se instala
 * Play Integrity si existe Play Store; si falta, se omite para no generar errores de
 * token y Firestore/Auth siguen funcionando en modo Supervisión.
 */
internal fun shouldInstallAppCheckProvider(isDebug: Boolean, hasPlayStore: Boolean): Boolean =
    isDebug || hasPlayStore

/**
 * Inicializa Firebase App Check antes de usar Firestore/Auth.
 *
 * - Release sideload: Play Integrity si hay Play Store; en modo Supervisión (Monitor)
 *   los fallos de token no bloquean Firestore/Auth.
 * - Debug: proveedor de depuración; no requiere Play Store ni tokens registrados
 *   mientras App Check permanezca en modo Supervisión.
 *
 * Cualquier fallo se registra y se ignora para no impedir el arranque ni el uso de la app.
 */
object AppCheckInitializer {
    private const val TAG = "AppCheck"

    fun install(context: Context, isDebug: Boolean = BuildConfig.DEBUG) {
        try {
            val appContext = context.applicationContext
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            val mode = appCheckProviderMode(isDebug)
            val hasPlayStore = isPlayStoreAvailable(appContext)
            if (!shouldInstallAppCheckProvider(isDebug, hasPlayStore)) {
                AppLog.w(
                    TAG,
                    "Google Play no disponible; App Check sigue en modo ${AppCheckPolicy.ENFORCEMENT_MODE} " +
                        "sin Play Integrity (Firestore y Auth continúan disponibles)"
                )
                return
            }
            val appCheck = FirebaseAppCheck.getInstance()
            when (mode) {
                AppCheckProviderMode.PLAY_INTEGRITY -> {
                    appCheck.installAppCheckProviderFactory(
                        PlayIntegrityAppCheckProviderFactory.getInstance(),
                        /* isTokenAutoRefreshEnabled = */ AppCheckPolicy.TOKEN_AUTO_REFRESH
                    )
                }
                AppCheckProviderMode.DEBUG -> {
                    installDebugAppCheckProvider(appCheck)
                }
            }
            AppLog.d(
                TAG,
                "App Check inicializado (${mode.name}, modo ${AppCheckPolicy.ENFORCEMENT_MODE}, " +
                    "bloquea sideload=${AppCheckPolicy.BLOCKS_SIDELOADED_APKS})"
            )
        } catch (t: Throwable) {
            AppLog.w(
                TAG,
                "No se pudo inicializar App Check (modo ${AppCheckPolicy.ENFORCEMENT_MODE}): ${t.javaClass.simpleName}"
            )
        }
    }
}
