package com.auraplayer

import com.auraplayer.data.repository.RELEASE_SIGNING_CERT_SHA256
import com.auraplayer.data.repository.isSafeUpdateDownloadUrl
import com.auraplayer.data.repository.isTrustedUpdateApkSignature
import com.auraplayer.data.repository.isTrustedUpdateHost
import com.auraplayer.data.repository.keepFilesForNewestUpdate
import com.auraplayer.data.repository.oldUpdateFilesToDelete
import com.auraplayer.data.repository.parseContentRange
import com.auraplayer.data.repository.parseVersionJsonPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Endurecimiento del actualizador: huella permanente fijada en código, limpieza de
 * APKs antiguos y parseo de rangos para descargas reanudables.
 */
class UpdaterHardeningTest {
    @Test
    fun `accepts apk signed with pinned key and matching installed signature`() {
        assertTrue(
            isTrustedUpdateApkSignature(
                setOf(RELEASE_SIGNING_CERT_SHA256),
                setOf(RELEASE_SIGNING_CERT_SHA256),
            ),
        )
        assertTrue(
            isTrustedUpdateApkSignature(
                setOf(RELEASE_SIGNING_CERT_SHA256.uppercase()),
                setOf(RELEASE_SIGNING_CERT_SHA256),
            ),
        )
    }

    @Test
    fun `rejects apk signed with another key even if installed app was modified to match`() {
        val other = "b6909279" + "0".repeat(56)
        assertFalse(isTrustedUpdateApkSignature(setOf(other), setOf(other)))
        assertFalse(isTrustedUpdateApkSignature(setOf(other), setOf(RELEASE_SIGNING_CERT_SHA256)))
    }

    @Test
    fun `rejects mismatched or missing signatures`() {
        val other = "a".repeat(64)
        assertFalse(isTrustedUpdateApkSignature(emptySet(), setOf(RELEASE_SIGNING_CERT_SHA256)))
        assertFalse(isTrustedUpdateApkSignature(setOf(RELEASE_SIGNING_CERT_SHA256), emptySet()))
        assertFalse(
            isTrustedUpdateApkSignature(
                setOf(RELEASE_SIGNING_CERT_SHA256),
                setOf(RELEASE_SIGNING_CERT_SHA256, other),
            ),
        )
    }

