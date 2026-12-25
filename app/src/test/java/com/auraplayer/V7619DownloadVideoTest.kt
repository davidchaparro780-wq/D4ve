package com.auraplayer

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.repository.CoverArtManager
import com.auraplayer.data.repository.DownloadEngine
import com.auraplayer.data.repository.DownloadQueueCodec
import com.auraplayer.data.repository.DownloadQueueLogic
import com.auraplayer.data.repository.DownloadStatus
import com.auraplayer.data.repository.LyricsManager
import com.auraplayer.data.repository.OrphanPartCleanupLogic
import com.auraplayer.data.repository.VideoDownloadResumeLogic
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.util.Collections
import kotlin.concurrent.thread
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

private class VideoTestContext(
    private val root: File,
    val prefs: SharedPreferences = InMemorySharedPreferences()
) : ContextWrapper(null) {
    private val cache = File(root, "cache").apply { mkdirs() }
    private val files = File(root, "files").apply { mkdirs() }
    private val videos = File(root, "videos").apply { mkdirs() }

    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
    override fun getApplicationContext(): Context = this
    override fun getCacheDir(): File = cache
    override fun getFilesDir(): File = files
    override fun getExternalFilesDir(type: String?): File = files
    override fun getPackageName(): String = "com.auraplayer"
}

private data class TestHttpReply(
    val status: String,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray = ByteArray(0),
    val contentLength: Long = body.size.toLong()
)

