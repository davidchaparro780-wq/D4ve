package com.auraplayer.audio

import android.content.Context
import android.net.wifi.WifiManager
import com.auraplayer.data.model.MediaModel
import com.auraplayer.service.LocalMusicServer
import com.auraplayer.service.ServerController
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL

data class SmartTvDevice(
    val id: String,
    val friendlyName: String,
    val locationUrl: String,
    val controlUrl: String
)

/**
 * Gestor de Transmisión a Smart TV / Altavoces Wi-Fi por DLNA / UPnP.
 * Descubre televisores en la red Wi-Fi local vía SSDP multicast y envía la canción/video
 * servida por LocalMusicServer para reproducir directamente en la TV.
 */
class SmartTvCastManager(private val context: Context) {

    companion object {
        private const val TAG = "SmartTvCastManager"
        private const val SSDP_ADDR = "239.255.255.250"
        private const val SSDP_PORT = 1900
    }

    private var localServer: LocalMusicServer? = null

    suspend fun discoverDevices(timeoutMs: Int = 2500): List<SmartTvDevice> = withContext(Dispatchers.IO) {
        val devices = mutableListOf<SmartTvDevice>()
        val seenLocations = mutableSetOf<String>()
        val wifiMgr = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = wifiMgr?.createMulticastLock("dave_ssdp_lock")?.apply {
            setReferenceCounted(true)
            acquire()
        }

        try {
            val searchPayload = (
                "M-SEARCH * HTTP/1.1\r\n" +
                    "HOST: $SSDP_ADDR:$SSDP_PORT\r\n" +
                    "MAN: \"ssdp:discover\"\r\n" +
                    "MX: 2\r\n" +
                    "ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n"
                ).toByteArray(Charsets.UTF_8)

            DatagramSocket().use { socket ->
                socket.soTimeout = 700
                socket.reuseAddress = true
                val target = InetSocketAddress(InetAddress.getByName(SSDP_ADDR), SSDP_PORT)
                socket.send(DatagramPacket(searchPayload, searchPayload.size, target))

                val deadline = System.currentTimeMillis() + timeoutMs
                val buf = ByteArray(2048)
                while (System.currentTimeMillis() < deadline) {
                    try {
                        val packet = DatagramPacket(buf, buf.size)
                        socket.receive(packet)
                        val response = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val location = extractHeader(response, "LOCATION")
                        if (!location.isNullOrBlank() && seenLocations.add(location)) {
                            fetchDeviceInfo(location)?.let { devices.add(it) }
                        }
                    } catch (_: Exception) {
                        // Timeout por paquete: continuar hasta deadline
                    }
                }
            }
        } catch (t: Throwable) {
            AppLog.w(TAG, "Error en descubrimiento SSDP Smart TV: ${t.message}")
        } finally {
            try { lock?.release() } catch (_: Throwable) {}
        }

        devices
    }

    private fun extractHeader(response: String, headerName: String): String? {
        return response.lines()
            .firstOrNull { it.startsWith("$headerName:", ignoreCase = true) }
            ?.substringAfter(":")
            ?.trim()
    }

