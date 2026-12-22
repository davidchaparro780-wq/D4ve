package com.auraplayer

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.repository.CoverArtManager
import com.auraplayer.data.repository.DownloadEngine
import com.auraplayer.data.repository.DownloadStatus
import com.auraplayer.data.repository.LyricsManager
import com.auraplayer.data.repository.SourceChainConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

private class FakeSharedPreferences : SharedPreferences {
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

        override fun putString(key: String?, value: String?): SharedPreferences.Editor { pending[key.orEmpty()] = value; return this }
        override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor { pending[key.orEmpty()] = values; return this }
        override fun putInt(key: String?, value: Int): SharedPreferences.Editor { pending[key.orEmpty()] = value; return this }
        override fun putLong(key: String?, value: Long): SharedPreferences.Editor { pending[key.orEmpty()] = value; return this }
        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor { pending[key.orEmpty()] = value; return this }
        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor { pending[key.orEmpty()] = value; return this }
        override fun remove(key: String?): SharedPreferences.Editor { removals += key.orEmpty(); return this }
        override fun clear(): SharedPreferences.Editor { clearAll = true; return this }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() {
            if (clearAll) data.clear()
            removals.forEach { data.remove(it) }
            data.putAll(pending)
        }
    }

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
}

private class DownloadTestContext(private val root: File) : ContextWrapper(null) {
    private val prefs = FakeSharedPreferences()

    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
    override fun getApplicationContext(): Context = this
    override fun getFilesDir(): File = root
    override fun getCacheDir(): File = root
    override fun getPackageName(): String = "com.auraplayer"
    override fun getExternalFilesDir(type: String?): File = root
}

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadEngineFallbackTest {

    private lateinit var tempDir: File
    private var serverSocket: ServerSocket? = null
    private var serverThread: Thread? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        tempDir = Files.createTempDirectory("dave-download-test").toFile()
        SourceChainConfig.clearAllCooldowns()
        SourceChainConfig.ORDERED_SOURCES.forEach { SourceChainConfig.setEnabled(it, true) }
    }

    @After
    fun tearDown() {
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        Dispatchers.resetMain()
        tempDir.deleteRecursively()
        SourceChainConfig.clearAllCooldowns()
        SourceChainConfig.ORDERED_SOURCES.forEach { SourceChainConfig.setEnabled(it, true) }
    }

    @Test
    fun youtubeBlockedDownloadFallsBackToOpenSourceAndWritesFile() = runBlocking {
        val payload = ByteArray(4096) { (it % 251).toByte() }
        var observedReferer: String? = null
        val socket = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        serverSocket = socket
        serverThread = thread(start = true, isDaemon = true, name = "dave-test-http") {
            try {
                socket.accept().use { client ->
                    val reader = client.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                    var line = reader.readLine()
                    while (!line.isNullOrEmpty()) {
                        if (line.startsWith("Referer:", ignoreCase = true)) {
                            observedReferer = line.substringAfter(":").trim()
                        }
                        line = reader.readLine()
                    }
                    val header = "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: audio/mpeg\r\n" +
                        "Content-Length: ${payload.size}\r\n" +
                        "Connection: close\r\n\r\n"
                    val output = client.getOutputStream()
                    output.write(header.toByteArray(Charsets.ISO_8859_1))
                    output.write(payload)
                    output.flush()
                }
            } catch (_: Exception) {
            }
        }
        val port = socket.localPort

        val context = DownloadTestContext(tempDir)
        val engine = DownloadEngine(
            context = context,
            coverArtManager = CoverArtManager(context),
            lyricsManager = LyricsManager(context)
        )
        engine.lyricsFetcher = { }
        engine.downloadDirectoryOverride = tempDir

        // YouTube "bloquea": no devuelve stream y activa el cooldown compartido.
        engine.streamResolverOverride = { videoId ->
            assertEquals("blockedVideo", videoId)
            SourceChainConfig.setCooldown(
                SourceChainConfig.YOUTUBE_PLAYER_KEY,
                YouTubeMusicRepositoryCooldownMs,
                "HTTP 429"
            )
            null
        }
        var fallbackCalls = 0
        engine.fallbackUrlResolverOverride = { artist, title ->
            fallbackCalls++
            assertEquals("Blocked Artist", artist)
            assertEquals("Blocked Song", title)
            "http://127.0.0.1:$port/ccmixter.org/open-track.mp3"
        }

        val track = OnlineTrack(
            id = "video_1",
            title = "Blocked Song",
            artist = "Blocked Artist",
            album = "Test Album",
            durationSec = 120,
            audioUrl = "https://www.youtube.com/watch?v=blockedVideo",
            coverUrl = "",
            format = "MP3",
            source = "YouTube",
            isDownloadable = true
        )

        var completed = false
        var errorMessage: String? = null
        engine.downloadTrack(
            track = track,
            onComplete = { completed = true },
            onError = { errorMessage = it }
        )

        assertNull("No debe fallar tras el fallback: $errorMessage", errorMessage)
        assertTrue("Debe completar la descarga", completed)
        assertEquals(1, fallbackCalls)
        assertEquals(DownloadStatus.Completed, engine.getStatus(track.id))

        val savedFile = File(tempDir, "Blocked Artist - Blocked Song.mp3")
        assertTrue("El archivo descargado debe existir en ${tempDir.absolutePath}", savedFile.exists())
        assertEquals(payload.size.toLong(), savedFile.length())
        assertTrue(payload.contentEquals(savedFile.readBytes()))

        // La URL de ccMixter exige y recibe el Referer correcto en la descarga.
        assertEquals("https://ccmixter.org/", observedReferer)
        assertTrue("El cooldown de YouTube debe ser visible para banner/panel", SourceChainConfig.isYouTubePaused())
    }

    @Test
    fun ccMixterRequestHeadersUseOfficialRefererOnlyForCcMixter() {
        assertEquals(
            mapOf("Referer" to "https://ccmixter.org/"),
            com.auraplayer.data.repository.CcMixterRepository.requestHeadersFor(
                "https://ccmixter.org/content/artist/track.mp3"
            )
        )
        assertTrue(
            com.auraplayer.data.repository.CcMixterRepository.requestHeadersFor(
                "https://api.audius.co/stream/track"
            ).isEmpty()
        )
    }

    @Test
    fun youtubeBlockedDownloadRejectsPreviewFallbackAndNeverSavesIt() = runBlocking {
        val context = DownloadTestContext(tempDir)
        val engine = DownloadEngine(
            context = context,
            coverArtManager = CoverArtManager(context),
            lyricsManager = LyricsManager(context)
        )
        engine.lyricsFetcher = { }
        engine.downloadDirectoryOverride = tempDir
        engine.streamResolverOverride = { videoId ->
            assertEquals("blockedVideo2", videoId)
            SourceChainConfig.setCooldown(
                SourceChainConfig.YOUTUBE_PLAYER_KEY,
                YouTubeMusicRepositoryCooldownMs,
                "HTTP 429"
            )
            null
        }
        engine.fallbackUrlResolverOverride = { _, _ ->
            "https://cdnt-preview.dzcdn.net/api/1/1/preview-deezer.mp3"
        }

        val track = OnlineTrack(
            id = "video_2",
            title = "Blocked Song",
            artist = "Blocked Artist",
            album = "Test Album",
            durationSec = 120,
            audioUrl = "https://www.youtube.com/watch?v=blockedVideo2",
            coverUrl = "",
            format = "MP3",
            source = "YouTube",
            isDownloadable = true
        )

        var completed = false
        var errorMessage: String? = null
        engine.downloadTrack(
            track = track,
            onComplete = { completed = true },
            onError = { errorMessage = it }
        )

        assertFalse("Un preview de 30s nunca debe completarse como canción", completed)
        assertNotNull(errorMessage)
        assertTrue(
            "Debe explicar que solo es una muestra de 30s: $errorMessage",
            errorMessage!!.contains("30 segundos") || errorMessage!!.contains("muestra")
        )
        assertTrue(engine.getStatus(track.id) is DownloadStatus.Error)
        val savedFile = File(tempDir, "Blocked Artist - Blocked Song.mp3")
        assertFalse("No debe escribirse ningún archivo preview en $tempDir", savedFile.exists())
        assertNull(engine.getOfflineRecord(track.id))
    }

    @Test
    fun youtube403DownloadDoesNotPoisonGlobalCooldownAndRetriesWithFreshStream() = runBlocking {
        val payload = ByteArray(4096) { (it % 251).toByte() }
        val socket = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        serverSocket = socket
        serverThread = thread(start = true, isDaemon = true, name = "dave-test-http-403") {
            try {
                while (!socket.isClosed) {
                    val client = try { socket.accept() } catch (_: Exception) { break }
                    client.use {
                        val reader = it.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                        val requestLine = reader.readLine().orEmpty()
                        var line = reader.readLine()
                        while (!line.isNullOrEmpty()) line = reader.readLine()
                        val output = it.getOutputStream()
                        if (requestLine.contains("/forbidden")) {
                            output.write(
                                ("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
                                    .toByteArray(Charsets.ISO_8859_1)
                            )
                        } else {
                            output.write(
                                ("HTTP/1.1 200 OK\r\nContent-Type: audio/mpeg\r\n" +
                                    "Content-Length: ${payload.size}\r\nConnection: close\r\n\r\n")
                                    .toByteArray(Charsets.ISO_8859_1)
                            )
                            output.write(payload)
                        }
                        output.flush()
                    }
                }
            } catch (_: Exception) {
            }
        }
        val port = socket.localPort

        val context = DownloadTestContext(tempDir)
        val engine = DownloadEngine(
            context = context,
            coverArtManager = CoverArtManager(context),
            lyricsManager = LyricsManager(context)
        )
        engine.lyricsFetcher = { }
        engine.downloadDirectoryOverride = tempDir
        var streamCalls = 0
        engine.streamResolverOverride = { videoId ->
            assertEquals("forbiddenVideo", videoId)
            streamCalls++
            if (streamCalls == 1) "http://127.0.0.1:$port/forbidden"
            else "http://127.0.0.1:$port/ok.mp3"
        }

        val track = OnlineTrack(
            id = "yt_forbiddenVideo",
            rawTrackId = "forbiddenVideo",
            title = "Forbidden Song",
            artist = "Forbidden Artist",
            album = "Test Album",
            durationSec = 120,
            audioUrl = "https://www.youtube.com/watch?v=forbiddenVideo",
            coverUrl = "",
            format = "M4A HQ",
            source = "YouTube",
            isDownloadable = true
        )

        var completed = false
        var errorMessage: String? = null
        engine.downloadTrack(
            track = track,
            onComplete = { completed = true },
            onError = { errorMessage = it }
        )

        assertNull("El reintento con URL fresca debe completar: $errorMessage", errorMessage)
        assertTrue(completed)
        assertEquals(2, streamCalls)
        assertFalse(
            "Un 403 de descarga es fallo de URL/formato, no bloqueo global",
            SourceChainConfig.isInCooldown(SourceChainConfig.YOUTUBE_PLAYER_KEY)
        )
        val savedFile = File(tempDir, "Forbidden Artist - Forbidden Song.mp3")
        assertTrue(savedFile.exists())
        assertTrue(payload.contentEquals(savedFile.readBytes()))
    }

    @Test
    fun downloadFailsWithSpanishMessageWhenAllSourcesFail() = runBlocking {
        val context = DownloadTestContext(tempDir)
        val engine = DownloadEngine(
            context = context,
            coverArtManager = CoverArtManager(context),
            lyricsManager = LyricsManager(context)
        )
        engine.lyricsFetcher = { }
        engine.downloadDirectoryOverride = tempDir
        engine.streamResolverOverride = { null }
        engine.openFallbackResolverOverride = { _, _ -> null }
        engine.jamendoFallbackResolverOverride = { _, _ -> null }
        engine.ccMixterFallbackResolverOverride = { _, _ -> null }

        val track = OnlineTrack(
            id = "video_3",
            title = "No Source Song",
            artist = "No Source Artist",
            album = "Test Album",
            durationSec = 120,
            audioUrl = "https://www.youtube.com/watch?v=noSource",
            coverUrl = "",
            format = "MP3",
            source = "YouTube",
            isDownloadable = true
        )

        var completed = false
        var errorMessage: String? = null
        engine.downloadTrack(
            track = track,
            onComplete = { completed = true },
            onError = { errorMessage = it }
        )

        assertFalse(completed)
        assertNotNull(errorMessage)
        assertTrue("Mensaje en español esperado: $errorMessage", errorMessage!!.contains("No se pudo obtener el audio"))
        assertTrue(errorMessage!!.contains("Audius"))
        assertTrue(errorMessage!!.contains("Jamendo"))
        assertTrue(engine.getStatus(track.id) is DownloadStatus.Error)
    }

    @Test
    fun downloadDuringYouTubeCooldownShowsSpanishRateLimitMessage() = runBlocking {
        val context = DownloadTestContext(tempDir)
        val engine = DownloadEngine(
            context = context,
            coverArtManager = CoverArtManager(context),
            lyricsManager = LyricsManager(context)
        )
        engine.lyricsFetcher = { }
        engine.downloadDirectoryOverride = tempDir
        engine.streamResolverOverride = {
            SourceChainConfig.setCooldown(
                SourceChainConfig.YOUTUBE_PLAYER_KEY,
                YouTubeMusicRepositoryCooldownMs,
                "HTTP 429"
            )
            null
        }
        engine.openFallbackResolverOverride = { _, _ -> null }
        engine.jamendoFallbackResolverOverride = { _, _ -> null }
        engine.ccMixterFallbackResolverOverride = { _, _ -> null }

        val track = OnlineTrack(
            id = "video_4",
            title = "Cooldown Song",
            artist = "Cooldown Artist",
            album = "Test Album",
            durationSec = 120,
            audioUrl = "https://www.youtube.com/watch?v=cooldownVideo",
            coverUrl = "",
            format = "MP3",
            source = "YouTube",
            isDownloadable = true
        )

        var errorMessage: String? = null
        engine.downloadTrack(track = track, onError = { errorMessage = it })
        assertNotNull(errorMessage)
        assertTrue("Mensaje 429 en español esperado: $errorMessage", errorMessage!!.contains("HTTP 429"))
        assertTrue(errorMessage!!.contains("Audius"))
    }

    @Test
    fun cancelDownloadKeepsPreviousGoodFileAndRemovesPartFile() = runBlocking {
        val oldBytes = "previous-good-audio".toByteArray()
        val target = File(tempDir, "Cancel Artist - Cancel Song.mp3")
        target.writeBytes(oldBytes)

        val chunk = ByteArray(64 * 1024) { 7 }
        val declaredLength = chunk.size * 32
        val sent = CountDownLatch(1)
        val release = CountDownLatch(1)
        val socket = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        serverSocket = socket
        serverThread = thread(start = true, isDaemon = true, name = "dave-test-http-cancel") {
            try {
                socket.accept().use { client ->
                    val reader = client.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                    var line = reader.readLine()
                    while (!line.isNullOrEmpty()) line = reader.readLine()
                    val output = client.getOutputStream()
                    val header = "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: audio/mpeg\r\n" +
                        "Content-Length: $declaredLength\r\n" +
                        "Connection: close\r\n\r\n"
                    output.write(header.toByteArray(Charsets.ISO_8859_1))
                    output.write(chunk)
                    output.write(chunk)
                    output.flush()
                    sent.countDown()
                    // Mantiene la conexión abierta a medias para que el cliente bloquee en read().
                    release.await(15, TimeUnit.SECONDS)
                }
            } catch (_: Exception) {
            }
        }

        val context = DownloadTestContext(tempDir)
        val engine = DownloadEngine(
            context = context,
            coverArtManager = CoverArtManager(context),
            lyricsManager = LyricsManager(context)
        )
        engine.lyricsFetcher = { }
        engine.downloadDirectoryOverride = tempDir

        val track = OnlineTrack(
            id = "cancel_1",
            title = "Cancel Song",
            artist = "Cancel Artist",
            album = "Test Album",
            durationSec = 120,
            audioUrl = "http://127.0.0.1:${socket.localPort}/stream.mp3",
            coverUrl = "",
            format = "MP3",
            source = "Audius",
            isDownloadable = true
        )

        try {
            assertTrue(engine.enqueueDownload(track))
            assertTrue("El servidor debe enviar la primera parte", sent.await(5, TimeUnit.SECONDS))

            // Espera a que la descarga haya leído progreso real (stream registrado y bloqueado en read).
            val progressDeadline = System.currentTimeMillis() + 5_000
            var observedProgress = false
            while (System.currentTimeMillis() < progressDeadline) {
                val status = engine.getStatus(track.id)
                if (status is DownloadStatus.Downloading && status.progress > 0) {
                    observedProgress = true
                    break
                }
                Thread.sleep(20)
            }
            assertTrue("Debe observarse progreso antes de cancelar (estado=${engine.getStatus(track.id)})", observedProgress)

            engine.cancelDownload(track.id)

            val partFile = File(tempDir, "Cancel Artist - Cancel Song.mp3.part")
            fun isActiveDownload(): Boolean {
                val st = engine.getStatus(track.id)
                return st is DownloadStatus.Downloading || st is DownloadStatus.Tagging || st is DownloadStatus.Paused
            }
            val cleanupDeadline = System.currentTimeMillis() + 5_000
            while (System.currentTimeMillis() < cleanupDeadline && (partFile.exists() || isActiveDownload())) {
                Thread.sleep(20)
            }

            assertTrue("La copia previa debe seguir existiendo", target.exists())
            assertTrue("La copia previa no debe ser modificada", oldBytes.contentEquals(target.readBytes()))
            assertFalse("El archivo temporal .part debe limpiarse al cancelar", partFile.exists())
            assertFalse("Sin descarga previa registrada, no debe quedar estado activo", isActiveDownload())
            assertFalse(engine.getStatus(track.id) is DownloadStatus.Completed)
            assertNull(engine.getOfflineRecord(track.id))
        } finally {
            release.countDown()
        }
    }

    @Test
    fun successfulDownloadReplacesExistingFileAndLeavesNoPartFile() = runBlocking {
        val oldBytes = "old-corrupt-copy".toByteArray()
        val target = File(tempDir, "Replace Artist - Replace Song.mp3")
        target.writeBytes(oldBytes)
        val payload = ByteArray(8192) { (it % 241).toByte() }
        val socket = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        serverSocket = socket
        serverThread = thread(start = true, isDaemon = true, name = "dave-test-http-replace") {
            try {
                socket.accept().use { client ->
                    val reader = client.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                    var line = reader.readLine()
                    while (!line.isNullOrEmpty()) line = reader.readLine()
                    val header = "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: audio/mpeg\r\n" +
                        "Content-Length: ${payload.size}\r\n" +
                        "Connection: close\r\n\r\n"
                    val output = client.getOutputStream()
                    output.write(header.toByteArray(Charsets.ISO_8859_1))
                    output.write(payload)
                    output.flush()
                }
            } catch (_: Exception) {
            }
        }

        val context = DownloadTestContext(tempDir)
        val engine = DownloadEngine(
            context = context,
            coverArtManager = CoverArtManager(context),
            lyricsManager = LyricsManager(context)
        )
        engine.lyricsFetcher = { }
        engine.downloadDirectoryOverride = tempDir

        val track = OnlineTrack(
            id = "replace_1",
            title = "Replace Song",
            artist = "Replace Artist",
            album = "Test Album",
            durationSec = 120,
            audioUrl = "http://127.0.0.1:${socket.localPort}/stream.mp3",
            coverUrl = "",
            format = "MP3",
            source = "Audius",
            isDownloadable = true
        )

        var completed = false
        var errorMessage: String? = null
        engine.downloadTrack(track = track, onComplete = { completed = true }, onError = { errorMessage = it })

        assertNull("No debe fallar: $errorMessage", errorMessage)
        assertTrue(completed)
        assertTrue(target.exists())
        assertTrue("El archivo final debe ser el nuevo contenido", payload.contentEquals(target.readBytes()))
        assertFalse(File(tempDir, "Replace Artist - Replace Song.mp3.part").exists())
    }

    @Test
    fun htmlSavedAsAudioIsRejectedDeletedAndNeverRegisteredOffline() = runBlocking {
        val html = "<!DOCTYPE html><html><body>Error 403 - not audio</body></html>".repeat(20).toByteArray()
        val socket = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        serverSocket = socket
        serverThread = thread(start = true, isDaemon = true, name = "dave-test-http-html") {
            try {
                repeat(3) {
                    socket.accept().use { client ->
                        val reader = client.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                        var line = reader.readLine()
                        while (!line.isNullOrEmpty()) line = reader.readLine()
                        val header = "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: audio/mpeg\r\n" +
                            "Content-Length: ${html.size}\r\n" +
                            "Connection: close\r\n\r\n"
                        val output = client.getOutputStream()
                        output.write(header.toByteArray(Charsets.ISO_8859_1))
                        output.write(html)
                        output.flush()
                    }
                }
            } catch (_: Exception) {
            }
        }

        val context = DownloadTestContext(tempDir)
        val engine = DownloadEngine(
            context = context,
            coverArtManager = CoverArtManager(context),
            lyricsManager = LyricsManager(context)
        )
        engine.lyricsFetcher = { }
        engine.downloadDirectoryOverride = tempDir

        val track = OnlineTrack(
            id = "html_1",
            title = "Fake Html Song",
            artist = "Fake Artist",
            album = "Test",
            durationSec = 200,
            audioUrl = "http://127.0.0.1:${socket.localPort}/fake.mp3",
            coverUrl = "",
            format = "MP3",
            source = "Enlace Web",
            isDownloadable = true
        )

        var completed = false
        var errorMessage: String? = null
        engine.downloadTrack(track = track, onComplete = { completed = true }, onError = { errorMessage = it })

        assertFalse("Un cuerpo HTML nunca debe completarse como canción", completed)
        assertNotNull("Debe reportar error de integridad", errorMessage)
        assertTrue(engine.getStatus(track.id) is DownloadStatus.Error)
        assertNull("No debe registrarse offline una descarga inválida", engine.getOfflineRecord(track.id))
        val saved = File(tempDir, "Fake Artist - Fake Html Song.mp3")
        assertFalse("El archivo inválido debe eliminarse", saved.exists())
        assertFalse("El .part inválido debe eliminarse", File(tempDir, "Fake Artist - Fake Html Song.mp3.part").exists())
        assertEquals(0, engine.offlineRecords.value.size)
    }

    private companion object {
        const val YouTubeMusicRepositoryCooldownMs = 60_000L
    }
}
