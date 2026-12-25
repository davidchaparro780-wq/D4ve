package com.auraplayer.ui.deathnote

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.ui.motion.rememberInfiniteTransition
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lógica pura de las cinemáticas exclusivas del creador (sin Android/Compose),
 * testeable en JVM: sello Shinigami giratorio, aura HUD, ojo ampliado con
 * pupila móvil y anillos de bienvenida.
 */
/** Intensidad configurable de las capas exclusivas del creador. */
enum class CreatorMotionLevel(
    val storageKey: String,
    val displayName: String,
    val summary: String
) {
    OFF("off", "Off", "Sin capas del creador"),
    SUAVE("suave", "Suave", "Sello, ojo y marco estáticos"),
    COMPLETO("completo", "Completo", "Sello giratorio, aura y barrido");

    companion object {
        fun fromKey(raw: String?): CreatorMotionLevel =
            entries.firstOrNull { it.storageKey == raw } ?: SUAVE
    }
}

/** Persistencia reactiva del nivel de cinemáticas del creador (default: Suave). */
object CreatorMotionPreferences {
    private const val PREFS_NAME = "dave_creator_motion"
    private const val KEY_LEVEL = "creator_motion_level"

    private val _level = MutableStateFlow(CreatorMotionLevel.SUAVE)
    val level: StateFlow<CreatorMotionLevel> = _level.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    fun initialize(context: Context) {
        val app = context.applicationContext ?: context
        if (appContext === app) return
        synchronized(this) {
            if (appContext === app) return
            appContext = app
            val prefs: SharedPreferences = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _level.value = CreatorMotionLevel.fromKey(prefs.getString(KEY_LEVEL, null))
        }
    }

    fun currentLevel(): CreatorMotionLevel = _level.value

    fun setLevel(context: Context, level: CreatorMotionLevel) {
        val app = context.applicationContext ?: context
        initialize(app)
        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_LEVEL, level.storageKey).apply()
        _level.value = level
    }

    internal fun setLevelForTest(level: CreatorMotionLevel) {
        _level.value = level
    }
}

@Composable
fun rememberCreatorMotionLevel(): CreatorMotionLevel {
    val context = LocalContext.current
    val preferences =
        remember(context) {
            CreatorMotionPreferences.initialize(context)
            CreatorMotionPreferences
        }
    return preferences.level.collectAsState().value
}

object CreatorCinematicsLogic {
    const val SIGIL_ROTATION_PERIOD_MS = 48_000L
    const val AURA_PULSE_PERIOD_MS = 3_600L
    const val EYE_BLINK_PERIOD_MS = 12_000L
    const val CREATOR_SWEEP_PERIOD_MS = 7_000L
    const val WELCOME_RING_PERIOD_MS = 9_000L
    const val MAX_SIGIL_ALPHA = 0.16f

    private fun norm(value: Float): Float =
        if (value.isNaN()) 0f else value.coerceIn(0f, 1f)

    /** Defensa en profundidad: solo la cuenta del creador renderiza estas capas. */
    fun shouldRender(isCreator: Boolean): Boolean = isCreator

    /** Nivel configurable: el creador puede apagar o moderar sus capas. */
    fun shouldRender(isCreator: Boolean, level: CreatorMotionLevel): Boolean =
        isCreator && level != CreatorMotionLevel.OFF

    fun isAnimated(level: CreatorMotionLevel): Boolean =
        level == CreatorMotionLevel.COMPLETO

    fun sigilRotation(phase: Float): Float = norm(phase) * 360f

    fun auraPulse(phase: Float): Float {
        val p = norm(phase)
        return ((sin(p * 2f * PI.toFloat() - PI.toFloat() / 2f) + 1f) * 0.5f).coerceIn(0f, 1f)
    }

    fun sigilAlpha(phase: Float): Float {
        val p = norm(phase)
        val wave = (sin(p * 2f * PI.toFloat()) + 1f) * 0.5f
        return (0.06f + (MAX_SIGIL_ALPHA - 0.06f) * wave).coerceIn(0f, MAX_SIGIL_ALPHA)
    }

