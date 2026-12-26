@file:Suppress("FunctionName")

package com.auraplayer.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.Playlist
import com.auraplayer.ui.deathnote.DeathNoteColors

/**
 * Hoja HUD "Añadir a playlist": búsqueda instantánea de playlists existentes y
 * creación rápida con el nombre escrito. Mantiene el lenguaje Death Note HUD.
 */
private const val MAX_PLAYLIST_NAME_LENGTH = 48

@Suppress("LongMethod")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    song: MediaModel,
    playlists: List<Playlist>,
    onAdd: (Playlist) -> Unit,
    onQuickCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    val filtered =
        remember(playlists, query) {
            com.auraplayer.util.PlaylistSummaryLogic.filterByName(playlists, query) { it.name }
        }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DeathNoteColors.Void,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.semantics { heading() }) {
                Text(
                    text = "// AÑADIR A PLAYLIST",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = DeathNoteColors.ColdTeal,
                )
                Text(
                    text = song.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = DeathNoteColors.Bone,
                    maxLines = 1,
                )
                Text(
                    text = song.artist,
                    fontSize = 12.sp,
                    color = DeathNoteColors.Muted,
                    maxLines = 1,
                )
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(MAX_PLAYLIST_NAME_LENGTH) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Buscar playlist") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                shape = RoundedCornerShape(12.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HudActionButton(
                    label = if (showCreate) "Ocultar creación" else "Nueva playlist rápida",
                    onClick = { showCreate = !showCreate },
                    accent = DeathNoteColors.ColdTeal,
                    filled = false,
                    modifier = Modifier.weight(1f),
                )
            }

            if (showCreate) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it.take(MAX_PLAYLIST_NAME_LENGTH) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("Nombre de la nueva playlist") },
                        shape = RoundedCornerShape(12.dp),
                    )
                    HudActionButton(
                        label = "Crear",
                        onClick = {
                            if (newName.isNotBlank()) onQuickCreate(newName.trim())
                        },
                        accent = DeathNoteColors.BloodRed,
                        filled = true,
                        enabled = newName.isNotBlank(),
                    )
                }
            }

            if (filtered.isEmpty()) {
                Text(
                    text =
                        if (playlists.isEmpty()) {
                            "Aún no tienes playlists. Crea una con el nombre que quieras."
                        } else {
                            "Sin resultados para \"${query.trim()}\"."
                        },
                    fontSize = 13.sp,
                    color = DeathNoteColors.Muted,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                LazyColumn(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    items(filtered, key = { it.id }) { playlist ->
                        val already = song.id in playlist.songIds
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(DeathNoteColors.Panel)
                                    .border(
                                        1.dp,
                                        if (already) {
                                            DeathNoteColors.ColdTeal.copy(alpha = 0.45f)
                                        } else {
                                            DeathNoteColors.PanelBorder
                                        },
                                        RoundedCornerShape(14.dp),
                                    )
                                    .clickable(enabled = !already) { onAdd(playlist) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .semantics {
                                        contentDescription =
                                            if (already) {
                                                "${playlist.name}, ya contiene esta canción"
                                            } else {
                                                "Añadir a ${playlist.name}"
                                            }
                                    },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(DeathNoteColors.ColdTeal.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (already) Icons.Default.Check else Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = null,
                                    tint = DeathNoteColors.ColdTeal,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DeathNoteColors.Bone,
                                    maxLines = 1,
                                )
                                Text(
                                    text =
                                        if (already) {
                                            "Ya está en esta playlist • ${playlist.songIds.size} pistas"
                                        } else {
                                            "${playlist.songIds.size} pistas"
                                        },
                                    fontSize = 12.sp,
                                    color = DeathNoteColors.Muted,
                                    maxLines = 1,
                                )
                            }
                            IconButton(
                                onClick = { if (!already) onAdd(playlist) },
                                enabled = !already,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = if (already) Icons.Default.Check else Icons.Default.Add,
                                    contentDescription = if (already) "Ya añadida" else "Añadir a ${playlist.name}",
                                    tint = if (already) DeathNoteColors.ColdTeal else DeathNoteColors.Bone,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

/**
 * Envoltorio conectado a PlaylistManager para la hoja "Añadir a playlist":
 * muestra el aviso de resultado y cierra la hoja al terminar.
 */
@Composable
fun AddToPlaylistHost(
    song: MediaModel,
    playlists: List<Playlist>,
    playlistManager: com.auraplayer.data.repository.PlaylistManager,
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    AddToPlaylistSheet(
        song = song,
        playlists = playlists,
        onAdd = { pl ->
            val added = playlistManager.addSongToPlaylist(pl.id, song.id)
            Toast.makeText(
                context,
                if (added) "Añadida a '${pl.name}'" else "Ya estaba en '${pl.name}'",
                Toast.LENGTH_SHORT,
            ).show()
            onFinished()
        },
        onQuickCreate = { name ->
            val created = playlistManager.createPlaylistWithSongs(name, listOf(song.id))
            Toast.makeText(
                context,
                "Playlist '${created.name}' creada con 1 canción",
                Toast.LENGTH_SHORT,
            ).show()
            onFinished()
        },
        onDismiss = onFinished,
    )
}
