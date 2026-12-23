package com.auraplayer.service

import android.content.Context
import android.net.ConnectivityManager
import com.auraplayer.data.model.MediaModel
import com.auraplayer.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Collections
import java.util.Locale
import java.util.concurrent.Semaphore

data class ServerController(
    val getCurrentSong: () -> MediaModel?,
    val isPlaying: () -> Boolean,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onPrev: () -> Unit,
    val onPlaySongById: (Long) -> Unit
)

class LocalMusicServer {

    companion object {
        private const val TAG = "LocalMusicServer"
        private const val MAX_FAILED_AUTH_ATTEMPTS = 5
        private const val AUTH_LOCKOUT_MS = 5 * 60 * 1000L
        private const val AUTH_FAILURE_WINDOW_MS = 10 * 60 * 1000L
        private const val MAX_CONCURRENT_CLIENTS = 32
        private const val MAX_REQUEST_LINE_CHARS = 8 * 1024
        private const val MAX_HEADER_COUNT = 64
        private const val MAX_HEADER_TOTAL_CHARS = 16 * 1024
    }

    private data class AuthAttempt(
        var failures: Int = 0,
        var lastFailureAt: Long = 0L,
        var blockedUntil: Long = 0L
    )

    private val authLock = Any()
    private val authAttempts = mutableMapOf<String, AuthAttempt>()
    private val connectionLimit = Semaphore(MAX_CONCURRENT_CLIENTS)
    private val secureRandom = SecureRandom()
    private var serverSocket: ServerSocket? = null
    private var serverScope: CoroutineScope? = null
    private var songList: List<MediaModel> = emptyList()
    private var controller: ServerController? = null
    private var appContext: Context? = null
    val port = 8080

    @Volatile
    var isRunning = false
        private set

    // Código de invocación: se regenera en cada arranque y protege todas las rutas
    // contra control, listado y descarga no autorizada desde la red local
    @Volatile
    var pairingCode: String = "----"
        private set

