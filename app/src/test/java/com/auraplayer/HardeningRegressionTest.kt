package com.auraplayer

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.auraplayer.audio.ABRepeatManager
import com.auraplayer.audio.AbLooperManager
import com.auraplayer.data.repository.AccountGateResult
import com.auraplayer.data.repository.BackupCodec
import com.auraplayer.data.repository.BackupPlaylist
import com.auraplayer.data.repository.BackupSnapshot
import com.auraplayer.data.repository.OfflineDownloadRecord
import com.auraplayer.data.repository.OfflineIndexCodec
import com.auraplayer.data.repository.OfflineMediaNaming
import com.auraplayer.data.repository.UpdateInfo
import com.auraplayer.data.repository.VaultFiles
import com.auraplayer.data.repository.VaultPinCrypto
import com.auraplayer.data.repository.accountStatusEvent
import com.auraplayer.notification.UpdateNotificationHelper
import com.auraplayer.service.RequestTooLargeException
import com.auraplayer.service.escapeHtml
import com.auraplayer.service.isAllowedServerMethod
import com.auraplayer.service.readLineBounded
import com.auraplayer.ui.components.safeClipBaseName
import com.auraplayer.util.AppLockLogic
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.StringReader
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

private class HardeningPrefs : SharedPreferences {
    private val data = mutableMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = data.toMutableMap()
    override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
    override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
    override fun contains(key: String?): Boolean = data.containsKey(key)

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val pending = mutableMapOf<String, Any?>()
        private val removals = mutableSetOf<String>()
        private var clearAll = false

        override fun putString(key: String?, value: String?): SharedPreferences.Editor {
            pending[key.orEmpty()] = value
            return this
        }

        override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor {
            pending[key.orEmpty()] = values
            return this
        }

        override fun putInt(key: String?, value: Int): SharedPreferences.Editor {
            pending[key.orEmpty()] = value
            return this
        }

        override fun putLong(key: String?, value: Long): SharedPreferences.Editor {
            pending[key.orEmpty()] = value
            return this
        }

        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor {
            pending[key.orEmpty()] = value
            return this
        }

        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor {
            pending[key.orEmpty()] = value
            return this
        }

        override fun remove(key: String?): SharedPreferences.Editor {
            removals += key.orEmpty()
            return this
        }

        override fun clear(): SharedPreferences.Editor {
            clearAll = true
            return this
        }

        override fun commit(): Boolean {
            apply()
            return true
        }

        override fun apply() {
            if (clearAll) data.clear()
            removals.forEach { data.remove(it) }
            data.putAll(pending)
        }
    }

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
}

private class HardeningContext : ContextWrapper(null) {
    private val prefs = HardeningPrefs()
    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
    override fun getApplicationContext(): Context = this
}

class HardeningRegressionTest {

