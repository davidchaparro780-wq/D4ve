package com.auraplayer

import com.auraplayer.data.repository.isReleaseApkUrl
import com.auraplayer.data.repository.normalizeSha256
import com.auraplayer.data.repository.selectReleaseApkAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * El auto-actualizador jamás debe elegir app-debug.apk ni un APK sin nombre release.
 */
class UpdateAssetSelectionTest {

    @Test
    fun `prefers app-release-apk even when debug apk appears first`() {
        val assets = listOf(
            "app-debug.apk" to "https://github.com/u/r/releases/download/v1/app-debug.apk",
            "app-release.apk" to "https://github.com/u/r/releases/download/v1/app-release.apk"
        )
        val chosen = selectReleaseApkAsset(assets)
        assertEquals("app-release.apk", chosen?.first)
        assertEquals("https://github.com/u/r/releases/download/v1/app-release.apk", chosen?.second)
    }

    @Test
    fun `never chooses debug apk when it is the only apk`() {
        assertNull(
            selectReleaseApkAsset(
                listOf("app-debug.apk" to "https://github.com/u/r/releases/download/v1/app-debug.apk")
            )
        )
        assertNull(selectReleaseApkAsset(emptyList()))
    }

    @Test
    fun `accepts an alternate release-suffixed apk but not debug or unsigned`() {
        val chosen = selectReleaseApkAsset(
            listOf(
                "app-debug.apk" to "https://x/app-debug.apk",
                "dave-universal-release.apk" to "https://x/dave-universal-release.apk"
            )
        )
        assertEquals("dave-universal-release.apk", chosen?.first)
        assertNull(
            selectReleaseApkAsset(listOf("dave-debug-release.apk" to "https://x/dave-debug-release.apk"))
        )
    }

    @Test
    fun `release url validation rejects debug and non apk links`() {
        assertTrue(isReleaseApkUrl("https://github.com/u/r/releases/download/v7.1/app-release.apk"))
        assertTrue(isReleaseApkUrl("https://example.com/dave-universal-release.apk"))
        assertFalse(isReleaseApkUrl("https://github.com/u/r/releases/download/v7.1/app-debug.apk"))
        assertFalse(isReleaseApkUrl("https://example.com/app-debug.apk"))
        assertFalse(isReleaseApkUrl("https://example.com/app-release-old.apk"))
        assertFalse(isReleaseApkUrl("https://example.com/release-candidate.apk"))
        assertFalse(isReleaseApkUrl("https://example.com/app-release.aab"))
        assertFalse(isReleaseApkUrl(""))
    }

    @Test
    fun `sha256 normalization accepts github digest format and rejects invalid values`() {
        val hex = "0123456789abcdef".repeat(4)
        assertEquals(hex, normalizeSha256("sha256:$hex"))
        assertEquals(hex, normalizeSha256("SHA256:${hex.uppercase()}"))
        assertEquals(hex, normalizeSha256(hex))
        assertNull(normalizeSha256(""))
        assertNull(normalizeSha256("sha256:abc"))
        assertNull(normalizeSha256("z".repeat(64)))
    }
}
