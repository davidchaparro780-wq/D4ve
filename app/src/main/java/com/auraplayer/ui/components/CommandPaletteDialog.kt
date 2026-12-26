@file:Suppress("FunctionName")

package com.auraplayer.ui.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.auraplayer.data.model.MediaModel
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.util.CommandPaletteLogic
import com.auraplayer.util.PaletteCommand
import com.auraplayer.util.PaletteCommandKind

private const val MAX_COMMAND_QUERY_LENGTH = 60
private val PalettePanel = Color(0xFF070A12)
private val PaletteGradientTop = Color(0xFF0C1426)
private val PaletteGradientBottom = Color(0xFF05080F)
private val PaletteRowBackground = Color(0xFF0E172B)

/**
 * Buscador global HUD / command palette. Permite saltar a pestañas, ejecutar
 * acciones de reproducción o abrir cualquier canción de la biblioteca.
 */
@Suppress("LongMethod")
@Composable
fun CommandPaletteDialog(
    songs: List<MediaModel>,
    onDismiss: () -> Unit,
    onCommand: (PaletteCommand) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val result = remember(query, songs) { CommandPaletteLogic.search(query, songs) }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
            shape = RoundedCornerShape(20.dp),
            color = PalettePanel,
            tonalElevation = 4.dp,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(PaletteGradientTop, PaletteGradientBottom),
                            ),
                        )
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.semantics { heading() }) {
                    Text(
                        text = "// BÚSQUEDA GLOBAL",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        color = DeathNoteColors.ColdTeal,
                    )
                    Text(
                        text = "Command Palette",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = DeathNoteColors.Bone,
                    )
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(MAX_COMMAND_QUERY_LENGTH) },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    singleLine = true,
                    label = { Text("Buscar canción, acción o sección") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    shape = RoundedCornerShape(14.dp),
                )

                if (result.isEmpty) {
                    Text(
                        text = "Sin resultados para \"${query.trim()}\".",
                        color = DeathNoteColors.Muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 18.dp),
                    )
                } else {
                    LazyColumn(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (result.commands.isNotEmpty()) {
                            item(key = "palette_header_commands") {
                                PaletteSectionLabel("ACCIONES")
                            }
                            items(result.commands, key = { it.id }) { cmd ->
                                PaletteRow(
                                    command = cmd,
                                    accent = DeathNoteColors.ColdTeal,
                                    onClick = { onCommand(cmd) },
                                )
                            }
                        }
                        if (result.songs.isNotEmpty()) {
                            item(key = "palette_header_songs") {
                                PaletteSectionLabel(
                                    if (query.isBlank()) "CANCIONES RECIENTES" else "CANCIONES",
                                )
                            }
                            items(result.songs, key = { it.id }) { cmd ->
                                PaletteRow(
                                    command = cmd,
                                    accent = DeathNoteColors.Highlight,
                                    onClick = { onCommand(cmd) },
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Toca una acción para ejecutarla. Se cerrará al seleccionar.",
                    fontSize = 12.sp,
                    color = DeathNoteColors.Muted,
                )
            }
        }
    }
}

@Composable
private fun PaletteSectionLabel(label: String) {
    Text(
        text = "// $label",
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        color = DeathNoteColors.Muted,
        modifier =
            Modifier
                .padding(top = 4.dp, bottom = 2.dp)
                .semantics { heading() },
    )
}

@Composable
private fun PaletteRow(
    command: PaletteCommand,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(PaletteRowBackground)
                .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .semantics {
                    contentDescription = "${command.title}. ${command.subtitle}"
                },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = commandIcon(command),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = command.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = DeathNoteColors.Bone,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (command.subtitle.isNotBlank()) {
                Text(
                    text = command.subtitle,
                    fontSize = 12.sp,
                    color = DeathNoteColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun commandIcon(command: PaletteCommand): ImageVector =
    when {
        command.kind == PaletteCommandKind.SONG -> Icons.Default.MusicNote
        command.id == "nav_library" -> Icons.Default.MusicNote
        command.id == "nav_discover" -> Icons.Default.Explore
        command.id == "nav_videos" -> Icons.Default.VideoLibrary
        command.id == "nav_equalizer" -> Icons.Default.Equalizer
        command.id == "open_settings" -> Icons.Default.Settings
        command.id == "toggle_play" -> Icons.Default.PlayArrow
        command.id == "next_track" -> Icons.Default.SkipNext
        command.id == "prev_track" -> Icons.Default.SkipPrevious
        command.id == "open_player" -> Icons.AutoMirrored.Filled.QueueMusic
        else -> Icons.Default.Search
    }
