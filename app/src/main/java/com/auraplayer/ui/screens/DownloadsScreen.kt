package com.auraplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.repository.DownloadEngine
import com.auraplayer.data.repository.DownloadFormatPlanner
import com.auraplayer.data.repository.DownloadQueueLogic
import com.auraplayer.data.repository.DownloadStatus
import com.auraplayer.data.repository.DownloadStorageGuard
import com.auraplayer.util.DownloadGroups
import com.auraplayer.ui.components.HudActionButton
import com.auraplayer.ui.components.HudEmptyState
import com.auraplayer.ui.components.HudNotice
import com.auraplayer.ui.components.HudScreenHeader
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteChamferButton
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.deathnote.DeathNoteTitleFamily
import com.auraplayer.ui.deathnote.deathNoteChamferPanel
import com.auraplayer.ui.deathnote.deathNoteCornerTicks
import java.util.Locale

@Composable
fun DownloadsScreen(
    downloadEngine: DownloadEngine,
    onClose: () -> Unit,
    onPlayTrack: (OnlineTrack) -> Unit = {},
    onPlayVideo: (OnlineTrack) -> Unit = {}
) {
    val context = LocalContext.current
    val states by downloadEngine.downloadStates.collectAsState()
    val tracks by downloadEngine.trackRegistry.collectAsState()
    val offlineRecords by downloadEngine.offlineRecords.collectAsState()
    val queue by downloadEngine.downloadQueue.collectAsState()
    val cleanupNotice by downloadEngine.offlineCleanupNotice.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) } // 0: Todo, 1: Música, 2: Videos
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var lowSpaceDismissed by remember { mutableStateOf(false) }
    val errorEntries = remember(states, tracks) { DownloadQueueLogic.errorEntries(states, tracks) }

    val registryEntries = tracks.entries.toList()
    val activeEntries = registryEntries.filter { (key, _) ->
        when (states[key]) {
            is DownloadStatus.Downloading, is DownloadStatus.Paused,
            is DownloadStatus.Tagging, is DownloadStatus.Error -> true
            else -> false
        }
    }
    val completedEntries = registryEntries.filter { (key, _) ->
        states[key] is DownloadStatus.Completed
    }
    val visibleEntries = activeEntries + completedEntries
    val musicEntries = visibleEntries.filter { !it.key.startsWith("vid_") }
    val videoEntries = visibleEntries.filter { it.key.startsWith("vid_") }
    val currentFilteredEntries = when (selectedTab) {
        1 -> musicEntries
        2 -> videoEntries
        else -> visibleEntries
    }
    val groupedEntries = remember(currentFilteredEntries, states) {
        DownloadGroups.group(currentFilteredEntries, states) { it.key }
    }
    val storageBytes = downloadEngine.offlineStorageUsageBytes().let { computed ->
        if (computed > 0L) computed else offlineRecords.values.sumOf { it.sizeBytes }
    }
    val localTrackIds = offlineRecords.keys
    val freeSpaceBytes = remember(storageBytes, queue.size, offlineRecords.size) {
        DownloadStorageGuard.freeSpaceBytes(context)
    }
    val lowSpace = DownloadStorageGuard.isLowSpace(freeSpaceBytes)
    val pausableKeys = remember(states) { DownloadQueueLogic.pausableKeys(states) }
    val resumableKeys = remember(states) { DownloadQueueLogic.resumableKeys(states) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeathNoteColors.Void)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 14.dp)
        ) {
            // Cabecera HUD Death Note compartida
            HudScreenHeader(
                title = "OFFLINE//LIBRARY",
                subtitle = "SYS://LOCAL-STORAGE // ${offlineRecords.size} PISTAS LOCALES",
                titleLetterSpacing = 1.8.sp,
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (offlineRecords.isNotEmpty() || completedEntries.any { !it.key.startsWith("vid_") }) {
                            DeathNoteChamferButton(
                                onClick = { showDeleteAllConfirm = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "BORRAR TODO",
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = DeathNoteColors.BloodRed
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        IconButton(onClick = onClose) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar biblioteca offline",
                                tint = DeathNoteColors.Bone,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            )

            // Panel de uso de almacenamiento y cola
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .deathNoteChamferPanel(
                        cut = 9.dp,
                        background = DeathNoteColors.Panel.copy(alpha = 0.95f),
                        borderColor = DeathNoteColors.PanelBorder,
                        hardShadow = 3.dp
                    )
                    .deathNoteCornerTicks(color = DeathNoteColors.Bone.copy(alpha = 0.35f), length = 5.dp)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ALMACENAMIENTO OFFLINE",
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                        color = DeathNoteColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatBytes(storageBytes),
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = DeathNoteColors.Bone
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = if (queue.isNotEmpty()) "COLA // ${queue.size} ACTIVA(S)" else "COLA // VACÍA",
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                        color = if (queue.isNotEmpty()) DeathNoteColors.ColdTeal else DeathNoteColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (freeSpaceBytes >= 0L) "LIBRE: ${formatBytes(freeSpaceBytes)}" else "AUDIO LOCAL + METADATOS",
                        fontFamily = DeathNoteBodyFamily,
                        fontSize = 12.sp,
                        color = if (lowSpace) DeathNoteColors.Highlight else DeathNoteColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (cleanupNotice != null) {
                Spacer(modifier = Modifier.height(8.dp))
                HudNotice(
                    title = "LIMPIEZA AUTOMÁTICA DE BIBLIOTECA",
                    message = cleanupNotice?.summaryText().orEmpty(),
                    icon = Icons.Default.CleaningServices,
                    accent = DeathNoteColors.ColdTeal,
                    actionLabel = "ENTENDIDO",
                    onAction = { downloadEngine.dismissOfflineCleanupNotice() }
                )
            }

            if (lowSpace && !lowSpaceDismissed) {
                Spacer(modifier = Modifier.height(8.dp))
                HudNotice(
                    title = "POCO ESPACIO LIBRE",
                    message = DownloadStorageGuard.warningMessage(freeSpaceBytes),
                    icon = Icons.Default.Warning,
                    accent = DeathNoteColors.Highlight,
                    actionLabel = "ENTENDIDO",
                    onAction = { lowSpaceDismissed = true }
                )
            }

            if (pausableKeys.isNotEmpty() || resumableKeys.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (pausableKeys.isNotEmpty()) {
                        HudActionButton(
                            label = "PAUSAR TODO (${pausableKeys.size})",
                            onClick = { downloadEngine.pauseAllActive() },
                            accent = DeathNoteColors.ColdTeal,
                            filled = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (resumableKeys.isNotEmpty()) {
                        HudActionButton(
                            label = "REANUDAR TODO (${resumableKeys.size})",
                            onClick = { downloadEngine.resumeAllPaused() },
                            accent = DeathNoteColors.ColdTeal,
                            filled = pausableKeys.isEmpty(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (errorEntries.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DeathNoteChamferButton(
                        onClick = { downloadEngine.retryAllFailed() },
                        active = true,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "REINTENTAR TODAS (${errorEntries.size})",
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = DeathNoteColors.Bone
                        )
                    }
                    DeathNoteChamferButton(
                        onClick = { downloadEngine.clearErrors() },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "LIMPIAR ERRORES",
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = DeathNoteColors.BloodRed
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Tabs chamferadas
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OfflineTab("TODO (${visibleEntries.size})", selectedTab == 0, Modifier.weight(1f)) { selectedTab = 0 }
                OfflineTab("MÚSICA (${musicEntries.size})", selectedTab == 1, Modifier.weight(1f)) { selectedTab = 1 }
                OfflineTab("VIDEOS (${videoEntries.size})", selectedTab == 2, Modifier.weight(1f)) { selectedTab = 2 }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (currentFilteredEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    HudEmptyState(
                        title = when (selectedTab) {
                            1 -> "SIN PISTAS OFFLINE"
                            2 -> "SIN VIDEOS DESCARGADOS"
                            else -> "BIBLIOTECA OFFLINE VACÍA"
                        },
                        message = "Descarga música desde Explorar para escucharla sin conexión. Se conservan fuente, bitrate y metadatos.",
                        icon = if (selectedTab == 2) Icons.Default.Videocam else Icons.Default.CloudDownload,
                        accent = DeathNoteColors.ColdTeal,
                        actionLabel = "VOLVER AL HUB",
                        onAction = onClose
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 24.dp)
                ) {
                    groupedEntries.forEach { (group, entries) ->
                        item(key = "download_group_${group.name}", contentType = "download_group") {
                            DownloadGroupHeader(
                                label = group.label,
                                count = entries.size,
                                accent = when (group) {
                                    DownloadGroups.Group.ERROR -> DeathNoteColors.BloodRed
                                    DownloadGroups.Group.ACTIVE -> DeathNoteColors.ColdTeal
                                    DownloadGroups.Group.COMPLETED -> DeathNoteColors.ColdTeal
                                    else -> DeathNoteColors.Muted
                                },
                                actionLabel = if (group == DownloadGroups.Group.ERROR) "REINTENTAR" else null,
                                onAction = if (group == DownloadGroups.Group.ERROR) {
                                    { downloadEngine.retryAllFailed() }
                                } else {
                                    null
                                }
                            )
                        }
                        items(entries, key = { it.key }, contentType = { "download_row" }) { entry ->
                            val (downloadKey, track) = entry
                            val isVideo = downloadKey.startsWith("vid_")
                            val status = states[downloadKey] ?: DownloadStatus.Idle
                            val isLocal = !isVideo && (
                                downloadKey in localTrackIds ||
                                    offlineRecords.values.any { it.rawTrackId == track.rawTrackId }
                                )
                            DownloadRow(
                                track = track,
                                isVideo = isVideo,
                                isLocal = isLocal,
                                status = status,
                                onClick = {
                                    if (status is DownloadStatus.Completed) {
                                        if (isVideo) onPlayVideo(track) else onPlayTrack(track)
                                    }
                                },
                                onPause = { downloadEngine.pauseDownload(downloadKey) },
                                // Audio y video comparten pausa/reanudación/reintento controlados por DownloadEngine.
                                onResume = { downloadEngine.resumeDownload(track) },
                                onCancel = { downloadEngine.cancelDownload(downloadKey) },
                                onDelete = { downloadEngine.deleteOfflineDownload(downloadKey) },
                                onRetry = { downloadEngine.retryDownload(track) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteAllConfirm) {
        Dialog(onDismissRequest = { showDeleteAllConfirm = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .deathNoteChamferPanel(
                        cut = 12.dp,
                        background = DeathNoteColors.Panel,
                        borderColor = DeathNoteColors.BloodRed.copy(alpha = 0.65f),
                        hardShadow = 4.dp
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "CONFIRMAR BORRADO",
                    fontFamily = DeathNoteTitleFamily,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                    color = DeathNoteColors.Bone
                )
                Text(
                    text = "Se eliminarán todos los archivos de audio offline, sus sidecars de metadatos y el índice local. Esta acción no se puede deshacer.",
                    fontFamily = DeathNoteBodyFamily,
                    fontSize = 12.5.sp,
                    color = DeathNoteColors.Muted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    DeathNoteChamferButton(
                        onClick = {
                            downloadEngine.deleteAllDownloads()
                            showDeleteAllConfirm = false
                        },
                        active = true,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "BORRAR TODO",
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = DeathNoteColors.Bone
                        )
                    }
                    DeathNoteChamferButton(
                        onClick = { showDeleteAllConfirm = false },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "CANCELAR",
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = DeathNoteColors.Muted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadGroupHeader(
    label: String,
    count: Int,
    accent: Color,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "// $label ($count)",
            fontFamily = DeathNoteHudFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = accent
        )
        if (actionLabel != null && onAction != null) {
            HudActionButton(
                label = actionLabel,
                onClick = onAction,
                accent = accent,
                filled = true
            )
        }
    }
}

@Composable
private fun OfflineTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = ChamferShape(cut = 7.dp)
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) DeathNoteColors.BloodRed.copy(alpha = 0.22f) else DeathNoteColors.Panel)
            .border(1.dp, if (selected) DeathNoteColors.BloodRed else DeathNoteColors.PanelBorder, shape)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                contentDescription = label
                stateDescription = if (selected) "Pestaña seleccionada" else "Pestaña no seleccionada"
            }
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = DeathNoteHudFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.7.sp,
            color = if (selected) DeathNoteColors.HoloWhite else DeathNoteColors.Muted
        )
    }
}

@Composable
private fun LocalBadge(isVideo: Boolean) {
    Box(
        modifier = Modifier
            .clip(ChamferShape(cut = 4.dp))
            .background(DeathNoteColors.ColdTeal.copy(alpha = 0.16f))
            .border(1.dp, DeathNoteColors.ColdTeal.copy(alpha = 0.55f), ChamferShape(cut = 4.dp))
            .padding(horizontal = 5.dp, vertical = 1.5.dp)
    ) {
        Text(
            text = if (isVideo) "LOCAL MP4" else "LOCAL",
            fontFamily = DeathNoteHudFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = DeathNoteColors.ColdTeal
        )
    }
}

@Composable
private fun QualityBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(ChamferShape(cut = 4.dp))
            .background(DeathNoteColors.PanelElevated)
            .padding(horizontal = 5.dp, vertical = 1.5.dp)
    ) {
        Text(
            text = text,
            fontFamily = DeathNoteHudFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DownloadRow(
    track: OnlineTrack,
    isVideo: Boolean,
    isLocal: Boolean,
    status: DownloadStatus,
    onClick: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onRetry: () -> Unit
) {
    val isCompleted = status is DownloadStatus.Completed
    val shape = ChamferShape(cut = 9.dp)
    // Estructura vertical: portada/metadatos arriba y estado/acciones a ancho completo.
    // Así los botones de 48 dp y los textos grandes no se cortan en pantallas de 320 dp.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DeathNoteColors.Panel.copy(alpha = 0.96f))
            .border(
                1.dp,
                if (isLocal && isCompleted) DeathNoteColors.ColdTeal.copy(alpha = 0.35f) else DeathNoteColors.PanelBorder,
                shape
            )
            .clickable(enabled = isCompleted, onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(ChamferShape(cut = 6.dp))
                    .background(DeathNoteColors.PanelElevated),
                contentAlignment = Alignment.Center
            ) {
                if (track.coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(track.coverUrl)
                            .size(100, 100)
                            .crossfade(true)
                            .build(),
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.CloudDownload,
                        contentDescription = null,
                        tint = if (isVideo) DeathNoteColors.ColdTeal else DeathNoteColors.BloodRed.copy(alpha = 0.75f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    fontFamily = DeathNoteBodyFamily,
                    fontWeight = FontWeight.Bold,
                    color = DeathNoteColors.HoloWhite,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    fontFamily = DeathNoteBodyFamily,
                    color = DeathNoteColors.Muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isCompleted && isLocal) {
                        LocalBadge(isVideo)
                    } else if (isVideo) {
                        QualityBadge("MP4 ≤720p", DeathNoteColors.ColdTeal)
                    } else {
                        QualityBadge(DownloadFormatPlanner.audioQualityBadge(track), DeathNoteColors.Bone)
                    }
                    if (track.durationSec > 0) {
                        QualityBadge(
                            String.format(Locale.US, "%d:%02d", track.durationSec / 60, track.durationSec % 60),
                            DeathNoteColors.Muted
                        )
                    }
                    val sourceLabel = track.realSourceName.ifBlank { track.source }.ifBlank { "Local" }
                    QualityBadge(sourceLabel.take(14).uppercase(), DeathNoteColors.Muted)
                }
            }
        }

        when (status) {
            is DownloadStatus.Downloading -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    LinearProgressIndicator(
                        progress = { status.progress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(ChamferShape(cut = 2.dp)),
                        color = DeathNoteColors.ColdTeal,
                        trackColor = DeathNoteColors.PanelElevated
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val speedText = DownloadFormatPlanner.formatSpeed(status.speedBytesPerSec)
                    val etaText = DownloadFormatPlanner.formatEta(
                        remainingBytes = (status.totalBytes - status.downloadedBytes).coerceAtLeast(0L),
                        bytesPerSec = status.speedBytesPerSec
                    )
                    val detail = listOfNotNull(
                        speedText.takeIf { it.isNotBlank() },
                        etaText.takeIf { it.isNotBlank() }?.let { "restan $it" }
                    ).joinToString(" · ")
                    Text(
                        text = buildString {
                            append("DESCARGANDO ${status.progress}%")
                            if (detail.isNotBlank()) append(" · $detail")
                        },
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = DeathNoteColors.ColdTeal,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)
                    ) {
                        SmallAction("PAUSA", DeathNoteColors.Bone, onPause)
                        SmallAction("CANCELAR", DeathNoteColors.BloodRed, onCancel)
                    }
                }
            }
            is DownloadStatus.Paused -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = status.message.ifBlank { "Descarga en pausa" },
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = DeathNoteColors.Bone,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)
                    ) {
                        SmallAction("REANUDAR", DeathNoteColors.ColdTeal, onResume)
                        SmallAction("QUITAR", DeathNoteColors.Muted, onCancel)
                    }
                }
            }
            is DownloadStatus.Tagging -> {
                Text(
                    text = "APLICANDO ETIQUETAS…",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = DeathNoteColors.Muted,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            is DownloadStatus.Completed -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isVideo) "VIDEO LISTO" else if (isLocal) "DISPONIBLE OFFLINE" else "LISTO",
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = DeathNoteColors.ColdTeal,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                    SmallAction("ELIMINAR", DeathNoteColors.BloodRed, onDelete)
                }
            }
            is DownloadStatus.Error -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = DownloadQueueLogic.friendlyError(status.message),
                        fontFamily = DeathNoteBodyFamily,
                        fontSize = 12.sp,
                        color = DeathNoteColors.BloodRed,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                liveRegion = LiveRegionMode.Polite
                            }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)
                    ) {
                        SmallAction("REINTENTAR", DeathNoteColors.ColdTeal, onRetry)
                        SmallAction("QUITAR", DeathNoteColors.Muted, onCancel)
                    }
                }
            }
            DownloadStatus.Idle -> {}
        }
    }
}

@Composable
private fun SmallAction(
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(ChamferShape(cut = 4.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = DeathNoteHudFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            color = color
        )
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0.0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.2f MB", mb)
    }
}
