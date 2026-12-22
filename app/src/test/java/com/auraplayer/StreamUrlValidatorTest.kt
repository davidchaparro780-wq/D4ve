package com.auraplayer

import com.auraplayer.data.repository.HttpStreamUrlProbe
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

class StreamUrlValidatorTest {

    private var serverSocket: ServerSocket? = null
    private var serverThread: Thread? = null

    @After
    fun tearDown() {
        runCatching { serverSocket?.close() }
    }

    private fun startServer(): Int {
        val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        serverSocket = socket
        val port = socket.localPort
        serverThread = thread(start = true, isDaemon = true, name = "stream-probe-test-http") {
            while (!socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (_: Exception) {
                    break
                }
                runCatching {
                    client.use { c ->
                        val reader = c.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                        val requestLine = reader.readLine().orEmpty()
                        var rangeHeader: String? = null
                        var line = reader.readLine()
                        while (!line.isNullOrEmpty()) {
                            if (line.startsWith("Range:", ignoreCase = true)) {
                                rangeHeader = line.substringAfter(":").trim()
                            }
                            line = reader.readLine()
                        }
                        val path = requestLine.split(" ").getOrNull(1).orEmpty()
                        val out = c.getOutputStream()
                        fun respond(status: String, headers: Map<String, String>, body: ByteArray = ByteArray(0)) {
                            val sb = StringBuilder("HTTP/1.1 $status\r\n")
                            headers.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\r\n") }
                            sb.append("Content-Length: ").append(body.size).append("\r\n")
                            sb.append("Connection: close\r\n\r\n")
                            out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
                            if (body.isNotEmpty()) out.write(body)
                            out.flush()
                        }
                        when {
                            path == "/ok" -> respond(
                                "206 Partial Content",
                                mapOf("Content-Type" to "audio/mp4"),
                                ByteArray(256) { 1 }
                            )
                            path == "/range-forbidden" && rangeHeader != null ->
                                respond("403 Forbidden", emptyMap())
                            path == "/range-forbidden" -> respond(
                                "200 OK",
                                mapOf("Content-Type" to "audio/mpeg"),
                                ByteArray(256) { 2 }
                            )
                            path == "/html" -> respond(
                                "200 OK",
                                mapOf("Content-Type" to "text/html; charset=utf-8"),
                                "<html>error</html>".toByteArray()
                            )
                            path == "/empty" -> respond(
                                "200 OK",
                                mapOf("Content-Type" to "audio/mpeg"),
                                ByteArray(0)
                            )
                            path == "/redirect" -> respond(
                                "302 Found",
                                mapOf("Location" to "http://127.0.0.1:$port/ok")
                            )
                            path == "/forbidden" -> respond("403 Forbidden", emptyMap())
                            else -> respond("404 Not Found", emptyMap())
                        }
                    }
                }
            }
        }
        return port
    }

    @Test
    fun `http probe accepts 206 media response`() {
        val port = startServer()
        val result = HttpStreamUrlProbe.probe("http://127.0.0.1:$port/ok", "test-agent")
        assertTrue("Debe aceptar 206 multimedia: $result", result.ok)
        assertTrue(result.statusCode == 206)
        assertTrue(result.contentType.contains("audio/mp4", ignoreCase = true))
    }

    @Test
    fun `http probe retries without Range on 403 like real download does`() {
        val port = startServer()
        val result = HttpStreamUrlProbe.probe("http://127.0.0.1:$port/range-forbidden", "test-agent")
        assertTrue("Debe reintentar sin Range y aceptar 200: $result", result.ok)
        assertTrue(result.statusCode == 200)
    }

    @Test
    fun `http probe rejects html empty and forbidden responses`() {
        val port = startServer()
        val html = HttpStreamUrlProbe.probe("http://127.0.0.1:$port/html", "test-agent")
        assertFalse("HTML no es un stream de audio", html.ok)
        assertTrue(html.reason.contains("multimedia"))

        val empty = HttpStreamUrlProbe.probe("http://127.0.0.1:$port/empty", "test-agent")
        assertFalse("Cuerpo vacío no es un stream válido", empty.ok)

        val forbidden = HttpStreamUrlProbe.probe("http://127.0.0.1:$port/forbidden", "test-agent")
        assertFalse("403 definitivo debe rechazarse", forbidden.ok)
        assertTrue(forbidden.statusCode == 403)
    }

    @Test
    fun `http probe follows redirects and rejects invalid urls`() {
        val port = startServer()
        val redirected = HttpStreamUrlProbe.probe("http://127.0.0.1:$port/redirect", "test-agent")
        assertTrue("Debe seguir la redirección hasta el stream válido: $redirected", redirected.ok)

        val invalid = HttpStreamUrlProbe.probe("ftp://example.com/audio.mp3", "test-agent")
        assertFalse(invalid.ok)
        val blank = HttpStreamUrlProbe.probe("", "test-agent")
        assertFalse(blank.ok)
    }
}
