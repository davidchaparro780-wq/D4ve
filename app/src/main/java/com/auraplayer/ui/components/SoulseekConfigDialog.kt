package com.auraplayer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.data.repository.SettingsManager
import com.auraplayer.data.repository.SoulseekRepository
import kotlinx.coroutines.launch

@Composable
fun SoulseekConfigDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val settings = remember { SettingsManager.getInstance(context) }
    val repo = remember { SoulseekRepository.getInstance(context) }
    val scope = rememberCoroutineScope()

    var enabled by remember { mutableStateOf(settings.soulseekEnabled) }
    var mode by remember { mutableStateOf(settings.soulseekMode) }
    var username by remember { mutableStateOf(settings.soulseekUsername) }
    var password by remember { mutableStateOf(settings.soulseekPassword) }
    var slskdUrl by remember { mutableStateOf(settings.slskdUrl) }
    var slskdApiKey by remember { mutableStateOf(settings.slskdApiKey) }

    var isTesting by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF101422),
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = "Soulseek P2P / API",
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Activar Soulseek en Descubrir",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Busca FLAC y MP3 HQ en la red Soulseek",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 11.sp
                        )
                    }
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }

                Text(
                    text = "Modo de conexión",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = mode == "direct",
                        onClick = { mode = "direct" },
                        label = { Text("P2P Directo", fontSize = 12.sp) }
                    )
                    FilterChip(
                        selected = mode == "slskd",
                        onClick = { mode = "slskd" },
                        label = { Text("Servidor slskd", fontSize = 12.sp) }
                    )
                }

                if (mode == "direct") {
                    Text(
                        text = "Usa tu cuenta de Soulseek. Cierra otras sesiones de la misma cuenta. El protocolo transmite la contraseña sin cifrar.",
                        color = Color(0xFF38BDF8),
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Usuario Soulseek") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Contraseña") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = "Conecta a tu instancia slskd (PC, NAS, Docker o Termux) vía REST API.",
                        color = Color(0xFF38BDF8),
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = slskdUrl,
                        onValueChange = { slskdUrl = it },
                        label = { Text("URL slskd (ej. http://192.168.1.50:5030)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = slskdApiKey,
                        onValueChange = { slskdApiKey = it },
                        label = { Text("API Key (X-API-Key)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedButton(
                    onClick = {
                        isTesting = true
                        testMessage = null
                        scope.launch {
                            testMessage = repo.testConnection(
                                mode = mode,
                                username = username,
                                password = password,
                                slskdUrl = slskdUrl,
                                slskdApiKey = slskdApiKey
                            )
                            isTesting = false
                        }
                    },
                    enabled = !isTesting,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.size(8.dp))
                    }
                    Text("Probar conexión")
                }

                testMessage?.let { (ok, msg) ->
                    Text(
                        text = (if (ok) "OK: " else "ERROR: ") + msg,
                        color = if (ok) Color(0xFF34D399) else Color(0xFFF87171),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!enabled || mode != "direct" || settings.soulseekUsername != username.trim() ||
                        settings.soulseekPassword != password) {
                        com.auraplayer.data.repository.SoulseekHub.disconnect()
                    }
                    settings.setSoulseekIntegrationEnabled(enabled)
                    settings.updateSoulseekConfig(
                        mode = mode,
                        username = username,
                        password = password,
                        slskdServerUrl = slskdUrl,
                        slskdKey = slskdApiKey
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Guardar", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
