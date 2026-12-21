package com.auraplayer

import com.auraplayer.util.AppCheckPolicy
import com.auraplayer.util.AppCheckProviderMode
import com.auraplayer.util.appCheckProviderMode
import com.auraplayer.util.shouldInstallAppCheckProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCheckConfigTest {

    @Test
    fun releaseUsesPlayIntegrityAndDebugUsesDebugProvider() {
        assertEquals(AppCheckProviderMode.PLAY_INTEGRITY, appCheckProviderMode(isDebug = false))
        assertEquals(AppCheckProviderMode.DEBUG, appCheckProviderMode(isDebug = true))
    }

    @Test
    fun appCheckStaysInMonitorModeAndNeverBlocksSideloadedApks() {
        assertEquals("MONITOR", AppCheckPolicy.ENFORCEMENT_MODE)
        assertFalse(AppCheckPolicy.BLOCKS_SIDELOADED_APKS)
        assertTrue(AppCheckPolicy.TOKEN_AUTO_REFRESH)
    }

    @Test
    fun releaseSideloadWithoutPlayStoreSkipsProviderWithoutBlocking() {
        // Release con Play Store: instala Play Integrity (en modo Supervisión).
        assertTrue(shouldInstallAppCheckProvider(isDebug = false, hasPlayStore = true))
        // Release sideload en un dispositivo sin Play Store: no instala proveedor,
        // Firestore/Auth siguen funcionando porque App Check no aplica bloqueo.
        assertFalse(shouldInstallAppCheckProvider(isDebug = false, hasPlayStore = false))
        // Debug: siempre proveedor de depuración, con o sin Play Store.
        assertTrue(shouldInstallAppCheckProvider(isDebug = true, hasPlayStore = false))
        assertTrue(shouldInstallAppCheckProvider(isDebug = true, hasPlayStore = true))
    }
}
