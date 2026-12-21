package com.auraplayer

import com.auraplayer.util.AppCheckProviderMode
import com.auraplayer.util.appCheckProviderMode
import org.junit.Assert.assertEquals
import org.junit.Test

class AppCheckConfigTest {

    @Test
    fun releaseUsesPlayIntegrityAndDebugUsesDebugProvider() {
        assertEquals(AppCheckProviderMode.PLAY_INTEGRITY, appCheckProviderMode(isDebug = false))
        assertEquals(AppCheckProviderMode.DEBUG, appCheckProviderMode(isDebug = true))
    }
}