    private fun mainSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
    }

    private fun manifest(): File {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/AndroidManifest.xml")
        return if (direct.exists()) direct else File(base, "src/main/AndroidManifest.xml")
    }

    @Test
    fun `offline index distinguishes corrupt empty and valid payloads`() {
        val corrupt = OfflineIndexCodec.decodeDetailed("not-json")
        assertTrue(corrupt.corrupted)
        assertTrue(corrupt.records.isEmpty())

        val empty = OfflineIndexCodec.decodeDetailed("[]")
        assertFalse(empty.corrupted)
        assertTrue(empty.records.isEmpty())

        val allInvalid = OfflineIndexCodec.decodeDetailed("[{\"bad\":true},2]")
        assertTrue(allInvalid.corrupted)
        assertEquals(2, allInvalid.skippedEntries)

        val record = OfflineDownloadRecord(
            trackId = "t1",
            title = "Tema",
            artist = "Artista",
            localUri = "file:///tmp/tema.mp3",
            localPath = "/tmp/tema.mp3",
            fileName = "tema.mp3",
            sizeBytes = 1234L,
            downloadedAt = 99L
        )
        val encoded = OfflineIndexCodec.encode(listOf(record))
        val decoded = OfflineIndexCodec.decodeDetailed(encoded)
        assertFalse(decoded.corrupted)
        assertEquals(1, decoded.records.size)
        assertEquals("t1", decoded.records.single().trackId)
        assertEquals(1234L, decoded.records.single().sizeBytes)
        assertEquals(listOf("t1"), OfflineIndexCodec.decode(encoded).map { it.trackId })
    }

    @Test
    fun `vault pin crypto upgrades legacy hashes and rejects wrong pin`() {
        val hash = VaultPinCrypto.hashPin("2468")
        assertTrue(hash.startsWith("pbkdf2_sha256\$v1\$"))
        assertFalse(VaultPinCrypto.needsUpgrade(hash))
        assertTrue(VaultPinCrypto.verifyPin("2468", hash))
        assertFalse(VaultPinCrypto.verifyPin("0000", hash))

        val legacy = MessageDigest.getInstance("SHA-256")
            .digest("2468".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertTrue(VaultPinCrypto.needsUpgrade(legacy))
        assertTrue(VaultPinCrypto.verifyPin("2468", legacy))
        assertFalse(VaultPinCrypto.verifyPin("1357", legacy))

        assertTrue(VaultPinCrypto.verifyDecoyPin("1111", "1111"))
        assertFalse(VaultPinCrypto.verifyDecoyPin("2222", "1111"))
        assertFalse(VaultPinCrypto.verifyPin("2468", "no-es-hash"))
    }

    @Test
    fun `app lock hashes with pbkdf2 and rehashes legacy credentials`() {
        val hash = AppLockLogic.hashPin("4321")
        assertTrue(hash.startsWith("pbkdf2\$"))
        assertFalse(AppLockLogic.needsRehash(hash))
        assertTrue(AppLockLogic.verifyPin("4321", hash))
        assertFalse(AppLockLogic.verifyPin("1234", hash))
        assertNull(AppLockLogic.verifyPinAndRehash("4321", hash))

        val legacy = MessageDigest.getInstance("SHA-256")
            .digest("dave-v75-lock:4321".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertTrue(AppLockLogic.isLegacyHash(legacy))
        assertTrue(AppLockLogic.needsRehash(legacy))
        assertTrue(AppLockLogic.verifyPin("4321", legacy))
        val upgraded = AppLockLogic.verifyPinAndRehash("4321", legacy)
        assertNotNull(upgraded)
        assertTrue(upgraded!!.startsWith("pbkdf2\$"))
        assertFalse(AppLockLogic.needsRehash(upgraded))
        assertTrue(AppLockLogic.verifyPin("4321", upgraded))
        assertNull(AppLockLogic.verifyPinAndRehash("0000", legacy))
    }

    @Test
    fun `backup codec enforces read limits and roundtrips zip`() {
        try {
            BackupCodec.readBytesLimited(ByteArrayInputStream(ByteArray(16)), maxBytes = 16)
        } catch (e: IllegalArgumentException) {
            fail("No debía fallar con el límite exacto: ${e.message}")
        }
        try {
            BackupCodec.readBytesLimited(ByteArrayInputStream(ByteArray(17)), maxBytes = 16)
            fail("Debía rechazar lecturas que superan el límite")
        } catch (_: IllegalArgumentException) {
        }

        val snapshot = BackupSnapshot(
            timestamp = 10L,
            favorites = setOf(1L, 2L),
            playlists = listOf(BackupPlaylist("p1", "Lista", listOf(1L, 2L)))
        )
        val zip = BackupCodec.encodeZip(snapshot)
        val decoded = BackupCodec.decodeZip(zip)
        assertNotNull(decoded)
        assertEquals(setOf(1L, 2L), decoded!!.favorites)
        assertEquals("Lista", decoded.playlists.single().name)

        val manyEntries = ByteArrayOutputStream()
        ZipOutputStream(manyEntries).use { zos ->
            repeat(BackupCodec.MAX_ZIP_ENTRIES + 1) { index ->
                zos.putNextEntry(ZipEntry("e$index.txt"))
                zos.write(1)
                zos.closeEntry()
            }
        }
        assertNull(BackupCodec.decodeZip(manyEntries.toByteArray()))
    }

    @Test
    fun `vault migration copies verifies and removes legacy source`() {
        val root = Files.createTempDirectory("dave-vault-test").toFile()
        try {
            val legacyDir = File(root, "legacy").apply { mkdirs() }
            val secureDir = File(root, "secure").apply { mkdirs() }
            val source = File(legacyDir, "nota.txt").apply { writeText("contenido privado") }

            val migrated = VaultFiles.migrateVerified(source, secureDir)
            assertNotNull(migrated)
            assertEquals("contenido privado", migrated!!.readText())
            assertFalse(source.exists())

            val repeatedSource = File(legacyDir, "nota.txt").apply { writeText("contenido privado") }
            val reused = VaultFiles.migrateVerified(repeatedSource, secureDir)
            assertNotNull(reused)
            assertEquals(migrated.canonicalPath, reused!!.canonicalPath)
            assertArrayEquals(
                "contenido privado".toByteArray(),
                reused.readBytes()
            )
            assertFalse(repeatedSource.exists())

            assertNull(VaultFiles.migrateVerified(File(legacyDir, "no-existe.txt"), secureDir))
            assertNull(VaultFiles.migrateVerified(legacyDir.apply { mkdirs() }, secureDir))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `legacy ab looper delegates to the single ab repeat manager`() {
        val repeat = ABRepeatManager.instance
        repeat.clear()
        val looper = AbLooperManager.instance
        assertFalse(looper.isEnabled)

        looper.setPointA(1_000L)
        looper.setPointB(3_000L)
        assertTrue(looper.isEnabled)
        assertTrue(repeat.isActive.value)
        assertEquals(1_000L, repeat.pointA.value)
        assertEquals(3_000L, repeat.pointB.value)

        var sought: Long? = null
        looper.checkAndLoop(2_500L) { sought = it }
        assertNull(sought)
        looper.checkAndLoop(3_000L) { sought = it }
        assertEquals(1_000L, sought)

        looper.clear()
        assertFalse(repeat.isActive.value)
        assertNull(repeat.pointA.value)
        assertNull(repeat.pointB.value)
    }

    @Test
    fun `pending update only accepts https release apk and is consumed once`() {
        val context = HardeningContext()
        UpdateNotificationHelper.storePendingUpdate(
            context,
            UpdateInfo("7.6.9", "cambios", "http://example.com/app-release.apk", 20.0)
        )
        assertNull(UpdateNotificationHelper.consumePendingUpdate(context))

        UpdateNotificationHelper.storePendingUpdate(
            context,
            UpdateInfo("7.6.9", "cambios", "https://example.com/app-debug.apk", 20.0)
        )
        assertNull(UpdateNotificationHelper.consumePendingUpdate(context))

        UpdateNotificationHelper.storePendingUpdate(
            context,
            UpdateInfo("7.6.9", "cambios", "https://example.com/app-release.apk", 21.5, 769L, "abc")
        )
        val stored = UpdateNotificationHelper.consumePendingUpdate(context)
        assertNotNull(stored)
        assertEquals("7.6.9", stored!!.versionName)
        assertEquals("https://example.com/app-release.apk", stored.downloadUrl)
        assertEquals(769L, stored.versionCode)
        assertEquals("abc", stored.sha256)
        assertNull(UpdateNotificationHelper.consumePendingUpdate(context))
    }

    @Test
    fun `html escaping covers single quotes used in server attributes`() {
        assertEquals("&#39;&quot;&lt;&gt;&amp;", escapeHtml("'\"<>&"))
        assertEquals("Tema &#39; especial", escapeHtml("Tema ' especial"))
        val server = mainSource("com/auraplayer/service/LocalMusicServer.kt")
        assertTrue(server.contains("private fun escHtml(s: String) = escapeHtml(s)"))
        assertTrue(server.contains(".replace(\"'\", \"&#39;\")"))
    }

    @Test
    fun `wifi server bounds headers concurrency and rejects write methods`() {
        assertTrue(isAllowedServerMethod("GET"))
        assertTrue(isAllowedServerMethod("get"))
        assertTrue(isAllowedServerMethod("OPTIONS"))
        assertFalse(isAllowedServerMethod("POST"))
        assertFalse(isAllowedServerMethod("DELETE"))

        val reader = BufferedReader(StringReader("GET / HTTP/1.1\r\nHost: x\r\n\r\nrest"))
        assertEquals("GET / HTTP/1.1", readLineBounded(reader, 64))
        assertEquals("Host: x", readLineBounded(reader, 64))
        assertEquals("", readLineBounded(reader, 64))

        try {
            readLineBounded(BufferedReader(StringReader("A".repeat(65))), 64)
            fail("Debía rechazar una línea por encima del límite")
        } catch (_: RequestTooLargeException) {
        }

        val server = mainSource("com/auraplayer/service/LocalMusicServer.kt")
        assertTrue(server.contains("MAX_CONCURRENT_CLIENTS"))
        assertTrue(server.contains("connectionLimit.tryAcquire()"))
        assertTrue(server.contains("MAX_HEADER_COUNT"))
        assertTrue(server.contains("MAX_HEADER_TOTAL_CHARS"))
        assertTrue(server.contains("serve405(socket)"))
        assertTrue(server.contains("secureRandom.nextInt(9000)"))
        assertFalse(server.contains("(1000..9999).random()"))
    }

    @Test
    fun `account gate stays unavailable until failed listener recovers from server`() {
        val healthy = accountStatusEvent(
            profileDisabled = false,
            profileFromCache = false,
            profileError = false,
            lockExists = false,
            lockFromCache = false,
            lockError = false
        )
        assertEquals(AccountGateResult.ALLOWED, healthy.result)
        assertFalse(healthy.fromCache)

        val profileError = accountStatusEvent(
            profileDisabled = false,
            profileFromCache = false,
            profileError = true,
            lockExists = false,
            lockFromCache = false,
            lockError = false
        )
        assertEquals(AccountGateResult.UNAVAILABLE, profileError.result)

        val lockError = accountStatusEvent(
            profileDisabled = false,
            profileFromCache = false,
            profileError = false,
            lockExists = false,
            lockFromCache = false,
            lockError = true
        )
        assertEquals(AccountGateResult.UNAVAILABLE, lockError.result)

        val disabledAfterRecovery = accountStatusEvent(
            profileDisabled = false,
            profileFromCache = false,
            profileError = false,
            lockExists = true,
            lockFromCache = false,
            lockError = false
        )
        assertEquals(AccountGateResult.DISABLED, disabledAfterRecovery.result)

        val cachedRecovery = accountStatusEvent(
            profileDisabled = false,
            profileFromCache = true,
            profileError = false,
            lockExists = false,
            lockFromCache = false,
            lockError = false
        )
        assertEquals(AccountGateResult.ALLOWED, cachedRecovery.result)
        assertTrue(cachedRecovery.fromCache)

        val directory = mainSource("com/auraplayer/data/repository/AccountDirectory.kt")
        assertTrue(directory.contains("var profileError = false"))
        assertTrue(directory.contains("var lockError = false"))
        assertTrue(directory.contains("profileError = false"))
        assertTrue(directory.contains("lockError = false"))
    }

    @Test
    fun `download file names strip control chars and cap length for videos and audio`() {
        val longName = "A".repeat(500) + "\n\t\u0000.."
        val sanitized = OfflineMediaNaming.sanitizePart(longName, "fallback")
        assertTrue(sanitized.length <= 120)
        assertFalse(sanitized.any { it.code < 0x20 || it.code == 0x7F })
        assertFalse(sanitized.endsWith("."))

        val controlName = "Tema\u0000\ncon\tcontrol/:*?\"<>|"
        val clean = OfflineMediaNaming.sanitizePart(controlName, "fallback")
        assertFalse(clean.any { it.code < 0x20 || it.code == 0x7F })
        assertFalse(clean.contains('/'))
        assertFalse(clean.contains(':'))

        val engine = mainSource("com/auraplayer/data/repository/DownloadEngine.kt")
        assertTrue(engine.contains("val safeTitle = OfflineMediaNaming.sanitizePart("))
        assertTrue(engine.contains("private fun sanitize(text: String): String =\n        OfflineMediaNaming.sanitizePart(text, \"\")"))

        val converter = mainSource("com/auraplayer/audio/VideoToAudioConverter.kt")
        assertTrue(converter.contains("OfflineMediaNaming.sanitizePart(videoTitle, \"Audio_Extraído\")"))
        val tiktok = mainSource("com/auraplayer/data/repository/TikTokDownloader.kt")
        assertTrue(tiktok.contains("private fun sanitizeFileName(name: String): String =\n        OfflineMediaNaming.sanitizePart(name, \"\")"))

        val hub = mainSource("com/auraplayer/data/repository/SoulseekHub.kt")
        assertTrue(hub.contains("waiting.getOrPut(t.audioUrl)"))
        assertTrue(hub.contains("waiting.remove(item.track.audioUrl)"))
        assertTrue(hub.contains("waiting.remove(track.audioUrl)"))

        val clipName = safeClipBaseName("Tema con acentos ñ y espacios", "Corte")
        assertTrue(clipName.length <= 80)
        assertTrue(clipName.all { it.isLetterOrDigit() || it in "._-" })
        assertTrue(safeClipBaseName("A".repeat(400), "Corte").length <= 80)
        assertEquals("Tono", safeClipBaseName("", "Tono"))
        val cutter = mainSource("com/auraplayer/ui/components/AudioCutterDialog.kt")
        assertTrue(cutter.contains("safeClipBaseName(song.title, \"Tono\")"))
        assertTrue(cutter.contains("safeClipBaseName(song.title, \"Corte\")"))
        assertTrue(cutter.contains("safeClipBaseName(song.title, \"Estado\")"))
        val wa = mainSource("com/auraplayer/data/repository/WhatsAppStatusManager.kt")
        assertTrue(wa.contains("OfflineMediaNaming.sanitizePart(it, \"Status\")"))
    }

    @Test
    fun `security sensitive components and server hardening stay in place`() {
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(manifest())
        val ns = "http://schemas.android.com/apk/res/android"
        val receivers = doc.getElementsByTagName("receiver")
        fun receiverByName(name: String): org.w3c.dom.Element {
            for (i in 0 until receivers.length) {
                val element = receivers.item(i) as org.w3c.dom.Element
                if (element.getAttributeNS(ns, "name") == name) return element
            }
            error("No se encontró receiver $name")
        }

        val actionReceiver = receiverByName("com.auraplayer.widget.DaVEAppWidgetActionReceiver")
        assertEquals("false", actionReceiver.getAttributeNS(ns, "exported"))

        val provider = receiverByName("com.auraplayer.widget.DaVEAppWidgetProvider")
        assertEquals("true", provider.getAttributeNS(ns, "exported"))
        val actions = provider.getElementsByTagName("action")
        assertEquals(1, actions.length)
        assertEquals(
            "android.appwidget.action.APPWIDGET_UPDATE",
            (actions.item(0) as org.w3c.dom.Element).getAttributeNS(ns, "name")
        )

        val bootReceiver = receiverByName("com.auraplayer.audio.MusicAlarmBootReceiver")
        assertEquals("true", bootReceiver.getAttributeNS(ns, "exported"))
        val bootActions = bootReceiver.getElementsByTagName("action")
        val actionNames = (0 until bootActions.length).map {
            (bootActions.item(it) as org.w3c.dom.Element).getAttributeNS(ns, "name")
        }
        assertTrue(actionNames.contains("android.intent.action.BOOT_COMPLETED"))
        assertTrue(actionNames.contains("android.intent.action.TIME_SET"))

        val widget = mainSource("com/auraplayer/widget/DaVEAppWidgetProvider.kt")
        assertTrue(widget.contains("DaVEAppWidgetActionReceiver::class.java"))
        val receiveStart = widget.indexOf("override fun onReceive(context: Context, intent: Intent) {")
        assertTrue(receiveStart >= 0)
        val receiveEnd = widget.indexOf("\n    }", receiveStart)
        assertTrue(receiveEnd > receiveStart)
        val providerReceive = widget.substring(receiveStart, receiveEnd)
        assertFalse(providerReceive.contains("handleWidgetAction"))

        val server = mainSource("com/auraplayer/service/LocalMusicServer.kt")
        assertTrue(server.contains("MAX_FAILED_AUTH_ATTEMPTS"))
        assertTrue(server.contains("constantTimeEquals(providedCode.orEmpty(), pairingCode)"))
        assertFalse(server.contains("Access-Control-Allow-Origin: *"))

        val playerScreen = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        assertFalse(playerScreen.contains("\$localUi.currentArcaneHz"))
        assertFalse(playerScreen.contains("isKaraokeVocalRemoved"))
        assertFalse(playerScreen.contains("AbLooperManager"))

        val updateHelper = mainSource("com/auraplayer/notification/UpdateNotificationHelper.kt")
        assertFalse(updateHelper.contains("UPDATE_DOWNLOAD_URL"))
        assertFalse(updateHelper.contains("UPDATE_VERSION_NAME"))
    }
}
