package com.auraplayer.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.auraplayer.audio.SleepTimerLogic
import com.auraplayer.audio.SleepTimerManager
import com.auraplayer.audio.SleepTimerMode
import com.auraplayer.audio.SleepTimerState
import com.auraplayer.audio.SmartSleepSensorManager
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteAtmosphereLayer
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteChamferButton
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.deathnote.deathNoteAccentColor
import com.auraplayer.ui.deathnote.deathNoteCornerTicks
import com.auraplayer.ui.motion.MotionGate
import com.auraplayer.ui.motion.rememberInfiniteTransition
import com.auraplayer.ui.theme.CursedSerifFamily
import com.auraplayer.ui.theme.rememberReducedMotion

/**
 * HUD modal "Hora de la Muerte": temporizador de sueño Death Note.
 *
 * - Modos: Off, 5, 15, 30, 45, 60 min y "Al final de la pista".
 * - Countdown monospace "HORA DE MUERTE // MM:SS" con tick sutil rojo/teal.
 * - Reduced motion: sin pulso ni glow (estado estático).
 */
@Composable
fun SleepTimerDialog(
    sleepTimerManager: SleepTimerManager,
    onDismiss: () -> Unit,
    onFinish: () -> Unit,
    isMysterious: Boolean = false
) {
    val context = LocalContext.current
    val state by sleepTimerManager.state.collectAsState()
    val reduced = rememberReducedMotion()
    val accent = deathNoteAccentColor(false)
    val tickColor = if (state.sleepTimerEndOfTrack) DeathNoteColors.ColdTeal else accent
    val active = state.isTimerActive || state.sleepTimerEndOfTrack
    val shape = ChamferShape(14.dp, cutTopStart = false, cutBottomEnd = true)
    val panelShape = ChamferShape(10.dp, cutTopStart = true, cutBottomEnd = true)

    // Tick sutil de reloj (sin pulso/glow con reduced motion).
    val livePulse = MotionGate.isInfiniteLoopEnabled(reduced)
    val pulseAlpha = if (active && livePulse) {
        val transition = rememberInfiniteTransition(label = "sleep_hud_tick")
        val p by transition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1000),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sleep_tick_alpha"
        )
        p
    } else 1f

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DeathNoteColors.InkBlack.copy(alpha = 0.78f)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(ChamferShape(0.dp, cutTopStart = false, cutBottomStart = false, cutBottomEnd = false))
            ) {
                DeathNoteAtmosphereLayer(
                    modifier = Modifier.fillMaxSize(),
                    isPlaying = active,
                    lMode = false
                )
            }

            Column(
                modifier = Modifier
                    .padding(horizontal = 18.dp)
                    .widthIn(max = 430.dp)
                    .fillMaxWidth()
                    .clip(shape)
                    .background(DeathNoteColors.Panel.copy(alpha = 0.96f))
                    .border(1.dp, tickColor.copy(alpha = 0.5f), shape)
                    .deathNoteCornerTicks(color = tickColor.copy(alpha = 0.8f), length = 8.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                // Cabecera
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "HUD // HORA DE LA MUERTE",
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                            color = tickColor.copy(alpha = 0.9f * pulseAlpha)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Temporizador de Sueño",
                            fontFamily = CursedSerifFamily,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = DeathNoteColors.Bone
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar temporizador",
                            tint = DeathNoteColors.Bone,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // HUD countdown
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(panelShape)
                        .background(DeathNoteColors.Void.copy(alpha = 0.92f))
                        .border(
                            1.dp,
                            tickColor.copy(alpha = (if (active) 0.6f else 0.25f) * pulseAlpha),
                            panelShape
                        )
                        .padding(horizontal = 14.dp, vertical = 16.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = hudTitle(state),
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp,
                            color = if (active) DeathNoteColors.Bone else DeathNoteColors.Muted,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = hudSubtitle(state),
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = tickColor.copy(alpha = if (active) 0.9f * pulseAlpha else 0.6f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        // Barra de progreso/tick sutil
                        val fraction = progressFraction(state)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(ChamferShape(0.dp))
                                .background(DeathNoteColors.PanelElevated)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                                    .height(3.dp)
                                    .background(tickColor.copy(alpha = if (active) pulseAlpha else 0.35f))
                            )
                        }
                        if (state.sleepTimerEndOfTrack) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "FADE 4 S + PAUSA LIMPIA AL TERMINAR",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 8.5.sp,
                                letterSpacing = 1.0.sp,
                                color = DeathNoteColors.Muted,
                                textAlign = TextAlign.Center
                            )
                        } else if (state.isTimerActive) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "FADE 10 S AL FINAL · EL RELOJ SIGUE EN PAUSA",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 8.5.sp,
                                letterSpacing = 1.0.sp,
                                color = DeathNoteColors.Muted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Acciones de temporizador activo
                if (state.isTimerActive && state.sleepTimerMode.isTimed) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DeathNoteChamferButton(
                            onClick = { sleepTimerManager.extendTimer(10) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "+10 MIN",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = DeathNoteColors.Bone,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                        DeathNoteChamferButton(
                            onClick = { sleepTimerManager.extendTimer(15) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "+15 MIN",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = DeathNoteColors.Bone,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (active) {
                    DeathNoteChamferButton(
                        onClick = { sleepTimerManager.cancelTimer() },
                        modifier = Modifier.fillMaxWidth(),
                        active = true,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "CANCELAR // RESTAURAR VOLUMEN",
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.0.sp,
                            color = accent,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                // Presets
                Text(
                    text = "MODOS DEL RELOJ",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.3.sp,
                    color = DeathNoteColors.Muted
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(5, 15, 30).forEach { minutes ->
                        PresetButton(
                            label = "$minutes MIN",
                            selected = state.sleepTimerMode == SleepTimerMode.fromMinutes(minutes) && state.isTimerActive,
                            accent = accent,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                sleepTimerManager.startTimer(minutes, onFinish)
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(45, 60).forEach { minutes ->
                        PresetButton(
                            label = "$minutes MIN",
                            selected = state.sleepTimerMode == SleepTimerMode.fromMinutes(minutes) && state.isTimerActive,
                            accent = accent,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                sleepTimerManager.startTimer(minutes, onFinish)
                            }
                        )
                    }
                    PresetButton(
                        label = "OFF",
                        selected = !active,
                        accent = DeathNoteColors.ColdTeal,
                        modifier = Modifier.weight(1f),
                        onClick = { sleepTimerManager.cancelTimer() }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                PresetButton(
                    label = "AL FINAL DE LA PISTA",
                    selected = state.sleepTimerEndOfTrack,
                    accent = DeathNoteColors.ColdTeal,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { sleepTimerManager.startEndOfTrackTimer(onFinish) }
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Sensor de cama (compatibilidad)
                val bedSensorManager = remember { SmartSleepSensorManager.getInstance(context) }
                var isBedSensorActive by remember { mutableStateOf(bedSensorManager.isBedSensorEnabled) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(panelShape)
                        .background(DeathNoteColors.Void.copy(alpha = 0.85f))
                        .border(1.dp, DeathNoteColors.PanelBorderSoft, panelShape)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SENSOR DE CAMA",
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp,
                            color = DeathNoteColors.Bone
                        )
                        Text(
                            text = "Fade-out al detectar inmovilidad",
                            fontFamily = DeathNoteBodyFamily,
                            fontSize = 11.sp,
                            color = DeathNoteColors.Muted
                        )
                    }
                    Switch(
                        checked = isBedSensorActive,
                        onCheckedChange = {
                            isBedSensorActive = it
                            bedSensorManager.isBedSensorEnabled = it
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = DeathNoteColors.Bone,
                            checkedTrackColor = DeathNoteColors.ColdTeal,
                            uncheckedThumbColor = DeathNoteColors.Muted,
                            uncheckedTrackColor = DeathNoteColors.PanelElevated
                        )
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "// REDUCED MOTION: SIN PULSO NI GLOW",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 8.sp,
                    letterSpacing = 0.8.sp,
                    color = DeathNoteColors.Muted.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun PresetButton(
    label: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    DeathNoteChamferButton(
        onClick = onClick,
        modifier = modifier,
        active = selected,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            fontFamily = DeathNoteHudFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
            color = if (selected) accent else DeathNoteColors.Bone.copy(alpha = 0.85f),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
    }
}

private fun hudTitle(state: SleepTimerState): String = when {
    state.sleepTimerMode.isEndOfTrack -> {
        if (state.sleepTimerRemainingMs > 0L) {
            "HORA DE MUERTE // ${SleepTimerLogic.formatMmSs(state.sleepTimerRemainingMs)}"
        } else {
            "HORA DE MUERTE // FIN DE PISTA"
        }
    }
    state.sleepTimerMode.isTimed && state.isTimerActive -> {
        SleepTimerLogic.hudLabel(state.sleepTimerRemainingMs)
    }
    else -> "HORA DE MUERTE // APAGADO"
}

private fun hudSubtitle(state: SleepTimerState): String = when {
    state.sleepTimerMode.isEndOfTrack -> "AL FINAL DE LA PISTA"
    state.sleepTimerMode.isTimed && state.isTimerActive -> {
        val mins = state.sleepTimerMode.minutes
        if (mins != null) "TEMPORIZADOR $mins MIN" else "TEMPORIZADOR ACTIVO"
    }
    state.isSmartSensorActive -> "DETECTOR DE SUEÑO"
    else -> "SIN TEMPORIZADOR"
}

private fun progressFraction(state: SleepTimerState): Float {
    if (state.sleepTimerMode.isTimed && state.isTimerActive) {
        val totalMs = (state.sleepTimerMode.minutes ?: 0) * 60_000L
        if (totalMs > 0L) {
            return (1f - (state.sleepTimerRemainingMs.toFloat() / totalMs.toFloat())).coerceIn(0f, 1f)
        }
        return 0f
    }
    if (state.sleepTimerEndOfTrack) {
        return if (state.isSleepFadeActive) state.fadeFactor.coerceIn(0f, 1f) else 0.35f
    }
    return 0f
}