    @Test
    fun `old update cleanup deletes only stale apks and tmp files while keeping current ones`() {
        val dir =
            File.createTempFile("dave-updates-", "").let { file ->
                file.delete()
                file.mkdirs()
                file
            }
        try {
            val oldApk = File(dir, "DaVE-update-v6.6.1.apk").apply { writeText("old") }
            val oldTmp = File(dir, "DaVE-update-v7.0.0.apk.tmp").apply { writeText("tmp") }
            val current = File(dir, "DaVE-update-v7.1.9.apk").apply { writeText("new") }
            val currentTmp = File(dir, "DaVE-update-v7.1.9.apk.tmp").apply { writeText("new-tmp") }
            val unrelated = File(dir, "backup.json").apply { writeText("{}") }

            val toDelete =
                oldUpdateFilesToDelete(
                    files = dir.listFiles()!!.toList(),
                    keepFiles = setOf(current, currentTmp),
                )

            assertEquals(setOf(oldApk.name, oldTmp.name), toDelete.map { it.name }.toSet())
            assertFalse(toDelete.any { it.name == unrelated.name })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `newest update pair is kept while stale versions are removed`() {
        val dir =
            File.createTempFile("dave-updates-", "").let { file ->
                file.delete()
                file.mkdirs()
                file
            }
        try {
            val oldApk =
                File(dir, "DaVE-update-v6.6.1.apk").apply {
                    writeText("old")
                    setLastModified(1_700_000_000_000L)
                }
            val newerApk =
                File(dir, "DaVE-update-v7.1.9.apk").apply {
                    writeText("new")
                    setLastModified(1_700_000_200_000L)
                }
            val newerTmp =
                File(dir, "DaVE-update-v7.1.9.apk.tmp").apply {
                    writeText("partial")
                    setLastModified(1_700_000_300_000L)
                }
            val unrelated = File(dir, "notes.txt").apply { writeText("x") }

            val files = dir.listFiles()!!.toList()
            val keep = keepFilesForNewestUpdate(files)
            assertEquals(setOf(newerApk.name, newerTmp.name), keep.map { it.name }.toSet())

            val toDelete = oldUpdateFilesToDelete(files, keep)
            assertEquals(setOf(oldApk.name), toDelete.map { it.name }.toSet())
            assertFalse(toDelete.any { it.name == unrelated.name })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `download URLs require https github or pages hosts and a release apk`() {
        assertTrue(
            isSafeUpdateDownloadUrl(
                "https://github.com/davidchaparro780-wq/D4ve/releases/download/v8.0.0/app-release.apk",
            ),
        )
        assertTrue(
            isSafeUpdateDownloadUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/1/app-release.apk",
            ),
        )
        assertTrue(isTrustedUpdateHost("https://raw.githubusercontent.com/davidchaparro780-wq/D4ve/main/version.json"))
        assertTrue(isTrustedUpdateHost("https://davidchaparro780-wq.github.io/D4ve/version.json"))

        assertFalse(
            isSafeUpdateDownloadUrl(
                "http://github.com/davidchaparro780-wq/D4ve/releases/download/v8.0.0/app-release.apk",
            ),
        )
        assertFalse(isSafeUpdateDownloadUrl("https://evil.example/app-release.apk"))
        assertFalse(isSafeUpdateDownloadUrl("https://github.com.evil.example/app-release.apk"))
        assertFalse(isSafeUpdateDownloadUrl("https://github.com/../app-debug.apk"))
        assertFalse(isTrustedUpdateHost("https://github.com@evil.example/app-release.apk"))
        assertFalse(isTrustedUpdateHost("https://github.com:8443/app-release.apk"))
        assertFalse(isTrustedUpdateHost("ftp://github.com/app-release.apk"))
        assertFalse(isTrustedUpdateHost(""))
        assertFalse(isTrustedUpdateHost("not-a-url"))
    }

    @Test
    fun `parses content range headers for resumable downloads`() {
        val complete = parseContentRange("bytes 100-199/500")
        assertEquals(100L, complete?.start)
        assertEquals(199L, complete?.end)
        assertEquals(500L, complete?.total)

        val unknownTotal = parseContentRange("bytes 0-9/*")
        assertEquals(0L, unknownTotal?.start)
        assertNull(unknownTotal?.total)

        assertNull(parseContentRange(null))
        assertNull(parseContentRange("bytes */500"))
        assertNull(parseContentRange("bytes 200-100/500"))
        assertNull(parseContentRange("bytes 0-100/100"))
    }

    @Test
    fun `version json rejects malformed sha256 but accepts absent or prefixed digest`() {
        val base =
            "{\"versionCode\":311,\"versionName\":\"8.0.0\"," +
                "\"downloadUrl\":\"https://github.com/davidchaparro780-wq/D4ve/releases/download/v8.0.0/app-release.apk\"," +
                "\"changelog\":\"Notas\",\"fileSizeMb\":10.5"
        assertNull(parseVersionJsonPayload("$base,\"sha256\":\"not-a-hash\"}"))
        assertNull(parseVersionJsonPayload("$base,\"sha256\":\"abc\"}"))

        val absent = parseVersionJsonPayload("$base}")
        assertNotNull(absent)
        assertEquals("", absent!!.sha256)

        val prefixed = parseVersionJsonPayload("$base,\"sha256\":\"sha256:${"A".repeat(64)}\"}")
        assertNotNull(prefixed)
        assertEquals("a".repeat(64), prefixed!!.sha256)
    }

    @Test
    fun `version json normalizes literal escaped newlines in changelog`() {
        val payload =
            parseVersionJsonPayload(
                """{"versionCode":311,"versionName":"8.0.0","changelog":"v8.0.0:\\n- Uno\\n- Dos"}""",
            )
        assertNotNull(payload)
        assertEquals("v8.0.0:\n- Uno\n- Dos", payload!!.changelog)
        assertFalse(payload.changelog.contains("\\n"))
    }
}
