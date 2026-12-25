package com.auraplayer.audio

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.auraplayer.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TAG = "HeadphoneManager"

data class AudioDeviceModel(
    val id: Int,
    val name: String,
    val typeName: String,
    val isBluetooth: Boolean,
    val isWired: Boolean,
    val isUsb: Boolean,
    val isSpeaker: Boolean,
    val batteryPercent: Int?,
    val sampleRatesText: String,
    val channelText: String,
    val recommendedPresetIndex: Int?,
    val recommendedPresetName: String?
)

class HeadphoneManager(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(Dispatchers.Default)

    var currentDevice by mutableStateOf<AudioDeviceModel?>(null)
        private set

    var isHeadphonesConnected by mutableStateOf(false)
        private set

    var currentVolume by mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
        private set

    val maxVolume: Int
        get() = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

    private var audioDeviceCallback: AudioDeviceCallback? = null
    private var broadcastReceiver: BroadcastReceiver? = null
    private var isListening = false
    private val autoEqPrefs = context.applicationContext.getSharedPreferences("dave_bt_autoeq", Context.MODE_PRIVATE)
    private var lastAppliedDeviceKey: String? = null

    fun setCustomDevicePreset(deviceName: String, presetIndex: Int) {
        autoEqPrefs.edit().putInt("dev_${deviceName.lowercase().trim()}", presetIndex).apply()
    }

    fun getCustomDevicePreset(deviceName: String): Int? {
        val key = "dev_${deviceName.lowercase().trim()}"
        return if (autoEqPrefs.contains(key)) autoEqPrefs.getInt(key, -1).takeIf { it >= 0 } else null
    }

    private fun maybeApplyAutoEq(name: String, isBt: Boolean, isWired: Boolean, isUsb: Boolean, fallbackPresetIdx: Int?) {
        val deviceKey = "$name|$isBt|$isWired|$isUsb"
        if (lastAppliedDeviceKey == deviceKey) return
        lastAppliedDeviceKey = deviceKey

        if (!com.auraplayer.data.repository.SettingsManager.getInstance(context).autoEqBluetooth) return
        if (!isBt && !isWired && !isUsb) return

        val targetPreset = getCustomDevicePreset(name) ?: fallbackPresetIdx ?: return
        try {
            EqualizerManager.instance.initPrefs(context)
            EqualizerManager.instance.applyPreset(targetPreset)
            android.widget.Toast.makeText(
                context,
                "AutoEQ aplicado para $name",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            AppLog.w(TAG, "Error aplicando AutoEQ para $name: ${e.message}")
        }
    }

    fun startListening() {
        if (isListening) return
        isListening = true

        refreshAudioDevices()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            audioDeviceCallback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    mainHandler.post { refreshAudioDevices() }
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    mainHandler.post { refreshAudioDevices() }
                }
            }
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        }

        broadcastReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_HEADSET_PLUG,
                    BluetoothDevice.ACTION_ACL_CONNECTED,
                    BluetoothDevice.ACTION_ACL_DISCONNECTED,
                    "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED",
                    "android.media.VOLUME_CHANGED_ACTION" -> {
                        mainHandler.post {
                            refreshAudioDevices()
                            currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        }
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED")
            addAction("android.media.VOLUME_CHANGED_ACTION")
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(broadcastReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(broadcastReceiver, filter)
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo registrar el detector de auriculares", e)
        }
    }

    fun stopListening() {
        if (!isListening) return
        isListening = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            audioDeviceCallback?.let { audioManager.unregisterAudioDeviceCallback(it) }
            audioDeviceCallback = null
        }

        broadcastReceiver?.let {
            try {
                context.unregisterReceiver(it)
            } catch (e: Exception) {
                AppLog.d(TAG, "Error al anular el registro del detector de auriculares", e)
            }
            broadcastReceiver = null
        }
    }

    fun refreshAudioDevices(applyAutoEq: Boolean = true) {
        currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            // Priority: Bluetooth -> Wired -> USB -> Builtin Speaker
            val bestDevice = devices.firstOrNull { it.isBluetooth() }
                ?: devices.firstOrNull { it.isWired() }
                ?: devices.firstOrNull { it.isUsb() }
                ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                ?: devices.firstOrNull()

            if (bestDevice != null) {
                val isBt = bestDevice.isBluetooth()
                val isW = bestDevice.isWired()
                val isU = bestDevice.isUsb()
                val isSpk = bestDevice.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ||
                            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && bestDevice.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE)

                val rawName = bestDevice.productName.toString().trim()
                val name = if (rawName.isEmpty() || rawName.equals("Speaker", true) || rawName.equals("Default", true)) {
                    when {
                        isBt -> "Auriculares Bluetooth"
                        isW -> "Auriculares con cable 3.5mm"
                        isU -> "Audio USB-C (DAC)"
                        isSpk -> "Altavoz del Teléfono"
                        else -> "Dispositivo de Audio"
                    }
                } else rawName

                val typeName = when {
                    isBt -> "Bluetooth A2DP / LE Audio"
                    isW -> "Conector Jack 3.5mm"
                    isU -> "Audio Digital USB-C"
                    isSpk -> "Altavoz Estéreo Integrado"
                    else -> "Salida de Audio"
                }

                val battery = if (isBt) queryBluetoothBattery(name) else null

                val sampleRates = bestDevice.sampleRates
                val ratesText = if (sampleRates.isNotEmpty()) {
                    sampleRates.joinToString(", ") { "${it / 1000} kHz" }
                } else "48 kHz Hi-Fi"

                val channels = bestDevice.channelCounts
                val channelText = if (channels.isNotEmpty() && (channels.maxOrNull() ?: 1) > 1) "Estéreo 2.0" else "Mono / Estéreo"

                val (presetIdx, presetName) = matchPreset(name, isW)

                currentDevice = AudioDeviceModel(
                    id = bestDevice.id,
                    name = name,
                    typeName = typeName,
                    isBluetooth = isBt,
                    isWired = isW,
                    isUsb = isU,
                    isSpeaker = isSpk,
                    batteryPercent = battery,
                    sampleRatesText = ratesText,
                    channelText = channelText,
                    recommendedPresetIndex = presetIdx,
                    recommendedPresetName = presetName
                )
                isHeadphonesConnected = isBt || isW || isU
                if (applyAutoEq) maybeApplyAutoEq(name, isBt, isW, isU, presetIdx)
                return
            }
        }

        // Fallback for older devices or empty device list
        @Suppress("DEPRECATION")
        val isWired = audioManager.isWiredHeadsetOn
        @Suppress("DEPRECATION")
        val isBt = audioManager.isBluetoothA2dpOn
        val name = when {
            isBt -> "Auriculares Bluetooth"
            isWired -> "Auriculares con cable"
            else -> "Altavoz del Teléfono"
        }
        val (presetIdx, presetName) = matchPreset(name, isWired)
        currentDevice = AudioDeviceModel(
            id = 0,
            name = name,
            typeName = if (isBt) "Bluetooth A2DP" else if (isWired) "Cable Jack 3.5mm" else "Altavoz Integrado",
            isBluetooth = isBt,
            isWired = isWired,
            isUsb = false,
            isSpeaker = !isBt && !isWired,
            batteryPercent = null,
            sampleRatesText = "48 kHz Hi-Fi",
            channelText = "Estéreo 2.0",
            recommendedPresetIndex = presetIdx,
            recommendedPresetName = presetName
        )
        isHeadphonesConnected = isBt || isWired
    }

    private fun AudioDeviceInfo.isBluetooth(): Boolean {
        return type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
               type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
               (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_HEADSET) ||
               (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
    }

    private fun AudioDeviceInfo.isWired(): Boolean {
        return type == AudioDeviceInfo.TYPE_WIRED_HEADSET || type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
    }

    private fun AudioDeviceInfo.isUsb(): Boolean {
        return type == AudioDeviceInfo.TYPE_USB_DEVICE || type == AudioDeviceInfo.TYPE_USB_HEADSET
    }

    private fun queryBluetoothBattery(deviceName: String): Int? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        try {
            @Suppress("DEPRECATION")
            val adapter = BluetoothAdapter.getDefaultAdapter() ?: return null
            val bonded = adapter.bondedDevices ?: return null
            for (dev in bonded) {
                val devName = try { dev.name } catch (_: SecurityException) { null }
                if (devName != null && (devName.equals(deviceName, true) || deviceName.contains(devName, true) || devName.contains(deviceName, true))) {
                    try {
                        val batteryMethod = dev.javaClass.getMethod("getBatteryLevel")
                        val level = batteryMethod.invoke(dev) as? Int
                        if (level != null && level in 0..100) {
                            return level
                        }
                    } catch (e: Exception) {
                        AppLog.d(TAG, "No se pudo leer la batería por reflexión del auricular", e)
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.d(TAG, "Fallo al consultar la batería de dispositivos Bluetooth", e)
        }
        return null
    }

    private fun matchPreset(name: String, isWired: Boolean): Pair<Int?, String?> {
        val lower = name.lowercase()
        return when {
            lower.contains("airpod") -> Pair(8, "AirPods / AirPods Pro")
            lower.contains("sony") || lower.contains("wh-1000") || lower.contains("wf-1000") -> Pair(9, "Sony WH/WF-1000XM4 & XM5")
            lower.contains("galaxy") || lower.contains("buds") -> Pair(10, "Samsung Galaxy Buds")
            lower.contains("jbl") -> Pair(11, "JBL Tune Series")
            lower.contains("beats") -> Pair(13, "Beats Studio & Solo")
            lower.contains("sennheiser") || lower.contains("momentum") -> Pair(14, "Sennheiser Momentum / HD")
            lower.contains("moondrop") -> Pair(16, "Moondrop Harman Target")
            lower.contains("ath-m") || lower.contains("audio-technica") -> Pair(17, "Audio-Technica ATH-M50x")
            lower.contains("bose") -> Pair(7, "Bose QuietComfort Hi-Fi")
            lower.contains("boombox") || lower.contains("soundcore") || lower.contains("anker") ||
                lower.contains("tronsmart") || lower.contains("marshall") || lower.contains("speaker") -> Pair(15, "Altavoz Bluetooth Party")
            lower.contains("car") || lower.contains("auto") || lower.contains("pioneer") ||
                lower.contains("kenwood") || lower.contains("toyota") || lower.contains("honda") ||
                lower.contains("ford") || lower.contains("hyundai") || lower.contains("kia") ||
                lower.contains("chevrolet") || lower.contains("mazda") || lower.contains("nissan") -> Pair(4, "Car Audio")
            lower.contains("kz") || lower.contains("iem") || isWired -> Pair(12, "Monitores In-Ear (KZ / IEM Studio)")
            else -> Pair(null, null)
        }
    }

    fun setVolume(volume: Int) {
        val clamped = volume.coerceIn(0, maxVolume)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0)
        currentVolume = clamped
    }

    // Play Stereo Test Tone: 523.25 Hz Left or 659.25 Hz Right only
    fun playTestTone(isLeft: Boolean) {
        scope.launch {
            try {
                val sampleRate = 44100
                val durationSeconds = 0.7
                val numSamples = (sampleRate * durationSeconds).toInt()
                val buffer = ShortArray(numSamples * 2)

                val freq = if (isLeft) 523.25 else 659.25
                for (i in 0 until numSamples) {
                    val t = i.toDouble() / sampleRate
                    val envelope = 0.5 * (1 - cos(2 * PI * i / numSamples))
                    val sample = (sin(2 * PI * freq * t) * envelope * Short.MAX_VALUE * 0.75).toInt().toShort()

                    if (isLeft) {
                        buffer[i * 2] = sample
                        buffer[i * 2 + 1] = 0
                    } else {
                        buffer[i * 2] = 0
                        buffer[i * 2 + 1] = sample
                    }
                }

                val bufferSizeBytes = buffer.size * 2
                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferSizeBytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                audioTrack.write(buffer, 0, buffer.size)
                audioTrack.play()

                delay((durationSeconds * 1000).toLong() + 100)
                audioTrack.stop()
                audioTrack.release()
            } catch (e: Exception) {
                AppLog.w(TAG, "Fallo al reproducir el tono de prueba estéreo", e)
            }
        }
    }
}