    private fun fetchDeviceInfo(locationUrl: String): SmartTvDevice? {
        return try {
            val conn = (URL(locationUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2000
                readTimeout = 2000
            }
            if (conn.responseCode != 200) return null
            val xml = conn.inputStream.bufferedReader().use { it.readText() }
            val friendlyName = Regex("<friendlyName>(.*?)</friendlyName>", RegexOption.DOT_MATCHES_ALL)
                .find(xml)?.groupValues?.getOrNull(1)?.trim() ?: "Smart TV"

            // Buscar controlURL de AVTransport
            val avTransportBlock = Regex(
                "<serviceType>[^<]*AVTransport[^<]*</serviceType>.*?<controlURL>(.*?)</controlURL>",
                RegexOption.DOT_MATCHES_ALL
            ).find(xml)?.groupValues?.getOrNull(1)?.trim() ?: return null

            val base = URL(locationUrl)
            val fullControlUrl = if (avTransportBlock.startsWith("http")) {
                avTransportBlock
            } else {
                val path = if (avTransportBlock.startsWith("/")) avTransportBlock else "/$avTransportBlock"
                "${base.protocol}://${base.host}:${if (base.port > 0) base.port else 80}$path"
            }

            SmartTvDevice(
                id = locationUrl,
                friendlyName = friendlyName,
                locationUrl = locationUrl,
                controlUrl = fullControlUrl
            )
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun castMediaToDevice(
        device: SmartTvDevice,
        song: MediaModel,
        allSongs: List<MediaModel>
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val server = localServer ?: LocalMusicServer().also { localServer = it }
            if (!server.isRunning) {
                val songsForServer = if (allSongs.any { it.id == song.id }) allSongs else listOf(song) + allSongs
                server.start(
                    songs = songsForServer,
                    ctrl = ServerController(
                        getCurrentSong = { song },
                        isPlaying = { true },
                        onPlayPause = {},
                        onNext = {},
                        onPrev = {},
                        onPlaySongById = {}
                    ),
                    context = context
                )
            } else {
                val songsForServer = if (allSongs.any { it.id == song.id }) allSongs else listOf(song) + allSongs
                server.updateSongList(songsForServer)
            }
            val ip = server.getLocalIpAddress(context)
            if (ip.isBlank() || ip == "0.0.0.0") return@withContext false
            val streamUrl = "http://$ip:${server.port}/stream/${song.id}?code=${server.pairingCode}"
            val ext = File(song.path).extension.lowercase()
            val mime = if (song.isVideo || ext == "mp4") "video/mp4" else "audio/mpeg"

            val setUriSoap = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:SetAVTransportURI xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
      <InstanceID>0</InstanceID>
      <CurrentURI>${escapeXml(streamUrl)}</CurrentURI>
      <CurrentURIMetaData>&lt;DIDL-Lite xmlns=&quot;urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/&quot; xmlns:dc=&quot;http://purl.org/dc/elements/1.1/&quot; xmlns:upnp=&quot;urn:schemas-upnp-org:metadata-1-0/upnp/&quot;&gt;&lt;item id=&quot;${song.id}&quot; parentID=&quot;0&quot; restricted=&quot;1&quot;&gt;&lt;dc:title&gt;${escapeXml(song.title)}&lt;/dc:title&gt;&lt;dc:creator&gt;${escapeXml(song.artist)}&lt;/dc:creator&gt;&lt;res protocolInfo=&quot;http-get:*:$mime:*&quot;&gt;${escapeXml(streamUrl)}&lt;/res&gt;&lt;/item&gt;&lt;/DIDL-Lite&gt;</CurrentURIMetaData>
    </u:SetAVTransportURI>
  </s:Body>
</s:Envelope>"""

            val setOk = sendSoapAction(device.controlUrl, "urn:schemas-upnp-org:service:AVTransport:1#SetAVTransportURI", setUriSoap)
            if (!setOk) return@withContext false

            val playSoap = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:Play xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
      <InstanceID>0</InstanceID>
      <Speed>1</Speed>
    </u:Play>
  </s:Body>
</s:Envelope>"""
            sendSoapAction(device.controlUrl, "urn:schemas-upnp-org:service:AVTransport:1#Play", playSoap)
        } catch (t: Throwable) {
            AppLog.w(TAG, "Error enviando media a ${device.friendlyName}: ${t.message}")
            false
        }
    }

    private fun sendSoapAction(controlUrl: String, soapAction: String, body: String): Boolean {
        val conn = (URL(controlUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4000
            readTimeout = 4000
            requestMethod = "POST"
            setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
            setRequestProperty("SOAPACTION", "\"$soapAction\"")
            doOutput = true
        }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        return conn.responseCode in 200..299
    }

    private fun escapeXml(input: String): String {
        return input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }

    fun stopServer() {
        try { localServer?.stop() } catch (_: Throwable) {}
        localServer = null
    }
}
