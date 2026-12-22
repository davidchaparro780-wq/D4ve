package com.auraplayer.ui.deathnote

import androidx.compose.runtime.getValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.data.model.TrackMetadata
import com.auraplayer.ui.motion.rememberInfiniteTransition
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch

// HUD, Shinigami Eyes, metadatos técnicos y sello JUDGED.

@Composable
fun DeathNoteHudRow(
    metadata: TrackMetadata?,
    fallbackSource: String,
    fallbackBitrate: Int,
    isPlaying: Boolean,
    lMode: Boolean,
    sourceCooldownMs: Long = 0L,
    sourceBlocked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val source = metadata?.realSourceName?.takeIf { it.isNotBlank() }
        ?: fallbackSource.takeIf { it.isNotBlank() }
        ?: "local"
    val bitrate = metadata?.bitrateKbps?.takeIf { it > 0 } ?: fallbackBitrate.coerceAtLeast(0)
    val accent = deathNoteAccentColor(lMode)
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val live = isPlaying && inForeground && !reduced
    var tickIndex = 0
    if (live) {
        val transition = rememberInfiniteTransition(label = "dn_hud_ticks")
        val t by transition.animateFloat(
            initialValue = 0f,
            targetValue = 4f,
            animationSpec = infiniteRepeatable(
                animation = tween(800, easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_hud_tick"
        )
        tickIndex = t.toInt().coerceIn(0, 3)
    }
    val ticks = buildString {
        append("▮".repeat(tickIndex + 1))
        append("▯".repeat(3 - tickIndex))
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DeathNoteTypewriterText(
            text = "SYS://TRACK",
            color = DeathNoteColors.Bone.copy(alpha = 0.80f),
            fontFamily = DeathNoteHudFamily
        )
        HudSeparator(accent)
        DeathNoteTypewriterText(
            text = "SRC//${source.uppercase()}",
            color = accent,
            fontFamily = DeathNoteHudFamily
        )
        if (sourceCooldownMs > 0L || sourceBlocked) {
            Spacer(modifier = Modifier.width(5.dp))
            RyukBrokenAppleChip(
                remainingMs = if (sourceBlocked && sourceCooldownMs <= 0L) 60_000L else sourceCooldownMs,
                totalMs = 60_000L,
                labelPrefix = if (sourceBlocked) "FUENTE BLOQUEADA" else "FUENTE EN PAUSA"
            )
        }
        HudSeparator(accent)
        DeathNoteTypewriterText(
            text = "RATE//${bitrate}kbps",
            color = DeathNoteColors.HoloWhite.copy(alpha = 0.86f),
            fontFamily = DeathNoteHudFamily
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = ticks,
            fontFamily = DeathNoteHudFamily,
            fontSize = 8.sp,
            letterSpacing = 0.6.sp,
            color = accent.copy(alpha = 0.72f)
        )
    }
}

@Composable
private fun HudSeparator(accent: Color) {
    Text(
        text = " · ",
        fontFamily = DeathNoteHudFamily,
        fontSize = 9.sp,
        color = DeathNoteColors.Muted.copy(alpha = 0.8f)
    )
}

@Composable
fun DeathNoteTypewriterText(
    text: String,
    color: Color,
    fontFamily: androidx.compose.ui.text.font.FontFamily = DeathNoteHudFamily,
    fontSize: androidx.compose.ui.unit.TextUnit = 9.5.sp,
    fontWeight: FontWeight = FontWeight.Medium,
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(text, reduced) {
        if (reduced) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(DeathNoteLogic.HUD_TYPEWRITER_MS.toInt(), easing = LinearEasing))
        }
    }
    val visibleChars = (text.length * progress.value).toInt().coerceIn(0, text.length)
    val display = if (visibleChars >= text.length) text else text.take(visibleChars).padEnd(text.length, ' ')
    Text(
        text = display,
        fontFamily = fontFamily,
        fontSize = fontSize,
        fontWeight = fontWeight,
        letterSpacing = 0.9.sp,
        color = color,
        maxLines = 1,
        modifier = modifier
    )
}