    fun cornerArmLength(width: Float, height: Float): Float =
        minOf(width.coerceAtLeast(0f), height.coerceAtLeast(0f)) * 0.075f

    // --- Ojo de Shinigami ampliado ---

    fun eyeBlinkOpenness(phase: Float): Float {
        val p = norm(phase)
        val dist = kotlin.math.abs(p - 0.5f)
        return if (dist < 0.025f) (dist / 0.025f).coerceIn(0.06f, 1f) else 1f
    }

    fun eyePupilShift(phase: Float): Float {
        val p = norm(phase)
        return (sin(p * 2f * PI.toFloat()) * 0.85f).coerceIn(-1f, 1f)
    }

    // --- Anillos de bienvenida ---

    fun welcomeRingRadius(progress: Float, maxRadius: Float): Float {
        val p = norm(progress)
        val eased = 1f - (1f - p) * (1f - p)
        return maxRadius.coerceAtLeast(0f) * eased
    }

    fun welcomeRingAlpha(progress: Float): Float {
        val p = norm(progress)
        if (p <= 0f || p >= 1f) return 0f
        return (sin(PI.toFloat() * p) * 0.85f).coerceIn(0f, 0.85f)
    }
}

/**
 * Capa exclusiva del creador sobre el reproductor: marco HUD chamferado con
 * esquinas y rieles suaves, sello Shinigami giratorio con ojo central,
 * barrido de escaneo y etiqueta SYS://CREATOR. No bloquea toques y queda
 * estática con reduced motion o en segundo plano.
 */
