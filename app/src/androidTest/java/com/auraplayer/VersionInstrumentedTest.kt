package com.auraplayer

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Prueba instrumentada mínima: verifica paquete y versión instalados en dispositivo. */
@RunWith(AndroidJUnit4::class)
class VersionInstrumentedTest {

    @Test
    fun appContextHasExpectedPackageAndVersion() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.auraplayer", context.packageName)
        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        assertEquals(BuildConfig.VERSION_NAME, packageInfo.versionName)
        assertTrue(BuildConfig.VERSION_CODE >= 306)
    }
}
