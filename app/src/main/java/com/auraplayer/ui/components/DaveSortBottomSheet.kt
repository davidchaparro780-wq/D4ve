package com.auraplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.auraplayer.audio.AuraHaptic
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.motion.MotionGate
import com.auraplayer.ui.theme.rememberReducedMotion

private data class SortOption(
    val id: Int,
    val icon: ImageVector,
    val title: String,
    val description: String
)

private val SORT_OPTIONS = listOf(
    SortOption(
        id = 0,
        icon = Icons.Default.DownloadDone,
        title = "Recién Descargadas / Más Nuevas",
        description = "Las pistas añadidas más recientemente a tu teléfono"
    ),
    SortOption(
        id = 1,
        icon = Icons.Default.SortByAlpha,
        title = "Título (A - Z)",
        description = "Orden alfabético según el nombre de la pista"
    ),
    SortOption(
        id = 2,
        icon = Icons.Default.Person,
        title = "Nombre del Artista",
        description = "Agrupado y ordenado alfabéticamente por autor"
    ),
    SortOption(
        id = 3,
        icon = Icons.Default.AccessTime,
        title = "Mayor Duración",
        description = "De las canciones más largas a las más cortas"
    ),
    SortOption(
        id = 4,
        icon = Icons.Default.Whatshot,
        title = "Más Reproducidas",
        description = "Tus canciones favoritas más escuchadas en DaVE Player"
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaveSortBottomSheet(
    selectedSortMode: Int,
    onSortSelected: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    val reducedMotion = rememberReducedMotion()
    val animateSheet = MotionGate.isSheetAnimationEnabled(reducedMotion)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = remember { SORT_OPTIONS }

    val sheetContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "ORDENAR BIBLIOTECA",
                fontFamily = DeathNoteHudFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
                color = DeathNoteColors.Bone,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "Elige el criterio de orden para tus canciones.",
                fontFamily = DeathNoteBodyFamily,
                fontSize = 13.sp,
                color = DeathNoteColors.Muted
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { option ->
                    val isSelected = selectedSortMode == option.id
                    val optionShape = ChamferShape(8.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .clip(optionShape)
                            .background(
                                if (isSelected) DeathNoteColors.BloodRed.copy(alpha = 0.16f)
                                else DeathNoteColors.PanelElevated
                            )
                            .border(
                                1.dp,
                                if (isSelected) DeathNoteColors.BloodRed else DeathNoteColors.PanelBorder,
                                optionShape
                            )
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = {
                                    AuraHaptic.click(view)
                                    onSortSelected(option.id)
                                    onDismiss()
                                }
                            )
                            .semantics {
                                stateDescription = if (isSelected) "Seleccionado" else "No seleccionado"
                                contentDescription = "${option.title}. ${option.description}"
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(ChamferShape(6.dp))
                                .background(
                                    if (isSelected) DeathNoteColors.BloodRed.copy(alpha = 0.22f)
                                    else DeathNoteColors.Panel
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) DeathNoteColors.BloodRed.copy(alpha = 0.65f)
                                    else DeathNoteColors.PanelBorderSoft,
                                    ChamferShape(6.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = null,
                                tint = if (isSelected) DeathNoteColors.BloodRed else DeathNoteColors.Bone,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.title,
                                fontFamily = DeathNoteBodyFamily,
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isSelected) DeathNoteColors.Bone else DeathNoteColors.HoloWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = option.description,
                                fontFamily = DeathNoteBodyFamily,
                                fontSize = 12.sp,
                                color = DeathNoteColors.Muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isSelected) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(ChamferShape(5.dp))
                                    .background(DeathNoteColors.BloodRed),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = DeathNoteColors.Void,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (animateSheet) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = DeathNoteColors.Panel,
            contentColor = DeathNoteColors.Bone,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(vertical = 10.dp)
                        .width(42.dp)
                        .height(4.dp)
                        .clip(ChamferShape(2.dp))
                        .background(DeathNoteColors.BloodRed.copy(alpha = 0.85f))
                )
            }
        ) {
            sheetContent()
        }
    } else {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = DeathNoteColors.Void
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(top = 20.dp)) {
                    sheetContent()
                }
            }
        }
    }
}
