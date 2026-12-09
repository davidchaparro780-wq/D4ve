package com.auraplayer.data.repository

import android.content.Context
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.Inflater

/**
 * Repositorio dual de Soulseek para DaVE Player:
 * 1. Modo Directo P2P (protocolo binario TCP contra server.slsknet.org:2242, cero servidores externos).
 * 2. Modo API REST de slskd (para usuarios con servidor slskd propio en PC/NAS/Docker/Termux).
 */
class SoulseekRepository(private val context: Context? = null) {

    companion object {
        private const val TAG = "SoulseekRepo"
        private const val SLSK_SERVER_HOST = "server.slsknet.org"
        private const val SLSK_SERVER_PORT = 2242
        private const val CLIENT_VERSION = 160
        private const val MINOR_VERSION = 1

        // Server message codes
        private const val MSG_LOGIN = 1
        private const val MSG_SET_WAIT_PORT = 2
        private const val MSG_GET_PEER_ADDRESS = 3
        private const val MSG_CONNECT_TO_PEER = 18
        private const val MSG_FILE_SEARCH = 26
        private const val MSG_HAVE_NO_PARENTS = 71

        // Peer init / message codes
        private const val PEER_PIERCE_FIREWALL = 0
        private const val PEER_INIT = 1
        private const val PEER_SEARCH_RESPONSE = 9
        private const val PEER_TRANSFER_REQUEST = 40
        private const val PEER_TRANSFER_RESPONSE = 41
        private const val PEER_QUEUE_UPLOAD = 43

        private val AUDIO_EXTENSIONS = setOf("flac", "mp3", "m4a", "ogg", "opus", "wav", "aac", "alac")
        private val tokenCounter = AtomicInteger(1000)

        @Volatile
        private var INSTANCE: SoulseekRepository? = null

        fun getInstance(context: Context? = null): SoulseekRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SoulseekRepository(context?.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private fun settings(): SettingsManager? {
        return context?.let { SettingsManager.getInstance(it) } ?: SettingsManager.instance
    }

    suspend fun search(query: String, limit: Int = 25): List<OnlineTrack> = withContext(Dispatchers.IO) {
        val cfg = settings()
        if (cfg != null && !cfg.soulseekEnabled) return@withContext emptyList()
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()

        val useSlskd = cfg?.soulseekMode == "slskd" && cfg.slskdUrl.isNotBlank()
        return@withContext if (useSlskd) {
            searchViaSlskd(trimmed, cfg!!.slskdUrl, cfg.slskdApiKey, limit)
        } else {
            val user = cfg?.soulseekUsername ?: "dave_slsk_${(10000..99999).random()}"
            val pass = cfg?.soulseekPassword ?: "dave_${(100000..999999).random()}"
            searchViaDirectP2P(trimmed, user, pass, limit)
        }
    }

    suspend fun testConnection(
        mode: String,
        username: String,
        password: String,
        slskdUrl: String,
        slskdApiKey: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (mode == "slskd") {
            if (slskdUrl.isBlank()) return@withContext false to "Ingresa la URL del servidor slskd"
            return@withContext try {
                val base = slskdUrl.trim().trimEnd('/')
                val conn = (URL("$base/api/v0/session").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    requestMethod = "GET"
                    if (slskdApiKey.isNotBlank()) {
                        setRequestProperty("X-API-Key", slskdApiKey.trim())
                    }
                }
                if (conn.responseCode in 200..299) {
                    true to "Conectado a slskd correctamente"
                } else {
                    false to "Error HTTP ${conn.responseCode} al conectar con slskd"
                }
            } catch (t: Throwable) {
                false to "No se pudo conectar a slskd: ${t.localizedMessage ?: "Error de red"}"
            }
        } else {
            return@withContext try {
                val socket = Socket()
                socket.connect(InetSocketAddress(SLSK_SERVER_HOST, SLSK_SERVER_PORT), 6000)
                socket.soTimeout = 6000
                socket.use { sock ->
                    val out = sock.getOutputStream()
                    val inp = DataInputStream(sock.getInputStream())
                    sendLogin(out, username.ifBlank { "dave_test_${(1000..9999).random()}" }, password.ifBlank { "dave1234" })
                    val frame = readServerFrame(inp)
                    if (frame != null && frame.first == MSG_LOGIN) {
                        val bb = ByteBuffer.wrap(frame.second).order(ByteOrder.LITTLE_ENDIAN)
                        val success = bb.get().toInt() != 0
                        if (success) {
                            true to "Conectado a Soulseek P2P ($SLSK_SERVER_HOST)"
                        } else {
                            val reason = readString(bb)
                            false to "Login rechazado: $reason"
                        }
                    } else {
                        false to "Respuesta inválida del servidor Soulseek"
                    }
                }
            } catch (t: Throwable) {
                false to "Error de red Soulseek: ${t.localizedMessage ?: "Timeout"}"
            }
        }
    }

    // =========================================================================
    // 1. DIRECT P2P PROTOCOL CLIENT (server.slsknet.org:2242)
    // =========================================================================

    private fun searchViaDirectP2P(
        query: String,
        username: String,
        password: String,
        limit: Int
    ): List<OnlineTrack> {
        val results = CopyOnWriteArrayList<OnlineTrack>()
        val seenPeers = ConcurrentHashMap.newKeySet<String>()
        var serverListener: ServerSocket? = null
        var serverSock: Socket? = null

        try {
            serverListener = ServerSocket(0)
            serverListener.soTimeout = 500
            val listenPort = serverListener.localPort

            serverSock = Socket()
            serverSock.connect(InetSocketAddress(SLSK_SERVER_HOST, SLSK_SERVER_PORT), 5500)
            serverSock.soTimeout = 500
            val out = serverSock.getOutputStream()
            val inp = DataInputStream(serverSock.getInputStream())

            sendLogin(out, username, password)
            // Read login reply (wait up to 4s)
            var loggedIn = false
            val loginDeadline = System.currentTimeMillis() + 4000
            while (System.currentTimeMillis() < loginDeadline) {
                val frame = try { readServerFrame(inp) } catch (_: Throwable) { null }
                if (frame != null && frame.first == MSG_LOGIN) {
                    val bb = ByteBuffer.wrap(frame.second).order(ByteOrder.LITTLE_ENDIAN)
                    loggedIn = bb.get().toInt() != 0
                    break
                }
            }
            if (!loggedIn) {
                AppLog.w(TAG, "Login P2P falló para usuario $username")
                return emptyList()
            }

            // Announce listening port + request distributed search parents
            sendIntMessage(out, MSG_SET_WAIT_PORT, listenPort)
            sendBoolMessage(out, MSG_HAVE_NO_PARENTS, true)

            val searchToken = tokenCounter.incrementAndGet()
            sendFileSearch(out, searchToken, query)

            // Accept incoming PierceFirewall connections in background while listening for ConnectToPeer
            val searchDeadline = System.currentTimeMillis() + 6500
            val workerThreads = CopyOnWriteArrayList<Thread>()

            val acceptThread = Thread {
                while (System.currentTimeMillis() < searchDeadline && results.size < limit * 2) {
                    try {
                        val peerSock = serverListener.accept()
                        val t = Thread {
                            handleIncomingPeerForSearch(peerSock, searchToken, results, limit)
                        }
                        t.isDaemon = true
                        t.start()
                        workerThreads.add(t)
                    } catch (_: Throwable) {
                        // soTimeout tick
                    }
                }
            }.apply { isDaemon = true; start() }

            while (System.currentTimeMillis() < searchDeadline && results.size < limit * 2) {
                val frame = try { readServerFrame(inp) } catch (_: Throwable) { null } ?: continue
                if (frame.first == MSG_CONNECT_TO_PEER) {
                    val bb = ByteBuffer.wrap(frame.second).order(ByteOrder.LITTLE_ENDIAN)
                    val peerUser = readString(bb)
                    val connType = readString(bb)
                    val ipBytes = ByteArray(4).also { bb.get(it) }
                    val peerIp = "${ipBytes[3].toInt() and 0xFF}.${ipBytes[2].toInt() and 0xFF}.${ipBytes[1].toInt() and 0xFF}.${ipBytes[0].toInt() and 0xFF}"
                    val peerPort = bb.int
                    val peerToken = bb.int
                    if (connType == "P" && peerPort in 1..65535 && seenPeers.add("$peerUser:$peerToken")) {
                        val t = Thread {
                            connectOutboundPeerForSearch(
                                peerIp = peerIp,
                                peerPort = peerPort,
                                peerToken = peerToken,
                                expectedSearchToken = searchToken,
                                results = results,
                                limit = limit
                            )
                        }
                        t.isDaemon = true
                        t.start()
                        workerThreads.add(t)
                    }
                }
            }

            try { acceptThread.join(300) } catch (_: Throwable) {}
            workerThreads.forEach { try { it.join(150) } catch (_: Throwable) {} }
        } catch (t: Throwable) {
            AppLog.w(TAG, "Error en búsqueda Soulseek P2P: ${t.message}")
        } finally {
            try { serverListener?.close() } catch (_: Throwable) {}
            try { serverSock?.close() } catch (_: Throwable) {}
        }

        return results
            .distinctBy { "${it.title.lowercase()}_${it.artist.lowercase()}_${it.format}" }
            .sortedWith(
                compareByDescending<OnlineTrack> { it.format == "FLAC" }
                    .thenByDescending { it.bitrateKbps }
            )
            .take(limit)
    }

    private fun handleIncomingPeerForSearch(
        peerSock: Socket,
        expectedToken: Int,
        results: CopyOnWriteArrayList<OnlineTrack>,
        limit: Int
    ) {
        try {
            peerSock.soTimeout = 3500
            peerSock.use { sock ->
                val inp = DataInputStream(sock.getInputStream())
                val initFrame = readPeerInitFrame(inp) ?: return
                val code = initFrame.first
                if (code == PEER_PIERCE_FIREWALL || code == PEER_INIT) {
                    // Read next peer message (SearchResponse = 9, 4-byte int code)
                    val msgFrame = readServerFrame(inp) ?: return
                    if (msgFrame.first == PEER_SEARCH_RESPONSE) {
                        parseSearchResponse(msgFrame.second, expectedToken, results, limit)
                    }
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun connectOutboundPeerForSearch(
        peerIp: String,
        peerPort: Int,
        peerToken: Int,
        expectedSearchToken: Int,
        results: CopyOnWriteArrayList<OnlineTrack>,
        limit: Int
    ) {
        try {
            val sock = Socket()
            sock.connect(InetSocketAddress(peerIp, peerPort), 2500)
            sock.soTimeout = 3500
            sock.use { s ->
                val out = s.getOutputStream()
                val inp = DataInputStream(s.getInputStream())
                // Send PierceFirewall(token) on outbound reversed connection
                val buf = ByteBuffer.allocate(9).order(ByteOrder.LITTLE_ENDIAN)
                buf.putInt(5)
                buf.put(PEER_PIERCE_FIREWALL.toByte())
                buf.putInt(peerToken)
                out.write(buf.array())
                out.flush()

                val msgFrame = readServerFrame(inp) ?: return
                if (msgFrame.first == PEER_SEARCH_RESPONSE) {
                    parseSearchResponse(msgFrame.second, expectedSearchToken, results, limit)
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun parseSearchResponse(
        compressedBytes: ByteArray,
        expectedToken: Int,
        results: CopyOnWriteArrayList<OnlineTrack>,
        limit: Int
    ) {
        if (results.size >= limit * 2) return
        val raw = try { zlibDecompress(compressedBytes) } catch (_: Throwable) { return }
        val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)

        val peerUser = readString(bb)
        val token = bb.int
        if (token != expectedToken) return

        val fileCount = bb.int.coerceIn(0, 200)
        val parsed = mutableListOf<OnlineTrack>()
        for (i in 0 until fileCount) {
            if (bb.remaining() < 10) break
            bb.get() // code byte (1)
            val fullPath = readString(bb)
            val fileSize = bb.long
            val extRaw = readString(bb).lowercase().ifBlank {
                fullPath.substringAfterLast('.', "").lowercase()
            }
            val attrCount = bb.int.coerceIn(0, 16)
            var bitrate = 0
            var durationSec = 0
            for (a in 0 until attrCount) {
                if (bb.remaining() < 8) break
                val attrCode = bb.int
                val attrVal = bb.int
                when (attrCode) {
                    0 -> bitrate = attrVal
                    1 -> durationSec = attrVal
                }
            }

            if (extRaw !in AUDIO_EXTENSIONS || fileSize < 100_000L) continue
            val (artist, title, album) = parseTrackMetadataFromPath(fullPath, peerUser)
            val format = extRaw.uppercase()
            val effectiveBitrate = if (bitrate > 0) bitrate else if (format == "FLAC") 1411 else 320
            val encodedUser = URLEncoder.encode(peerUser, "UTF-8")
            val encodedPath = URLEncoder.encode(fullPath, "UTF-8")
            val id = "slsk_${peerUser.hashCode()}_${fullPath.hashCode()}"

            parsed.add(
                OnlineTrack(
                    id = id,
                    title = title,
                    artist = artist,
                    album = album,
                    durationSec = durationSec,
                    audioUrl = "slsk://$encodedUser/$encodedPath",
                    coverUrl = "",
                    format = format,
                    bitrateKbps = effectiveBitrate,
                    license = "P2P ($peerUser)",
                    source = "Soulseek",
                    isDownloadable = true
                )
            )
        }

        // Read trailing slotFree, avgSpeed, queueLength safely
        val slotFree = if (bb.remaining() >= 1) bb.get().toInt() != 0 else true
        if (slotFree) {
            results.addAll(0, parsed.take(6))
        } else {
            results.addAll(parsed.take(4))
        }
    }

    /**
     * Descarga un archivo desde Soulseek (ya sea vía P2P directo `slsk://` o servidor `slskd://`)
     * escribiendo directamente al [outputStream] con reporte de progreso.
     */
    suspend fun downloadTrackToStream(
        audioUrl: String,
        outputStream: OutputStream,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        return@withContext when {
            audioUrl.startsWith("slskd://") -> downloadViaSlskd(audioUrl, outputStream, onProgress)
            audioUrl.startsWith("slsk://") -> downloadViaDirectP2P(audioUrl, outputStream, onProgress)
            else -> false
        }
    }

    private fun downloadViaDirectP2P(
        audioUrl: String,
        outputStream: OutputStream,
        onProgress: (Long, Long) -> Unit
    ): Boolean {
        val stripped = audioUrl.removePrefix("slsk://")
        val slashIdx = stripped.indexOf('/')
        if (slashIdx <= 0) return false
        val peerUser = URLDecoder.decode(stripped.substring(0, slashIdx), "UTF-8")
        val remotePath = URLDecoder.decode(stripped.substring(slashIdx + 1), "UTF-8")

        val cfg = settings()
        val username = cfg?.soulseekUsername ?: "dave_slsk_${(10000..99999).random()}"
        val password = cfg?.soulseekPassword ?: "dave_${(100000..999999).random()}"

        var serverListener: ServerSocket? = null
        var serverSock: Socket? = null
        try {
            serverListener = ServerSocket(0)
            serverListener.soTimeout = 500
            val listenPort = serverListener.localPort

            serverSock = Socket()
            serverSock.connect(InetSocketAddress(SLSK_SERVER_HOST, SLSK_SERVER_PORT), 6000)
            serverSock.soTimeout = 500
            val sOut = serverSock.getOutputStream()
            val sInp = DataInputStream(serverSock.getInputStream())

            sendLogin(sOut, username, password)
            var loggedIn = false
            val loginDeadline = System.currentTimeMillis() + 4000
            while (System.currentTimeMillis() < loginDeadline) {
                val frame = try { readServerFrame(sInp) } catch (_: Throwable) { null }
                if (frame != null && frame.first == MSG_LOGIN) {
                    val bb = ByteBuffer.wrap(frame.second).order(ByteOrder.LITTLE_ENDIAN)
                    loggedIn = bb.get().toInt() != 0
                    break
                }
            }
            if (!loggedIn) return false

            sendIntMessage(sOut, MSG_SET_WAIT_PORT, listenPort)

            // Request peer IP:port
            sendStringMessage(sOut, MSG_GET_PEER_ADDRESS, peerUser)
            var peerIp: String? = null
            var peerPort = 0
            val addrDeadline = System.currentTimeMillis() + 4000
            while (System.currentTimeMillis() < addrDeadline) {
                val frame = try { readServerFrame(sInp) } catch (_: Throwable) { null } ?: continue
                if (frame.first == MSG_GET_PEER_ADDRESS) {
                    val bb = ByteBuffer.wrap(frame.second).order(ByteOrder.LITTLE_ENDIAN)
                    val u = readString(bb)
                    if (u == peerUser) {
                        val ipBytes = ByteArray(4).also { bb.get(it) }
                        peerIp = "${ipBytes[3].toInt() and 0xFF}.${ipBytes[2].toInt() and 0xFF}.${ipBytes[1].toInt() and 0xFF}.${ipBytes[0].toInt() and 0xFF}"
                        peerPort = bb.int
                        break
                    }
                }
            }

            if (peerIp.isNullOrBlank() || peerPort !in 1..65535) return false

            val transferToken = tokenCounter.incrementAndGet()
            val peerSock = Socket()
            peerSock.connect(InetSocketAddress(peerIp, peerPort), 5000)
            peerSock.soTimeout = 15000
            peerSock.use { pSock ->
                val pOut = pSock.getOutputStream()
                val pInp = DataInputStream(pSock.getInputStream())

                // PeerInit ("P")
                sendPeerInit(pOut, username, "P", 0)
                // QueueUpload(remotePath) + TransferRequest(direction=0, token, remotePath)
                sendPeerQueueUpload(pOut, remotePath)
                sendPeerTransferRequest(pOut, transferToken, remotePath)

                // Wait for peer response or incoming "F" socket on listener
                var remoteTransferToken = transferToken
                var fileSize = -1L
                val waitDeadline = System.currentTimeMillis() + 18000
                var fileSocket: Socket? = null

                while (System.currentTimeMillis() < waitDeadline && fileSocket == null) {
                    // Check if peer sent TransferRequest(direction=1) or TransferResponse
                    if (pSock.getInputStream().available() > 0) {
                        val frame = try { readServerFrame(pInp) } catch (_: Throwable) { null }
                        if (frame != null) {
                            val bb = ByteBuffer.wrap(frame.second).order(ByteOrder.LITTLE_ENDIAN)
                            when (frame.first) {
                                PEER_TRANSFER_REQUEST -> {
                                    val dir = bb.int
                                    val tok = bb.int
                                    readString(bb) // filename
                                    if (dir == 1) {
                                        fileSize = bb.long
                                        remoteTransferToken = tok
                                        // Reply TransferResponse(tok, allowed=1)
                                        sendPeerTransferResponse(pOut, tok, true)
                                    }
                                }
                                PEER_TRANSFER_RESPONSE -> {
                                    val tok = bb.int
                                    val allowed = bb.get().toInt() != 0
                                    if (!allowed) return false
                                    if (bb.remaining() >= 8) {
                                        fileSize = bb.long
                                    }
                                    remoteTransferToken = tok
                                }
                            }
                        }
                    }

                    // Check incoming "F" connection on serverListener
                    try {
                        val incoming = serverListener.accept()
                        fileSocket = incoming
                    } catch (_: Throwable) {
                    }
                }

                // If peer didn't connect to us, try opening outbound "F" socket
                if (fileSocket == null) {
                    fileSocket = Socket().apply {
                        connect(InetSocketAddress(peerIp, peerPort), 5000)
                        soTimeout = 15000
                    }
                    sendPeerInit(fileSocket.getOutputStream(), username, "F", remoteTransferToken)
                }

                fileSocket.use { fSock ->
                    fSock.soTimeout = 15000
                    val fOut = fSock.getOutputStream()
                    val fInp = fSock.getInputStream()
                    // Send 4-byte token + 8-byte starting offset (0L)
                    val req = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
                    req.putInt(remoteTransferToken)
                    req.putLong(0L)
                    fOut.write(req.array())
                    fOut.flush()

                    val buffer = ByteArray(16384)
                    var totalRead = 0L
                    while (true) {
                        val n = fInp.read(buffer)
                        if (n <= 0) break
                        outputStream.write(buffer, 0, n)
                        totalRead += n
                        onProgress(totalRead, fileSize)
                        if (fileSize > 0 && totalRead >= fileSize) break
                    }
                    outputStream.flush()
                    return totalRead > 32_768L
                }
            }
        } catch (t: Throwable) {
            AppLog.w(TAG, "Error en descarga Soulseek P2P: ${t.message}")
            return false
        } finally {
            try { serverListener?.close() } catch (_: Throwable) {}
            try { serverSock?.close() } catch (_: Throwable) {}
        }
    }

    // =========================================================================
    // 2. SLSKD REST API CLIENT
    // =========================================================================

    private fun searchViaSlskd(
        query: String,
        baseUrl: String,
        apiKey: String,
        limit: Int
    ): List<OnlineTrack> {
        val list = mutableListOf<OnlineTrack>()
        val cleanBase = baseUrl.trim().trimEnd('/')
        try {
            val searchId = UUID.randomUUID().toString()
            val bodyJson = JSONObject().apply {
                put("id", searchId)
                put("searchText", query)
                put("searchTimeout", 5000)
                put("filterResponses", true)
                put("maximumPeerQueueLength", 50)
                put("minimumPeerUploadSpeed", 0)
            }
            val postConn = (URL("$cleanBase/api/v0/searches").openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (apiKey.isNotBlank()) setRequestProperty("X-API-Key", apiKey)
            }
            postConn.outputStream.use { it.write(bodyJson.toString().toByteArray(Charsets.UTF_8)) }
            if (postConn.responseCode !in 200..299) {
                AppLog.w(TAG, "slskd POST /searches devolvió ${postConn.responseCode}")
                return list
            }

            // Poll responses up to ~4.5s
            var responsesArr: JSONArray? = null
            for (attempt in 0 until 6) {
                Thread.sleep(750)
                val getConn = (URL("$cleanBase/api/v0/searches/$searchId?includeResponses=true").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 3500
                    requestMethod = "GET"
                    if (apiKey.isNotBlank()) setRequestProperty("X-API-Key", apiKey)
                }
                if (getConn.responseCode in 200..299) {
                    val obj = JSONObject(getConn.inputStream.bufferedReader().use { it.readText() })
                    val arr = obj.optJSONArray("responses")
                    if (arr != null && arr.length() > 0) {
                        responsesArr = arr
                        if (obj.optBoolean("isComplete", false) || arr.length() >= 8) break
                    }
                }
            }

            val responses = responsesArr ?: return list
            for (i in 0 until responses.length()) {
                val resp = responses.getJSONObject(i)
                val peerUser = resp.optString("username", "peer")
                val files = resp.optJSONArray("files") ?: continue
                for (f in 0 until files.length()) {
                    val fileObj = files.getJSONObject(f)
                    val filename = fileObj.optString("filename", "")
                    val size = fileObj.optLong("size", 0L)
                    val ext = filename.substringAfterLast('.', "").lowercase()
                    if (ext !in AUDIO_EXTENSIONS || size < 100_000L) continue

                    val bitrate = fileObj.optInt("bitRate", if (ext == "flac") 1411 else 320)
                    val duration = fileObj.optInt("length", 0)
                    val (artist, title, album) = parseTrackMetadataFromPath(filename, peerUser)
                    val encodedUser = URLEncoder.encode(peerUser, "UTF-8")
                    val encodedPath = URLEncoder.encode(filename, "UTF-8")
                    val id = "slskd_${peerUser.hashCode()}_${filename.hashCode()}"

                    list.add(
                        OnlineTrack(
                            id = id,
                            title = title,
                            artist = artist,
                            album = album,
                            durationSec = duration,
                            audioUrl = "slskd://$encodedUser/$encodedPath",
                            coverUrl = "",
                            format = ext.uppercase(),
                            bitrateKbps = bitrate,
                            license = "slskd ($peerUser)",
                            source = "Soulseek",
                            isDownloadable = true
                        )
                    )
                    if (list.size >= limit * 2) break
                }
                if (list.size >= limit * 2) break
            }
        } catch (t: Throwable) {
            AppLog.w(TAG, "Error consultando slskd REST API: ${t.message}")
        }
        return list
            .distinctBy { "${it.title.lowercase()}_${it.artist.lowercase()}_${it.format}" }
            .sortedWith(compareByDescending<OnlineTrack> { it.format == "FLAC" }.thenByDescending { it.bitrateKbps })
            .take(limit)
    }

    private fun downloadViaSlskd(
        audioUrl: String,
        outputStream: OutputStream,
        onProgress: (Long, Long) -> Unit
    ): Boolean {
        val cfg = settings() ?: return false
        val cleanBase = cfg.slskdUrl.trim().trimEnd('/')
        val apiKey = cfg.slskdApiKey
        if (cleanBase.isBlank()) return false

        val stripped = audioUrl.removePrefix("slskd://")
        val slashIdx = stripped.indexOf('/')
        if (slashIdx <= 0) return false
        val peerUser = URLDecoder.decode(stripped.substring(0, slashIdx), "UTF-8")
        val remotePath = URLDecoder.decode(stripped.substring(slashIdx + 1), "UTF-8")

        return try {
            val payload = JSONArray().apply {
                put(JSONObject().apply {
                    put("filename", remotePath)
                    put("size", 0)
                })
            }
            val encodedUser = URLEncoder.encode(peerUser, "UTF-8")
            val enqueueConn = (URL("$cleanBase/api/v0/transfers/downloads/$encodedUser").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (apiKey.isNotBlank()) setRequestProperty("X-API-Key", apiKey)
            }
            enqueueConn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            if (enqueueConn.responseCode !in 200..299) return false

            // Poll transfer status in slskd until completed
            var completedFilePath: String? = null
            var totalBytes = -1L
            for (i in 0 until 60) {
                Thread.sleep(1500)
                val statusConn = (URL("$cleanBase/api/v0/transfers/downloads/$encodedUser").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                    requestMethod = "GET"
                    if (apiKey.isNotBlank()) setRequestProperty("X-API-Key", apiKey)
                }
                if (statusConn.responseCode !in 200..299) continue
                val userObj = JSONObject(statusConn.inputStream.bufferedReader().use { it.readText() })
                val dirs = userObj.optJSONArray("directories") ?: continue
                for (d in 0 until dirs.length()) {
                    val dirObj = dirs.getJSONObject(d)
                    val files = dirObj.optJSONArray("files") ?: continue
                    for (f in 0 until files.length()) {
                        val fObj = files.getJSONObject(f)
                        if (fObj.optString("filename") == remotePath) {
                            val state = fObj.optString("state", "")
                            totalBytes = fObj.optLong("size", -1L)
                            val transferred = fObj.optLong("bytesTransferred", 0L)
                            if (totalBytes > 0) onProgress(transferred / 2, totalBytes)
                            if (state.contains("Succeeded", ignoreCase = true)) {
                                completedFilePath = remotePath
                                break
                            }
                            if (state.contains("Errored", ignoreCase = true) || state.contains("Rejected", ignoreCase = true)) {
                                return false
                            }
                        }
                    }
                    if (completedFilePath != null) break
                }
                if (completedFilePath != null) break
            }

            if (completedFilePath == null) return false

            // Fetch downloaded bytes from slskd files endpoint
            val relName = remotePath.replace("\\", "/").substringAfterLast('/')
            val encodedFile = URLEncoder.encode(relName, "UTF-8")
            val dlConn = (URL("$cleanBase/api/v0/files/downloads/$encodedFile").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 20000
                requestMethod = "GET"
                if (apiKey.isNotBlank()) setRequestProperty("X-API-Key", apiKey)
            }
            if (dlConn.responseCode !in 200..299) return false
            val len = dlConn.contentLengthLong
            val buf = ByteArray(16384)
            var copied = 0L
            dlConn.inputStream.use { inp ->
                while (true) {
                    val n = inp.read(buf)
                    if (n <= 0) break
                    outputStream.write(buf, 0, n)
                    copied += n
                    onProgress(copied, len)
                }
            }
            outputStream.flush()
            copied > 32_768L
        } catch (t: Throwable) {
            AppLog.w(TAG, "Error descargando desde slskd: ${t.message}")
            false
        }
    }

    // =========================================================================
    // BINARY HELPERS
    // =========================================================================

    private fun parseTrackMetadataFromPath(fullPath: String, fallbackArtist: String): Triple<String, String, String> {
        val normalized = fullPath.replace("\\", "/")
        val fileName = normalized.substringAfterLast('/').substringBeforeLast('.')
        val parentFolder = normalized.substringBeforeLast('/', "").substringAfterLast('/', "Soulseek")
        val cleaned = fileName.replace(Regex("^\\d{1,2}[.\\-\\s]+"), "").trim()
        return if (cleaned.contains(" - ")) {
            val parts = cleaned.split(" - ", limit = 2)
            Triple(parts[0].trim().ifBlank { fallbackArtist }, parts[1].trim().ifBlank { cleaned }, parentFolder)
        } else {
            val artistGuess = normalized.split('/').let { segs ->
                if (segs.size >= 3) segs[segs.size - 3].ifBlank { fallbackArtist } else fallbackArtist
            }
            Triple(artistGuess, cleaned.ifBlank { fileName }, parentFolder)
        }
    }

    private fun sendLogin(out: OutputStream, username: String, password: String) {
        val md5 = md5Hex(username + password)
        val uBytes = username.toByteArray(Charsets.UTF_8)
        val pBytes = password.toByteArray(Charsets.UTF_8)
        val mBytes = md5.toByteArray(Charsets.UTF_8)
        val payloadLen = 4 + (4 + uBytes.size) + (4 + pBytes.size) + 4 + (4 + mBytes.size) + 4
        val bb = ByteBuffer.allocate(4 + payloadLen).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(payloadLen)
        bb.putInt(MSG_LOGIN)
        writeString(bb, uBytes)
        writeString(bb, pBytes)
        bb.putInt(CLIENT_VERSION)
        writeString(bb, mBytes)
        bb.putInt(MINOR_VERSION)
        out.write(bb.array())
        out.flush()
    }

    private fun sendIntMessage(out: OutputStream, code: Int, value: Int) {
        val bb = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(8)
        bb.putInt(code)
        bb.putInt(value)
        out.write(bb.array())
        out.flush()
    }

    private fun sendBoolMessage(out: OutputStream, code: Int, value: Boolean) {
        val bb = ByteBuffer.allocate(9).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(5)
        bb.putInt(code)
        bb.put(if (value) 1.toByte() else 0.toByte())
        out.write(bb.array())
        out.flush()
    }

    private fun sendStringMessage(out: OutputStream, code: Int, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val payloadLen = 4 + 4 + bytes.size
        val bb = ByteBuffer.allocate(4 + payloadLen).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(payloadLen)
        bb.putInt(code)
        writeString(bb, bytes)
        out.write(bb.array())
        out.flush()
    }

    private fun sendFileSearch(out: OutputStream, token: Int, query: String) {
        val qBytes = query.toByteArray(Charsets.UTF_8)
        val payloadLen = 4 + 4 + 4 + qBytes.size
        val bb = ByteBuffer.allocate(4 + payloadLen).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(payloadLen)
        bb.putInt(MSG_FILE_SEARCH)
        bb.putInt(token)
        writeString(bb, qBytes)
        out.write(bb.array())
        out.flush()
    }

    private fun sendPeerInit(out: OutputStream, username: String, type: String, token: Int) {
        val uBytes = username.toByteArray(Charsets.UTF_8)
        val tBytes = type.toByteArray(Charsets.UTF_8)
        val payloadLen = 1 + (4 + uBytes.size) + (4 + tBytes.size) + 4
        val bb = ByteBuffer.allocate(4 + payloadLen).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(payloadLen)
        bb.put(PEER_INIT.toByte())
        writeString(bb, uBytes)
        writeString(bb, tBytes)
        bb.putInt(token)
        out.write(bb.array())
        out.flush()
    }

    private fun sendPeerQueueUpload(out: OutputStream, filename: String) {
        val fBytes = filename.toByteArray(Charsets.UTF_8)
        val payloadLen = 4 + 4 + fBytes.size
        val bb = ByteBuffer.allocate(4 + payloadLen).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(payloadLen)
        bb.putInt(PEER_QUEUE_UPLOAD)
        writeString(bb, fBytes)
        out.write(bb.array())
        out.flush()
    }

    private fun sendPeerTransferRequest(out: OutputStream, token: Int, filename: String) {
        val fBytes = filename.toByteArray(Charsets.UTF_8)
        val payloadLen = 4 + 4 + 4 + (4 + fBytes.size)
        val bb = ByteBuffer.allocate(4 + payloadLen).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(payloadLen)
        bb.putInt(PEER_TRANSFER_REQUEST)
        bb.putInt(0) // 0 = download from peer
        bb.putInt(token)
        writeString(bb, fBytes)
        out.write(bb.array())
        out.flush()
    }

    private fun sendPeerTransferResponse(out: OutputStream, token: Int, allowed: Boolean) {
        val payloadLen = 4 + 4 + 1
        val bb = ByteBuffer.allocate(4 + payloadLen).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(payloadLen)
        bb.putInt(PEER_TRANSFER_RESPONSE)
        bb.putInt(token)
        bb.put(if (allowed) 1.toByte() else 0.toByte())
        out.write(bb.array())
        out.flush()
    }

    private fun readPeerInitFrame(inp: DataInputStream): Pair<Int, ByteArray>? {
        val lenBytes = ByteArray(4)
        try {
            inp.readFully(lenBytes)
        } catch (_: EOFException) {
            return null
        }
        val len = ByteBuffer.wrap(lenBytes).order(ByteOrder.LITTLE_ENDIAN).int
        if (len < 1 || len > 1024 * 1024) return null
        val payload = ByteArray(len)
        inp.readFully(payload)
        val code = payload[0].toInt() and 0xFF
        val body = payload.copyOfRange(1, len)
        return code to body
    }

    private fun readServerFrame(inp: DataInputStream): Pair<Int, ByteArray>? {
        val lenBytes = ByteArray(4)
        try {
            inp.readFully(lenBytes)
        } catch (_: EOFException) {
            return null
        }
        val len = ByteBuffer.wrap(lenBytes).order(ByteOrder.LITTLE_ENDIAN).int
        if (len < 4 || len > 4 * 1024 * 1024) return null
        val payload = ByteArray(len)
        inp.readFully(payload)
        val bb = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val code = bb.int
        val body = ByteArray(len - 4)
        bb.get(body)
        return code to body
    }

    private fun writeString(bb: ByteBuffer, utf8: ByteArray) {
        bb.putInt(utf8.size)
        bb.put(utf8)
    }

    private fun readString(bb: ByteBuffer): String {
        if (bb.remaining() < 4) return ""
        val len = bb.int
        if (len <= 0 || len > bb.remaining()) return ""
        val bytes = ByteArray(len)
        bb.get(bytes)
        return String(bytes, Charsets.UTF_8)
    }

    private fun zlibDecompress(data: ByteArray): ByteArray {
        val inflater = Inflater()
        inflater.setInput(data)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        try {
            while (!inflater.finished()) {
                val count = inflater.inflate(buf)
                if (count == 0) {
                    if (inflater.needsInput()) break
                } else {
                    out.write(buf, 0, count)
                }
            }
        } finally {
            inflater.end()
        }
        return out.toByteArray()
    }

    private fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
