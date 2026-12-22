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
import androidx.compose.ui.graphics.drawscope.DrawScope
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
    var phase01 = 0f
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
        phase01 = (phase / (2f * PI).toFloat()).coerceIn(0f, 1f)
    }
    val accent = if (lMode) DeathNoteColors.ColdTeal else DeathNoteColors.BloodRed
    val alpha = if (live) 0.62f + 0.38f * pulse else 0.92f
    val glitchPx = if (live) CreatorCinematicsLogic.glitchOffset(phase01, 17) * 2.2f else 0f
    Row(
        modifier = modifier
            .graphicsLayer {
                this.alpha = alpha
                translationX = glitchPx
            }
            .clip(ChamferShape(5.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.68f), ChamferShape(5.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(modifier = Modifier.size(9.dp)) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension / 2f
            val hex = Path().apply {
                for (i in 0..5) {
                    val a = Math.toRadians(60.0 * i - 90.0)
                    val x = c.x + kotlin.math.cos(a).toFloat() * r
                    val y = c.y + kotlin.math.sin(a).toFloat() * r
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            drawPath(hex, accent, style = Stroke(width = 1.3.dp.toPx()))
            drawCircle(color = accent, radius = r * 0.34f, center = c)
        }
        Spacer(modifier = Modifier.width(6.dp))
        Column(verticalArrangement = Arrangement.Center) {
            Text(
                text = "CREADOR OFICIAL",
                fontFamily = DeathNoteHudFamily,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
                color = accent
            )
            Text(
                text = "SYS://OWNER · D4VE",
                fontFamily = DeathNoteHudFamily,
                fontSize = 6.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.9.sp,
                color = DeathNoteColors.Bone.copy(alpha = 0.72f)
            )
        }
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
    val ringProgress = remember { Animatable(0f) }
    val wingAlpha = remember { Animatable(0f) }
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
            ringProgress.snapTo(0f)
            wingAlpha.snapTo(0f)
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
                ringProgress.snapTo(0f)
                ringProgress.animateTo(1f, tween(1000, easing = LinearEasing))
            }
            launch {
                wingAlpha.snapTo(0f)
                wingAlpha.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
                delay(420)
                wingAlpha.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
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
        // Anillos Shinigami expansivos + alas de creador (solo sin reduced motion).
        if (!reduced && (ringProgress.value > 0.01f || wingAlpha.value > 0.01f)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val cy = h / 2f
                val accent = DeathNoteColors.BloodRed
                if (wingAlpha.value > 0.01f) {
                    val unit = minOf(w, h) * 0.13f
                    drawCreatorWelcomeWing(cx, cy, unit, -1f, wingAlpha.value, accent)
                    drawCreatorWelcomeWing(cx, cy, unit, 1f, wingAlpha.value, accent)
                }
                val rp = ringProgress.value
                val ringAlpha = CreatorCinematicsLogic.welcomeRingAlpha(rp)
                if (ringAlpha > 0.01f) {
                    val maxR = minOf(w, h) * 0.46f
                    val outer = CreatorCinematicsLogic.welcomeRingRadius(rp, maxR)
                    val inner = outer * 0.72f
                    drawCircle(
                        color = accent.copy(alpha = 0.55f * ringAlpha),
                        radius = outer,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                    drawCircle(
                        color = accent.copy(alpha = 0.35f * ringAlpha),
                        radius = inner,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                    val rot = rp * 120f
                    for (ring in 0..1) {
                        val rr = outer * (if (ring == 0) 1.12f else 0.82f)
                        for (k in 0 until 6) {
                            val a = Math.toRadians(60.0 * k + rot * (if (ring == 0) 1.0 else -1.5))
                            val px = cx + kotlin.math.cos(a).toFloat() * rr
                            val py = cy + kotlin.math.sin(a).toFloat() * rr
                            val hr = 10.dp.toPx()
                            val hex = Path().apply {
                                for (j in 0..5) {
                                    val ha = Math.toRadians(60.0 * j - 90.0)
                                    val hx = px + kotlin.math.cos(ha).toFloat() * hr
                                    val hy = py + kotlin.math.sin(ha).toFloat() * hr
                                    if (j == 0) moveTo(hx, hy) else lineTo(hx, hy)
                                }
                                close()
                            }
                            drawPath(
                                path = hex,
                                color = accent.copy(alpha = 0.55f * ringAlpha),
                                style = Stroke(width = 1.4.dp.toPx())
                            )
                        }
                    }
                    for (i in 0 until 24) {
                        val a = Math.toRadians(i * 15.0 + rot)
                        val r1 = outer * 1.20f
                        val r2 = outer * (if (i % 4 == 0) 1.30f else 1.25f)
                        drawLine(
                            color = DeathNoteColors.Bone.copy(alpha = 0.35f * ringAlpha),
                            start = Offset(cx + kotlin.math.cos(a).toFloat() * r1, cy + kotlin.math.sin(a).toFloat() * r1),
                            end = Offset(cx + kotlin.math.cos(a).toFloat() * r2, cy + kotlin.math.sin(a).toFloat() * r2),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
                // Columnas de glitch verticales mientras aparece el texto.
                val textA = textAlpha.value
                if (textA > 0.01f) {
                    for (i in 0 until 10) {
                        val gx = w * ((i * 29 + 7) % 100) / 100f
                        val jitter = CreatorCinematicsLogic.glitchOffset(rp, i) * 8.dp.toPx()
                        drawLine(
                            color = accent.copy(alpha = 0.16f * textA),
                            start = Offset(gx + jitter, 0f),
                            end = Offset(gx + jitter, h),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
            }
        }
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
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "// D4VE · ACCESO DE CREADOR",
                fontFamily = DeathNoteHudFamily,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp,
                color = DeathNoteColors.BloodRed.copy(alpha = 0.85f)
            )
        }
    }
}

private fun DrawScope.drawCreatorWelcomeWing(
    cx: Float,
    cy: Float,
    unit: Float,
    side: Float,
    alpha: Float,
    accent: Color
) {
    val wing = Path().apply {
        moveTo(cx + side * unit * 0.10f, cy - unit * 0.10f)
        quadraticTo(
            cx + side * unit * 1.05f,
            cy - unit * 0.92f,
            cx + side * unit * 1.72f,
            cy - unit * 0.28f
        )
        quadraticTo(
            cx + side * unit * 1.10f,
            cy - unit * 0.30f,
            cx + side * unit * 1.34f,
            cy + unit * 0.10f
        )
        quadraticTo(
            cx + side * unit * 0.88f,
            cy - unit * 0.08f,
            cx + side * unit * 0.98f,
            cy + unit * 0.38f
        )
        quadraticTo(
            cx + side * unit * 0.52f,
            cy + unit * 0.14f,
            cx + side * unit * 0.12f,
            cy + unit * 0.30f
        )
        close()
    }
    drawPath(wing, Color.Black.copy(alpha = 0.80f * alpha))
    drawPath(
        path = wing,
        color = accent.copy(alpha = 0.62f * alpha),
        style = Stroke(width = 1.6.dp.toPx())
    )
    for (i in 0 until 3) {
        val off = (0.12f + i * 0.18f) * unit
        drawLine(
            color = DeathNoteColors.Bone.copy(alpha = 0.30f * alpha),
            start = Offset(cx + side * unit * 0.24f, cy + unit * 0.04f + off * 0.25f),
            end = Offset(cx + side * unit * 1.28f, cy - unit * 0.26f + off * 0.30f),
            strokeWidth = 1.dp.toPx()
        )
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
