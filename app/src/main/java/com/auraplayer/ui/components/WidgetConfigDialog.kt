@file:Suppress("FunctionName")

package com.auraplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.auraplayer.data.repository.SettingsManager
import com.auraplayer.util.WidgetStyleLogic
import com.auraplayer.widget.DaVEAppWidgetProvider

private val WidgetDialogBackground = Color(0xFF0A0C10)
private val WidgetDialogMuted = Color(0xFFC5D2E0)
private val WidgetSwitchChecked = Color(0xFFB31217)
private val WidgetSwitchUnchecked = Color(0xFF1E293B)

/**
 * Configuración del widget de inicio con vista previa en vivo. Los cambios se
 * guardan al instante y se aplican a los widgets colocados.
 */
@Suppress("LongMethod")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetConfigDialog(
    settings: SettingsManager,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val palette = WidgetStyleLogic.styleFor(settings.widgetStyle)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
            shape = RoundedCornerShape(22.dp),
            color = WidgetDialogBackground,
            tonalElevation = 4.dp,
        ) {
            Column(
                modifier =
                    Modifier
                        .padding(18.dp)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.semantics { heading() }) {
                    Text(
                        text = "// WIDGET DE INICIO",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        color = Color(palette.accent),
                    )
                    Text(
                        text = "Vista previa del widget",
                        fontFamily = FontFamily.Default,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = "Personaliza el aspecto antes de añadirlo a la pantalla de inicio.",
                        fontFamily = FontFamily.Default,
                        fontSize = 13.sp,
                        color = WidgetDialogMuted,
                    )
                }

                // Vista previa con los colores y opciones reales del widget.
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(palette.background))
                            .border(1.dp, Color(palette.accent).copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                            .padding(14.dp)
                            .semantics { contentDescription = "Vista previa del widget estilo ${palette.label}" },
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "DAVE // AHORA",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = Color(palette.accent),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = palette.label.uppercase(),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = Color(palette.textSecondary),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (settings.widgetShowArtwork) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(palette.accent).copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = Color(palette.accent),
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Título de ejemplo",
                                fontFamily = FontFamily.Default,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(palette.textPrimary),
                                maxLines = 1,
                            )
                            if (settings.widgetShowSecondaryText) {
                                Text(
                                    text = "Artista de ejemplo",
                                    fontFamily = FontFamily.Default,
                                    fontSize = 12.sp,
                                    color = Color(palette.textSecondary),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color(palette.accent),
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = null,
                            tint = Color(palette.textPrimary),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }

                Text(
                    text = "ESTILO",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                    color = WidgetDialogMuted,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WidgetStyleLogic.styles.forEach { style ->
                        HudChip(
                            label = style.label,
                            selected = style.key == palette.key,
                            onClick = {
                                settings.updateWidgetStyle(style.key)
                                DaVEAppWidgetProvider.refreshAll(context)
                            },
                            accent = Color(style.accent),
                            contentDescription = "Estilo ${style.label}",
                        )
                    }
                }

                WidgetConfigToggle(
                    title = "Mostrar carátula",
                    subtitle = "Enseña la portada de la canción actual en el widget",
                    checked = settings.widgetShowArtwork,
                    onCheckedChange = {
                        settings.updateWidgetShowArtwork(it)
                        DaVEAppWidgetProvider.refreshAll(context)
                    },
                )
                WidgetConfigToggle(
                    title = "Mostrar artista",
                    subtitle = "Muestra el texto secundario debajo del título",
                    checked = settings.widgetShowSecondaryText,
                    onCheckedChange = {
                        settings.updateWidgetShowSecondaryText(it)
                        DaVEAppWidgetProvider.refreshAll(context)
                    },
                )

                HudActionButton(
                    label = "Listo",
                    onClick = onDismiss,
                    accent = Color(palette.accent),
                    filled = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun WidgetConfigToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = WidgetDialogMuted,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = WidgetSwitchChecked,
                    uncheckedThumbColor = WidgetDialogMuted,
                    uncheckedTrackColor = WidgetSwitchUnchecked,
                ),
        )
    }
}
