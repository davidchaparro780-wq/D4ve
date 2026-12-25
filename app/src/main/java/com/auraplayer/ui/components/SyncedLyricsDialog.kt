package com.auraplayer.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.auraplayer.audio.EqualizerManager
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.model.MediaIdentity
import com.auraplayer.data.repository.LrcParser
import com.auraplayer.data.repository.LyricsDocument
import com.auraplayer.data.repository.LyricsSource
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteAtmosphereLayer
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteChamferButton
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.deathnote.deathNoteAccentColor
import com.auraplayer.ui.deathnote.deathNoteCornerTicks
import com.auraplayer.ui.theme.CursedSerifFamily
import com.auraplayer.ui.theme.rememberReducedMotion
import com.auraplayer.ui.viewmodel.LyricsViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * "Página del Cuaderno": letras sincronizadas LRC en estilo Death Note.
 *
 * - Sincroniza con [currentPositionMs] (PlayerUiState.positionMs).
 * - Línea activa resaltada; pasadas en muted; futuras atenuadas.
 * - Auto-scroll centrado en la línea activa; el scroll manual lo pausa y
 *   muestra el botón "Sincronizar" / "Volver a la letra".
 * - Letras planas (no sincronizadas) se muestran sin resaltado dinámico.
 * - Modo L: monocromo/teal, sin aura roja. Reduced motion: sin animaciones.
 * - Cancela la carga y reinicia estado al cambiar de pista.
 */
