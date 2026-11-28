package com.auraplayer.ui.components

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.audio.SmartTvCastManager
import com.auraplayer.audio.SmartTvDevice
import com.auraplayer.data.model.MediaModel
import kotlinx.coroutines.launch

@Composable
fun SmartTvCastDialog(
    currentSong: MediaModel,
    allSongs: List<MediaModel>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val castManager = remember { SmartTvCastManager(context) }

    var isScanning by remember { mutableStateOf(true) }
    var devices by remember { mutableStateOf<List<SmartTvDevice>>(emptyList()) }
    var isCastingToId by remember { mutableStateOf<String?>(null) }

    fun scan() {
        scope.launch {
            isScanning = true
            devices = castManager.discoverDevices()
            isScanning = false
        }
    }

    LaunchedEffect(Unit) { scan() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0C101D),
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Cast, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Transmitir a Smart TV", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = Color(0xFF94A3B8))
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Reproduciendo: ${currentSong.title}",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(12.dp))

                if (isScanning) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = Color(0xFF38BDF8))
                        Spacer(Modifier.width(10.dp))
                        Text("Buscando Smart TVs / DLNA en Wi-Fi...", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                    }
                } else if (devices.isEmpty()) {
                    Text(
                        text = "No se detectaron TVs DLNA en esta red Wi-Fi. Asegúrate de estar en la misma red o usa Cast del sistema.",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(devices, key = { it.id }) { tv ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF161F33))
                                    .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                    .clickable {
                                        isCastingToId = tv.id
                                        scope.launch {
                                            val ok = castManager.castMediaToDevice(tv, currentSong, allSongs)
                                            isCastingToId = null
                                            Toast.makeText(
                                                context,
                                                if (ok) "📺 Transmitiendo a ${tv.friendlyName}" else "No se pudo conectar con ${tv.friendlyName}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            if (ok) onDismiss()
                                        }
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(36.dp).clip(CircleShape).background(Color(0xFF38BDF8).copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Tv, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tv.friendlyName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                                    Text("DLNA / Smart TV Wi-Fi", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                }
                                if (isCastingToId == tv.id) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF38BDF8))
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        try {
                            context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS))
                        } catch (_: Exception) {
                            Toast.makeText(context, "Abre 'Enviar / Cast' desde los ajustes rápidos de tu teléfono", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Abrir Cast / Pantalla Inalámbrica del Sistema", fontSize = 11.5.sp, color = Color(0xFF38BDF8))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { scan() }) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF38BDF8))
                Spacer(Modifier.width(4.dp))
                Text("Reescanear", color = Color(0xFF38BDF8))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = Color(0xFF94A3B8))
            }
        }
    )
}
