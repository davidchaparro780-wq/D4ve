package com.auraplayer.ui.deathnote

import androidx.compose.runtime.getValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.ui.motion.rememberInfiniteTransition
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion
import com.auraplayer.ui.viewmodel.PlayerEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

// Línea de muerte 40s, insignia/bienvenida de creador y botones chamferados.

@Composable
fun DeathNoteDeathTimer(
    positionMs: Long,
    durationMs: Long,
    fortySecondMarkReached: Boolean,
    skipEvent: PlayerEvent.SkipBeforeFortySeconds?,
    lMode: Boolean,
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    val accent = deathNoteAccentColor(lMode)
    val timerState = DeathNoteLogic.deathTimerState(positionMs, fortySecondMarkReached)
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(skipEvent) {
        if (skipEvent != null) {
            // Pulso de 400ms (solo opacidad con reduced motion)
            pulse.snapTo(1f)
            pulse.animateTo(0f, tween(DeathNoteLogic.DEATH_TIMER_PULSE_MS.toInt(), easing = FastOutSlowInEasing))
        }
    }
    val pulseValue = pulse.value
    val pulseText = skipEvent?.let { DeathNoteLogic.skipEventTimerText(it) }
    val pulseScale = DeathNoteLogic.deathPulseScale(reduced, pulseValue)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        // Línea roja de muerte cerca de la barra de progreso
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (timerState.sealed) 4.dp else 10.dp)
                .graphicsLayer {
                    scaleY = if (timerState.sealed) 1f else pulseScale
                    alpha = if (pulseValue > 0.01f) (0.45f + 0.55f * pulseValue) else 1f
                }
        ) {
            val w = size.width
            val h = size.height
            val y = h / 2f
            if (timerState.sealed) {
                drawLine(
                    color = DeathNoteColors.BloodRed.copy(alpha = 0.30f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
                // Marca de tinta sutil
                drawCircle(
                    color = DeathNoteColors.BloodRed.copy(alpha = 0.40f),
                    radius = h * 0.38f,
                    center = Offset(w * 0.5f, y)
                )
            } else {
                val remainingFraction = (timerState.secondsRemaining / 40f).coerceIn(0f, 1f)
                drawLine(
                    color = DeathNoteColors.BloodRed.copy(alpha = 0.22f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = accent.copy(alpha = (0.65f + 0.35f * pulseValue).coerceIn(0f, 1f)),
                    start = Offset(0f, y),
                    end = Offset(w * remainingFraction, y),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Square
                )
                // Punta de la línea
                val tipX = w * remainingFraction
                drawLine(
                    color = accent,
                    start = Offset(tipX, 0f),
                    end = Offset(tipX, h),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (timerState.sealed) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "✕",
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = DeathNoteColors.BloodRed
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "SELLADO",
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                        color = DeathNoteColors.BloodRed
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "†",
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 9.sp,
                        color = accent
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = timerState.label.orEmpty(),
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.1.sp,
                        color = accent
                    )
                }
            }
            if (pulseValue > 0.01f && pulseText != null) {
                Text(
                    text = pulseText,
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = accent,
                    modifier = Modifier.graphicsLayer { alpha = pulseValue }
                )
            } else {
                Text(
                    text = if (timerState.sealed) "SYS://SEALED" else "SYS://40s-RULE",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 8.5.sp,
                    letterSpacing = 0.8.sp,
                    color = DeathNoteColors.Muted
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Insignia de creador con pulso suave de 3s (solo creador, gated)
// ---------------------------------------------------------------------------

@Composable
fun DeathNoteCreatorBadge(
    isCreator: Boolean,
    lMode: Boolean,
    modifier: Modifier = Modifier
) {
    if (!isCreator) return
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val live = inForeground && !reduced
    var pulse = 0f
    if (live) {
        val transition = rememberInfiniteTransition(label = "dn_creator_badge")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(DeathNoteLogic.CREATOR_BADGE_PULSE_MS.toInt(), easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_creator_badge_phase"
        )
        pulse = ((sin(phase) + 1f) / 2f).coerceIn(0f, 1f)
    }
    val accent = if (lMode) DeathNoteColors.ColdTeal else DeathNoteColors.BloodRed
    val alpha = if (live) 0.62f + 0.38f * pulse else 0.92f
    Row(
        modifier = modifier
            .graphicsLayer { this.alpha = alpha }
            .clip(ChamferShape(5.dp))
            .background(accent.copy(alpha = 0.10f))
            .border(1.dp, accent.copy(alpha = 0.60f), ChamferShape(5.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(RoundedCornerShape(50))
                .background(accent)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = "CREADOR OFICIAL",
            fontFamily = DeathNoteHudFamily,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.1.sp,
            color = accent
        )
    }
}

// ---------------------------------------------------------------------------
// Bienvenida de creador (primera sesión del día)
// ---------------------------------------------------------------------------

@Composable
fun CreatorWelcomeOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    val view = LocalView.current
    val flashAlpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val eyeAlpha = remember { Animatable(0f) }
    val finished = remember { mutableStateOf(false) }
    val spec = DeathNoteLogic.creatorWelcomeSpec(
        isCreator = true,
        lastWelcomeDay = null,
        todayKey = "today",
        reducedMotion = reduced
    )

    LaunchedEffect(reduced) {
        if (finished.value) return@LaunchedEffect
        if (reduced) {
            // Reduced motion: sin flash rojo ni parpadeo; solo fade de opacidad.
            flashAlpha.snapTo(0f)
            eyeAlpha.snapTo(0.55f)
            textAlpha.snapTo(0f)
            textAlpha.animateTo(1f, tween(120))
            delay(120)
            textAlpha.animateTo(0f, tween(260))
            eyeAlpha.animateTo(0f, tween(260))
        } else {
            launch {
                flashAlpha.snapTo(0f)
                flashAlpha.animateTo(0.88f, tween(150, easing = FastOutSlowInEasing))
                flashAlpha.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
            }
            launch {
                eyeAlpha.snapTo(0f)
                eyeAlpha.animateTo(1f, tween(120))
                delay(120)
                eyeAlpha.animateTo(0f, tween(180))
            }
            launch {
                textAlpha.snapTo(0f)
                delay(180)
                textAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
                delay(360)
                textAlpha.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
            }
        }
        delay(spec.totalDurationMs)
        finished.value = true
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.90f)),
        contentAlignment = Alignment.Center
    ) {
        // Flash rojo full-screen de 300ms (opacidad animada, gated)
        if (!reduced && flashAlpha.value > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = flashAlpha.value }
                    .background(
                        Brush.radialGradient(
                            listOf(
                                DeathNoteColors.BloodRed.copy(alpha = 0.90f),
                                DeathNoteColors.BloodRed.copy(alpha = 0.35f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
        // Ojo de shinigami (parpadeo / blink)
        if (eyeAlpha.value > 0.005f) {
            Canvas(
                modifier = Modifier
                    .size(128.dp)
                    .graphicsLayer {
                        alpha = eyeAlpha.value
                        val blink = if (flashAlpha.value > 0.2f) 0.35f else 1f
                        scaleY = blink
                    }
            ) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val cy = h / 2f
                val eye = Path().apply {
                    moveTo(w * 0.06f, cy)
                    quadraticTo(cx, h * 0.05f, w * 0.94f, cy)
                    quadraticTo(cx, h * 0.95f, w * 0.06f, cy)
                    close()
                }
                drawPath(eye, DeathNoteColors.BloodRed.copy(alpha = 0.75f), style = Stroke(2.5.dp.toPx()))
                drawCircle(DeathNoteColors.BloodRed, radius = w * 0.17f, center = Offset(cx, cy))
                drawCircle(DeathNoteColors.Void, radius = w * 0.06f, center = Offset(cx, cy))
            }
        }
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .graphicsLayer { alpha = textAlpha.value },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "SYS://ACCESS // CREATOR",
                fontFamily = DeathNoteHudFamily,
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                color = DeathNoteColors.BloodRed
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = DeathNoteLogic.CREATOR_WELCOME_TEXT,
                fontFamily = DeathNoteTitleFamily,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp,
                color = DeathNoteColors.Bone,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(1.dp)
                    .background(DeathNoteColors.BloodRed)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Botón chamferado con corner ticks, glow y glitch micro de 60ms
// ---------------------------------------------------------------------------

@Composable
fun DeathNoteChamferButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    lMode: Boolean = false,
    active: Boolean = false,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    content: @Composable RowScope.() -> Unit
) {
    val accent = deathNoteAccentColor(lMode)
    val shape = ChamferShape(7.dp)
    val borderColor = if (active) accent.copy(alpha = 0.85f) else DeathNoteColors.PanelBorder
    val bgColor = if (active) accent.copy(alpha = 0.14f) else DeathNoteColors.Panel.copy(alpha = 0.92f)
    val tickColor = if (active) accent.copy(alpha = 0.85f) else DeathNoteColors.Bone.copy(alpha = 0.35f)
    Row(
        modifier = modifier
            .deathNoteGlitchPress(enabled = enabled)
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .deathNoteCornerTicks(color = tickColor, length = 5.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}
