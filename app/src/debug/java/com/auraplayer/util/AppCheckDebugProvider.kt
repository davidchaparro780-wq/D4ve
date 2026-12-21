package com.auraplayer.util

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/** Proveedor de App Check para builds debug (token de depuración registrable en consola). */
internal fun installDebugAppCheckProvider(appCheck: FirebaseAppCheck) {
    appCheck.installAppCheckProviderFactory(
        DebugAppCheckProviderFactory.getInstance(),
        /* isTokenAutoRefreshEnabled = */ AppCheckPolicy.TOKEN_AUTO_REFRESH
    )
}
