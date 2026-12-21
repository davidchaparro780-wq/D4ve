package com.auraplayer.util

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/**
 * En release nunca se instala el proveedor de depuración: incluso si se pidiera el modo
 * debug por error, se usa Play Integrity.
 */
internal fun installDebugAppCheckProvider(appCheck: FirebaseAppCheck) {
    appCheck.installAppCheckProviderFactory(
        PlayIntegrityAppCheckProviderFactory.getInstance(),
        /* isTokenAutoRefreshEnabled = */ AppCheckPolicy.TOKEN_AUTO_REFRESH
    )
}
