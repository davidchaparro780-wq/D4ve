@file:Suppress("FunctionName")

package com.auraplayer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.auraplayer.ui.deathnote.DeathNoteColors

/**
 * Panel mínimo que sustituye carátula/letras cuando el modo enfoque las oculta.
 * Sin animaciones para respetar MotionGate.
 */
@Composable
fun FocusModeMinimalPanel(
    title: String,
    artist: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onExitFocus: (() -> Unit)? = null,
) {
    HudPanel(
        modifier = modifier.fillMaxWidth(),
        borderColor = accent.copy(alpha = 0.45f),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(34.dp),
            )
            Text(
                text = "// MODO ENFOQUE",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                color = accent,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = title,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = DeathNoteColors.Bone,
                textAlign = TextAlign.Center,
            )
            Text(
                text = artist,
                fontSize = 13.sp,
                color = DeathNoteColors.Muted,
                textAlign = TextAlign.Center,
            )
            if (onExitFocus != null) {
                Spacer(modifier = Modifier.height(4.dp))
                HudActionButton(
                    label = "Salir del enfoque",
                    onClick = onExitFocus,
                    accent = accent,
                    filled = false,
                )
            }
        }
    }
}

/**
 * Ayuda inicial de gestos del reproductor. Se muestra una vez y solo enumera
 * los gestos que el usuario tiene activos. Estática, sin animaciones.
 */
@Suppress("LongMethod")
@Composable
fun PlayerGesturesHelpDialog(
    enabledVolume: Boolean,
    enabledBrightness: Boolean,
    enabledDoubleTap: Boolean,
    enabledSwipeTrack: Boolean,
    onDismiss: () -> Unit,
) {
    val rows =
        buildList {
            if (enabledBrightness) add(Triple("Brillo", "Desliza verticalmente en el lado izquierdo", Icons.Default.Brightness6))
            if (enabledVolume) add(Triple("Volumen", "Desliza verticalmente en el lado derecho", Icons.AutoMirrored.Filled.VolumeUp))
            if (enabledDoubleTap) add(Triple("Saltar ±10 s", "Doble toque a izquierda o derecha", Icons.Default.FastForward))
            if (enabledSwipeTrack) add(Triple("Cambiar pista", "Desliza horizontalmente sobre la carátula", Icons.Default.Swipe))
        }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        HudPanel(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            borderColor = DeathNoteColors.ColdTeal.copy(alpha = 0.55f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(modifier = Modifier.semantics { heading() }) {
                    Text(
                        text = "// GESTOS DEL REPRODUCTOR",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = DeathNoteColors.ColdTeal,
                    )
                    Text(
                        text = "Atajos táctiles rápidos",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = DeathNoteColors.Bone,
                    )
                    Text(
                        text = "Puedes activar o desactivar cada gesto en Ajustes.",
                        fontSize = 12.sp,
                        color = DeathNoteColors.Muted,
                    )
                }
                if (rows.isEmpty()) {
                    Text(
                        text = "No tienes gestos activos en este momento.",
                        fontSize = 13.sp,
                        color = DeathNoteColors.Muted,
                    )
                } else {
                    rows.forEach { (title, description, icon) ->
                        GestureHelpRow(icon = icon, title = title, description = description)
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                HudActionButton(
                    label = "Entendido",
                    onClick = onDismiss,
                    accent = DeathNoteColors.ColdTeal,
                    filled = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun GestureHelpRow(
    icon: ImageVector,
    title: String,
    description: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = DeathNoteColors.ColdTeal,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = DeathNoteColors.Bone,
            )
            Text(
                text = description,
                fontSize = 12.sp,
                color = DeathNoteColors.Muted,
            )
        }
    }
}