/** Servidor HTTP local mínimo con ServerSocket para probar 200/206/416, cortes y redirecciones. */
private class TestVideoServer(
    private val handler: (path: String, headers: Map<String, String>) -> TestHttpReply
) : Closeable {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val port: Int = socket.localPort
    val requests: MutableList<Pair<String, Map<String, String>>> =
        Collections.synchronizedList(mutableListOf())
    private val worker = thread(start = true, isDaemon = true, name = "dave-video-test-http") {
        while (!socket.isClosed) {
            val client = try {
                socket.accept()
            } catch (_: Exception) {
                break
            }
            try {
                client.soTimeout = 5000
                val input = client.getInputStream().buffered()
                val requestLine = readAsciiLine(input).orEmpty()
                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = readAsciiLine(input) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                    }
                }
                val path = requestLine.split(" ").getOrNull(1) ?: "/"
                requests += path to headers
                val reply = handler(path, headers)
                val out = client.getOutputStream()
                val head = buildString {
                    append("HTTP/1.1 ${reply.status}\r\n")
                    reply.headers.forEach { (key, value) -> append("$key: $value\r\n") }
                    append("Content-Length: ${reply.contentLength}\r\n")
                    append("Connection: close\r\n\r\n")
                }
                out.write(head.toByteArray(Charsets.ISO_8859_1))
                out.write(reply.body)
                out.flush()
            } catch (_: Exception) {
            } finally {
                runCatching { client.close() }
            }
        }
    }

    private fun readAsciiLine(input: InputStream): String? {
        val buffer = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) return if (buffer.size() == 0) null else buffer.toString("ISO-8859-1")
            if (b == '\n'.code) return buffer.toString("ISO-8859-1").trimEnd('\r')
            buffer.write(b)
        }
    }

    override fun close() {
        runCatching { socket.close() }
        runCatching { worker.join(1000) }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class V7619DownloadVideoTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        tempDir = Files.createTempDirectory("dave-video-download-test").toFile()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        tempDir.deleteRecursively()
    }

    private fun engine(context: VideoTestContext): DownloadEngine {
        val engine = DownloadEngine(
            context = context,
            coverArtManager = CoverArtManager(context),
            lyricsManager = LyricsManager(context)
        )
        engine.lyricsFetcher = { }
        engine.videoDownloadDirectoryOverride = File(tempDir, "movies").apply { mkdirs() }
        return engine
    }

    private fun videoTrack(id: String, url: String, title: String = "Video Test") = OnlineTrack(
        id = id,
        title = title,
        artist = "Artista Test",
        album = "Álbum Test",
        durationSec = 60,
        audioUrl = url,
        coverUrl = "",
        format = "MP4",
        source = "Direct",
        isDownloadable = true
    )

    private fun payload(size: Int) = ByteArray(size) { ((it * 31 + 7) and 0xFF).toByte() }

    private fun seedPendingVideo(context: VideoTestContext, track: OnlineTrack) {
        context.prefs.edit()
            .putString("queue_tracks_v1", DownloadQueueCodec.encode(listOf(track)))
            .putString(
                "queue_keys_v1",
                DownloadQueueCodec.encodeKeys(listOf(DownloadQueueLogic.videoKeyForTrack(track)))
            )
            .apply()
    }

    private fun rangeStart(headers: Map<String, String>): Int? =
        Regex("bytes=(\\d+)-").find(headers["range"].orEmpty())?.groupValues?.getOrNull(1)?.toIntOrNull()

    @Test
    fun `video directo 200 completa archivo y limpia cola pendiente`() = runBlocking {
        val bytes = payload(40_000)
        TestVideoServer { _, _ ->
            TestHttpReply(
                status = "200 OK",
                headers = mapOf("Content-Type" to "video/mp4"),
                body = bytes
            )
        }.use { server ->
            val context = VideoTestContext(tempDir)
            val engine = engine(context)
            val track = videoTrack("video_200", "http://127.0.0.1:${server.port}/video.mp4")
            var completed = false
            var error: String? = null
            engine.downloadVideo(track, onComplete = { completed = true }, onError = { error = it })

            assertNull("No debe fallar la descarga 200: $error", error)
            assertTrue(completed)
            assertEquals(DownloadStatus.Completed, engine.getStatus(DownloadQueueLogic.videoKeyForTrack(track)))
            assertFalse("La cola durable debe quedar limpia al completar", engine.hasPendingQueueTracks())
            assertTrue(DownloadQueueCodec.decodeKeys(context.prefs.getString("queue_keys_v1", null)).isEmpty())
            val saved = File(File(tempDir, "movies"), "Video Test.mp4")
            assertTrue("Falta el MP4 guardado en ${saved.absolutePath}", saved.isFile)
            assertTrue(bytes.contentEquals(saved.readBytes()))
            val cachePart = File(
                context.cacheDir,
                VideoDownloadResumeLogic.partialFileName(DownloadQueueLogic.videoKeyForTrack(track), "mp4")
            )
            assertFalse("El .part debe borrarse al completar", cachePart.exists())
            assertTrue(server.requests.any { it.second["range"] == "bytes=0-" })
        }
    }

    @Test
    fun `video 206 reanuda desde el parcial existente y conserva los bytes`() = runBlocking {
        val full = payload(90_000)
        val offset = 35_000
        var observedRange: String? = null
        TestVideoServer { _, headers ->
            val start = rangeStart(headers) ?: 0
            if (start > 0) observedRange = headers["range"]
            val body = if (start > 0) full.copyOfRange(start, full.size) else full
            TestHttpReply(
                status = if (start > 0) "206 Partial Content" else "200 OK",
                headers = buildMap {
                    put("Content-Type", "video/mp4")
                    if (start > 0) put("Content-Range", "bytes $start-${full.size - 1}/${full.size}")
                },
                body = body
            )
        }.use { server ->
            val context = VideoTestContext(tempDir)
            val track = videoTrack("video_206", "http://127.0.0.1:${server.port}/video.mp4")
            // Simula un parcial de una descarga pendiente que sobrevive al reinicio.
            seedPendingVideo(context, track)
            val part = File(
                context.cacheDir,
                VideoDownloadResumeLogic.partialFileName(DownloadQueueLogic.videoKeyForTrack(track), "mp4")
            )
            part.writeBytes(full.copyOfRange(0, offset))
            val engine = engine(context)

            var completed = false
            var error: String? = null
            engine.downloadVideo(track, onComplete = { completed = true }, onError = { error = it })

            assertNull("La reanudación 206 no debe fallar: $error", error)
            assertTrue(completed)
            assertEquals("bytes=$offset-", observedRange)
            val saved = File(File(tempDir, "movies"), "Video Test.mp4")
            assertTrue(saved.isFile)
            assertTrue("El archivo reanudado debe ser idéntico", full.contentEquals(saved.readBytes()))
            assertFalse(part.exists())
        }
    }

    @Test
    fun `video 416 reinicia el rango y cae a descarga completa sin Range`() = runBlocking {
        val full = payload(50_000)
        TestVideoServer { _, headers ->
            if (headers.containsKey("range")) {
                TestHttpReply(
                    status = "416 Range Not Satisfiable",
                    headers = mapOf("Content-Range" to "bytes */${full.size}")
                )
            } else {
                TestHttpReply(
                    status = "200 OK",
                    headers = mapOf("Content-Type" to "video/mp4"),
                    body = full
                )
            }
        }.use { server ->
            val context = VideoTestContext(tempDir)
            val track = videoTrack("video_416", "http://127.0.0.1:${server.port}/video.mp4")
            seedPendingVideo(context, track)
            val part = File(
                context.cacheDir,
                VideoDownloadResumeLogic.partialFileName(DownloadQueueLogic.videoKeyForTrack(track), "mp4")
            )
            part.writeBytes(ByteArray(5_000) { 1 })
            val engine = engine(context)

            var completed = false
            var error: String? = null
            engine.downloadVideo(track, onComplete = { completed = true }, onError = { error = it })

            assertNull("Tras 416 debe reintentar sin Range y completar: $error", error)
            assertTrue(completed)
            val saved = File(File(tempDir, "movies"), "Video Test.mp4")
            assertTrue(full.contentEquals(saved.readBytes()))
            val requests = server.requests.toList()
            assertTrue("Debe intentar Range con el parcial: ${requests.map { it.second["range"] }}", requests.size >= 3)
            assertEquals("bytes=5000-", requests[0].second["range"])
            assertTrue(requests.any { !it.second.containsKey("range") })
        }
    }

    @Test
    fun `video con 416 persistente informa el codigo en el error`() = runBlocking {
        TestVideoServer { _, _ ->
            TestHttpReply(status = "416 Range Not Satisfiable")
        }.use { server ->
            val context = VideoTestContext(tempDir)
            val engine = engine(context)
            val track = videoTrack("video_416_fail", "http://127.0.0.1:${server.port}/video.mp4")
            var completed = false
            var error: String? = null
            engine.downloadVideo(track, onComplete = { completed = true }, onError = { error = it })

            assertFalse(completed)
            assertNotNull(error)
            assertTrue("El error debe mencionar 416: $error", error!!.contains("416"))
            assertTrue(engine.getStatus(DownloadQueueLogic.videoKeyForTrack(track)) is DownloadStatus.Error)
        }
    }

    @Test
    fun `corte de conexion conserva el parcial y la siguiente descarga lo completa`() = runBlocking {
        val full = payload(200_000)
        val cutBytes = 100_000
        val mode = java.util.concurrent.atomic.AtomicReference("cut")
        TestVideoServer { _, headers ->
            if (mode.get() == "cut") {
                TestHttpReply(
                    status = "200 OK",
                    headers = mapOf("Content-Type" to "video/mp4"),
                    body = full.copyOfRange(0, cutBytes),
                    contentLength = full.size.toLong()
                )
            } else {
                val start = rangeStart(headers) ?: 0
                if (start <= 0) {
                    TestHttpReply(
                        status = "200 OK",
                        headers = mapOf("Content-Type" to "video/mp4"),
                        body = full
                    )
                } else {
                    TestHttpReply(
                        status = "206 Partial Content",
                        headers = mapOf(
                            "Content-Type" to "video/mp4",
                            "Content-Range" to "bytes $start-${full.size - 1}/${full.size}"
                        ),
                        body = full.copyOfRange(start, full.size)
                    )
                }
            }
        }.use { server ->
            val context = VideoTestContext(tempDir)
            val engine = engine(context)
            val track = videoTrack("video_cut", "http://127.0.0.1:${server.port}/video.mp4")
            val downloadId = DownloadQueueLogic.videoKeyForTrack(track)
            val part = File(context.cacheDir, VideoDownloadResumeLogic.partialFileName(downloadId, "mp4"))

            var firstCompleted = false
            var firstError: String? = null
            engine.downloadVideo(track, onComplete = { firstCompleted = true }, onError = { firstError = it })

            assertFalse("Un corte con Content-Length incompleto no debe completar", firstCompleted)
            assertNotNull("Debe notificar el error del corte", firstError)
            assertTrue("El .part debe conservarse para reanudar", part.isFile && part.length() > 0L)
            assertTrue("El estado debe quedar en Error", engine.getStatus(downloadId) is DownloadStatus.Error)
            assertFalse(File(File(tempDir, "movies"), "Video Test.mp4").exists())

            mode.set("resume")
            var resumedCompleted = false
            var resumedError: String? = null
            engine.downloadVideo(track, onComplete = { resumedCompleted = true }, onError = { resumedError = it })

            assertNull("La reanudación tras corte debe completar: $resumedError", resumedError)
            assertTrue(resumedCompleted)
            val saved = File(File(tempDir, "movies"), "Video Test.mp4")
            assertTrue(saved.isFile)
            assertTrue("El MP4 reanudado debe coincidir byte a byte", full.contentEquals(saved.readBytes()))
            assertFalse(part.exists())
            assertTrue(
                "La reanudación debe pedir Range desde el parcial",
                server.requests.any { (rangeStart(it.second) ?: 0) > 0 }
            )
        }
    }

    @Test
    fun `redireccion 302 del video se sigue hasta el archivo final`() = runBlocking {
        val full = payload(30_000)
        lateinit var server: TestVideoServer
        server = TestVideoServer { path, _ ->
            if (path == "/start.mp4") {
                TestHttpReply(
                    status = "302 Found",
                    headers = mapOf("Location" to "http://127.0.0.1:${server.port}/final.mp4")
                )
            } else {
                TestHttpReply(
                    status = "200 OK",
                    headers = mapOf("Content-Type" to "video/mp4"),
                    body = full
                )
            }
        }
        server.use { srv ->
            val context = VideoTestContext(tempDir)
            val engine = engine(context)
            val track = videoTrack("video_redirect", "http://127.0.0.1:${srv.port}/start.mp4")
            var completed = false
            var error: String? = null
            engine.downloadVideo(track, onComplete = { completed = true }, onError = { error = it })

            assertNull("La redirección no debe fallar: $error", error)
            assertTrue(completed)
            val saved = File(File(tempDir, "movies"), "Video Test.mp4")
            assertTrue(full.contentEquals(saved.readBytes()))
            val paths = srv.requests.map { it.first }
            assertTrue("Debe solicitar el destino final: $paths", paths.contains("/start.mp4"))
            assertTrue("Debe seguir la redirección a /final.mp4: $paths", paths.contains("/final.mp4"))
        }
    }

    @Test
    fun `cola durable conserva clave vid y protege su part de la limpieza`() {
        val bytes = payload(2048)
        TestVideoServer { _, _ ->
            TestHttpReply(status = "404 Not Found")
        }.use { server ->
            val context = VideoTestContext(tempDir)
            val healthy = videoTrack("video_durable", "http://127.0.0.1:${server.port}/video.mp4")
            val orphanTrack = videoTrack("video_huerfano", "http://127.0.0.1:${server.port}/other.mp4")
            context.prefs.edit()
                .putString("queue_tracks_v1", DownloadQueueCodec.encode(listOf(healthy)))
                .putString(
                    "queue_keys_v1",
                    DownloadQueueCodec.encodeKeys(listOf(DownloadQueueLogic.videoKeyForTrack(healthy)))
                )
                .apply()

            val protectedPart = File(
                context.cacheDir,
                VideoDownloadResumeLogic.partialFileName(DownloadQueueLogic.videoKeyForTrack(healthy), "mp4")
            ).apply { writeBytes(bytes) }
            val orphanPart = File(
                context.cacheDir,
                VideoDownloadResumeLogic.partialFileName(DownloadQueueLogic.videoKeyForTrack(orphanTrack), "mp4")
            ).apply { writeBytes(bytes) }

            assertEquals(
                "vid_video_durable",
                DownloadQueueLogic.videoKeyForTrack(healthy)
            )
            assertEquals(
                listOf("vid_video_durable"),
                DownloadQueueCodec.decodeKeys(context.prefs.getString("queue_keys_v1", null))
            )

            val engine = engine(context)
            val deadline = System.currentTimeMillis() + 3000L
            while (System.currentTimeMillis() < deadline &&
                (!engine.hasPendingQueueTracks() || orphanPart.exists())
            ) {
                Thread.sleep(10L)
            }
            assertTrue("La cola durable debe cargar la clave vid_* al iniciar", engine.hasPendingQueueTracks())
            assertTrue("El parcial de una pista pendiente no debe borrarse", protectedPart.isFile)
            assertEquals(bytes.size.toLong(), protectedPart.length())
            assertFalse("El parcial huérfano debe limpiarse al iniciar", orphanPart.exists())

            engine.removeEntry(DownloadQueueLogic.videoKeyForTrack(healthy))
            assertFalse("Al quitar la entrada debe limpiarse la cola pendiente", engine.hasPendingQueueTracks())
            assertTrue(DownloadQueueCodec.decodeKeys(context.prefs.getString("queue_keys_v1", null)).isEmpty())
        }
    }

    @Test
    fun `politica de parciales huerfanos distingue video cache y movies antiguos`() {
        val now = 10_000_000_000L
        val ageMs = 24L * 60L * 60L * 1000L
        val root = File(tempDir, "orphans").apply { mkdirs() }
        val protectedNames = OrphanPartCleanupLogic.protectedVideoParts(setOf("vid_a"))
        assertTrue(protectedNames.contains("dave_video_vid_a_mp4.part"))
        assertTrue(protectedNames.contains("dave_video_vid_a_v.part"))
        assertTrue(protectedNames.contains("dave_video_vid_a_a.part"))
        assertTrue(protectedNames.contains("dave_video_vid_a_mux.part"))
        assertFalse(protectedNames.any { it.contains(" ") })

        val active = File(root, "dave_video_vid_a_mp4.part").apply { writeBytes(ByteArray(8)) }
        val orphanVideo = File(root, "dave_video_vid_b_mp4.part").apply { writeBytes(ByteArray(8)) }
        val staleMovie = File(root, "Pelicula.mp4.part").apply {
            writeBytes(ByteArray(8))
            setLastModified(now - ageMs - 1000L)
        }
        val recentMovie = File(root, "Reciente.mp4.part").apply {
            writeBytes(ByteArray(8))
            setLastModified(now - 1000L)
        }
        val finished = File(root, "Pelicula.mp4").apply { writeBytes(ByteArray(8)) }
        val other = File(root, "dave_video_notes.txt").apply { writeBytes(ByteArray(8)) }

        val files = listOf(active, orphanVideo, staleMovie, recentMovie, finished, other)
        val selected = OrphanPartCleanupLogic.selectOrphans(
            files = files,
            protectedVideoPartNames = protectedNames,
            nowMs = now,
            minMoviePartAgeMs = ageMs,
            includeVideoCachePartials = true
        )
        assertEquals(listOf(orphanVideo, staleMovie), selected)
        assertEquals(
            listOf(staleMovie),
            OrphanPartCleanupLogic.selectOrphans(
                files = files,
                protectedVideoPartNames = protectedNames,
                nowMs = now,
                minMoviePartAgeMs = ageMs,
                includeVideoCachePartials = false
            )
        )
        assertTrue(OrphanPartCleanupLogic.isManagedVideoPart(active.name))
        assertFalse(OrphanPartCleanupLogic.isManagedVideoPart(finished.name))
        assertFalse(OrphanPartCleanupLogic.isManagedVideoPart("dave_video_x_mp4.part.tmp"))
    }
}