// ---------------------------------------------------------------------------
// Shinigami Eyes: toggle, ojo parpadeante y panel de metadatos (blur -> sharp 120ms)
// ---------------------------------------------------------------------------

@Composable
fun ShinigamiEyesToggle(
    enabled: Boolean,
    lMode: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = deathNoteAccentColor(lMode)
    DeathNoteChamferButton(
        onClick = onToggle,
        modifier = modifier,
        lMode = lMode,
        active = enabled,
        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Visibility,
            contentDescription = "Shinigami Eyes",
            tint = if (enabled) accent else DeathNoteColors.Muted,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = "Shinigami Eyes",
            fontFamily = DeathNoteBodyFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = 0.6.sp,
            color = if (enabled) DeathNoteColors.Bone else DeathNoteColors.Muted
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = if (enabled) "ON" else "OFF",
            fontFamily = DeathNoteHudFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.5.sp,
            letterSpacing = 1.sp,
            color = if (enabled) accent else DeathNoteColors.Muted
        )
    }
}

/** Ojo rojo/teal que parpadea en la esquina; gated por reduced motion/foreground. */
@Composable
fun ShinigamiEyeCorner(
    active: Boolean,
    lMode: Boolean,
    isCreator: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (!active) return
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val live = inForeground && !reduced
    var phase = 0f
    if (live) {
        val transition = rememberInfiniteTransition(label = "dn_eye_blink")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(2400, easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "dn_eye_blink_phase"
        )
        phase = p
    }
    val blinkScaleY = if (live && phase in 0.86f..0.92f) 0.12f else 1f
    val accent = deathNoteAccentColor(lMode)
    val opposite = if (lMode) DeathNoteColors.BloodRed else DeathNoteColors.ColdTeal
    val glow = if (isCreator && live) {
        0.70f + 0.30f * kotlin.math.abs(kotlin.math.sin(phase * Math.PI.toFloat()))
    } else 1f
    val boxSize = if (isCreator) 38.dp else 32.dp
    Box(
        modifier = modifier
            .size(boxSize)
            .clip(ChamferShape(6.dp))
            .background(DeathNoteColors.Panel.copy(alpha = 0.88f))
            .border(
                width = if (isCreator) 1.4.dp else 1.dp,
                color = accent.copy(alpha = (if (isCreator) 0.88f else 0.70f) * glow),
                shape = ChamferShape(6.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (isCreator) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val rr = size.minDimension * 0.42f
                drawCircle(
                    color = accent.copy(alpha = 0.14f * glow),
                    radius = rr * 1.05f,
                    center = c
                )
                rotate(degrees = if (live) phase * 360f else 0f, pivot = c) {
                    val hex = Path().apply {
                        for (i in 0..5) {
                            val a = Math.toRadians(60.0 * i - 90.0)
                            val x = c.x + kotlin.math.cos(a).toFloat() * rr
                            val y = c.y + kotlin.math.sin(a).toFloat() * rr
                            if (i == 0) moveTo(x, y) else lineTo(x, y)
                        }
                        close()
                    }
                    drawPath(
                        path = hex,
                        color = accent.copy(alpha = 0.75f * glow),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
                for (i in 0 until 4) {
                    val a = Math.toRadians(i * 90.0 + if (live) phase * 360.0 else 0.0)
                    val r1 = rr * 1.00f
                    val r2 = rr * 1.12f
                    drawLine(
                        color = opposite.copy(alpha = 0.70f * glow),
                        start = Offset(
                            c.x + kotlin.math.cos(a).toFloat() * r1,
                            c.y + kotlin.math.sin(a).toFloat() * r1
                        ),
                        end = Offset(
                            c.x + kotlin.math.cos(a).toFloat() * r2,
                            c.y + kotlin.math.sin(a).toFloat() * r2
                        ),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            }
            // Esquinas y punto de estado
            drawLine(accent, Offset(0f, 6.dp.toPx()), Offset(0f, 0f), 1.dp.toPx())
            drawLine(accent, Offset(0f, 0f), Offset(6.dp.toPx(), 0f), 1.dp.toPx())
            drawCircle(
                color = accent,
                radius = 1.8.dp.toPx(),
                center = Offset(size.width - 5.dp.toPx(), 5.dp.toPx())
            )
        }
        Icon(
            imageVector = Icons.Default.Visibility,
            contentDescription = if (isCreator) "Shinigami Eyes de creador activo" else "Shinigami Eyes activo",
            tint = accent,
            modifier = Modifier
                .size(if (isCreator) 20.dp else 18.dp)
                .graphicsLayer { scaleY = blinkScaleY }
        )
    }
}

@Composable
fun DeathNoteMetadataPanel(
    metadata: TrackMetadata?,
    enabled: Boolean,
    lMode: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val reduced = rememberReducedMotion()
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduced) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(120, easing = FastOutSlowInEasing))
        }
    }
    val accent = deathNoteAccentColor(lMode)
    val lines = remember(metadata, enabled) {
        DeathNoteLogic.shinigamiMetadataLines(metadata, true)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = progress.value }
            .then(
                if (!reduced && progress.value < 0.99f) Modifier.blur(5.dp * (1f - progress.value))
                else Modifier
            )
            .deathNoteChamferPanel(
                cut = 8.dp,
                background = DeathNoteColors.Panel.copy(alpha = 0.92f),
                glowColor = accent.copy(alpha = 0.42f),
                borderWidth = 1.dp,
                hardShadow = 0.dp
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "// SHINIGAMI EYES · DATOS REALES",
                fontFamily = DeathNoteHudFamily,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = accent
            )
            Text(
                text = "RAW",
                fontFamily = DeathNoteHudFamily,
                fontSize = 8.sp,
                letterSpacing = 1.sp,
                color = DeathNoteColors.Muted
            )
        }
        lines.forEach { (label, value) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 9.sp,
                    letterSpacing = 0.5.sp,
                    color = DeathNoteColors.Muted,
                    modifier = Modifier.width(112.dp)
                )
                Text(
                    text = value,
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = DeathNoteColors.HoloWhite,
                    maxLines = 1
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Sello JUDGED (persistente, gated, oculto en modo L)
// ---------------------------------------------------------------------------

@Composable
fun DeathNoteSeal(
    visible: Boolean,
    lMode: Boolean,
    modifier: Modifier = Modifier,
    label: String = DeathNoteLogic.SEAL_LABEL,
    compact: Boolean = false
) {
    val show = visible && DeathNoteLogic.sealVisible(visible, lMode)
    if (!show) return
    val reduced = rememberReducedMotion()
    val scale = remember { Animatable(if (reduced) 1f else 1.8f) }
    val alpha = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduced) {
            scale.snapTo(1f)
            alpha.snapTo(1f)
        } else {
            launch { scale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 520f)) }
            alpha.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
        }
    }
    val shape = RoundedCornerShape(1.dp)
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
                rotationZ = -8f
            }
            .clip(shape)
            .background(DeathNoteColors.BloodRed.copy(alpha = 0.14f))
            .border(2.dp, DeathNoteColors.BloodRed, shape)
            .padding(horizontal = if (compact) 4.dp else 7.dp, vertical = if (compact) 2.dp else 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val pad = 3.dp.toPx()
            drawLine(
                color = DeathNoteColors.BloodRed.copy(alpha = 0.75f),
                start = Offset(pad, pad),
                end = Offset(w - pad, h - pad),
                strokeWidth = 1.1.dp.toPx()
            )
            drawLine(
                color = DeathNoteColors.BloodRed.copy(alpha = 0.75f),
                start = Offset(w - pad, pad),
                end = Offset(pad, h - pad),
                strokeWidth = 1.1.dp.toPx()
            )
        }
        Text(
            text = label,
            fontFamily = DeathNoteHudFamily,
            fontSize = if (compact) 7.5.sp else 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = if (compact) 1.sp else 1.6.sp,
            color = DeathNoteColors.BloodRed
        )
    }
}

// ---------------------------------------------------------------------------
// Regla de 40 segundos: línea de muerte + pulso SkipBeforeFortySeconds + SELLADO
// ---------------------------------------------------------------------------

