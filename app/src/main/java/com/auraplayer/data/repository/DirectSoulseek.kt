package com.auraplayer.data.repository

import java.io.*
import java.net.*
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.*
import java.util.zip.InflaterInputStream
import kotlin.concurrent.thread

internal data class PeerFile(
    val user: String, val path: String, val size: Long,
    val bitrate: Int = 0, val duration: Int = 0
)

private fun int(n: Int) = ByteBuffer.allocate(4).order(LITTLE_ENDIAN).putInt(n).array()
private fun str(s: String) = s.toByteArray().let { int(it.size) + it }
private fun ByteBuffer.text(): String {
    val n = int
    require(n in 0..minOf(remaining(), 65536))
    return String(ByteArray(n).also { get(it) }, Charsets.UTF_8)
}
private fun Socket.send(code: Int, data: ByteArray, init: Boolean = false) {
    val body = (if (init) byteArrayOf(code.toByte()) else int(code)) + data
    synchronized(this) { getOutputStream().write(int(body.size) + body) }
}
private fun InputStream.number() = Integer.reverseBytes(DataInputStream(this).readInt())
private fun InputStream.frame(init: Boolean = false): Pair<Int, ByteBuffer> {
    val size = number()
    require(size in (if (init) 1 else 4)..(if (init) 65536 else 4_194_304))
    val body = ByteBuffer.wrap(ByteArray(size).also { DataInputStream(this).readFully(it) }).order(LITTLE_ENDIAN)
    return (if (init) body.get().toInt() else body.int) to body
}

