package com.auraplayer.audio

import android.content.Context
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.auraplayer.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Temporizador de sueño "Hora de la Muerte".
 *
 * - Modos: Off, 5, 15, 30, 45, 60 min y "Al final de la pista".
 * - Countdown cada segundo (reloj real persistido por deadline absoluto).
 * - Fade de volumen a 0 en los últimos 10 s (lo aplica PlaybackService leyendo
 *   [globalTimedDeadlineMs] / [globalFadeFactor] en cada tick de 150 ms).
 * - End-of-track: fade en los últimos ~4 s y pausa limpia al terminar; PlaybackService
 *   activa `setPauseAtEndOfMediaItems(true)` para evitar doble avance.
 * - Cancelar restaura el volumen (factores globales a 1f y estado fade=1f).
 * - Sobrevive cambios de configuración/background mediante SharedPreferences.
 */
class SleepTimerManager(
    context: Context? = null,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Main),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val tickMs: Long = 1_000L,
    prefs: SharedPreferences? = null
) {
    private val prefs: SharedPreferences? = prefs ?: runCatching {
        val app = context?.applicationContext ?: context
        app?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }.getOrNull()

    private var timerJob: Job? = null
    private var deadlineMs: Long = 0L
    private var endOfTrackCallback: (() -> Unit)? = null
    private var onFinishCallback: (() -> Unit)? = null
    private var finishHandler: (() -> Unit)? = null
    private var pendingFinish: Boolean = false

    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    // Flujos de compatibilidad con la UI/overlay existentes.
    private val _remainingSeconds = MutableStateFlow(0)
    val remainingSeconds: StateFlow<Int> = _remainingSeconds.asStateFlow()

    private val _isTimerActive = MutableStateFlow(false)
    val isTimerActive: StateFlow<Boolean> = _isTimerActive.asStateFlow()

    private val _isEndOfTrackActive = MutableStateFlow(false)
    val isEndOfTrackActive: StateFlow<Boolean> = _isEndOfTrackActive.asStateFlow()

    private val _isSmartSensorActive = MutableStateFlow(false)
    val isSmartSensorActive: StateFlow<Boolean> = _isSmartSensorActive.asStateFlow()

    private val _fadeVolumeFactor = MutableStateFlow(1f)
    val fadeVolumeFactor: StateFlow<Float> = _fadeVolumeFactor.asStateFlow()

    private var sensorManager: SensorManager? = null
    private var sensorListener: SensorEventListener? = null
    private var lastMovementTime: Long = 0L

    companion object {
        private const val TAG = "SleepTimerManager"
        const val PREFS_NAME = "dave_sleep_timer"

        @Volatile
        private var sharedInstance: SleepTimerManager? = null

        /** Instancia única por proceso: comparte temporizador, deadline y finishHandler
         *  entre MainActivity, PlaybackService y el Quick Settings Tile. */
        fun getInstance(context: Context): SleepTimerManager {
            val app = context.applicationContext ?: context
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: SleepTimerManager(
                    context = app,
                    scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
                ).also { sharedInstance = it }
            }
        }
        const val KEY_MODE = "mode"
        const val KEY_DEADLINE = "deadline_ms"

        /** Factor combinado publicado para consumidores legados. */
        @Volatile
        var globalFadeFactor: Float = 1.0f

        /** Deadline absoluto del temporizador por tiempo (0 si inactivo). */
        @Volatile
        var globalTimedDeadlineMs: Long = 0L

        /** True mientras el modo "al final de la pista" está armado. */
        @Volatile
        var globalEndOfTrackActive: Boolean = false

        /** True mientras el fade de fin de pista está aplicándose. */
        @Volatile
        var globalEndOfTrackFadeActive: Boolean = false
    }

    init {
        restorePersistedState()
    }

    // ---------------------------------------------------------------------
    // API pública
    // ---------------------------------------------------------------------

    fun setFinishHandler(handler: (() -> Unit)?) {
        finishHandler = handler
        if (pendingFinish && handler != null) {
            pendingFinish = false
            handler.invoke()
        }
    }

    fun startTimer(minutes: Int, onFinish: (() -> Unit)? = null) {
        if (minutes <= 0) {
            cancelTimer()
            return
        }
        cancelTimerInternal(clearPersistence = false)
        val mode = SleepTimerMode.fromMinutes(minutes)
        val now = clock()
        deadlineMs = now + minutes * 60_000L
        onFinishCallback = onFinish
        endOfTrackCallback = null
        pendingFinish = false
        globalEndOfTrackActive = false
        globalEndOfTrackFadeActive = false
        globalTimedDeadlineMs = deadlineMs
        persistState(mode, deadlineMs)
        publishTimed(mode, deadlineMs, now)
        startTicker()
    }

    fun extendTimer(extraMinutes: Int = 10) {
        val current = _state.value
        if (!current.sleepTimerMode.isTimed || deadlineMs <= 0L) return
        val now = clock()
        deadlineMs += extraMinutes * 60_000L
        globalTimedDeadlineMs = deadlineMs
        persistState(current.sleepTimerMode, deadlineMs)
        publishTimed(current.sleepTimerMode, deadlineMs, now)
        if (timerJob?.isActive != true) startTicker()
    }

    fun startEndOfTrackTimer(onFinish: () -> Unit) {
        cancelTimerInternal(clearPersistence = false)
        val mode = SleepTimerMode.END_OF_TRACK
        deadlineMs = 0L
        endOfTrackCallback = onFinish
        onFinishCallback = null
        pendingFinish = false
        globalTimedDeadlineMs = 0L
        globalEndOfTrackActive = true
        globalEndOfTrackFadeActive = false
        globalFadeFactor = 1f
        persistState(mode, 0L)
        publish(
            mode = mode,
            remainingMs = 0L,
            endOfTrack = true,
            fadeActive = false,
            fadeFactor = 1f,
            timerActive = false,
            smart = false
        )
    }

    /**
     * Actualiza el tiempo restante de la pista para el modo end-of-track
     * (llamado desde el bucle de posición de MainActivity).
     */
    fun onPlaybackProgress(positionMs: Long, durationMs: Long) {
        val current = _state.value
        if (!current.sleepTimerMode.isEndOfTrack) return
        if (durationMs <= 0L) return
        val remaining = (durationMs - positionMs.coerceAtLeast(0L)).coerceAtLeast(0L)
        val fadeActive = SleepTimerLogic.isEndOfTrackFadeActive(remaining)
        val factor = if (fadeActive) {
            SleepTimerLogic.endOfTrackFadeFactor(positionMs, durationMs)
        } else 1f
        globalEndOfTrackFadeActive = fadeActive
        globalFadeFactor = factor
        publish(
            mode = SleepTimerMode.END_OF_TRACK,
            remainingMs = remaining,
            endOfTrack = true,
            fadeActive = fadeActive,
            fadeFactor = factor,
            timerActive = false,
            smart = false
        )
    }

    /**
     * Debe llamarse cuando termina la pista actual. Idempotente: si se dispara
     * dos veces (STATE_ENDED + transición AUTO) solo ejecuta la pausa una vez.
     */
    fun onTrackEnded() {
        if (!_state.value.sleepTimerMode.isEndOfTrack && !globalEndOfTrackActive) return
        val callback = endOfTrackCallback ?: finishHandler
        endOfTrackCallback = null
        onFinishCallback = null
        deadlineMs = 0L
        timerJob?.cancel()
        timerJob = null
        globalTimedDeadlineMs = 0L
        globalEndOfTrackActive = false
        globalEndOfTrackFadeActive = false
        globalFadeFactor = 1f
        persistState(SleepTimerMode.OFF, 0L)
        publish(
            mode = SleepTimerMode.OFF,
            remainingMs = 0L,
            endOfTrack = false,
            fadeActive = false,
            fadeFactor = 1f,
            timerActive = false,
            smart = false
        )
        invokeFinish(callback)
    }

    /** Cancela manualmente y restaura el volumen (factores a 1f). */
    fun cancelTimer() {
        cancelTimerInternal(clearPersistence = true)
    }

    fun getFormattedTime(): String {
        if (_state.value.sleepTimerMode.isEndOfTrack) return "Fin de canción"
        return SleepTimerLogic.formatMmSs(_state.value.sleepTimerRemainingMs)
    }

    // ---------------------------------------------------------------------
    // Sensor de sueño (compatibilidad)
    // ---------------------------------------------------------------------

    fun startSmartSensorTimer(context: Context, idleMinutes: Int, onFinish: () -> Unit) {
        cancelTimerInternal(clearPersistence = false)
        val idleMs = idleMinutes.coerceAtLeast(1) * 60_000L
        lastMovementTime = clock()
        deadlineMs = lastMovementTime + idleMs
        onFinishCallback = onFinish
        endOfTrackCallback = null
        pendingFinish = false
        globalTimedDeadlineMs = deadlineMs
        globalEndOfTrackActive = false

        try {
            sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            var lastX = 0f
            var lastY = 0f
            var lastZ = 0f
            sensorListener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    if (event == null) return
                    val x = event.values[0]
                    val y = event.values[1]
                    val z = event.values[2]
                    val delta = abs(x - lastX) + abs(y - lastY) + abs(z - lastZ)
                    lastX = x
                    lastY = y
                    lastZ = z
                    if (delta > 0.45f) {
                        lastMovementTime = clock()
                        deadlineMs = lastMovementTime + idleMs
                        globalTimedDeadlineMs = deadlineMs
                        globalFadeFactor = 1f
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
            sensorManager?.registerListener(sensorListener, accel, SensorManager.SENSOR_DELAY_UI)
        } catch (e: Exception) {
            AppLog.w(TAG, "Sensor de movimiento no disponible", e)
        }

        publish(
            mode = SleepTimerMode.CUSTOM,
            remainingMs = idleMs,
            endOfTrack = false,
            fadeActive = false,
            fadeFactor = 1f,
            timerActive = true,
            smart = true
        )
        startTicker(smart = true)
    }

    // ---------------------------------------------------------------------
    // Internos
    // ---------------------------------------------------------------------

    private fun cancelTimerInternal(clearPersistence: Boolean) {
        timerJob?.cancel()
        timerJob = null
        try {
            sensorListener?.let { sensorManager?.unregisterListener(it) }
        } catch (_: Exception) {
        }
        sensorListener = null
        sensorManager = null
        deadlineMs = 0L
        endOfTrackCallback = null
        onFinishCallback = null
        pendingFinish = false
        globalTimedDeadlineMs = 0L
        globalEndOfTrackActive = false
        globalEndOfTrackFadeActive = false
        globalFadeFactor = 1f
        if (clearPersistence) persistState(SleepTimerMode.OFF, 0L)
        publish(
            mode = SleepTimerMode.OFF,
            remainingMs = 0L,
            endOfTrack = false,
            fadeActive = false,
            fadeFactor = 1f,
            timerActive = false,
            smart = false
        )
    }

    private fun startTicker(smart: Boolean = false) {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive) {
                val now = clock()
                val remaining = (deadlineMs - now).coerceAtLeast(0L)
                if (remaining <= 0L) {
                    val callback = onFinishCallback ?: finishHandler
                    timerJob = null
                    deadlineMs = 0L
                    onFinishCallback = null
                    endOfTrackCallback = null
                    try {
                        sensorListener?.let { sensorManager?.unregisterListener(it) }
                    } catch (_: Exception) {
                    }
                    sensorListener = null
                    sensorManager = null
                    globalTimedDeadlineMs = 0L
                    globalEndOfTrackActive = false
                    globalEndOfTrackFadeActive = false
                    globalFadeFactor = 1f
                    persistState(SleepTimerMode.OFF, 0L)
                    publish(
                        mode = SleepTimerMode.OFF,
                        remainingMs = 0L,
                        endOfTrack = false,
                        fadeActive = false,
                        fadeFactor = 1f,
                        timerActive = false,
                        smart = false
                    )
                    invokeFinish(callback)
                    break
                }
                val mode = _state.value.sleepTimerMode
                publishTimed(mode, deadlineMs, now, smart = smart)
                delay(tickMs)
            }
        }
    }

    private fun publishTimed(
        mode: SleepTimerMode,
        deadline: Long,
        now: Long,
        smart: Boolean = false
    ) {
        val remaining = (deadline - now).coerceAtLeast(0L)
        val fadeActive = remaining in 1..SleepTimerLogic.FADE_WINDOW_MS
        val factor = SleepTimerLogic.fadeFactorForRemaining(remaining)
        globalTimedDeadlineMs = deadline
        globalEndOfTrackActive = false
        globalEndOfTrackFadeActive = false
        globalFadeFactor = factor
        publish(
            mode = mode,
            remainingMs = remaining,
            endOfTrack = false,
            fadeActive = fadeActive,
            fadeFactor = factor,
            timerActive = true,
            smart = smart
        )
    }

    private fun publish(
        mode: SleepTimerMode,
        remainingMs: Long,
        endOfTrack: Boolean,
        fadeActive: Boolean,
        fadeFactor: Float,
        timerActive: Boolean,
        smart: Boolean
    ) {
        _state.value = SleepTimerState(
            sleepTimerMode = mode,
            sleepTimerRemainingMs = remainingMs,
            sleepTimerEndOfTrack = endOfTrack,
            isSleepFadeActive = fadeActive,
            fadeFactor = fadeFactor,
            isTimerActive = timerActive,
            isSmartSensorActive = smart
        )
        _remainingSeconds.value = ((remainingMs + 999L) / 1000L).toInt()
        _fadeVolumeFactor.value = fadeFactor
        _isTimerActive.value = timerActive
        _isEndOfTrackActive.value = endOfTrack
        _isSmartSensorActive.value = smart
    }

    private fun invokeFinish(callback: (() -> Unit)?) {
        if (callback != null) {
            callback.invoke()
        } else {
            pendingFinish = true
        }
    }

    private fun persistState(mode: SleepTimerMode, deadline: Long) {
        val p = prefs ?: return
        try {
            if (mode == SleepTimerMode.OFF) {
                p.edit().remove(KEY_MODE).remove(KEY_DEADLINE).apply()
            } else {
                p.edit().putString(KEY_MODE, mode.name).putLong(KEY_DEADLINE, deadline).apply()
            }
        } catch (_: Exception) {
        }
    }

    private fun restorePersistedState() {
        val p = prefs ?: return
        val modeName = runCatching { p.getString(KEY_MODE, null) }.getOrNull() ?: return
        val mode = runCatching { SleepTimerMode.valueOf(modeName) }.getOrNull() ?: return
        if (mode.isTimed) {
            val savedDeadline = runCatching { p.getLong(KEY_DEADLINE, 0L) }.getOrDefault(0L)
            val now = clock()
            val remaining = savedDeadline - now
            if (savedDeadline > 0L && remaining > 0L) {
                deadlineMs = savedDeadline
                globalTimedDeadlineMs = savedDeadline
                publishTimed(mode, savedDeadline, now)
                startTicker()
            } else {
                // El temporizador expiró mientras la UI estaba destruida: pedir pausa al reconectar.
                pendingFinish = true
                persistState(SleepTimerMode.OFF, 0L)
            }
        } else if (mode == SleepTimerMode.END_OF_TRACK) {
            globalTimedDeadlineMs = 0L
            globalEndOfTrackActive = true
            globalEndOfTrackFadeActive = false
            globalFadeFactor = 1f
            publish(
                mode = mode,
                remainingMs = 0L,
                endOfTrack = true,
                fadeActive = false,
                fadeFactor = 1f,
                timerActive = false,
                smart = false
            )
        }
    }
}
