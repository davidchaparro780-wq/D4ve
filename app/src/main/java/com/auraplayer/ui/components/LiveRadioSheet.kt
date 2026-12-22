package com.auraplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.auraplayer.audio.AuraHaptic
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.repository.LiveRadioRepository
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.deathnote.deathNoteAccentColor
import kotlinx.coroutines.CancellationException

/**
 * Radio en vivo (Radio Browser): integra [LiveRadioRepository] en Discover.
 * Permite escuchar emisoras reales por género o búsqueda directa, con
 * descripciones accesibles por emisora y estados de carga/error/vacío.
 */
@Composable
fun LiveRadioSheet(
    initialTag: String = "Trending",
    lMode: Boolean = false,
    onPlayTrack: (OnlineTrack) -> Unit,
    onDismiss: () -> Unit
) {
    val repository = remember { LiveRadioRepository() }
    val view = LocalView.current
    val accent = deathNoteAccentColor(lMode)
    var query by rememberSaveable { mutableStateOf("") }
    var submittedQuery by rememberSaveable { mutableStateOf("") }
    var stations by remember { mutableStateOf<List<OnlineTrack>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var requestId by remember { mutableIntStateOf(0) }

    LaunchedEffect(requestId, submittedQuery) {
        loading = true
        error = null
        stations = try {
            if (submittedQuery.isBlank()) repository.getTopStations(initialTag)
            else repository.searchStations(submittedQuery)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "No se pudieron cargar las emisoras. Revisa tu conexión."
            emptyList()
        }
        loading = false
    }

    fun runSearch() {
        submittedQuery = query.trim()
        requestId++
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DeathNoteColors.Void)
                .padding(horizontal = 14.dp, vertical = 18.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Radio,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "RADIO EN VIVO",
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = accent
                        )
                        Text(
                            text = "EMISORAS 24/7 // RADIO BROWSER",
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 9.5.sp,
                            letterSpacing = 0.6.sp,
                            color = DeathNoteColors.Muted
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar radio en vivo",
                            tint = DeathNoteColors.Bone,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(80) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            text = "Buscar emisora por nombre…",
                            color = DeathNoteColors.Muted,
                            fontSize = 12.sp
                        )
                    },
                    singleLine = true,
                    shape = ChamferShape(8.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                    leadingIcon = {
                        IconButton(onClick = { runSearch() }) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Buscar emisora",
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    trailingIcon = {
                        IconButton(onClick = { requestId++ }) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Recargar emisoras",
                                tint = DeathNoteColors.Bone.copy(alpha = 0.75f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent.copy(alpha = 0.75f),
                        unfocusedBorderColor = DeathNoteColors.PanelBorder,
                        focusedTextColor = DeathNoteColors.Bone,
                        unfocusedTextColor = DeathNoteColors.Bone,
                        cursorColor = accent,
                        focusedContainerColor = DeathNoteColors.Panel,
                        unfocusedContainerColor = DeathNoteColors.Panel
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))

                when {
                    loading -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(
                                color = accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "SINTONIZANDO EMISORAS…",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp,
                                color = DeathNoteColors.Muted
                            )
                        }
                    }
                    error != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = error ?: "",
                                fontFamily = DeathNoteBodyFamily,
                                fontSize = 13.sp,
                                color = DeathNoteColors.Bone.copy(alpha = 0.85f)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            com.auraplayer.ui.deathnote.DeathNoteChamferButton(
                                onClick = { requestId++ },
                                lMode = lMode,
                                active = true
                            ) {
                                Text(
                                    text = "REINTENTAR",
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                            }
                        }
                    }
                    stations.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "// SIN EMISORAS — PRUEBA OTRO NOMBRE",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 11.sp,
                                letterSpacing = 0.7.sp,
                                color = DeathNoteColors.Muted
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(stations.distinctBy { it.id }, key = { it.id }) { station ->
                                val shape = ChamferShape(8.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(shape)
                                        .background(DeathNoteColors.Panel)
                                        .border(1.dp, DeathNoteColors.PanelBorder, shape)
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "Reproducir emisora ${station.title}, ${station.artist}"
                                        }
                                        .clickable {
                                            AuraHaptic.click(view)
                                            onPlayTrack(station)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(ChamferShape(6.dp))
                                            .background(accent.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Radio,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = station.title,
                                            fontFamily = DeathNoteBodyFamily,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = DeathNoteColors.Bone,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = station.album.takeIf { it.isNotBlank() } ?: station.artist,
                                            fontFamily = DeathNoteBodyFamily,
                                            fontSize = 11.sp,
                                            color = DeathNoteColors.Muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = if (station.bitrateKbps > 0) "${station.bitrateKbps}K" else "LIVE",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
