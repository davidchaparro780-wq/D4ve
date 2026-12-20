package com.auraplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.BuildConfig
import com.auraplayer.data.repository.SourceChainConfig
import com.auraplayer.data.repository.UserManager
import kotlinx.coroutines.delay

private fun formatRemaining(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSec = (ms + 999L) / 1000L
    val minutes = totalSec / 60L
    val seconds = totalSec % 60L
    return String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
}

private fun sourceDisplayName(source: String): String = when (source) {
    "Archive" -> "Internet Archive"
    "Deezer" -> "Deezer (preview)"
    else -> source
}

@Composable
fun CreatorPanelScreen(
    userManager: UserManager,
    onDismiss: () -> Unit,
    onToggleSource: ((String, Boolean) -> Unit)? = null,
    onClearYouTubeCooldown: (() -> Unit)? = null,
    onClearAllCooldowns: (() -> Unit)? = null,
    onCooldownTick: (() -> Unit)? = null
) {
    val user = userManager.currentUser
    // Defensa en profundidad: el panel jamás se muestra a una cuenta no creadora.
    if (user?.isCreator != true) return

    val revision by SourceChainConfig.revision.collectAsState()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            onCooldownTick?.invoke()
            delay(1000L)
        }
    }

    val youtubeRemaining = SourceChainConfig.youtubeCooldownRemainingMs(nowMs)
    val youtubeReason = SourceChainConfig.youtubeCooldownReason(nowMs)
    val searchRemaining = SourceChainConfig.cooldownRemainingMs(SourceChainConfig.YOUTUBE_SEARCH_KEY, nowMs)
    val playerRemaining = SourceChainConfig.cooldownRemainingMs(SourceChainConfig.YOUTUBE_PLAYER_KEY, nowMs)
    val snapshot = SourceChainConfig.snapshotCooldowns(nowMs)
    val otherCooldowns = snapshot.filterKeys { it != "YouTube" && it != SourceChainConfig.YOUTUBE_SEARCH_KEY && it != SourceChainConfig.YOUTUBE_PLAYER_KEY }
    val activeSources = SourceChainConfig.enabledSources()

    // Leer revision mantiene la UI sincronizada con setEnabled, cooldowns y última fuente usada.
    revision.let { }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF070707)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = Color(0xFFE8E0CF))
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Panel del Creador",
                        color = Color(0xFFE8E0CF),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Control de fuentes, cooldowns y diagnóstico",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFFFFD700).copy(alpha = 0.18f))
                        .border(1.dp, Color(0xFFFFD700).copy(alpha = 0.5f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = Color(0xFFFFD700), modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Creador Oficial", color = Color(0xFFFFD700), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Diagnóstico
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF111111))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Diagnóstico", color = Color(0xFFE8E0CF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                DebugRow("Versión", "${BuildConfig.VERSION_NAME} (código ${BuildConfig.VERSION_CODE})")
                DebugRow("Última fuente usada", SourceChainConfig.lastSourceUsed)
                DebugRow("Fuentes activas", activeSources.joinToString(", ") { sourceDisplayName(it) }.ifBlank { "Ninguna" })
                DebugRow(
                    "YouTube en pausa",
                    if (youtubeRemaining > 0L) "Sí · ${formatRemaining(youtubeRemaining)} restantes" else "No"
                )
            }

            // Cooldowns
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF111111))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Cooldowns", color = Color(0xFFE8E0CF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                DebugRow(
                    "YouTube búsqueda",
                    if (searchRemaining > 0L) "${formatRemaining(searchRemaining)} · ${SourceChainConfig.cooldownReason(SourceChainConfig.YOUTUBE_SEARCH_KEY) ?: "Limitado"}" else "Sin cooldown"
                )
                DebugRow(
                    "YouTube reproducción",
                    if (playerRemaining > 0L) "${formatRemaining(playerRemaining)} · ${SourceChainConfig.cooldownReason(SourceChainConfig.YOUTUBE_PLAYER_KEY) ?: "Limitado"}" else "Sin cooldown"
                )
                if (otherCooldowns.isNotEmpty()) {
                    otherCooldowns.forEach { (source, pair) ->
                        DebugRow(sourceDisplayName(source), "${formatRemaining(pair.first * 1000L)} · ${pair.second}")
                    }
                } else {
                    DebugRow("Otras fuentes", "Sin cooldowns activos")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (onClearYouTubeCooldown != null) onClearYouTubeCooldown()
                            else SourceChainConfig.clearYouTubeCooldowns()
                            nowMs = System.currentTimeMillis()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB31217), contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Limpiar YouTube", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            if (onClearAllCooldowns != null) onClearAllCooldowns()
                            else SourceChainConfig.clearAllCooldowns()
                            nowMs = System.currentTimeMillis()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Limpiar todos", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Fuentes activas
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF111111))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Fuentes activas", color = Color(0xFFE8E0CF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    "Desactiva una fuente para excluirla de la cadena de búsqueda y respaldo.",
                    color = Color(0xFF94A3B8),
                    fontSize = 10.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                SourceChainConfig.ORDERED_SOURCES.forEach { source ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sourceDisplayName(source), color = Color(0xFFE8E0CF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            val remaining = SourceChainConfig.cooldownRemainingMs(source, nowMs)
                            if (remaining > 0L) {
                                Text(
                                    "Cooldown: ${formatRemaining(remaining)}",
                                    color = Color(0xFFF59E0B),
                                    fontSize = 10.sp
                                )
                            }
                        }
                        Switch(
                            checked = SourceChainConfig.isEnabled(source),
                            onCheckedChange = { enabled ->
                                if (onToggleSource != null) onToggleSource(source, enabled)
                                else SourceChainConfig.setEnabled(source, enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFFE8E0CF),
                                checkedTrackColor = Color(0xFFB31217)
                            )
                        )
                    }
                }
            }

            Text(
                text = "El sello Creador Oficial solo se concede a la cuenta verificada configurada en CreatorConfig.",
                color = Color(0xFF64748B),
                fontSize = 10.sp,
                modifier = Modifier.padding(bottom = 20.dp)
            )
        }
    }
}

@Composable
private fun DebugRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(label, color = Color(0xFF94A3B8), fontSize = 11.sp, modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            color = Color(0xFFE8E0CF),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1.4f)
        )
    }
}
