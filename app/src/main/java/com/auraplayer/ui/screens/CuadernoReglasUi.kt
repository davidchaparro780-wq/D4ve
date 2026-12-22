package com.auraplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.CUADERNO_EMPTY_LABEL
import com.auraplayer.data.repository.CuadernoRegla
import com.auraplayer.data.repository.CuadernoReglasInput
import com.auraplayer.data.repository.CuadernoReglasLogic
import com.auraplayer.data.repository.GlobalConfigLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteAtmosphereLayer
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteChamferButton
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.deathnote.deathNoteAccentColor
import com.auraplayer.ui.deathnote.deathNoteCornerTicks
import com.auraplayer.ui.theme.CursedSerifFamily
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion

/** Descripción corta de cada regla del Cuaderno. */
fun CuadernoRegla.descripcion(): String = when (this) {
    CuadernoRegla.ESCRITOS -> "Favoritos y pistas con sello Kira"
    CuadernoRegla.CONDENADOS -> "Saltadas antes de los 40 segundos"
    CuadernoRegla.JUZGADOS_40S -> "Escuchadas al menos 40 segundos"
    CuadernoRegla.DESCARGADAS -> "Disponibles sin conexión"
    CuadernoRegla.MAS_ESCUCHADAS -> "Más reproducciones y tiempo escuchado"
}

/**
 * Tarjetas Death Note "Cuaderno de Reglas" para Library y Discover.
 * Borde sobrio y estático para no recomponer mientras se navega la biblioteca.
 */
@Composable
fun CuadernoReglasSection(
    input: CuadernoReglasInput,
    remoteRules: List<String> = emptyList(),
    currentMediaId: Long?,
    lMode: Boolean,
    isMysterious: Boolean,
    onSongClick: (MediaModel) -> Unit,
    onPlayQueue: (List<MediaModel>, Boolean) -> Unit,
    onSongOptions: (MediaModel) -> Unit = {},
    isCreator: Boolean = false,
    modifier: Modifier = Modifier
) {
    // El cálculo de las 5 reglas se ejecuta fuera del hilo principal y conserva el
    // resultado anterior mientras llega el nuevo para evitar parpadeos al recomponer.
    val resolved by produceState<Map<CuadernoRegla, List<MediaModel>>>(
        initialValue = emptyMap(),
        key1 = input
    ) {
        value = withContext(Dispatchers.Default) {
            CuadernoReglasLogic.buildAll(input)
        }
    }
    val reduced = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val accent = deathNoteAccentColor(lMode)
    var openRule by remember { mutableStateOf<CuadernoRegla?>(null) }

    // Reglas remotas del Creador: rotación determinista y segura, solo con la app
    // en primer plano y sin reduced motion (sin loops en segundo plano).
    val cleanRemoteRules = remember(remoteRules) {
        GlobalConfigLogic.normalizeNotebookRules(remoteRules)
    }
    var remoteRuleTick by remember(cleanRemoteRules) { mutableIntStateOf(0) }
    LaunchedEffect(cleanRemoteRules, reduced, inForeground) {
        if (inForeground && !reduced && cleanRemoteRules.size > 1) {
            while (true) {
                delay(GlobalConfigLogic.RULE_ROTATION_INTERVAL_MS)
                remoteRuleTick = GlobalConfigLogic.nextRuleTick(cleanRemoteRules, remoteRuleTick)
            }
        }
    }
    val activeRemoteRule = GlobalConfigLogic.rotatingRule(cleanRemoteRules, remoteRuleTick)

    val borderPulse = 0.52f

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "CUADERNO DE REGLAS",
                fontFamily = DeathNoteHudFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
                color = accent
            )
            Text(
                text = "5 REGLAS // JUICIO AUTOMÁTICO",
                fontFamily = DeathNoteHudFamily,
                fontSize = 9.sp,
                letterSpacing = 0.8.sp,
                color = DeathNoteColors.Muted
            )
        }
        if (activeRemoteRule != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ChamferShape(6.dp, cutTopStart = false, cutBottomEnd = true))
                    .background(DeathNoteColors.Panel.copy(alpha = 0.9f))
                    .border(1.dp, accent.copy(alpha = 0.4f), ChamferShape(6.dp, cutTopStart = false, cutBottomEnd = true))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "REGLA REMOTA //",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                    color = accent
                )
                Text(
                    text = activeRemoteRule,
                    fontFamily = DeathNoteBodyFamily,
                    fontSize = 11.sp,
                    color = DeathNoteColors.Bone,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CuadernoRegla.values().forEach { rule ->
                val songs = resolved[rule].orEmpty()
                CuadernoReglaCard(
                    rule = rule,
                    count = songs.size,
                    lMode = lMode,
                    accent = accent,
                    borderAlpha = borderPulse,
                    onClick = { openRule = rule }
                )
            }
        }
    }

    val currentRule = openRule
    if (currentRule != null) {
        CuadernoReglaDetailDialog(
            rule = currentRule,
            songs = resolved[currentRule].orEmpty(),
            currentMediaId = currentMediaId,
            favoriteIds = input.favoriteIds,
            judgedIds = input.judgedIds,
            lMode = lMode,
            isMysterious = isMysterious,
            isCreator = isCreator,
            onSongClick = { song ->
                openRule = null
                onSongClick(song)
            },
            onPlayQueue = { queue, shuffle ->
                openRule = null
                onPlayQueue(queue, shuffle)
            },
            onSongOptions = { song ->
                openRule = null
                onSongOptions(song)
            },
            onDismiss = { openRule = null }
        )
    }
}

