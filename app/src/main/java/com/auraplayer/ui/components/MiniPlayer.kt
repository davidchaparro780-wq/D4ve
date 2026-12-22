package com.auraplayer.ui.components

import com.auraplayer.util.MediaTitleCleaner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.auraplayer.audio.AuraHaptic
import com.auraplayer.data.model.MediaModel
import com.auraplayer.ui.theme.CursedCondensedFamily
import com.auraplayer.ui.theme.CursedCutShape
import com.auraplayer.ui.theme.CursedNotebookColors
import com.auraplayer.ui.theme.CursedSerifFamily
import com.auraplayer.ui.theme.GrayscaleHighContrastFilter
import com.auraplayer.ui.theme.notebookButtonScale
import com.auraplayer.ui.theme.notebookHardShadow
import com.auraplayer.ui.theme.notebookReveal
import com.auraplayer.ui.theme.rememberReducedMotion
import com.auraplayer.ui.screens.DiscoverHudLogic
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * MiniPlayer "Cursed Notebook":
 * panel #101010 con esquinas casi rectas (2dp), sombra dura desplazada (#000),
 * carátula en B/N alto contraste con borde rojo de 1dp, tipografía serif/condensada,
 * botón Play circular negro con anillo rojo que se invierte al pulsar y línea hueso+rojo.
 */
