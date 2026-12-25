package com.auraplayer.ui.motion

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Fuente única de verdad para "reduced motion" en todo DaVE Player.
 *
 * Lee las escalas globales de animación de Android y se mantiene reactiva mediante
 * un ContentObserver: si el usuario activa "Quitar animaciones" o cambia la escala
 * mientras la app está abierta, [reducedMotion] emite el nuevo valor y todas las
 * animaciones infinitas se detienen/colapsan a un estado estático.
 */
object MotionPreferences {
    private val _reducedMotion = MutableStateFlow(false)
    val reducedMotion: StateFlow<Boolean> = _reducedMotion.asStateFlow()

    val isReducedMotion: Boolean
        get() = _reducedMotion.value

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var observer: ContentObserver? = null

    @Volatile
    private var initialized: Boolean = false

    /** Registra el ContentObserver y calcula el estado inicial. Idempotente. */
    fun initialize(context: Context) {
        val app = context.applicationContext ?: context
        if (initialized && appContext === app) return
        synchronized(this) {
            if (initialized && appContext === app) return
            observer?.let { old ->
                runCatching { appContext?.contentResolver?.unregisterContentObserver(old) }
            }
            appContext = app
            val newObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    refreshFromSystem()
                }

                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    refreshFromSystem()
                }
            }
            val resolver = app.contentResolver
            listOf(
                Settings.Global.ANIMATOR_DURATION_SCALE,
                Settings.Global.TRANSITION_ANIMATION_SCALE,
                Settings.Global.WINDOW_ANIMATION_SCALE
            ).forEach { key ->
                runCatching {
                    resolver.registerContentObserver(Settings.Global.getUriFor(key), false, newObserver)
                }
            }
            observer = newObserver
            initialized = true
            refreshFromSystem()
        }
    }

    /** Relee las escalas del sistema (también invocado por el ContentObserver). */
    fun refreshFromSystem() {
        val ctx = appContext ?: return
        _reducedMotion.value = computeReducedMotion(
            readScale(ctx, Settings.Global.ANIMATOR_DURATION_SCALE),
            readScale(ctx, Settings.Global.TRANSITION_ANIMATION_SCALE),
            readScale(ctx, Settings.Global.WINDOW_ANIMATION_SCALE)
        )
    }

    fun readScale(context: Context, key: String): Float {
        return try {
            Settings.Global.getFloat(context.contentResolver, key, 1f)
        } catch (_: Throwable) {
            1f
        }
    }

    /**
     * Regla pura y testeable:
     * - ANIMATOR_DURATION_SCALE == 0f (animaciones desactivadas) => reduced motion
     * - TRANSITION_ANIMATION_SCALE == 0f => reduced motion
     * - WINDOW_ANIMATION_SCALE == 0f => reduced motion
     */
    fun computeReducedMotion(
        animatorDurationScale: Float,
        transitionAnimationScale: Float,
        windowAnimationScale: Float = 1f
    ): Boolean {
        return animatorDurationScale == 0f ||
            transitionAnimationScale == 0f ||
            windowAnimationScale == 0f
    }

    fun isReducedMotionActive(context: Context): Boolean {
        return computeReducedMotion(
            readScale(context, Settings.Global.ANIMATOR_DURATION_SCALE),
            readScale(context, Settings.Global.TRANSITION_ANIMATION_SCALE),
            readScale(context, Settings.Global.WINDOW_ANIMATION_SCALE)
        )
    }

    /** Solo para tests JVM: fuerza el valor sin depender de Android. */
    internal fun setReducedMotionForTest(value: Boolean) {
        _reducedMotion.value = value
    }
}

/**
 * Flags explícitos de loops infinitos. Todos se derivan de un único booleano
 * ([MotionPreferences]) para que cualquier capa (UI, hooks Phase 3, tests)
 * consulte exactamente la misma decisión.
 */
data class MotionLoopFlags(
    val breathingTilt: Boolean = true,
    val ambientVignette: Boolean = true,
    val scanlines: Boolean = true,
    val grainShift: Boolean = true,
    val visualizerBars: Boolean = true,
    val creatorBadgePulse: Boolean = true,
    val trackArtReveal: Boolean = true
) {
    val anyEnabled: Boolean
        get() = breathingTilt || ambientVignette || scanlines || grainShift ||
            visualizerBars || creatorBadgePulse || trackArtReveal
}

/**
 * Decisión pura de gating para animaciones infinitas y hooks de Phase 3.
 * Un solo lugar para responder "¿debe correr este loop?".
 */
object MotionGate {
    const val BREATHING_TILT = "breathing_tilt"
    const val SCANLINES = "scanlines"
    const val AMBIENT = "ambient"
    const val VISUALIZER = "visualizer"
    const val CREATOR_BADGE = "creator_badge"
    const val GRAIN = "grain"
    const val TRACK_ART_REVEAL = "track_art_reveal"

    fun isInfiniteLoopEnabled(reducedMotion: Boolean): Boolean = !reducedMotion

    fun isLoopActive(kind: String, reducedMotion: Boolean): Boolean =
        kind.isNotBlank() && !reducedMotion

    /** Transiciones de pestañas y hojas: con reduced motion se muestran sin deslizamiento. */
    fun isSheetAnimationEnabled(reducedMotion: Boolean): Boolean = !reducedMotion

    fun isTransitionAnimationEnabled(reducedMotion: Boolean): Boolean = !reducedMotion

    /** Estado completo de loops: con reduced motion activo todo queda en false. */
    fun flags(reducedMotion: Boolean): MotionLoopFlags =
        if (reducedMotion) MotionLoopFlags(
            breathingTilt = false,
            ambientVignette = false,
            scanlines = false,
            grainShift = false,
            visualizerBars = false,
            creatorBadgePulse = false,
            trackArtReveal = false
        ) else MotionLoopFlags()

    /** Colapsa a un valor estático cuando reduced motion está activo. */
    fun gatedValue(reducedMotion: Boolean, initialValue: Float, animatedValue: Float): Float =
        if (reducedMotion) initialValue else animatedValue

    /**
     * Hook Phase 3: con reduced motion el reveal de carátula no progresa de forma
     * animada; se colapsa a un estado estático (0 si aún no se llegó a 40s, 1 si ya).
     */
    fun revealFraction(reducedMotion: Boolean, targetFraction: Float): Float {
        val clamped = targetFraction.coerceIn(0f, 1f)
        return if (reducedMotion) {
            if (clamped > 0f) 1f else 0f
        } else {
            clamped
        }
    }
}

/** Estado Compose reactivo de reduced motion respaldado por [MotionPreferences]. */
@Composable
fun rememberReducedMotionState(): Boolean {
    val context = LocalContext.current
    LaunchedEffect(context) { MotionPreferences.initialize(context) }
    val reduced by MotionPreferences.reducedMotion.collectAsState()
    return reduced
}