// A session owns every socket, including reverse connections requested by the server.
// Chat, searches, uploads and one active download share a login.
internal class DirectSoulseek(
    private val user: String, private val password: String,
    private val endpoint: InetSocketAddress? = null
) : Closeable {
    private val server = Socket()
    private val listener = ServerSocket()
    private val sockets = ConcurrentHashMap.newKeySet<Socket>()
    private val workers = ThreadPoolExecutor(0, 12, 1, TimeUnit.SECONDS, SynchronousQueue())
    private val results = ConcurrentHashMap<Pair<String, String>, PeerFile>()
    private val stopped = CompletableFuture<Unit>()
    @Volatile private var transfer: Transfer? = null
    private class Transfer(val file: PeerFile, val output: OutputStream, val offset: Long,
                           val progress: (Long, Long) -> Unit) {
        val done = CompletableFuture<Unit>()
        val receiving = java.util.concurrent.atomic.AtomicBoolean()
        @Volatile var ticket: Int? = null
        @Volatile var data: Socket? = null
        @Volatile var control: Socket? = null
    }
    @Volatile private var searchToken = SecureRandom().nextInt(Int.MAX_VALUE) + 1
    @Volatile private var reverseToken = SecureRandom().nextInt(Int.MAX_VALUE) + 1
    var message: (String, String) -> Unit = { _, _ -> }
    var disconnected: (String) -> Unit = {}
    val connected get() = server.isConnected && !server.isClosed
    @Volatile private var shared = emptyMap<String, SharedAudio>()
    private data class Request(val peer: String, val type: String, val expires: Long, val work: (Socket) -> Unit)
    private val pending = ConcurrentHashMap<String, Request>()
    private val indirect = ConcurrentHashMap<Int, Request>()
    private val uploadSockets = ConcurrentHashMap.newKeySet<Socket>()

    fun chat(to: String, text: String) {
        require(to.isNotBlank() && text.isNotBlank() && text.length <= 2000)
        server.send(22, str(to) + str(text))
    }

    fun share(files: Map<String, SharedAudio>) {
        shared = files
        if (files.isEmpty()) uploadSockets.forEach { it.close() }
        val folders = files.keys.map { it.substringBeforeLast('\\') }.distinct()
        server.send(35, int(folders.size) + int(files.size))
        server.send(71, byteArrayOf(if (files.isEmpty()) 0 else 1))
    }

    private fun request(peer: String, type: String, work: (Socket) -> Unit) {
        val now = System.currentTimeMillis()
        pending.entries.removeIf { it.value.expires < now }
        indirect.entries.removeIf { it.value.expires < now }
        if (pending.size + indirect.size >= 128) return
        val req = Request(peer, type, now + 20000, work)
        // A transfer that has already been accepted takes priority over a search reply.
        if (type == "F") {
            if (pending.put(peer, req) == null) server.send(3, str(peer))
        } else if (pending.putIfAbsent(peer, req) == null) server.send(3, str(peer))
    }

    private fun searchReply(b: ByteBuffer) {
        if (shared.isEmpty()) return
        val peer = b.text()
        val token = b.int
        val terms = b.text().lowercase().split(' ').filter { it.isNotBlank() }
        if (peer == user || terms.none { it.length >= 2 && !it.startsWith("-") }) return
        val snapshot = shared
        val matches = snapshot.filterKeys { name ->
            terms.all { if (it.startsWith("-")) !name.contains(it.drop(1), true) else name.contains(it.trimStart('*'), true) }
        }.entries.take(50)
        if (matches.isEmpty()) return
        request(peer, "P") { socket ->
            if (shared === snapshot) socket.send(9, compress {
                write(str(user)); write(int(token)); write(int(matches.size))
                matches.forEach { write(entry(it.key, it.value.size)) }
                write(1); write(int(0)); write(int(0)); write(int(0)); write(int(0))
            })
        }
    }

    private fun serve(socket: Socket, peer: String, path: String) {
        val source = shared[path]
        if (source == null) {
            socket.send(50, str(path) + str("File not shared."))
            return
        }
        val id = SecureRandom().nextInt(Int.MAX_VALUE) + 1
        socket.send(40, int(1) + int(id) + str(path) + longBytes(source.size))
        socket.soTimeout = 15000
        val input = socket.getInputStream()
        var response = input.frame()
        while (response.first == 51) {
            if (response.second.text() == path) socket.send(44, str(path) + int(1))
            response = input.frame()
        }
        val (code, reply) = response
        if (code != 41 || reply.int != id || reply.get().toInt() != 1) return
        request(peer, "F") { data ->
            uploadSockets.add(data)
            try {
                if (shared[path] !== source) return@request
                data.soTimeout = 20000
                data.getOutputStream().write(int(id))
                val start = java.lang.Long.reverseBytes(DataInputStream(data.getInputStream()).readLong())
                require(start in 0..source.size)
                source.open().use { input ->
                    var skipped = 0L
                    while (skipped < start) {
                        val n = input.skip(start - skipped)
                        if (n > 0) skipped += n else { check(input.read() >= 0); skipped++ }
                    }
                    var left = source.size - start
                    val buffer = ByteArray(65536)
                    while (left > 0 && shared[path] === source) {
                        val n = input.read(buffer, 0, minOf(left, 65536L).toInt())
                        if (n < 0) break
                        data.getOutputStream().write(buffer, 0, n)
                        left -= n
                    }
                }
            } finally { uploadSockets.remove(data) }
        }
    }

    @Synchronized
    fun login() {
        if (connected) return
        require(user.isNotBlank() && password.isNotBlank()) { "Configura tu cuenta de Soulseek" }
        server.connect(endpoint ?: InetSocketAddress("server.slsknet.org", 2242), 7000)
        server.soTimeout = 8000
        val digest = MessageDigest.getInstance("MD5").digest((user + password).toByteArray())
            .joinToString("") { "%02x".format(it) }
        server.send(1, str(user) + str(password) + int(177) + str(digest) + int(1))
        val (code, reply) = server.getInputStream().frame()
        check(code == 1) { "Respuesta de Soulseek inválida" }
        check(reply.get().toInt() == 1) { "Soulseek rechazó el acceso: ${reply.text()}" }
        listener.bind(InetSocketAddress(0))
        server.send(2, int(listener.localPort))
        server.soTimeout = 0
        listen()
    }

    fun search(query: String, limit: Int, waitMs: Long = 8500): List<PeerFile> {
        login()
        searchToken = SecureRandom().nextInt(Int.MAX_VALUE) + 1
        results.clear()
        server.send(26, int(searchToken) + str(query))
        try {
            stopped.get(waitMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) { /* Searches have no end marker. */ }
        return results.values.sortedWith(compareByDescending<PeerFile> { it.path.endsWith(".flac", true) }
            .thenByDescending { it.bitrate }).take(limit)
    }

    @JvmOverloads
    fun download(file: PeerFile, dest: OutputStream, report: (Long, Long) -> Unit, offset: Long = 0) {
        require(offset in 0 until file.size)
        login()
        val job = Transfer(file, dest, offset, report)
        check(transfer == null)
        transfer = job
        reverseToken = SecureRandom().nextInt(Int.MAX_VALUE) + 1
        try {
            server.send(3, str(file.user))
            try {
                job.done.get(120, TimeUnit.SECONDS)
            } catch (_: TimeoutException) {
                if (!job.receiving.get()) throw IOException("El usuario no inició la descarga en dos minutos")
                job.done.get()
            }
        } catch (e: ExecutionException) {
            throw IOException(e.cause?.message ?: "Falló la transferencia", e.cause)
        } finally {
            transfer = null
            job.control?.close()
            job.data?.close()
            synchronized(job) { /* wait for any in-flight output write */ }
        }
    }

    private fun launch(socket: Socket, work: (Socket) -> Unit) {
        sockets.add(socket)
        try {
            workers.execute {
                try {
                    socket.use { work(it) }
                } catch (_: Exception) {
                    // An unrelated peer can close, time out or return a malformed frame.
                } finally { sockets.remove(socket) }
            }
        } catch (_: RejectedExecutionException) {
            sockets.remove(socket)
            socket.close()
        }
    }

    private fun listen() {
        thread(isDaemon = true, name = "slsk-accept") {
            try {
                while (!listener.isClosed) launch(listener.accept()) { socket ->
                    socket.soTimeout = 6000
                    val (code, data) = socket.getInputStream().frame(true)
                    if (code == 0) {
                        val id = data.int
                        val req = indirect.remove(id)
                        if (req != null && req.expires >= System.currentTimeMillis()) req.work(socket)
                        else if (transfer != null && id == reverseToken) queue(socket)
                    } else if (code == 1) {
                        val peer = data.text()
                        val type = data.text()
                        handle(socket, peer, type)
                    }
                }
            } catch (_: IOException) { /* closed by the session */ }
        }
        thread(isDaemon = true, name = "slsk-server") {
            try {
                val input = server.getInputStream()
                while (!server.isClosed) {
                    val (code, b) = input.frame()
                    if (code == 41) error("Sesión de Soulseek iniciada en otro dispositivo")
                    if (code == 22) {
                        val id = b.int
                        b.int
                        message(b.text(), b.text())
                        server.send(23, int(id))
                        continue
                    }
                    if (code == 26) searchReply(b)
                    if (code == 93 && b.get().toInt() == 3 && b.int == 49) searchReply(b)
                    if (code != 3 && code != 18) continue
                    val peer = b.text()
                    val req = if (code == 3) pending.remove(peer) else null
                    val job = transfer
                    if (code == 3 && req == null && job?.file?.user != peer) continue
                    val type = if (code == 18) b.text() else req?.type ?: "P"
                    if (type != "P" && type != "F") continue
                    val ip = InetAddress.getByAddress(ByteArray(4).also { b.get(it) }.reversedArray())
                    val port = b.int
                    val token = if (code == 18) b.int else 0
                    launch(Socket()) { socket ->
                        try {
                            require(port in 1..65535 && !ip.isAnyLocalAddress)
                            socket.connect(InetSocketAddress(ip, port), 3500)
                        } catch (_: Exception) {
                            if (code == 3) {
                                val id = if (req != null) SecureRandom().nextInt() else reverseToken
                                if (req != null) indirect[id] = req
                                server.send(18, int(id) + str(peer) + str(type))
                            }
                            return@launch
                        }
                        if (code == 3) {
                            socket.soTimeout = 15000
                            socket.send(1, str(user) + str(type) + int(0), true)
                            if (req != null) req.work(socket) else if (job === transfer) queue(socket)
                        } else {
                            socket.send(0, int(token), true)
                            handle(socket, peer, type)
                        }
                    }
                }
            } catch (e: Exception) {
                if (!server.isClosed) {
                    disconnected(e.message ?: "Sesión cerrada")
                    close()
                }
            }
        }
    }

    private fun queue(socket: Socket) {
        val job = transfer ?: return
        job.control = socket
        val file = job.file
        socket.send(43, str(file.path))
        handle(socket, file.user, "P")
    }

    private fun handle(socket: Socket, peer: String, type: String) {
        socket.soTimeout = if (transfer?.file?.user == peer) 120000 else 20000
        val input = socket.getInputStream()
        if (type == "F") {
            val job = transfer ?: return
            val file = job.file
            if (peer != file.user) return
            if (input.number() != job.ticket || !job.receiving.compareAndSet(false, true)) return
            try {
                socket.soTimeout = 30000
                job.data = socket
                socket.getOutputStream().write(longBytes(job.offset))
                var done = job.offset
                val buffer = ByteArray(65536)
                while (done < file.size) {
                    val n = input.read(buffer, 0, minOf(buffer.size.toLong(), file.size - done).toInt())
                    if (n < 0) throw EOFException("Archivo incompleto ($done/${file.size})")
                    synchronized(job) {
                        if (transfer !== job) return
                        job.output.write(buffer, 0, n)
                    }
                    done += n
                    job.progress(done, file.size)
                }
                job.output.flush()
                job.done.complete(Unit)
            } catch (e: Exception) { job.done.completeExceptionally(e) }
            return
        }
        if (type != "P") return
        while (!server.isClosed) {
            val (code, b) = input.frame()
            val job = transfer?.takeIf { it.file.user == peer }
            val file = job?.file
            when {
                code == 4 -> socket.send(5, shareList(shared))
                code == 43 -> serve(socket, peer, b.text())
                code == 9 -> {
                    parse(peer, b)
                    return
                }
                code == 40 && file != null -> {
                    val direction = b.int
                    val token = b.int
                    if (direction != 1 || b.text() != file.path || job.ticket != null) continue
                    if (b.long != file.size) {
                        job.done.completeExceptionally(IOException("El tamaño publicado cambió"))
                        return
                    }
                    job.ticket = token
                    socket.send(41, int(token) + byteArrayOf(1))
                }
                (code == 50 || code == 46) && file != null && b.text() == file.path -> {
                    job.done.completeExceptionally(IOException("El usuario rechazó la transferencia"))
                    return
                }
            }
        }
    }

    private fun parse(peer: String, compressed: ByteBuffer) {
        val raw = ByteArrayOutputStream()
        InflaterInputStream(ByteArrayInputStream(compressed.array(), compressed.position(), compressed.remaining())).use { zin ->
            val buf = ByteArray(16384)
            while (true) {
                val n = zin.read(buf)
                if (n == -1) break
                require(raw.size() + n <= 8_388_608)
                raw.write(buf, 0, n)
            }
        }
        val b = ByteBuffer.wrap(raw.toByteArray()).order(LITTLE_ENDIAN)
        if (b.text() != peer || b.int != searchToken) return
        repeat(b.int.coerceIn(0, 1000)) {
            b.get()
            val path = b.text()
            val size = b.long
            b.text()
            var rate = 0
            var duration = 0
            val count = b.int
            require(count in 0..64)
            repeat(count) {
                val key = b.int
                val value = b.int
                if (key == 0) rate = value
                if (key == 1) duration = value
            }
            if (size > 0 && path.substringAfterLast('.').lowercase() in formats && results.size < 200) {
                results[peer to path] = PeerFile(peer, path, size, rate, duration)
            }
        }
    }

    override fun close() {
        stopped.completeExceptionally(IOException("Sesión cerrada"))
        transfer?.done?.completeExceptionally(IOException("Sesión cerrada"))
        server.close()
        listener.close()
        workers.shutdownNow()
        sockets.forEach { runCatching { it.close() } }
        workers.awaitTermination(2, TimeUnit.SECONDS)
    }

    companion object {
        val formats = setOf("flac", "mp3", "m4a", "ogg", "opus", "wav", "aac", "alac")
    }
}

internal class SharedAudio(val size: Long, val open: () -> InputStream)
private fun longBytes(value: Long) = ByteBuffer.allocate(8).order(LITTLE_ENDIAN).putLong(value).array()
private fun entry(name: String, size: Long) = byteArrayOf(1) + str(name) + longBytes(size) + str("") + int(0)
private fun compress(writeData: OutputStream.() -> Unit): ByteArray {
    val bytes = ByteArrayOutputStream()
    java.util.zip.DeflaterOutputStream(bytes).use { it.writeData() }
    return bytes.toByteArray()
}
private fun shareList(files: Map<String, SharedAudio>) = compress {
    val groups = files.entries.groupBy { it.key.substringBeforeLast('\\') }
    write(int(groups.size))
    for ((name, items) in groups) {
        write(str(name)); write(int(items.size))
        items.forEach { write(entry(it.key.substringAfterLast('\\'), it.value.size)) }
    }
    write(int(0)); write(int(0))
}
