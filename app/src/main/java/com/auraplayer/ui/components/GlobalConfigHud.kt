package com.auraplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.auraplayer.data.repository.GlobalConfig
import com.auraplayer.data.repository.GlobalConfigLogic
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteHudFamily

private val HudVoid = Color(0xFF050505)
private val HudPanel = Color(0xFF0E0E10)
private val HudBone = Color(0xFFE6DFD3)
private val HudBlood = Color(0xFFB31217)
private val HudAmber = Color(0xFFD97706)
private val HudTeal = Color(0xFF2DD4BF)

private fun severityAccent(severity: String): Color = when (GlobalConfigLogic.normalizeSeverity(severity)) {
    GlobalConfig.SEVERITY_CRITICAL -> HudBlood
    GlobalConfig.SEVERITY_WARNING -> HudAmber
    else -> HudTeal
}

/** Banner HUD Death Note descartable (salvo severidad critical). */
@Composable
fun GlobalBannerHud(
    text: String,
    severity: String,
    dismissible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = severityAccent(severity)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(HudPanel)
                .border(1.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                .padding(start = 10.dp, end = if (dismissible) 2.dp else 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "DAVE // AVISO GLOBAL",
                    fontFamily = DeathNoteHudFamily,
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp
                )
                Text(
                    text = text,
                    fontFamily = DeathNoteBodyFamily,
                    color = HudBone,
                    fontSize = 12.sp,
                    lineHeight = 15.sp
                )
            }
            if (dismissible) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Descartar aviso",
                        tint = HudBone.copy(alpha = 0.75f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/** Indicador compacto para el creador verificado cuando el mantenimiento está activo. */
@Composable
fun CreatorMaintenanceBypassHud(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = "MANTENIMIENTO ACTIVO // BYPASS CREADOR VERIFICADO",
            fontFamily = DeathNoteHudFamily,
            color = HudTeal,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(HudPanel)
                .border(1.dp, HudTeal.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

/** Puerta de versión mínima: no se puede descartar. */
@Composable
fun GlobalVersionGateDialog(
    config: GlobalConfig,
    currentVersionCode: Int,
    onUpdateNow: () -> Unit,
    onOpenReleases: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        containerColor = HudPanel,
        shape = RoundedCornerShape(6.dp),
        title = {
            Column {
                Text(
                    text = "ACTUALIZACIÓN REQUERIDA",
                    fontFamily = DeathNoteHudFamily,
                    color = HudBlood,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                Text(
                    text = "DAVE // CONTROL DE VERSIÓN",
                    fontFamily = DeathNoteHudFamily,
                    color = HudBone.copy(alpha = 0.84f),
                    fontSize = 12.sp,
                    letterSpacing = 0.8.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = GlobalConfigLogic.versionGateMessage(config),
                    fontFamily = DeathNoteBodyFamily,
                    color = HudBone,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
                if (config.minVersionCode > 0) {
                    Text(
                        text = "Versión instalada: $currentVersionCode · Mínima requerida: ${config.minVersionCode}",
                        fontFamily = DeathNoteHudFamily,
                        color = HudBone.copy(alpha = 0.86f),
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onUpdateNow,
                colors = ButtonDefaults.buttonColors(containerColor = HudBlood, contentColor = Color.White),
                shape = RoundedCornerShape(3.dp)
            ) {
                Text("ACTUALIZAR AHORA", fontFamily = DeathNoteHudFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onOpenReleases) {
                Text("Abrir GitHub", color = HudBone.copy(alpha = 0.8f), fontSize = 12.sp)
            }
        }
    )
}

/** Aviso de mantenimiento no descartable para usuarios normales. */
@Composable
fun GlobalMaintenanceDialog(
    config: GlobalConfig,
    onRetry: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        containerColor = HudPanel,
        shape = RoundedCornerShape(6.dp),
        title = {
            Text(
                text = "MANTENIMIENTO // DAVE",
                fontFamily = DeathNoteHudFamily,
                color = HudAmber,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp
            )
        },
        text = {
            Text(
                text = GlobalConfigLogic.maintenanceMessage(config),
                fontFamily = DeathNoteBodyFamily,
                color = HudBone,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = HudBlood, contentColor = Color.White),
                shape = RoundedCornerShape(3.dp)
            ) {
                Text("REINTENTAR", fontFamily = DeathNoteHudFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    )
}