@Composable
fun MiniPlayer(
    currentMedia: MediaModel?,
    isPlaying: Boolean,
    progress: Float,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit = {},
    onQueueClick: () -> Unit = {},
    onClick: () -> Unit,
    isMysterious: Boolean = false,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val coroutineScope = rememberCoroutineScope()
    val dragOffsetX = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    var accumulatedDragY by remember { mutableFloatStateOf(0f) }
    val reducedMotion = rememberReducedMotion()

    AnimatedVisibility(
        visible = currentMedia != null,
        enter = if (reducedMotion) EnterTransition.None
        else slideInVertically(animationSpec = tween(150, easing = FastOutSlowInEasing)) { it },
        exit = if (reducedMotion) ExitTransition.None
        else slideOutVertically(animationSpec = tween(130, easing = FastOutSlowInEasing)) { it },
        modifier = modifier
    ) {
        if (currentMedia != null) {
            val cleanedTags = remember(currentMedia.title, currentMedia.artist) {
                MediaTitleCleaner.cleanTrack(currentMedia.title, currentMedia.artist)
            }
            var artworkFailed by remember(currentMedia.id, currentMedia.artworkUri) { mutableStateOf(false) }
            val hasUsableArtwork = DiscoverHudLogic.miniArtworkHasUsableUri(currentMedia.artworkUri?.toString()) && !artworkFailed
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                val offsetVal = dragOffsetX.value
                if (offsetVal < -30f) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            androidx.compose.ui.res.stringResource(com.auraplayer.R.string.action_next).uppercase(),
                            fontFamily = CursedCondensedFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = CursedNotebookColors.Crimson
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = CursedNotebookColors.Crimson,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else if (offsetVal > 30f) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            tint = CursedNotebookColors.Bone,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            androidx.compose.ui.res.stringResource(com.auraplayer.R.string.action_previous).uppercase(),
                            fontFamily = CursedCondensedFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = CursedNotebookColors.Bone
                        )
                    }
                }

                val playInteraction = remember { MutableInteractionSource() }
                val isPlayPressed by playInteraction.collectIsPressedAsState()
                val playBg by animateColorAsState(
                    targetValue = if (isPlayPressed) CursedNotebookColors.Crimson else CursedNotebookColors.Void,
                    animationSpec = tween(120, easing = FastOutSlowInEasing),
                    label = "miniPlayBg"
                )
                val playTint by animateColorAsState(
                    targetValue = if (isPlayPressed) CursedNotebookColors.Void else CursedNotebookColors.Bone,
                    animationSpec = tween(120, easing = FastOutSlowInEasing),
                    label = "miniPlayTint"
                )

                val miniIconRot = remember { Animatable(0f) }
                androidx.compose.runtime.LaunchedEffect(isPlaying, reducedMotion) {
                    if (reducedMotion) miniIconRot.snapTo(0f)
                    else {
                        miniIconRot.snapTo(-90f)
                        miniIconRot.animateTo(0f, tween(140, easing = FastOutSlowInEasing))
                    }
                }
                val miniLinearProgress by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = progress.coerceIn(0f, 1f),
                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 120, easing = androidx.compose.animation.core.LinearEasing),
                    label = "mini_progress_linear"
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .notebookReveal(delayMillis = 140)
                        .offset {
                            IntOffset(
                                dragOffsetX.value.roundToInt(),
                                dragOffsetY.value.roundToInt()
                            )
                        }
                        .notebookHardShadow(offsetX = 6.dp, offsetY = 6.dp, cornerRadius = 2.dp)
                        .clip(CursedCutShape)
                        .background(CursedNotebookColors.Panel)
                        .border(
                            width = 1.dp,
                            color = if (isPlaying) CursedNotebookColors.Crimson else CursedNotebookColors.InkStroke,
                            shape = CursedCutShape
                        )
                        .semantics {
                            contentDescription = "Reproductor mini: ${currentMedia.title} de ${currentMedia.artist}. Toca o desliza hacia arriba para abrir el reproductor completo."
                        }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { accumulatedDragY = 0f },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    accumulatedDragY += dragAmount.y
                                    coroutineScope.launch {
                                        dragOffsetX.snapTo(dragOffsetX.value + dragAmount.x * 0.72f)
                                        // Resistencia elástica vertical: se eleva al deslizar hacia arriba
                                        val targetY = (accumulatedDragY * 0.32f).coerceIn(-22f, 10f)
                                        dragOffsetY.snapTo(targetY)
                                    }
                                    if (accumulatedDragY < -40f) {
                                        accumulatedDragY = 0f
                                        coroutineScope.launch {
                                            dragOffsetY.animateTo(0f, tween(120, easing = FastOutSlowInEasing))
                                        }
                                        AuraHaptic.click(view)
                                        onClick()
                                    }
                                },
                                onDragEnd = {
                                    accumulatedDragY = 0f
                                    val currentDrag = dragOffsetX.value
                                    coroutineScope.launch {
                                        if (currentDrag < -75f) {
                                            AuraHaptic.tick(view)
                                            onNextClick()
                                        } else if (currentDrag > 75f) {
                                            AuraHaptic.tick(view)
                                            onPreviousClick()
                                        }
                                        dragOffsetX.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
                                        dragOffsetY.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
                                    }
                                },
                                onDragCancel = {
                                    accumulatedDragY = 0f
                                    coroutineScope.launch {
                                        dragOffsetX.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
                                        dragOffsetY.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
                                    }
                                }
                            )
                        }
                        .clickable { onClick() },
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    color = Color.Transparent
                ) {
                    Column {
                        // Asa de arrastre: desliza hacia arriba para expandir el reproductor
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 1.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(30.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(1.5.dp))
                                    .background(CursedNotebookColors.Bone.copy(alpha = 0.28f))
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Carátula mini en blanco y negro alto contraste + borde rojo de 1dp + sombra dura
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .notebookHardShadow(offsetX = 3.dp, offsetY = 3.dp, cornerRadius = 1.dp)
                                    .clip(CursedCutShape)
                                    .border(1.dp, CursedNotebookColors.Crimson, CursedCutShape)
                                    .background(CursedNotebookColors.Void),
                                contentAlignment = Alignment.Center
                            ) {
                                if (hasUsableArtwork) {
                                    AsyncImage(
                                        model = currentMedia.artworkUri,
                                        contentDescription = "Artwork",
                                        contentScale = ContentScale.Crop,
                                        colorFilter = GrayscaleHighContrastFilter,
                                        onError = { artworkFailed = true },
                                        modifier = Modifier.size(44.dp).clip(CursedCutShape)
                                    )
                                } else {
                                    MiniPlayerArtworkPlaceholder(modifier = Modifier.size(44.dp))
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            // Título serif + artista condensado
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isPlaying) {
                                        LiveEqualizerMini(
                                            isPlaying = true,
                                            barColor = CursedNotebookColors.Crimson,
                                            modifier = Modifier.padding(end = 6.dp)
                                        )
                                    }
                                    Text(
                                        text = cleanedTags.title,
                                        fontFamily = CursedSerifFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.3.sp,
                                        color = CursedNotebookColors.Bone,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = cleanedTags.artist.ifBlank { "Artista desconocido" },
                                        fontFamily = CursedCondensedFamily,
                                        fontSize = 11.5.sp,
                                        letterSpacing = 0.4.sp,
                                        color = CursedNotebookColors.Ash,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (currentMedia.folderName.isNotBlank()) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "[${currentMedia.folderName.uppercase()}]",
                                            fontFamily = CursedCondensedFamily,
                                            fontSize = 9.sp,
                                            letterSpacing = 0.5.sp,
                                            color = CursedNotebookColors.Crimson,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            // Anterior
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clickable { onPreviousClick() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipPrevious,
                                    contentDescription = androidx.compose.ui.res.stringResource(com.auraplayer.R.string.action_previous),
                                    tint = CursedNotebookColors.Ash,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(2.dp))

                            // Play/Pause circular negro con anillo rojo sangre (se invierte al pulsar)
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .notebookButtonScale(playInteraction)
                                    .notebookHardShadow(offsetX = 2.dp, offsetY = 2.dp, isCircle = true)
                                    .clip(CircleShape)
                                    .background(playBg)
                                    .border(1.5.dp, CursedNotebookColors.Crimson, CircleShape)
                                    .clickable(
                                        interactionSource = playInteraction,
                                        indication = null
                                    ) { onPlayPauseClick() },
                                contentAlignment = Alignment.Center
                            ) {
                                AnimatedContent(
                                    targetState = isPlaying,
                                    transitionSpec = {
                                        fadeIn(tween(130, easing = FastOutSlowInEasing))
                                            .togetherWith(fadeOut(tween(110, easing = FastOutSlowInEasing)))
                                    },
                                    label = "miniPlayPauseIcon"
                                ) { playing ->
                                    Icon(
                                        imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = if (playing) "Pausar" else "Reproducir",
                                        tint = playTint,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .graphicsLayer { rotationZ = miniIconRot.value }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(2.dp))

                            // Siguiente
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clickable { onNextClick() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = androidx.compose.ui.res.stringResource(com.auraplayer.R.string.action_next),
                                    tint = CursedNotebookColors.Bone,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            // Cola de reproducción
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .semantics { contentDescription = "Ver cola de reproducción" }
                                    .clickable { onQueueClick() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = "Ver cola de reproducción",
                                    tint = CursedNotebookColors.Ash,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        // Línea fina de hueso con progreso rojo sangre (0dp sin curvas)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .semantics {
                                    contentDescription = "Progreso de reproducción"
                                    progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f)
                                }
                        ) {
                            val w = size.width
                            val h = size.height
                            drawRect(CursedNotebookColors.Bone.copy(alpha = 0.25f))
                            val barW = w * miniLinearProgress
                            if (barW > 0f) {
                                drawRect(
                                    color = CursedNotebookColors.Crimson,
                                    topLeft = Offset.Zero,
                                    size = Size(barW, h)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


/**
 * Placeholder HUD Death Note para el mini-reproductor cuando falta la carátula
 * o falla su carga: ojo de Shinigami + alas de cuervo + nota musical.
 */
@Composable
private fun MiniPlayerArtworkPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(CursedNotebookColors.Void),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val eye = Path().apply {
                moveTo(w * 0.14f, h * 0.50f)
                quadraticTo(w * 0.50f, h * 0.10f, w * 0.86f, h * 0.50f)
                quadraticTo(w * 0.50f, h * 0.90f, w * 0.14f, h * 0.50f)
                close()
            }
            drawPath(
                path = eye,
                color = CursedNotebookColors.Crimson.copy(alpha = 0.36f),
                style = Stroke(width = 1.2.dp.toPx())
            )
            drawCircle(
                color = CursedNotebookColors.Crimson.copy(alpha = 0.30f),
                radius = w * 0.16f,
                center = Offset(w * 0.50f, h * 0.50f),
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = CursedNotebookColors.Bone.copy(alpha = 0.22f),
                radius = w * 0.05f,
                center = Offset(w * 0.50f, h * 0.50f)
            )
            drawLine(
                color = CursedNotebookColors.Bone.copy(alpha = 0.20f),
                start = Offset(w * 0.08f, h * 0.16f),
                end = Offset(w * 0.26f, h * 0.08f),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = CursedNotebookColors.Bone.copy(alpha = 0.20f),
                start = Offset(w * 0.92f, h * 0.16f),
                end = Offset(w * 0.74f, h * 0.08f),
                strokeWidth = 1.dp.toPx()
            )
        }
        Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = null,
            tint = CursedNotebookColors.Bone.copy(alpha = 0.88f),
            modifier = Modifier.size(16.dp)
        )
    }
}
