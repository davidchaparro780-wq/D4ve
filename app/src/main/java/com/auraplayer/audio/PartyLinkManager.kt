package com.auraplayer.audio

import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import com.auraplayer.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.util.Collections

/**
 * Gestor de Silent Disco & Sincronización Multi-Teléfono por Wi-Fi Local (Party Link).
 * Transmite paquetes de sincronización de tiempo UDP ligeros en la red local para
 * reproducir la misma canción al milisegundo exacto en múltiples teléfonos a la vez.
 */
class PartyLinkManager private constructor(private val context: Context) {

    var isHosting: Boolean = false
        private set

    var isJoined: Boolean = false
        private set

    var connectedGuests: Int = 0
        private set

    var hostIp: String = "127.0.0.1"
        private set

    private var broadcastJob: Job? = null
    private var listenJob: Job? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private val PORT = 8844

    fun getLocalIpAddress(): String {
        // API moderna: LinkProperties de la red activa (sin WifiInfo.connectionInfo obsoleto)
        try {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val linkProps = cm?.activeNetwork?.let { cm.getLinkProperties(it) }
            linkProps?.linkAddresses?.forEach { linkAddr ->
                val addr = linkAddr.address
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    val host = addr.hostAddress
                    if (!host.isNullOrBlank() && host != "127.0.0.1") return host
                }
            }
        } catch (e: Exception) {
            AppLog.d(TAG, "No se pudo obtener la IP local por ConnectivityManager", e)
        }
        // Respaldo: interfaces de red locales
        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            val prioritized = interfaces.sortedByDescending { iface ->
                val n = iface.name.lowercase()
                if (n.startsWith("wlan") || n.startsWith("ap") || n.startsWith("eth")) 1 else 0
            }
            for (iface in prioritized) {
                for (addr in Collections.list(iface.inetAddresses)) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress
                        if (!host.isNullOrBlank() && host != "127.0.0.1") return host
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.d(TAG, "No se pudo obtener la IP local por NetworkInterface", e)
        }
        return "192.168.1.100"
    }

    fun startHosting(scope: CoroutineScope, currentTitle: String, currentPosMs: Long, isPlaying: Boolean) {
        stopAll()
        isHosting = true
        hostIp = getLocalIpAddress()
        connectedGuests = 1

        broadcastJob = scope.launch(Dispatchers.IO) {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket()
                socket.broadcast = true
                val broadcastAddr = InetAddress.getByName("255.255.255.255")

                while (isActive && isHosting) {
                    val payload = JSONObject().apply {
                        put("type", "PARTY_SYNC")
                        put("title", currentTitle)
                        put("posMs", currentPosMs)
                        put("isPlaying", isPlaying)
                        put("time", System.currentTimeMillis())
                    }.toString()

                    val data = payload.toByteArray()
                    val packet = DatagramPacket(data, data.size, broadcastAddr, PORT)
                    socket.send(packet)
                    kotlinx.coroutines.delay(1000)
                }
            } catch (e: Exception) {
                AppLog.w(TAG, "Se cortó la transmisión de sincronización Party Link", e)
            } finally {
                socket?.close()
            }
        }
    }

    fun joinParty(scope: CoroutineScope, onSyncReceived: (title: String, posMs: Long, isPlaying: Boolean) -> Unit) {
        stopAll()
        isJoined = true

        try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifiManager?.createMulticastLock("PartyLinkLock")?.apply {
                setReferenceCounted(true)
                acquire()
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo adquirir el MulticastLock", e)
        }

        listenJob = scope.launch(Dispatchers.IO) {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    bind(InetSocketAddress(PORT))
                }
                val buffer = ByteArray(1024)
                val packet = DatagramPacket(buffer, buffer.size)

                while (isActive && isJoined) {
                    socket.receive(packet)
                    val jsonStr = String(packet.data, 0, packet.length)
                    val obj = JSONObject(jsonStr)
                    if (obj.optString("type") == "PARTY_SYNC") {
                        val title = obj.optString("title", "")
                        val posMs = obj.optLong("posMs", 0L)
                        val isPlaying = obj.optBoolean("isPlaying", false)
                        onSyncReceived(title, posMs, isPlaying)
                    }
                }
            } catch (e: Exception) {
                AppLog.w(TAG, "Se cortó la recepción de la sincronización Party Link", e)
            } finally {
                socket?.close()
            }
        }
    }

    fun stopAll() {
        isHosting = false
        isJoined = false
        connectedGuests = 0
        broadcastJob?.cancel()
        broadcastJob = null
        listenJob?.cancel()
        listenJob = null
        try {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        } catch (_: Exception) {}
        multicastLock = null
    }

    companion object {
        private const val TAG = "PartyLinkManager"

        // applicationContext: instancia única durante toda la vida del proceso.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: PartyLinkManager? = null

        fun getInstance(context: Context): PartyLinkManager {
            return instance ?: synchronized(this) {
                instance ?: PartyLinkManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
