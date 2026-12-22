package com.auraplayer.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.data.preferences.HubPrefsBackup
import com.auraplayer.data.preferences.HubPreferencesStore
import com.auraplayer.data.repository.PlaylistManager
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import kotlinx.coroutines.launch

/**
 * Gestor de Copias de Seguridad & Restauración Completa de DaVE Player.
 * Exporta e importa listas de reproducción, favoritos, metadatos ID3 personalizados,
 * ajustes del ecualizador y temas a formato universal JSON (.davebackup).
 */
@Composable
fun BackupRestoreDialog(
    playlistManager: PlaylistManager,
    onDismiss: () -> Unit,
    onRestored: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hubStore = remember(context) { HubPreferencesStore(context) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var restoreJsonInput by remember { mutableStateOf("") }

    var backupJson by remember { mutableStateOf(playlistManager.exportBackupJson()) }
    LaunchedEffect(hubStore) {
        backupJson = HubPrefsBackup.mergeIntoBackup(
            playlistManager.exportBackupJson(),
            hubStore.snapshot()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeathNoteColors.Void,
        shape = ChamferShape(14.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(ChamferShape(7.dp))
                            .background(DeathNoteColors.PanelElevated)
                            .border(1.dp, DeathNoteColors.ColdTeal.copy(alpha = 0.6f), ChamferShape(7.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Backup,
                            contentDescription = null,
                            tint = DeathNoteColors.HoloWhite,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Copia de Seguridad",
                        fontFamily = DeathNoteHudFamily,
                        fontWeight = FontWeight.Bold,
                        color = DeathNoteColors.HoloWhite
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cerrar",
                        tint = DeathNoteColors.Bone
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.Transparent,
                    contentColor = DeathNoteColors.Highlight,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = DeathNoteColors.Highlight
                        )
                    }
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Exportar", fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Restaurar", fontWeight = FontWeight.Bold) }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (selectedTab == 0) {
                    // TAB 1: EXPORTAR
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Tu copia incluye playlists, tags, presets, ajustes y las preferencias del Hub (fijados, recientes y categoría).",
                            style = MaterialTheme.typography.bodySmall,
                            color = DeathNoteColors.Bone
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Botón Copiar al Portapapeles
                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("DaVE Backup JSON", backupJson)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "¡Copia de seguridad copiada al portapapeles!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DeathNoteColors.PanelElevated),
                            modifier = Modifier.fillMaxWidth(),
                            shape = ChamferShape(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                tint = DeathNoteColors.Highlight,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Copiar Código JSON", color = DeathNoteColors.HoloWhite, fontWeight = FontWeight.SemiBold)
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Botón Compartir
                        Button(
                            onClick = {
                                val sendIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, backupJson)
                                    type = "text/plain"
                                }
                                val shareIntent = Intent.createChooser(sendIntent, "Exportar Copia DaVE Player")
                                context.startActivity(shareIntent)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DeathNoteColors.ColdTeal),
                            modifier = Modifier.fillMaxWidth(),
                            shape = ChamferShape(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                tint = DeathNoteColors.HoloWhite,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Compartir Archivo / Datos", color = DeathNoteColors.HoloWhite, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    // TAB 2: RESTAURAR
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Pega aquí el código JSON de tu copia de seguridad previa para restaurar todo al instante:",
                            style = MaterialTheme.typography.bodySmall,
                            color = DeathNoteColors.Bone
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = restoreJsonInput,
                            onValueChange = { restoreJsonInput = it },
                            placeholder = { Text("Pega el JSON de respaldo aquí...", color = DeathNoteColors.Bone) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            shape = ChamferShape(8.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = DeathNoteColors.Highlight,
                                unfocusedBorderColor = DeathNoteColors.PanelElevated,
                                focusedTextColor = DeathNoteColors.HoloWhite,
                                unfocusedTextColor = DeathNoteColors.HoloWhite
                            ),
                            maxLines = 6
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = {
                                val pasted = restoreJsonInput.trim()
                                if (pasted.isNotBlank()) {
                                    scope.launch {
                                        val importedHub = HubPrefsBackup.parseFromBackup(pasted)
                                        val success = playlistManager.importBackupJson(pasted)
                                        if (success) {
                                            if (importedHub != null) hubStore.restore(importedHub)
                                            Toast.makeText(context, "Copia restaurada exitosamente", Toast.LENGTH_LONG).show()
                                            onRestored()
                                            onDismiss()
                                        } else {
                                            Toast.makeText(context, "Error: El formato de copia no es válido", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                            enabled = restoreJsonInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DeathNoteColors.ColdTeal,
                                disabledContainerColor = DeathNoteColors.PanelBorder
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            shape = ChamferShape(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Restore,
                                contentDescription = null,
                                tint = DeathNoteColors.HoloWhite,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Restaurar Ahora", color = DeathNoteColors.HoloWhite, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Listo", color = DeathNoteColors.Highlight, fontWeight = FontWeight.Bold)
            }
        }
    )
}