@Composable
private fun CuadernoReglaCard(
    rule: CuadernoRegla,
    count: Int,
    lMode: Boolean,
    accent: Color,
    borderAlpha: Float,
    onClick: () -> Unit
) {
    val shape = ChamferShape(8.dp, cutTopStart = false, cutBottomEnd = true)
    Column(
        modifier = Modifier
            .width(158.dp)
            .clip(shape)
            .background(DeathNoteColors.Panel.copy(alpha = 0.94f))
            .border(
                width = 1.dp,
                color = accent.copy(alpha = borderAlpha * 0.65f),
                shape = shape
            )
            .deathNoteCornerTicks(color = accent.copy(alpha = 0.75f), length = 6.dp)
            .semantics {
                contentDescription = "${rule.title}: $count pistas. ${rule.descripcion()}"
                role = Role.Button
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(
            text = rule.label,
            fontFamily = DeathNoteHudFamily,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = accent,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = rule.title,
            fontFamily = CursedSerifFamily,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = DeathNoteColors.Bone,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = rule.descripcion(),
            fontFamily = DeathNoteBodyFamily,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            color = DeathNoteColors.Muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = count.toString().padStart(2, '0'),
                fontFamily = DeathNoteHudFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = if (count == 1) "PISTA" else "PISTAS",
                fontFamily = DeathNoteHudFamily,
                fontSize = 9.sp,
                letterSpacing = 0.8.sp,
                color = DeathNoteColors.Muted
            )
        }
    }
}

/**
 * Vista detallada de una regla: lista filtrada reutilizando filas HUD/sellos,
 * Play All / Shuffle y estado vacío exacto "// SIN PISTAS — REGLA VACÍA".
 */
@Composable
fun CuadernoReglaDetailDialog(
    rule: CuadernoRegla,
    songs: List<MediaModel>,
    currentMediaId: Long?,
    favoriteIds: Set<Long>,
    judgedIds: Set<Long>,
    lMode: Boolean,
    isMysterious: Boolean,
    isCreator: Boolean = false,
    onSongClick: (MediaModel) -> Unit,
    onPlayQueue: (List<MediaModel>, Boolean) -> Unit,
    onSongOptions: (MediaModel) -> Unit,
    onDismiss: () -> Unit
) {
    val reduced = rememberReducedMotion()
    val accent = deathNoteAccentColor(lMode)
    val shape = ChamferShape(12.dp, cutTopStart = false, cutBottomEnd = true)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DeathNoteColors.Void)
        ) {
            DeathNoteAtmosphereLayer(
                modifier = Modifier.fillMaxSize(),
                isPlaying = songs.isNotEmpty() && !reduced,
                lMode = lMode,
                isCreator = isCreator
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 16.dp)
            ) {
                // Cabecera
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(DeathNoteColors.Panel.copy(alpha = 0.95f))
                        .border(
                            1.dp,
                            if (lMode) DeathNoteColors.ColdTeal.copy(alpha = 0.45f) else DeathNoteColors.PanelBorder,
                            shape
                        )
                        .deathNoteCornerTicks(color = accent.copy(alpha = 0.75f), length = 7.dp)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rule.label,
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp,
                                color = accent
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = rule.title,
                                fontFamily = CursedSerifFamily,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                color = DeathNoteColors.Bone,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${songs.size} PISTAS // ${rule.descripcion()}",
                                fontFamily = DeathNoteBodyFamily,
                                fontSize = 12.sp,
                                color = DeathNoteColors.Muted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar regla",
                                tint = DeathNoteColors.Bone,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DeathNoteChamferButton(
                            onClick = { onPlayQueue(songs, false) },
                            modifier = Modifier.weight(1f),
                            lMode = lMode,
                            active = songs.isNotEmpty(),
                            enabled = songs.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = if (songs.isNotEmpty()) accent else DeathNoteColors.Muted,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "PLAY ALL",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.9.sp,
                                color = if (songs.isNotEmpty()) accent else DeathNoteColors.Muted,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center
                            )
                        }
                        DeathNoteChamferButton(
                            onClick = { onPlayQueue(songs, true) },
                            modifier = Modifier.weight(1f),
                            lMode = lMode,
                            active = songs.isNotEmpty(),
                            enabled = songs.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = null,
                                tint = if (songs.isNotEmpty()) accent else DeathNoteColors.Muted,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "SHUFFLE",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.9.sp,
                                color = if (songs.isNotEmpty()) accent else DeathNoteColors.Muted,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (songs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "✕",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = CUADERNO_EMPTY_LABEL,
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp,
                                color = DeathNoteColors.Bone,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Cuando el Cuaderno registre pistas para esta regla, aparecerán aquí.",
                                fontFamily = DeathNoteBodyFamily,
                                fontSize = 13.sp,
                                color = DeathNoteColors.Muted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        itemsIndexed(
                            items = songs,
                            key = { index, song -> "${index}:${song.id}:${song.rawTrackId}" },
                            contentType = { _, _ -> "song" }
                        ) { index, song ->
                            SongListItem(
                                song = song,
                                isSelected = currentMediaId == song.id,
                                isFavorite = song.id in favoriteIds,
                                isMysterious = isMysterious,
                                onClick = { onSongClick(song) },
                                onLongClick = { onSongOptions(song) },
                                onOptionsClick = { onSongOptions(song) },
                                isJudged = song.id in judgedIds,
                                rowIndex = index,
                                lMode = lMode,
                                shinigamiEyes = false
                            )
                        }
                    }
                }
            }
        }
    }
}