@Composable
fun CreatorAuraOverlay(
    isCreator: Boolean,
    isPlaying: Boolean,
    lMode: Boolean,
    modifier: Modifier = Modifier
) {
    if (!CreatorCinematicsLogic.shouldRender(isCreator)) return
    val motionLevel = rememberCreatorMotionLevel()
    if (!CreatorCinematicsLogic.shouldRender(isCreator, motionLevel)) return
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val live = isPlaying && inForeground && !reduced &&
        CreatorCinematicsLogic.isAnimated(motionLevel)

    var auraPhase = 0.25f
    var sigilPhase = 0.18f
    var eyePhase = 0.20f
    var sweepPhase = 0.35f
    if (live) {
        val transition = rememberInfiniteTransition(label = "creator_aura")
        val a by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    CreatorCinematicsLogic.AURA_PULSE_PERIOD_MS.toInt(),
                    easing = LinearEasing
                ),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "creator_aura_phase"
        )
        val s by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    CreatorCinematicsLogic.SIGIL_ROTATION_PERIOD_MS.toInt(),
                    easing = LinearEasing
                ),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "creator_sigil_phase"
        )
        val e by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    CreatorCinematicsLogic.EYE_BLINK_PERIOD_MS.toInt(),
                    easing = LinearEasing
                ),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "creator_eye_phase"
        )
        val sw by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    CreatorCinematicsLogic.CREATOR_SWEEP_PERIOD_MS.toInt(),
                    easing = LinearEasing
                ),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "creator_sweep_phase"
        )
        auraPhase = a
        sigilPhase = s
        eyePhase = e
        sweepPhase = sw
    }

    val accent = deathNoteAccentColor(lMode)
    val opposite = if (lMode) DeathNoteColors.BloodRed else DeathNoteColors.ColdTeal
    val pulse = if (live) CreatorCinematicsLogic.auraPulse(auraPhase) else 0.45f
    val sigilAlpha = if (live) CreatorCinematicsLogic.sigilAlpha(sigilPhase) else 0.08f
    val rotation = CreatorCinematicsLogic.sigilRotation(sigilPhase)

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val cx = w * 0.5f
            val cy = h * 0.42f
            val r = minOf(w, h) * 0.30f

            // 1) Sello Shinigami giratorio detrás del área central.
            rotate(degrees = rotation, pivot = Offset(cx, cy)) {
                val ringColor = accent.copy(alpha = sigilAlpha)
                drawCircle(
                    color = ringColor,
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.4.dp.toPx())
                )
                drawCircle(
                    color = ringColor.copy(alpha = sigilAlpha * 0.65f),
                    radius = r * 0.86f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.dp.toPx())
                )
                for (i in 0 until 8) {
                    val ang = Math.toRadians(i * 45.0)
                    val hx = cx + cos(ang).toFloat() * r * 0.93f
                    val hy = cy + sin(ang).toFloat() * r * 0.93f
                    val hr = r * 0.085f
                    val hex = Path().apply {
                        for (k in 0..5) {
                            val a = Math.toRadians(60.0 * k - 90.0)
                            val px = hx + cos(a).toFloat() * hr
                            val py = hy + sin(a).toFloat() * hr
                            if (k == 0) moveTo(px, py) else lineTo(px, py)
                        }
                        close()
                    }
                    drawPath(
                        path = hex,
                        color = accent.copy(alpha = (sigilAlpha * 1.4f).coerceIn(0f, 0.26f)),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
                for (i in 0 until 16) {
                    val ang = Math.toRadians(i * 22.5)
                    val inner = r * 1.02f
                    val outer = r * (if (i % 4 == 0) 1.10f else 1.06f)
                    drawLine(
                        color = opposite.copy(alpha = (sigilAlpha * 0.9f).coerceIn(0f, 0.20f)),
                        start = Offset(
                            cx + cos(ang).toFloat() * inner,
                            cy + sin(ang).toFloat() * inner
                        ),
                        end = Offset(
                            cx + cos(ang).toFloat() * outer,
                            cy + sin(ang).toFloat() * outer
                        ),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            }

            // Ojo central del sello: no rota, su pupila sigue el ritmo.
            val eyeW = r * 0.72f
            val eyeH = r * 0.34f
            val eyeAlpha = (sigilAlpha * 1.25f).coerceIn(0f, 0.22f)
            val eye = Path().apply {
                moveTo(cx - eyeW, cy)
                quadraticTo(cx, cy - eyeH, cx + eyeW, cy)
                quadraticTo(cx, cy + eyeH, cx - eyeW, cy)
                close()
            }
            drawPath(eye, accent.copy(alpha = eyeAlpha), style = Stroke(width = 1.6.dp.toPx()))
            val shift = CreatorCinematicsLogic.eyePupilShift(eyePhase) * eyeW * 0.20f
            drawCircle(
                color = accent.copy(alpha = (eyeAlpha * 1.2f).coerceIn(0f, 0.28f)),
                radius = eyeH * 0.72f,
                center = Offset(cx + shift, cy)
            )
            drawCircle(
                color = DeathNoteColors.Void.copy(alpha = 0.85f),
                radius = eyeH * 0.30f,
                center = Offset(cx + shift, cy)
            )
            drawCircle(
                color = DeathNoteColors.HoloWhite.copy(alpha = eyeAlpha),
                radius = eyeH * 0.10f,
                center = Offset(cx + shift - eyeH * 0.16f, cy - eyeH * 0.16f)
            )

            // 2) Barrido horizontal de escaneo de creador (solo live).
            if (live) {
                val sy = sweepPhase * h
                drawLine(
                    color = accent.copy(alpha = 0.16f),
                    start = Offset(0f, sy),
                    end = Offset(w, sy),
                    strokeWidth = 1.2.dp.toPx()
                )
                drawLine(
                    color = DeathNoteColors.HoloWhite.copy(alpha = 0.10f),
                    start = Offset(0f, sy + 2.dp.toPx()),
                    end = Offset(w, sy + 2.dp.toPx()),
                    strokeWidth = 0.8.dp.toPx()
                )
            }

            // 3) Marco HUD: esquinas chamferadas, rieles y muescas.
            val inset = 9.dp.toPx()
            val arm = CreatorCinematicsLogic.cornerArmLength(w, h)
            val frameAlpha = 0.34f + 0.34f * pulse
            val frame = accent.copy(alpha = frameAlpha)
            val frameW = 1.6.dp.toPx()
            drawLine(frame, Offset(inset, inset + arm), Offset(inset, inset), frameW)
            drawLine(frame, Offset(inset, inset), Offset(inset + arm, inset), frameW)
            drawLine(frame, Offset(w - inset - arm, inset), Offset(w - inset, inset), frameW)
            drawLine(frame, Offset(w - inset, inset), Offset(w - inset, inset + arm), frameW)
            drawLine(frame, Offset(inset, h - inset - arm), Offset(inset, h - inset), frameW)
            drawLine(frame, Offset(inset, h - inset), Offset(inset + arm, h - inset), frameW)
            drawLine(frame, Offset(w - inset - arm, h - inset), Offset(w - inset, h - inset), frameW)
            drawLine(frame, Offset(w - inset, h - inset - arm), Offset(w - inset, h - inset), frameW)

            val innerInset = inset + 4.dp.toPx()
            val innerArm = arm * 0.42f
            val innerFrame = accent.copy(alpha = frameAlpha * 0.55f)
            drawLine(innerFrame, Offset(innerInset, innerInset + innerArm), Offset(innerInset, innerInset), 1.dp.toPx())
            drawLine(innerFrame, Offset(innerInset, innerInset), Offset(innerInset + innerArm, innerInset), 1.dp.toPx())
            drawLine(innerFrame, Offset(w - innerInset - innerArm, innerInset), Offset(w - innerInset, innerInset), 1.dp.toPx())
            drawLine(innerFrame, Offset(w - innerInset, innerInset), Offset(w - innerInset, innerInset + innerArm), 1.dp.toPx())
            drawLine(innerFrame, Offset(innerInset, h - innerInset - innerArm), Offset(innerInset, h - innerInset), 1.dp.toPx())
            drawLine(innerFrame, Offset(innerInset, h - innerInset), Offset(innerInset + innerArm, h - innerInset), 1.dp.toPx())
            drawLine(innerFrame, Offset(w - innerInset - innerArm, h - innerInset), Offset(w - innerInset, h - innerInset), 1.dp.toPx())
            drawLine(innerFrame, Offset(w - innerInset, h - innerInset - innerArm), Offset(w - innerInset, h - innerInset), 1.dp.toPx())

            val railColor = accent.copy(alpha = 0.10f + 0.10f * pulse)
            drawLine(railColor, Offset(inset, h * 0.30f), Offset(inset, h * 0.70f), 1.dp.toPx())
            drawLine(railColor, Offset(w - inset, h * 0.30f), Offset(w - inset, h * 0.70f), 1.dp.toPx())
            val tickColor = accent.copy(alpha = 0.22f + 0.18f * pulse)
            for (i in 0 until 5) {
                val ty = h * (0.34f + i * 0.08f)
                drawLine(tickColor, Offset(inset - 3.dp.toPx(), ty), Offset(inset + 3.dp.toPx(), ty), 1.dp.toPx())
                drawLine(tickColor, Offset(w - inset - 3.dp.toPx(), ty), Offset(w - inset + 3.dp.toPx(), ty), 1.dp.toPx())
            }
            for (i in 0 until 6) {
                val gx = w * ((i * 37 + 11) % 100) / 100f
                val gy = if (i % 2 == 0) inset + 10.dp.toPx() else h - inset - 10.dp.toPx()
                val gw = (8 + (i * 5) % 14).dp.toPx()
                drawRect(
                    color = opposite.copy(alpha = 0.22f * frameAlpha),
                    topLeft = Offset(gx, gy),
                    size = Size(gw, 1.4.dp.toPx())
                )
            }
        }

        // Etiqueta HUD de creador (simétrica al ojo Shinigami de la esquina).
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, top = 74.dp)
                .graphicsLayer { alpha = 0.72f + 0.28f * pulse }
                .clip(ChamferShape(5.dp))
                .background(DeathNoteColors.Void.copy(alpha = 0.62f))
                .border(1.dp, accent.copy(alpha = 0.55f), ChamferShape(5.dp))
                .padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SYS://CREATOR",
                fontFamily = DeathNoteHudFamily,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                color = accent,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = if (lMode) "L" else "KIRA",
                fontFamily = DeathNoteHudFamily,
                fontSize = 12.sp,
                lineHeight = 11.sp,
                color = DeathNoteColors.Bone.copy(alpha = 0.75f),
                maxLines = 1
            )
        }
    }
}