@Composable
fun SyncedLyricsDialog(
    song: MediaModel,
    currentPositionMs: Long,
    lyricsViewModel: LyricsViewModel,
    onSeekTo: (Long) -> Unit,
    onDismiss: () -> Unit,
    lMode: Boolean = false,
    isCreator: Boolean = false,
    offsetMs: Long = 0L,
    onOffsetChange: (Long) -> Unit = {},
    fontSizeMultiplier: Float = 1.0f,
    onFontSizeChange: (Float) -> Unit = {}
) {
    val effectiveFontScale = com.auraplayer.util.LyricsOffsetLogic.normalizeFontSize(fontSizeMultiplier)
    val context = LocalContext.current
    val reduced = rememberReducedMotion()
    val accent = deathNoteAccentColor(lMode)
    val listState = rememberLazyListState()
    val plainScrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val songKey = remember(song.id, song.rawTrackId, song.title, song.artist, song.duration) {
        MediaIdentity.trackKey(song)
    }

    // Estado compartido con la vista principal: abrir el cuaderno no duplica la carga.
    val uiState by lyricsViewModel.uiState.collectAsStateWithLifecycle()
    val document = uiState.document
    val isLoading = uiState.isLoading
    val isManualSearching = uiState.manualSearching
    val manualError = uiState.manualError
    val isTranslationEnabled = uiState.translationEnabled
    val translations = uiState.translations
    val isTranslating = uiState.isTranslating

    var autoScrollPaused by remember { mutableStateOf(false) }
    var manualArtist by remember(songKey) { mutableStateOf(song.artist) }
    var manualTitle by remember(songKey) { mutableStateOf(song.title) }
    var isKaraokeActive by remember { mutableStateOf(EqualizerManager.instance.isKaraokeMode) }

    // Al cambiar de pista solo se reinicia el scroll local; el ViewModel cancela
    // cargas, búsqueda manual y traducción de la pista anterior.
    LaunchedEffect(songKey, lyricsViewModel) {
        autoScrollPaused = false
        try {
            listState.scrollToItem(0)
        } catch (_: Exception) {
        }
        lyricsViewModel.loadSong(song)
    }

    val activeIndex = remember(document, currentPositionMs, offsetMs) {
        if (document.isSynced && document.lines.isNotEmpty()) {
            LrcParser.activeLineIndex(
                document.lines,
                com.auraplayer.util.LyricsOffsetLogic.effectivePosition(currentPositionMs, offsetMs)
            )
        } else -1
    }

    // El arrastre manual del usuario pausa el auto-scroll.
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isDragged) {
        if (isDragged) autoScrollPaused = true
    }

    suspend fun centerOn(index: Int) {
        if (index < 0 || index >= document.lines.size) return
        if (reduced) {
            listState.scrollToItem(index)
        } else {
            listState.animateScrollToItem(index)
        }
        val layout = listState.layoutInfo
        val item = layout.visibleItemsInfo.firstOrNull { it.index == index } ?: return
        val viewportCenter = layout.viewportStartOffset + layout.viewportSize.height / 2
        val itemCenter = item.offset + item.size / 2
        val delta = (itemCenter - viewportCenter).toFloat()
        if (kotlin.math.abs(delta) > 4f) {
            if (reduced) listState.scrollBy(delta) else listState.animateScrollBy(delta)
        }
    }

    // Auto-scroll centrado hacia la línea activa (pausado si hay scroll manual).
    LaunchedEffect(activeIndex, autoScrollPaused, document.isSynced, reduced, songKey, document) {
        if (document.isSynced && !autoScrollPaused && activeIndex in document.lines.indices) {
            centerOn(activeIndex)
        }
    }

    fun runManualSearch() {
        if (isManualSearching) return
        lyricsViewModel.searchManually(manualArtist, manualTitle)
    }

    fun retryAutoSearch() {
        if (isLoading) return
        lyricsViewModel.reload()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = DeathNoteColors.Void
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Scanlines/rejilla/renglones con MotionGate (estático con reduced motion).
                DeathNoteAtmosphereLayer(
                    modifier = Modifier.fillMaxSize(),
                    isPlaying = document.isSynced,
                    lMode = lMode,
                    isCreator = isCreator
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 18.dp)
                ) {
                    // Cabecera tipo ficha del cuaderno.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ChamferShape(10.dp, cutTopStart = false, cutBottomEnd = true))
                            .background(DeathNoteColors.Panel.copy(alpha = 0.94f))
                            .border(
                                1.dp,
                                if (lMode) DeathNoteColors.ColdTeal.copy(alpha = 0.45f) else DeathNoteColors.PanelBorder,
                                ChamferShape(10.dp, cutTopStart = false, cutBottomEnd = true)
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
                                    text = "PÁGINA DEL CUADERNO // ${sourceLabel(document.source)}",
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.3.sp,
                                    color = accent,
                                    modifier = Modifier.semantics { heading() }
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = song.title,
                                    fontFamily = CursedSerifFamily,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DeathNoteColors.Bone,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = song.artist,
                                    fontFamily = DeathNoteBodyFamily,
                                    fontSize = 13.sp,
                                    color = DeathNoteColors.Muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (document.isSynced && activeIndex in document.lines.indices) {
                                IconButton(onClick = {
                                    val trans = if (isTranslationEnabled) {
                                        translations[document.lines[activeIndex].text]?.let { "\n$it" } ?: ""
                                    } else ""
                                    val shareText = "\"${document.lines[activeIndex].text}\"$trans\n— ${song.title} (${song.artist})\nDaVE Player"
                                    val sendIntent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                        type = "text/plain"
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Compartir verso"))
                                }) {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = "Compartir verso activo",
                                        tint = accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cerrar letra",
                                    tint = DeathNoteColors.Bone,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "LETRA ${(effectiveFontScale * 100).toInt()}%",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = DeathNoteColors.Muted
                            )
                            IconButton(
                                onClick = {
                                    onFontSizeChange(
                                        com.auraplayer.util.LyricsOffsetLogic.adjustFontSize(
                                            effectiveFontScale,
                                            -com.auraplayer.util.LyricsOffsetLogic.FONT_STEP
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .semantics {
                                        contentDescription = "Reducir tamaño de letra"
                                        stateDescription = "${(effectiveFontScale * 100).toInt()} %"
                                    }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.TextDecrease,
                                    contentDescription = null,
                                    tint = DeathNoteColors.Bone,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    onFontSizeChange(
                                        com.auraplayer.util.LyricsOffsetLogic.adjustFontSize(
                                            effectiveFontScale,
                                            com.auraplayer.util.LyricsOffsetLogic.FONT_STEP
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .semantics {
                                        contentDescription = "Aumentar tamaño de letra"
                                        stateDescription = "${(effectiveFontScale * 100).toInt()} %"
                                    }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.TextIncrease,
                                    contentDescription = null,
                                    tint = DeathNoteColors.Bone,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (document.isSynced) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SmallHudChip(
                                    text = if (reduced) "LRC // ESTÁTICO" else "LRC // EN VIVO",
                                    accent = accent,
                                    lMode = lMode
                                )
                                SmallHudChip(
                                    text = "LÍNEA ${(activeIndex + 1).coerceAtLeast(1).toString().padStart(2, '0')}/${document.lines.size.toString().padStart(2, '0')}",
                                    accent = accent,
                                    lMode = lMode
                                )
                                // Retardo de sincronía ±0.5 s
                                Text(
                                    text = "-0.5",
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable {
                                            onOffsetChange(
                                                com.auraplayer.util.LyricsOffsetLogic.adjust(offsetMs, -500L)
                                            )
                                        }
                                        .padding(horizontal = 5.dp, vertical = 4.dp)
                                )
                                Text(
                                    text = com.auraplayer.util.LyricsOffsetLogic.formatOffset(offsetMs),
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DeathNoteColors.Bone
                                )
                                Text(
                                    text = "+0.5",
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable {
                                            onOffsetChange(
                                                com.auraplayer.util.LyricsOffsetLogic.adjust(offsetMs, 500L)
                                            )
                                        }
                                        .padding(horizontal = 5.dp, vertical = 4.dp)
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                // Traducción opcional
                                Text(
                                    text = if (isTranslationEnabled) "TR·ON" else "TR",
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = if (isTranslationEnabled) accent else DeathNoteColors.Muted,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { lyricsViewModel.setTranslationEnabled(!isTranslationEnabled) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                                // Karaoke opcional
                                Text(
                                    text = if (isKaraokeActive) "VOZ·OFF" else "VOZ",
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = if (isKaraokeActive) accent else DeathNoteColors.Muted,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable {
                                            val next = !isKaraokeActive
                                            isKaraokeActive = next
                                            EqualizerManager.instance.setKaraokeMode(next)
                                            Toast.makeText(
                                                context,
                                                if (next) "Voz atenuada para cantar" else "Voz restaurada",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        } else if (!document.isEmpty) {
                            Spacer(modifier = Modifier.height(6.dp))
                            SmallHudChip(text = "TEXTO PLANO // SIN SINCRONÍA", accent = accent, lMode = lMode)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Contenido central
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isLoading -> {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(
                                        color = accent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Text(
                                        text = "// ABRIENDO EL CUADERNO…",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 12.sp,
                                        letterSpacing = 1.4.sp,
                                        color = DeathNoteColors.Muted
                                    )
                                }
                            }

                            document.isEmpty -> {
                                // Estado vacío exacto + reintentar + búsqueda manual
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(plainScrollState)
                                        .padding(horizontal = 8.dp, vertical = 24.dp)
                                ) {
                                    Text(
                                        text = "∅",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accent
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "// SIN LETRA — PÁGINA EN BLANCO",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.2.sp,
                                        color = DeathNoteColors.Bone,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "No hay LRC offline ni resultado en LRCLIB. Puedes reintentar o buscar manualmente.",
                                        fontFamily = DeathNoteBodyFamily,
                                        fontSize = 13.sp,
                                        color = DeathNoteColors.Muted,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    DeathNoteChamferButton(
                                        onClick = { retryAutoSearch() },
                                        lMode = lMode,
                                        active = true,
                                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp)
                                    ) {
                                        Text(
                                            text = "REINTENTAR",
                                            fontFamily = DeathNoteHudFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.1.sp,
                                            color = accent
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(22.dp))
                                    Text(
                                        text = "BÚSQUEDA MANUAL",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.3.sp,
                                        color = DeathNoteColors.Muted,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Start
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    DnTextField(
                                        value = manualArtist,
                                        onValueChange = { manualArtist = it },
                                        label = "Artista",
                                        enabled = !isManualSearching,
                                        accent = accent,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    DnTextField(
                                        value = manualTitle,
                                        onValueChange = { manualTitle = it },
                                        label = "Canción",
                                        enabled = !isManualSearching,
                                        accent = accent,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    if (isManualSearching) {
                                        CircularProgressIndicator(
                                            color = accent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "// BUSCANDO…",
                                            fontFamily = DeathNoteHudFamily,
                                            fontSize = 12.sp,
                                            color = DeathNoteColors.Muted
                                        )
                                    } else {
                                        DeathNoteChamferButton(
                                            onClick = { runManualSearch() },
                                            lMode = lMode,
                                            enabled = manualArtist.isNotBlank() && manualTitle.isNotBlank(),
                                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp)
                                        ) {
                                            Text(
                                                text = "BUSCAR LETRA",
                                                fontFamily = DeathNoteHudFamily,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 1.1.sp,
                                                color = if (manualArtist.isNotBlank() && manualTitle.isNotBlank()) accent else DeathNoteColors.Muted
                                            )
                                        }
                                    }
                                    if (manualError) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "// SIN RESULTADOS PARA ESA BÚSQUEDA",
                                            fontFamily = DeathNoteHudFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (lMode) DeathNoteColors.ColdTeal else DeathNoteColors.BloodRed,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }

                            document.isSynced -> {
                                // Letra sincronizada: activa resaltada, pasadas muted, futuras dim.
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(vertical = 150.dp, horizontal = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    itemsIndexed(
                                        items = document.lines,
                                        key = { index, line -> "$index:${line.timeMs}:${line.text.hashCode()}" }
                                    ) { index, line ->
                                        val isActive = index == activeIndex
                                        val isPassed = activeIndex >= 0 && index < activeIndex
                                        val textColor = when {
                                            isActive && lMode -> DeathNoteColors.ColdTeal
                                            isActive -> DeathNoteColors.Bone
                                            isPassed -> DeathNoteColors.Muted
                                            else -> DeathNoteColors.Bone.copy(alpha = 0.72f)
                                        }
                                        val shape = ChamferShape(6.dp, cutTopStart = false, cutBottomEnd = true)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(shape)
                                                .background(
                                                    if (isActive) accent.copy(alpha = if (lMode) 0.12f else 0.10f)
                                                    else Color.Transparent
                                                )
                                                .border(
                                                    width = if (isActive) 1.dp else 0.dp,
                                                    color = if (isActive) accent.copy(alpha = 0.55f) else Color.Transparent,
                                                    shape = shape
                                                )
                                                .clickable {
                                                    onSeekTo(
                                                        com.auraplayer.util.LyricsOffsetLogic.seekPositionForLine(
                                                            line.timeMs,
                                                            offsetMs
                                                        )
                                                    )
                                                }
                                                .padding(horizontal = 12.dp, vertical = if (isActive) 10.dp else 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (isActive) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(2.dp)
                                                        .height(if (reduced) 22.dp else 26.dp)
                                                        .background(accent)
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = line.text,
                                                    fontFamily = CursedSerifFamily,
                                                    fontSize = if (isActive) (21 * effectiveFontScale).sp else (16 * effectiveFontScale).sp,
                                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                                    lineHeight = if (isActive) (29 * effectiveFontScale).sp else (23 * effectiveFontScale).sp,
                                                    color = textColor
                                                )
                                                if (isActive && isTranslationEnabled) {
                                                    val trans = translations[line.text]
                                                    if (!trans.isNullOrBlank()) {
                                                        Text(
                                                            text = trans,
                                                            fontFamily = DeathNoteBodyFamily,
                                                            fontSize = 13.sp,
                                                            color = accent.copy(alpha = 0.85f),
                                                            modifier = Modifier.padding(top = 2.dp)
                                                        )
                                                    } else if (isTranslating) {
                                                        Text(
                                                            text = "Traduciendo…",
                                                            fontFamily = DeathNoteBodyFamily,
                                                            fontSize = 12.sp,
                                                            color = DeathNoteColors.Muted,
                                                            modifier = Modifier.padding(top = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (isActive) {
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = formatLineTime(line.timeMs),
                                                    fontFamily = DeathNoteHudFamily,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.8.sp,
                                                    color = accent.copy(alpha = 0.85f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            else -> {
                                // Texto plano: sin resaltado ni auto-scroll sincronizado.
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(vertical = 24.dp, horizontal = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    itemsIndexed(
                                        items = document.plainLines,
                                        key = { index, text -> "plain_$index${text.hashCode()}" }
                                    ) { _, text ->
                                        Text(
                                            text = text,
                                            fontFamily = CursedSerifFamily,
                                            fontSize = (17 * effectiveFontScale).sp,
                                            lineHeight = (26 * effectiveFontScale).sp,
                                            color = DeathNoteColors.Bone.copy(alpha = 0.86f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Pie: estado de auto-scroll / botón Sincronizar · Volver a la letra
                    if (document.isSynced && !isLoading) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (autoScrollPaused) "// SCROLL LIBRE" else "// TOCA UN VERSO PARA SALTAR",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 12.sp,
                                letterSpacing = 1.0.sp,
                                color = DeathNoteColors.Muted,
                                modifier = Modifier.weight(1f)
                            )
                            if (autoScrollPaused) {
                                DeathNoteChamferButton(
                                    onClick = {
                                        autoScrollPaused = false
                                        scope.launch {
                                            if (activeIndex in document.lines.indices) centerOn(activeIndex)
                                        }
                                    },
                                    lMode = lMode,
                                    active = true,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = "Sincronizar",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.9.sp,
                                        color = accent
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Volver a la letra",
                                        fontFamily = DeathNoteBodyFamily,
                                        fontSize = 12.sp,
                                        color = DeathNoteColors.Bone.copy(alpha = 0.8f)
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

@Composable
private fun SmallHudChip(text: String, accent: Color, lMode: Boolean) {
    val shape = ChamferShape(4.dp, cutTopStart = false, cutBottomEnd = true)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(DeathNoteColors.PanelElevated)
            .border(1.dp, if (lMode) DeathNoteColors.ColdTeal.copy(alpha = 0.4f) else DeathNoteColors.PanelBorder, shape)
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            fontFamily = DeathNoteHudFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = accent
        )
    }
}

@Composable
private fun DnTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val shape = ChamferShape(6.dp, cutTopStart = false, cutBottomEnd = true)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = {
            Text(
                text = label,
                fontFamily = DeathNoteHudFamily,
                fontSize = 12.sp,
                letterSpacing = 0.8.sp
            )
        },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        shape = shape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = DeathNoteColors.Bone,
            unfocusedTextColor = DeathNoteColors.Bone,
            disabledTextColor = DeathNoteColors.Muted,
            focusedContainerColor = DeathNoteColors.Panel,
            unfocusedContainerColor = DeathNoteColors.Panel,
            disabledContainerColor = DeathNoteColors.Panel,
            focusedBorderColor = accent,
            unfocusedBorderColor = DeathNoteColors.PanelBorder,
            disabledBorderColor = DeathNoteColors.PanelBorderSoft,
            focusedLabelColor = accent,
            unfocusedLabelColor = DeathNoteColors.Muted,
            cursorColor = accent
        ),
        modifier = modifier
    )
}

private fun sourceLabel(source: LyricsSource?): String = when (source) {
    LyricsSource.OFFLINE_SIDECAR -> "OFFLINE"
    LyricsSource.CACHE -> "CACHÉ"
    LyricsSource.LRCLIB_GET -> "LRCLIB"
    LyricsSource.LRCLIB_SEARCH -> "LRCLIB SEARCH"
    LyricsSource.MANUAL -> "MANUAL"
    null -> "SIN FUENTE"
}

private fun formatLineTime(timeMs: Long): String {
    val safe = timeMs.coerceAtLeast(0L)
    val totalSec = safe / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(java.util.Locale.US, "%02d:%02d", min, sec)
}