    fun start(songs: List<MediaModel>, ctrl: ServerController, context: Context? = null) {
        if (isRunning) return
        songList = songs
        controller = ctrl
        appContext = context?.applicationContext
        pairingCode = (1000 + secureRandom.nextInt(9000)).toString()
        synchronized(authLock) { authAttempts.clear() }

        serverScope?.cancel()
        serverScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

        serverScope?.launch {
            try {
                serverSocket = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(port))
                }
                isRunning = true
                AppLog.d(TAG, "Servidor WiFi DaVE iniciado en el puerto $port")
                while (isActive && isRunning) {
                    val client = try {
                        serverSocket?.accept() ?: break
                    } catch (_: Exception) {
                        break
                    }
                    if (!connectionLimit.tryAcquire()) {
                        try { serve503(client) } catch (_: Exception) {
                        } finally {
                            try { client.close() } catch (_: Exception) {}
                        }
                        continue
                    }
                    try {
                        launch {
                            try { handleClient(client) } finally { connectionLimit.release() }
                        }
                    } catch (e: Exception) {
                        connectionLimit.release()
                        runCatching { client.close() }
                        throw e
                    }
                }
            } catch (e: Exception) {
                AppLog.e(TAG, "Error en el socket del servidor WiFi: ${e.message}", e)
            } finally {
                isRunning = false
            }
        }
    }

    fun updateSongList(newSongs: List<MediaModel>) {
        songList = newSongs
        AppLog.d(TAG, "Lista de canciones actualizada con ${newSongs.size} pistas")
    }

    fun stop() {
        isRunning = false
        try { serverSocket?.close() } catch (e: Exception) { AppLog.d(TAG, "No se pudo cerrar el socket del servidor al detener", e) }
        serverScope?.cancel()
        serverScope = null
        serverSocket = null
        synchronized(authLock) { authAttempts.clear() }
    }

    fun getLocalIpAddress(context: Context): String {
        return getAllIpAddresses(context).firstOrNull() ?: "127.0.0.1"
    }

    fun getAllIpAddresses(context: Context): List<String> {
        val result = mutableListOf<String>()

        // 1. Try ConnectivityManager on active network
        try {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val activeNetwork = cm?.activeNetwork
            if (activeNetwork != null) {
                val linkProps = cm.getLinkProperties(activeNetwork)
                linkProps?.linkAddresses?.forEach { linkAddr ->
                    val addr = linkAddr.address
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress
                        if (!host.isNullOrBlank() && host != "127.0.0.1" && !result.contains(host)) {
                            result.add(host)
                        }
                    }
                }
            }
        } catch (e: Exception) { AppLog.d(TAG, "No se pudo obtener la IP por ConnectivityManager", e) }

        // 2. Network Interfaces iteration
        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())

            // Prioritize Wi-Fi and Hotspot interfaces
            val prioritized = interfaces.filter { iface ->
                val n = iface.name.lowercase(Locale.ROOT)
                n.startsWith("wlan") || n.startsWith("ap") || n.startsWith("softap") || n.startsWith("rndis") || n.startsWith("eth")
            }

            for (iface in prioritized) {
                if (iface.isUp && !iface.isLoopback) {
                    for (addr in Collections.list(iface.inetAddresses)) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            val host = addr.hostAddress ?: continue
                            if (!result.contains(host)) {
                                result.add(host)
                            }
                        }
                    }
                }
            }

            // Fallback: other interfaces excluding cellular if possible
            for (iface in interfaces) {
                val n = iface.name.lowercase(Locale.ROOT)
                if (n.startsWith("rmnet") || n.startsWith("dummy") || n.startsWith("tun") || n.startsWith("p2p")) continue
                if (iface.isUp && !iface.isLoopback) {
                    for (addr in Collections.list(iface.inetAddresses)) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            val host = addr.hostAddress ?: continue
                            if (!result.contains(host)) {
                                result.add(host)
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) { AppLog.d(TAG, "No se pudieron enumerar las interfaces de red", e) }

        // Order results so 192.168.x.x comes first, then 10.x.x.x, then others
        result.sortWith(Comparator { a, b ->
            when {
                a.startsWith("192.168.") && !b.startsWith("192.168.") -> -1
                !a.startsWith("192.168.") && b.startsWith("192.168.") -> 1
                a.startsWith("10.") && !b.startsWith("10.") -> -1
                !a.startsWith("10.") && b.startsWith("10.") -> 1
                else -> a.compareTo(b)
            }
        })

        return if (result.isNotEmpty()) result else listOf("127.0.0.1")
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.soTimeout = 8000
            val inputStream = socket.getInputStream()
            val reader = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8))

            val requestLine: String
            val reqHeaders = mutableMapOf<String, String>()
            try {
                requestLine = readLineBounded(reader, MAX_REQUEST_LINE_CHARS) ?: return
                var headerCount = 0
                var totalHeaderChars = 0
                var headerLine: String? = readLineBounded(reader, MAX_REQUEST_LINE_CHARS)
                while (!headerLine.isNullOrEmpty()) {
                    headerCount++
                    if (headerCount > MAX_HEADER_COUNT) throw RequestTooLargeException()
                    totalHeaderChars += headerLine.length
                    if (totalHeaderChars > MAX_HEADER_TOTAL_CHARS) throw RequestTooLargeException()
                    val colon = headerLine.indexOf(':')
                    if (colon > 0) {
                        val key = headerLine.substring(0, colon).trim().lowercase()
                        val value = headerLine.substring(colon + 1).trim()
                        reqHeaders[key] = value
                    }
                    headerLine = readLineBounded(reader, MAX_REQUEST_LINE_CHARS)
                }
            } catch (_: RequestTooLargeException) {
                serve431(socket)
                return
            }

            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0) ?: "GET"
            val rawPath = parts.getOrNull(1) ?: "/"
            val path = rawPath.substringBefore("?")
            if (!isAllowedServerMethod(method)) {
                serve405(socket)
                return
            }

            val queryParams = parseQueryParams(rawPath)
            val clientIp = socket.inetAddress?.hostAddress ?: "unknown"
            if (isIpBlocked(clientIp)) {
                serve429(socket)
                return
            }

            val isHtmlRoute = path == "/" || path == "/index.html" || path == "/party"
            val providedCode = queryParams["code"]
            val hasProvidedCode = !providedCode.isNullOrEmpty()
            val isAuthorized = hasProvidedCode && constantTimeEquals(providedCode.orEmpty(), pairingCode)

            // Todas las rutas están protegidas salvo la página de emparejamiento sin código.
            if (!isAuthorized) {
                if (hasProvidedCode) {
                    recordAuthFailure(clientIp)
                }
                if (isHtmlRoute && !hasProvidedCode) {
                    servePairingPage(socket, path)
                } else {
                    serve401(socket)
                }
                return
            }
            clearAuthFailures(clientIp)

            if (method.equals("OPTIONS", ignoreCase = true)) {
                sendOptionsResponse(socket)
                return
            }

            when {
                path == "/" || path == "/index.html" -> serveIndex(socket)
                path == "/party" -> serveParty(socket)
                path == "/favicon.ico" -> sendNoContent(socket)
                path.startsWith("/api/songs") -> serveSongsApi(socket)
                path.startsWith("/api/status") -> serveStatusApi(socket)
                path.startsWith("/api/playpause") -> {
                    controller?.onPlayPause()
                    serveJsonSuccess(socket, "toggled")
                }
                path.startsWith("/api/next") -> {
                    controller?.onNext()
                    serveJsonSuccess(socket, "next")
                }
                path.startsWith("/api/prev") -> {
                    controller?.onPrev()
                    serveJsonSuccess(socket, "prev")
                }
                path.startsWith("/api/playid/") -> {
                    val id = path.removePrefix("/api/playid/").toLongOrNull()
                    if (id != null) controller?.onPlaySongById(id)
                    serveJsonSuccess(socket, "playing_$id")
                }
                path == "/stream/current" -> {
                    val song = controller?.getCurrentSong()
                    if (song != null) streamSong(socket, song, reqHeaders["range"])
                    else serve404(socket)
                }
                path.startsWith("/stream") -> {
                    val id = if (rawPath.contains("id=")) rawPath.substringAfter("id=").substringBefore("&").toLongOrNull()
                             else path.removePrefix("/stream/").removePrefix("/stream").toLongOrNull()
                    val song = songList.firstOrNull { it.id == id }
                    if (song != null) streamSong(socket, song, reqHeaders["range"])
                    else serve404(socket)
                }
                else -> serve404(socket)
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Error atendiendo la petición del cliente WiFi", e)
        } finally {
            try { socket.close() } catch (e: Exception) { AppLog.d(TAG, "No se pudo cerrar el socket del cliente", e) }
        }
    }

    private fun sendResponse(
        socket: Socket,
        statusCode: String = "200 OK",
        contentType: String = "text/html; charset=UTF-8",
        body: ByteArray
    ) {
        val headers = "HTTP/1.1 $statusCode\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${body.size}\r\n" +
                "Connection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(headers.toByteArray(Charsets.ISO_8859_1))
        out.write(body)
        out.flush()
        try { socket.shutdownOutput() } catch (e: Exception) { AppLog.d(TAG, "No se pudo hacer shutdownOutput del socket", e) }
    }

    private fun sendNoContent(socket: Socket) {
        val headers = "HTTP/1.1 204 No Content\r\n" +
                "Connection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(headers.toByteArray(Charsets.ISO_8859_1))
        out.flush()
        try { socket.shutdownOutput() } catch (e: Exception) { AppLog.d(TAG, "No se pudo hacer shutdownOutput del socket", e) }
    }

    private fun sendOptionsResponse(socket: Socket) {
        val headers = "HTTP/1.1 204 No Content\r\n" +
                "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n" +
                "Access-Control-Allow-Headers: Content-Type\r\n" +
                "Connection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(headers.toByteArray(Charsets.ISO_8859_1))
        out.flush()
        try { socket.shutdownOutput() } catch (e: Exception) { AppLog.d(TAG, "No se pudo hacer shutdownOutput del socket", e) }
    }

    private fun serveSongsApi(socket: Socket) {
        val array = org.json.JSONArray()
        songList.forEach { song ->
            val obj = JSONObject().apply {
                put("id", song.id)
                put("title", song.title)
                put("artist", song.artist)
                put("album", song.album)
                put("duration", song.duration)
            }
            array.put(obj)
        }
        sendResponse(socket, "200 OK", "application/json; charset=UTF-8", array.toString().toByteArray(Charsets.UTF_8))
    }

    private fun serveStatusApi(socket: Socket) {
        val current = controller?.getCurrentSong()
        val playing = controller?.isPlaying() ?: false

        val json = JSONObject().apply {
            put("isPlaying", playing)
            put("title", current?.title ?: "Sin reproducción")
            put("artist", current?.artist ?: "DaVE Player")
            put("album", current?.album ?: "")
            put("id", current?.id ?: -1)
        }.toString()

        sendResponse(socket, "200 OK", "application/json", json.toByteArray(Charsets.UTF_8))
    }

    private fun serveJsonSuccess(socket: Socket, msg: String) {
        val json = JSONObject().put("status", "ok").put("message", msg).toString()
        sendResponse(socket, "200 OK", "application/json", json.toByteArray(Charsets.UTF_8))
    }

    private fun serveIndex(socket: Socket) {
        val rows = songList.joinToString("") { song ->
            "<tr class='song-row' data-name='${escHtml(song.title.lowercase())} ${escHtml(song.artist.lowercase())}'>" +
            "<td><b>${escHtml(song.title)}</b></td>" +
            "<td>${escHtml(song.artist)}</td>" +
            "<td><button class='btn-play' onclick='playSong(${song.id})'>▶ Reproducir</button></td>" +
            "<td><a class='btn-dl' href='/stream/${song.id}' download='${escHtml(song.title)}.mp3'> Descargar</a></td>" +
            "</tr>"
        }

        val html = """<!DOCTYPE html>
<html lang='es'>
<head>
<meta charset='UTF-8'>
<meta name='viewport' content='width=device-width,initial-scale=1'>
<title> DaVE Player — Control Remoto WiFi & Cloud</title>
<style>
*{box-sizing:border-box;margin:0;padding:0}
body{background:#0a0e1a;color:#e2e8f0;font-family:system-ui,-apple-system,BlinkMacSystemFont,sans-serif;padding:20px;max-width:960px;margin:0 auto}
header{display:flex;align-items:center;justify-content:space-between;margin-bottom:20px;flex-wrap:wrap;gap:10px}
h1{color:#00f0ff;font-size:24px;display:flex;align-items:center;gap:10px;text-shadow:0 0 15px rgba(0,240,255,0.4)}
.badge{background:#10b981;color:#000;font-size:12px;font-weight:800;padding:4px 10px;border-radius:20px;text-transform:uppercase}
.badge-danger{background:#ef4444;color:#fff}
.badge-cloud{background:#00f0ff;color:#000}
.player-card{background:linear-gradient(135deg,#1e1b4b 0%,#0f172a 100%);border:1px solid #6366f1;border-radius:24px;padding:28px;margin-bottom:24px;text-align:center;box-shadow:0 15px 35px rgba(99,102,241,0.2)}
.now-title{font-size:22px;font-weight:800;color:#fff;margin-bottom:6px;word-break:break-word}
.now-artist{font-size:15px;color:#a5b4fc;margin-bottom:22px}
.controls{display:flex;justify-content:center;align-items:center;gap:16px;flex-wrap:wrap}
.btn-ctrl{background:#312e81;color:#fff;border:none;border-radius:50px;padding:12px 26px;font-size:16px;font-weight:700;cursor:pointer;transition:all 0.2s;box-shadow:0 4px 12px rgba(0,0,0,0.3)}
.btn-ctrl:hover{background:#4338ca;transform:scale(1.05)}
.btn-main{background:#00f0ff;color:#000;padding:15px 36px;font-size:18px;box-shadow:0 0 20px rgba(0,240,255,0.4)}
.btn-main:hover{background:#38bdf8}
.search-container{margin-bottom:14px}
.search-box{width:100%;padding:14px 18px;border-radius:12px;border:1px solid #334155;background:#1e293b;color:#fff;font-size:15px;outline:none;transition:border 0.2s}
.search-box:focus{border-color:#00f0ff}
table{width:100%;border-collapse:collapse;background:#0f172a;border-radius:14px;overflow:hidden;box-shadow:0 8px 20px rgba(0,0,0,0.4)}
th{background:#1e293b;padding:14px;text-align:left;color:#94a3b8;font-size:13px;text-transform:uppercase}
td{padding:12px 14px;border-bottom:1px solid #1e293b;font-size:14px}
tr:hover{background:#1e293b}
.btn-play{background:#059669;color:#fff;border:none;padding:7px 14px;border-radius:8px;cursor:pointer;font-weight:700;transition:background 0.2s}
.btn-play:hover{background:#10b981}
.btn-dl{color:#38bdf8;text-decoration:none;font-weight:600}
.btn-dl:hover{text-decoration:underline}
footer{text-align:center;color:#64748b;font-size:13px;margin-top:30px}
</style>
</head>
<body>
<header>
<div>
<h1 id='pageHeaderTitle'> DaVE Player</h1>
<p id='pageHeaderSub' style='color:#64748b;font-size:14px;margin-top:2px;'>Consola de Control Remoto WiFi • ${songList.size} canciones sincronizadas</p>
</div>
<div style='display:flex;align-items:center;gap:10px;'>
<div id='connectionBadge' class='badge'> Conectado</div>
</div>
</header>

<div class='player-card'>
<div class='now-title' id='nowTitle'>Conectando a DaVE Player...</div>
<div class='now-artist' id='nowArtist'>Celular vinculado</div>
<div class='controls'>
<button class='btn-ctrl' onclick='sendCmd("prev")'>⏮ Anterior</button>
<button class='btn-ctrl btn-main' id='btnPlayPause' onclick='togglePlayback()'>⏯ Play / Pausa</button>
<button class='btn-ctrl' onclick='sendCmd("next")'>⏭ Siguiente</button>
</div>
</div>

<div class='search-container'>
<input type='text' id='searchBox' class='search-box' placeholder=' Buscar en tus canciones...' oninput='filterSongs()'>
</div>

<table>
<thead><tr><th>Canción</th><th>Artista</th><th>Acción</th><th>Descarga</th></tr></thead>
<tbody id='songTbody'>$rows</tbody>
</table>

<footer>DaVE Player Legendary Edition • Transmisión Directa WiFi</footer>

<script>
var failedChecks = 0;
var authCode = '';
try {
  var params = new URLSearchParams(window.location.search);
  authCode = params.get('code') || '';
  if (!authCode) authCode = sessionStorage.getItem('dave_pair_code') || '';
  if (authCode) sessionStorage.setItem('dave_pair_code', authCode);
} catch (e) { authCode = ''; }

function withCode(path){
  return path + (path.indexOf('?') === -1 ? '?' : '&') + 'code=' + encodeURIComponent(authCode);
}

document.querySelectorAll('.btn-dl').forEach(function(link){
  var href = link.getAttribute('href') || '';
  if (href.indexOf('/stream/') === 0) link.href = withCode(href);
});

function sendCmd(cmd){
  fetch(withCode('/api/' + cmd)).then(()=>updateStatus());
}

function playSong(id){
  fetch(withCode('/api/playid/' + id)).then(()=>updateStatus());
}

function togglePlayback(){
  sendCmd('playpause');
}

function filterSongs(){
  var q = document.getElementById('searchBox').value.toLowerCase();
  var rows = document.querySelectorAll('.song-row');
  rows.forEach(function(r){
    var name = r.getAttribute('data-name');
    r.style.display = (!q || name.indexOf(q) !== -1) ? '' : 'none';
  });
}

function onServerDisconnected(){
  document.getElementById('connectionBadge').className = 'badge';
  document.getElementById('connectionBadge').innerText = 'RED CIRCULO DESCONECTADO';
  document.getElementById('nowTitle').innerText = 'Servidor desconectado';
  document.getElementById('nowArtist').innerText = 'Abre DaVE Player en el celular y activa el servidor WiFi';
}

function updateStatus(){
  fetch(withCode('/api/status'), { cache: 'no-store' })
    .then(function(r){
      if(!r.ok) throw new Error('status err');
      return r.json();
    })
    .then(function(data){
      failedChecks = 0;
      document.getElementById('nowTitle').innerText = data.title;
      document.getElementById('nowArtist').innerText = data.artist + (data.album ? ' - ' + data.album : '');
      document.getElementById('btnPlayPause').innerText = data.isPlaying ? 'PAUSAR' : 'REPRODUCIR';
    })
    .catch(function(){
      failedChecks++;
      if (failedChecks >= 2) {
        onServerDisconnected();
      }
    });
}

setInterval(updateStatus, 1500);
updateStatus();
</script>
</body>
</html>"""

        sendResponse(socket, "200 OK", "text/html; charset=UTF-8", html.toByteArray(Charsets.UTF_8))
    }

    private fun serveParty(socket: Socket) {
        val html = """<!DOCTYPE html>
<html lang='es'>
<head>
<meta charset='UTF-8'>
<meta name='viewport' content='width=device-width,initial-scale=1'>
<title> DaVE Party Sync — Discoteca Silenciosa</title>
<style>
*{box-sizing:border-box;margin:0;padding:0}
body{background:#05070e;color:#fff;font-family:system-ui,sans-serif;text-align:center;padding:30px 20px}
.disco-card{background:linear-gradient(135deg,#3b0764,#0f172a);border:2px solid #e040fb;border-radius:28px;padding:36px;max-width:500px;margin:20px auto;box-shadow:0 0 50px rgba(224,64,251,0.3)}
h1{color:#00f0ff;font-size:26px;margin-bottom:8px}
.sub{color:#cbd5e1;font-size:14px;margin-bottom:24px}
.song-box{background:#1e1b4b;padding:16px;border-radius:18px;margin-bottom:24px}
.title{font-size:20px;font-weight:800;color:#fff}
.artist{font-size:14px;color:#c084fc;margin-top:4px}
.btn-join{background:linear-gradient(135deg,#e040fb,#00f0ff);color:#000;font-size:18px;font-weight:900;border:none;border-radius:50px;padding:16px 40px;cursor:pointer;box-shadow:0 0 30px rgba(0,240,255,0.5);transition:all 0.2s}
.btn-join:hover{transform:scale(1.05)}
audio{width:100%;margin-top:20px;outline:none}
</style>
</head>
<body>
<div class='disco-card'>
<h1> DaVE Party Sync</h1>
<p class='sub'>Discoteca Silenciosa WiFi • Sintonizado con el DJ</p>
<div class='song-box'>
<div class='title' id='title'>Cargando pista...</div>
<div class='artist' id='artist'>DaVE Player</div>
</div>
<button class='btn-join' id='btnJoin' onclick='joinParty()'> Unirse al Audio en Vivo</button>
<audio id='partyAudio' controls style='display:none'></audio>
</div>
<script>
var audio = document.getElementById('partyAudio');
var currentId = -1;
var authCode = '';
try {
  var params = new URLSearchParams(window.location.search);
  authCode = params.get('code') || '';
  if (!authCode) authCode = sessionStorage.getItem('dave_pair_code') || '';
  if (authCode) sessionStorage.setItem('dave_pair_code', authCode);
} catch (e) { authCode = ''; }

function withCode(path){
  return path + (path.indexOf('?') === -1 ? '?' : '&') + 'code=' + encodeURIComponent(authCode);
}

function joinParty(){
  audio.style.display = 'block';
  audio.src = withCode('/stream/current') + '&t=' + Date.now();
  audio.play();
  document.getElementById('btnJoin').innerText = ' En Sintonía';
}
function checkSong(){
  fetch(withCode('/api/status')).then(r=>r.json()).then(data=>{
    document.getElementById('title').innerText = data.title;
    document.getElementById('artist').innerText = data.artist;
    if(currentId !== -1 && currentId !== data.id && audio.src){
      audio.src = withCode('/stream/current') + '&t=' + Date.now();
      audio.play();
    }
    currentId = data.id;
  }).catch(()=>{});
}
setInterval(checkSong, 2000);
checkSong();
</script>
</body>
</html>"""
        sendResponse(socket, "200 OK", "text/html; charset=UTF-8", html.toByteArray(Charsets.UTF_8))
    }

    private fun streamSong(socket: Socket, song: MediaModel, rangeHeader: String? = null) {
        var inputStream: InputStream? = null
        var fileSize = 0L
        val file = if (song.path.isNotBlank()) File(song.path) else null

        if (file != null && file.exists() && file.canRead()) {
            fileSize = file.length()
            inputStream = FileInputStream(file)
        } else if (appContext != null) {
            try {
                fileSize = song.size
                inputStream = appContext?.contentResolver?.openInputStream(song.uri)
            } catch (e: Exception) { AppLog.e(TAG, "No se pudo abrir el stream desde el ContentResolver", e) }
        }

        if (inputStream == null) {
            serve404(socket)
            return
        }

        val mimeType = when {
            song.title.endsWith(".flac", true) || song.path.endsWith(".flac", true) -> "audio/flac"
            song.title.endsWith(".wav", true) || song.path.endsWith(".wav", true) -> "audio/wav"
            song.title.endsWith(".ogg", true) || song.path.endsWith(".ogg", true) -> "audio/ogg"
            song.title.endsWith(".m4a", true) || song.title.endsWith(".aac", true) || song.path.endsWith(".m4a", true) -> "audio/mp4"
            else -> "audio/mpeg"
        }

        var startOffset = 0L
        var endOffset = if (fileSize > 0) fileSize - 1 else -1L
        var isPartial = false

        if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=") && fileSize > 0) {
            try {
                val rangeVal = rangeHeader.removePrefix("bytes=").trim()
                val parts = rangeVal.split("-")
                val rStart = parts.getOrNull(0)?.toLongOrNull()
                val rEnd = parts.getOrNull(1)?.toLongOrNull()

                if (rStart != null) {
                    startOffset = rStart.coerceIn(0L, fileSize - 1)
                    if (rEnd != null && rEnd >= startOffset) {
                        endOffset = rEnd.coerceIn(startOffset, fileSize - 1)
                    }
                    isPartial = true
                }
            } catch (e: Exception) { AppLog.d(TAG, "No se pudo interpretar la cabecera Range", e) }
        }

        val out = socket.getOutputStream()

        if (isPartial && fileSize > 0) {
            val contentLength = endOffset - startOffset + 1
            val headers = "HTTP/1.1 206 Partial Content\r\n" +
                    "Content-Type: $mimeType\r\n" +
                    "Content-Range: bytes $startOffset-$endOffset/$fileSize\r\n" +
                    "Content-Length: $contentLength\r\n" +
                    "Accept-Ranges: bytes\r\n" +
                    "Connection: close\r\n\r\n"
            out.write(headers.toByteArray(Charsets.ISO_8859_1))
            out.flush()

            inputStream.use { ins ->
                var skipped = 0L
                while (skipped < startOffset) {
                    val n = ins.skip(startOffset - skipped)
                    if (n <= 0L) {
                        if (ins.read() == -1) break
                        skipped += 1L
                    } else {
                        skipped += n
                    }
                }

                val buffer = ByteArray(16 * 1024)
                var remaining = contentLength
                while (remaining > 0) {
                    val toRead = remaining.coerceAtMost(buffer.size.toLong()).toInt()
                    val read = ins.read(buffer, 0, toRead)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    remaining -= read
                }
            }
        } else {
            val headers = "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: $mimeType\r\n" +
                    (if (fileSize > 0) "Content-Length: $fileSize\r\n" else "") +
                    "Accept-Ranges: bytes\r\n" +
                    "Connection: close\r\n\r\n"
            out.write(headers.toByteArray(Charsets.ISO_8859_1))
            out.flush()

            inputStream.use { ins ->
                ins.copyTo(out)
            }
        }

        out.flush()
        try { socket.shutdownOutput() } catch (e: Exception) { AppLog.d(TAG, "No se pudo hacer shutdownOutput del socket", e) }
    }

    private fun parseQueryParams(rawPath: String): Map<String, String> {
        val query = rawPath.substringAfter("?", "")
        if (query.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, String>()
        query.split("&").forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = decodeQueryComponent(pair.substring(0, idx))
                val value = decodeQueryComponent(pair.substring(idx + 1))
                result[key] = value
            }
        }
        return result
    }

    private fun decodeQueryComponent(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (_: Exception) {
        value
    }

    private fun constantTimeEquals(provided: String, expected: String): Boolean {
        if (provided.isEmpty() || expected.isEmpty()) return false
        return MessageDigest.isEqual(
            provided.toByteArray(Charsets.UTF_8),
            expected.toByteArray(Charsets.UTF_8)
        )
    }

    private fun isIpBlocked(ip: String): Boolean {
        synchronized(authLock) {
            val now = System.currentTimeMillis()
            val attempt = authAttempts[ip] ?: return false
            if (attempt.blockedUntil > now) return true
            if (attempt.blockedUntil > 0L) {
                authAttempts.remove(ip)
                return false
            }
            if (attempt.lastFailureAt > 0L && now - attempt.lastFailureAt > AUTH_FAILURE_WINDOW_MS) {
                authAttempts.remove(ip)
            }
        }
        return false
    }

    private fun recordAuthFailure(ip: String) {
        synchronized(authLock) {
            val now = System.currentTimeMillis()
            val attempt = authAttempts[ip] ?: AuthAttempt()
            if (attempt.lastFailureAt > 0L && now - attempt.lastFailureAt > AUTH_FAILURE_WINDOW_MS) {
                attempt.failures = 0
            }
            attempt.failures += 1
            attempt.lastFailureAt = now
            if (attempt.failures >= MAX_FAILED_AUTH_ATTEMPTS) {
                attempt.blockedUntil = now + AUTH_LOCKOUT_MS
            }
            authAttempts[ip] = attempt
            if (authAttempts.size > 256) {
                val iterator = authAttempts.entries.iterator()
                while (iterator.hasNext()) {
                    val entry = iterator.next()
                    val state = entry.value
                    if (state.blockedUntil <= now && now - state.lastFailureAt > AUTH_FAILURE_WINDOW_MS) {
                        iterator.remove()
                    }
                }
            }
        }
    }

    private fun clearAuthFailures(ip: String) {
        synchronized(authLock) { authAttempts.remove(ip) }
    }

    private fun servePairingPage(socket: Socket, path: String) {
        val nextPath = when (path) {
            "/party" -> "/party"
            "/index.html" -> "/index.html"
            else -> "/"
        }
        val html = """<!DOCTYPE html>
<html lang='es'>
<head>
<meta charset='UTF-8'>
<meta name='viewport' content='width=device-width,initial-scale=1'>
<title>DaVE Player — Emparejar dispositivo</title>
<style>
*{box-sizing:border-box;margin:0;padding:0}
body{background:#0a0e1a;color:#e2e8f0;font-family:system-ui,-apple-system,BlinkMacSystemFont,sans-serif;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:20px}
.pair-card{background:linear-gradient(135deg,#1e1b4b 0%,#0f172a 100%);border:1px solid #6366f1;border-radius:24px;padding:32px;max-width:420px;width:100%;text-align:center;box-shadow:0 15px 35px rgba(99,102,241,0.2)}
h1{color:#00f0ff;font-size:26px;margin-bottom:10px}
.sub{color:#cbd5e1;font-size:14px;line-height:1.5;margin-bottom:22px}
input{width:100%;padding:14px 16px;border-radius:12px;border:1px solid #334155;background:#1e293b;color:#fff;font-size:20px;text-align:center;letter-spacing:6px;outline:none;margin-bottom:14px}
input:focus{border-color:#00f0ff}
button{width:100%;padding:14px 20px;border:none;border-radius:12px;background:#00f0ff;color:#000;font-size:16px;font-weight:800;cursor:pointer}
button:hover{background:#38bdf8}
.error{color:#ef4444;font-size:13px;min-height:18px;margin-top:12px}
</style>
</head>
<body>
<div class='pair-card'>
<h1>DaVE Player</h1>
<p class='sub'>Ingresa el código de invocación que aparece en la app para controlar la reproducción y descargar tus canciones.</p>
<form id='pairForm' autocomplete='off'>
<input id='codeInput' type='text' inputmode='numeric' maxlength='4' placeholder='Código de 4 dígitos' aria-label='Código de invocación'>
<button type='submit'>Emparejar</button>
</form>
<div id='errorMsg' class='error'></div>
</div>
<script>
var nextPath = '$nextPath';
var form = document.getElementById('pairForm');
var input = document.getElementById('codeInput');
var errorMsg = document.getElementById('errorMsg');
function showError(msg){ errorMsg.innerText = msg; }
form.addEventListener('submit', function(ev){
  ev.preventDefault();
  var code = input.value.trim();
  if (!/^\d{4}$/.test(code)) { showError('Ingresa el código de 4 dígitos.'); return; }
  fetch('/api/status?code=' + encodeURIComponent(code), { cache: 'no-store' })
    .then(function(r){
      if (r.ok) {
        try { sessionStorage.setItem('dave_pair_code', code); } catch (e) {}
        window.location.href = nextPath + '?code=' + encodeURIComponent(code);
      } else if (r.status === 429) {
        showError('Demasiados intentos fallidos. Espera unos minutos.');
      } else {
        showError('Código incorrecto.');
      }
    })
    .catch(function(){ showError('No se pudo conectar con DaVE Player.'); });
});
</script>
</body>
</html>"""
        sendResponse(socket, "200 OK", "text/html; charset=UTF-8", html.toByteArray(Charsets.UTF_8))
    }

    private fun serve401(socket: Socket) {
        val json = JSONObject().put("error", "Código de invocación incorrecto").toString()
        sendResponse(socket, "401 Unauthorized", "application/json", json.toByteArray(Charsets.UTF_8))
    }

    private fun serve429(socket: Socket) {
        val json = JSONObject().put("error", "Demasiados intentos fallidos. Intenta más tarde.").toString()
        sendResponse(socket, "429 Too Many Requests", "application/json", json.toByteArray(Charsets.UTF_8))
    }

    private fun serve431(socket: Socket) {
        val json = JSONObject().put("error", "Cabeceras HTTP demasiado grandes.").toString()
        sendResponse(socket, "431 Request Header Fields Too Large", "application/json", json.toByteArray(Charsets.UTF_8))
    }

    private fun serve503(socket: Socket) {
        val json = JSONObject().put("error", "Servidor ocupado. Intenta de nuevo.").toString()
        sendResponse(socket, "503 Service Unavailable", "application/json", json.toByteArray(Charsets.UTF_8))
    }

    private fun serve405(socket: Socket) {
        val json = JSONObject().put("error", "Método no permitido.").toString()
        sendResponse(socket, "405 Method Not Allowed", "application/json", json.toByteArray(Charsets.UTF_8))
    }

    private fun serve404(socket: Socket) {
        val html = "<!DOCTYPE html><html><body style='background:#0a0e1a;color:#fff;font-family:sans-serif;text-align:center;padding:50px;'><h1>404 — No encontrado</h1></body></html>"
        sendResponse(socket, "404 Not Found", "text/html; charset=UTF-8", html.toByteArray(Charsets.UTF_8))
    }

    private fun escHtml(s: String) = escapeHtml(s)
}

/** Solo se aceptan lecturas y preflight CORS; las acciones no admiten otros métodos. */
internal fun isAllowedServerMethod(method: String): Boolean =
    method.equals("GET", ignoreCase = true) || method.equals("OPTIONS", ignoreCase = true)

internal class RequestTooLargeException : Exception()

/** Lee una línea HTTP con límite estricto de caracteres para evitar consumo ilimitado de memoria. */
internal fun readLineBounded(reader: BufferedReader, maxChars: Int): String? {
    val sb = StringBuilder()
    while (true) {
        val c = reader.read()
        if (c == -1) return if (sb.isEmpty()) null else sb.toString()
        if (c == '\n'.code) return sb.toString()
        if (c == '\r'.code) continue
        if (sb.length >= maxChars) throw RequestTooLargeException()
        sb.append(c.toChar())
    }
}

/** Escapa texto para insertarlo en HTML o en atributos entre comillas simples o dobles. */
internal fun escapeHtml(value: String): String = value
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
    .replace("'", "&#39;")
