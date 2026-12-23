package com.auraplayer.ui.screens

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import com.auraplayer.ui.motion.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.auraplayer.audio.AuraHaptic
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.model.formatDurationMs
import com.auraplayer.ui.deathnote.DeathNoteColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Modo StandBy OLED Always-On Display (Estilo Reloj de Noche & AOD Inteligente)
 * Transforma DaVE Player en un dock de mesa de noche con reloj cyberpunk,
 * protección anti-quemado OLED (Pixel Shifter), rotación acelerada por GPU,
 * indicador de batería, barra de progreso ambiental y gestos táctiles.
 */
@Composable
fun StandByScreen(
    currentMedia: MediaModel?,
    isPlaying: Boolean,
    currentPositionMs: Long = 0L,
    durationMs: Long = 0L,
    onSeekTo: (Long) -> Unit = {},
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler {
        onClose()
    }

    val context = LocalContext.current
    val view = LocalView.current

    var currentTimeText by remember { mutableStateOf("") }
    var currentDateText by remember { mutableStateOf("") }
    var batteryText by remember { mutableStateOf("") }
    var isSuperDimMode by remember { mutableStateOf(false) }

    // Anti Burn-In OLED Pixel Shifter (desplaza periódicamente el contenido ±5px)
    var burnInOffsetX by remember { mutableFloatStateOf(0f) }
    var burnInOffsetY by remember { mutableFloatStateOf(0f) }

    val reducedMotion = com.auraplayer.ui.theme.rememberReducedMotion()
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            burnInOffsetX = 0f
            burnInOffsetY = 0f
            return@LaunchedEffect
        }
        while (true) {
            delay(60000L)
            burnInOffsetX = ((-5..5).random()).toFloat()
            burnInOffsetY = ((-5..5).random()).toFloat()
        }
    }

    // Monitor de batería y carga en tiempo real
    LaunchedEffect(Unit) {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        while (true) {
            try {
                val batteryIntent = context.registerReceiver(null, filter)
                val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
                if (level >= 0 && scale > 0) {
                    val pct = (level * 100) / scale
                    batteryText = if (isCharging) "CARGANDO $pct%" else "$pct%"
                }
            } catch (_: Exception) {}
            delay(15000L)
        }
    }

    // Actualizador de reloj en tiempo real
    LaunchedEffect(Unit) {
        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val dateFormat = SimpleDateFormat("EEEE, d 'de' MMMM", Locale("es", "ES"))
        while (true) {
            val now = Date()
            currentTimeText = timeFormat.format(now)
            currentDateText = dateFormat.format(now).replaceFirstChar { it.uppercase() }
            delay(1000L)
        }
    }

    // Rotación de vinilo continua
    val infiniteTransition = rememberInfiniteTransition(label = "standby_vinyl")
    val rotationAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "standby_rotation"
    )

    val contentAlpha = if (isSuperDimMode) 0.35f else 1.0f

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectHorizontalDragGestures { _, dragAmount ->
                    if (dragAmount > 60) {
                        AuraHaptic.heavy(view)
                        onPrevious()
                    } else if (dragAmount < -60) {
                        AuraHaptic.heavy(view)
                        onNext()
                    }
                }
            },
        color = Color.Black // Negro puro OLED para 0% consumo en píxeles apagados
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .alpha(contentAlpha),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header: Botón de Dim Nocturno, Indicador de Batería y Salir
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        AuraHaptic.click(view)
                        isSuperDimMode = !isSuperDimMode
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color(0xFF18181B), CircleShape)
                ) {
                    Icon(
                        imageVector = if (isSuperDimMode) Icons.Default.WbSunny else Icons.Default.Bedtime,
                        contentDescription = "Atenuar Pantalla",
                        tint = if (isSuperDimMode) Color(0xFFFBBF24) else Color(0xFFC5D2E0),
                        modifier = Modifier.size(22.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "STANDBY OLED",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 2.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFA9BEE3)
                    )
                    if (batteryText.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF18181B))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = batteryText,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = if (batteryText.startsWith("CARGANDO")) DeathNoteColors.Highlight else DeathNoteColors.Bone
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color(0xFF18181B), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cerrar StandBy",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Contenedor Central con Protección Anti Burn-In OLED
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(burnInOffsetX.dp.roundToPx(), burnInOffsetY.dp.roundToPx()) }
            ) {
                // Reloj Cyberpunk Central Gigante
                Text(
                    text = currentTimeText.ifEmpty { "00:00:00" },
                    fontSize = 64.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 2.sp,
                    color = Color.White
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = currentDateText.ifEmpty { "Modo Noche DaVE" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFA855F7),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                // Información de Canción & Vinilo Neón
                if (currentMedia != null) {
                    // Vinilo con rotación optimizada por GPU (graphicsLayer)
                    Box(
                        modifier = Modifier
                            .size(160.dp)
                            .graphicsLayer {
                                rotationZ = if (isPlaying) rotationAngle else 0f
                            }
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        AuraHaptic.click(view)
                                        onPlayPause()
                                    }
                                )
                            }
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(Color(0xFF1E1B4B), Color(0xFF0F172A), Color.Black)
                                )
                            )
                            .border(2.dp, Color(0xFF8B5CF6).copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (currentMedia.artworkUri != null) {
                            AsyncImage(
                                model = currentMedia.artworkUri,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = Color(0xFFA78BFA),
                                modifier = Modifier.size(48.dp)
                            )
                        }

                        // Agujero central del vinilo
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color.Black)
                                .border(1.5.dp, Color(0xFF475569), CircleShape)
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = currentMedia.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = currentMedia.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFC5D2E0),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )

                    // Barra de progreso ambiental y tiempos
                    if (durationMs > 0L) {
                        val progress = (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .padding(top = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White.copy(alpha = 0.15f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress)
                                        .height(3.dp)
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color(0xFF8B5CF6), Color(0xFF38BDF8))
                                            )
                                        )
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = formatDurationMs(currentPositionMs),
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFFA9BEE3)
                                )
                                Text(
                                    text = formatDurationMs(durationMs),
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFFA9BEE3)
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Toca para reproducir música o descansa",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFA9BEE3)
                    )
                }
            }

            // Controles Táctiles de Reproducción & Pistas de Gestos
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (currentMedia != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                AuraHaptic.click(view)
                                onPrevious()
                            },
                            modifier = Modifier
                                .size(56.dp)
                                .background(Color(0xFF1E293B).copy(alpha = 0.8f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipPrevious,
                                contentDescription = "Anterior",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(28.dp))

                        IconButton(
                            onClick = {
                                AuraHaptic.click(view)
                                onPlayPause()
                            },
                            modifier = Modifier
                                .size(72.dp)
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF8B5CF6), Color(0xFF6366F1))
                                    ),
                                    CircleShape
                                )
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pausa" else "Reproducir",
                                tint = Color.White,
                                modifier = Modifier.size(40.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(28.dp))

                        IconButton(
                            onClick = {
                                AuraHaptic.click(view)
                                onNext()
                            },
                            modifier = Modifier
                                .size(56.dp)
                                .background(Color(0xFF1E293B).copy(alpha = 0.8f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Siguiente",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                }

                Text(
                    text = "Desliza para cambiar • Doble toque para pausar • Toca X para salir",
                    color = Color(0xFF475569),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
