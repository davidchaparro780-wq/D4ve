package com.auraplayer.ui.components

import com.auraplayer.util.MediaTitleCleaner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.auraplayer.R
import com.auraplayer.audio.AuraHaptic
import com.auraplayer.data.model.MediaModel
import com.auraplayer.ui.motion.rememberInfiniteTransition
import com.auraplayer.ui.screens.DiscoverHudLogic
import com.auraplayer.ui.theme.CursedNotebookColors
import com.auraplayer.ui.theme.FuturisticCutShape
import com.auraplayer.ui.theme.FuturisticHudColors
import com.auraplayer.ui.theme.hudCornerBrackets
import com.auraplayer.ui.theme.notebookButtonScale
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * MiniPlayer HUD futurista 7.5.4:
 * panel de vidrio oscuro con esquinas biseladas, neón cian/violeta, anillo de progreso
 * alrededor del botón play, línea de escaneo y gestos: toque para abrir, doble toque
 * para play/pausa, pulsación larga para acciones rápidas y arrastre para navegar.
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
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    positionState: State<Long>? = null,
    durationMs: Long = 0L
) {
    val view = LocalView.current
    val coroutineScope = rememberCoroutineScope()
    val dragOffsetX = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    var accumulatedDragY by remember { mutableFloatStateOf(0f) }
    val reducedMotion = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val motionActive = isPlaying && inForeground && !reducedMotion
    var showQuickActions by remember { mutableStateOf(false) }
    val accent = if (isMysterious) FuturisticHudColors.Violet else FuturisticHudColors.Cyan
    val secondaryAccent = if (isMysterious) FuturisticHudColors.Magenta else FuturisticHudColors.Violet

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
            val previousDescription = stringResource(R.string.action_previous)
            val nextDescription = stringResource(R.string.action_next)
            val queueDescription = stringResource(R.string.a11y_mini_queue)
            val playDescription = stringResource(
                if (isPlaying) R.string.a11y_mini_pause else R.string.a11y_mini_play
            )
            val playStateDescription = stringResource(
                if (isPlaying) R.string.a11y_mini_state_playing else R.string.a11y_mini_state_paused
            )
            val progressDescription = stringResource(R.string.a11y_mini_progress)

            val scanProgressState = if (motionActive) {
                val hudTransition = rememberInfiniteTransition(label = "mini_hud")
                hudTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(2400, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "mini_scan"
                )
            } else null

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
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = accent
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = accent,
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
                            tint = secondaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            androidx.compose.ui.res.stringResource(com.auraplayer.R.string.action_previous).uppercase(),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = secondaryAccent
                        )
                    }
                }

                val playInteraction = remember { MutableInteractionSource() }
                val isPlayPressed by playInteraction.collectIsPressedAsState()
                val playBg by animateColorAsState(
                    targetValue = if (isPlayPressed) secondaryAccent else FuturisticHudColors.Void,
                    animationSpec = tween(120, easing = FastOutSlowInEasing),
                    label = "miniPlayBg"
                )
                val playTint by animateColorAsState(
                    targetValue = if (isPlayPressed) Color.White else accent,
                    animationSpec = tween(120, easing = FastOutSlowInEasing),
                    label = "miniPlayTint"
                )

                val miniIconRot = remember { Animatable(0f) }
                LaunchedEffect(isPlaying, reducedMotion, inForeground) {
                    if (reducedMotion) {
                        miniIconRot.snapTo(0f)
                    } else if (inForeground) {
                        miniIconRot.snapTo(-90f)
                        miniIconRot.animateTo(0f, tween(140, easing = FastOutSlowInEasing))
                    }
                }
                // El progreso se lee en draw/semántica: no recompone el mini-reproductor a 2,5 Hz.
                val effectiveMiniDuration = if (durationMs > 0L) durationMs else (currentMedia.duration)
                val progressAnim = remember { Animatable(progress.coerceIn(0f, 1f)) }
                LaunchedEffect(positionState, durationMs, currentMedia.id, reducedMotion, progress) {
                    if (positionState == null) {
                        val target = progress.coerceIn(0f, 1f)
                        if (reducedMotion) progressAnim.snapTo(target)
                        else progressAnim.animateTo(target, tween(durationMillis = 120, easing = LinearEasing))
                        return@LaunchedEffect
                    }
                    snapshotFlow { positionState.value }
                        .collectLatest { pos ->
                            val target = if (effectiveMiniDuration > 0L) {
                                (pos.toFloat() / effectiveMiniDuration.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            if (reducedMotion) progressAnim.snapTo(target)
                            else progressAnim.animateTo(target, tween(durationMillis = 120, easing = LinearEasing))
                        }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset {
                            IntOffset(
                                dragOffsetX.value.roundToInt(),
                                dragOffsetY.value.roundToInt()
                            )
                        }
                        .shadow(
                            elevation = if (isPlaying) 14.dp else 6.dp,
                            shape = FuturisticCutShape,
                            spotColor = accent.copy(alpha = if (isPlaying) 0.55f else 0.28f),
                            ambientColor = secondaryAccent.copy(alpha = 0.25f)
                        )
                        .clip(FuturisticCutShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    FuturisticHudColors.PanelElevated,
                                    FuturisticHudColors.Panel,
                                    FuturisticHudColors.Void
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    accent.copy(alpha = if (isPlaying) 0.92f else 0.5f),
                                    secondaryAccent.copy(alpha = 0.6f),
                                    accent.copy(alpha = 0.22f)
                                )
                            ),
                            shape = FuturisticCutShape
                        )
                        .hudCornerBrackets(
                            color = accent.copy(alpha = if (isPlaying) 0.95f else 0.55f),
                            length = 10.dp
                        )
                        .pointerInput(currentMedia.id) {
                            detectTapGestures(
                                onTap = { onClick() },
                                onDoubleTap = {
                                    AuraHaptic.click(view)
                                    onPlayPauseClick()
                                },
                                onLongPress = {
                                    AuraHaptic.heavy(view)
                                    showQuickActions = true
                                }
                            )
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
                        .semantics {
                            contentDescription = "Reproductor mini: ${currentMedia.title} de ${currentMedia.artist}. Toca o desliza hacia arriba para abrir el reproductor completo. Doble toque para reproducir o pausar y mantén pulsado para acciones rápidas."
                            onClick(label = "Abrir reproductor") {
                                onClick()
                                true
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column {
                        // Asa de arrastre: desliza hacia arriba para expandir el reproductor
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 5.dp, bottom = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(40.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(1.5.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(accent, secondaryAccent, FuturisticHudColors.Magenta)
                                        )
                                    )
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Carátula HD con marco holográfico y línea de escaneo
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .shadow(4.dp, FuturisticCutShape, spotColor = accent.copy(alpha = 0.5f))
                                    .clip(FuturisticCutShape)
                                    .border(
                                        1.dp,
                                        Brush.linearGradient(listOf(accent, secondaryAccent)),
                                        FuturisticCutShape
                                    )
                                    .background(FuturisticHudColors.Void),
                                contentAlignment = Alignment.Center
                            ) {
                                if (hasUsableArtwork) {
                                    AsyncImage(
                                        model = currentMedia.artworkUri,
                                        contentDescription = "Artwork",
                                        contentScale = ContentScale.Crop,
                                        onError = { artworkFailed = true },
                                        modifier = Modifier.size(46.dp).clip(FuturisticCutShape)
                                    )
                                } else {
                                    MiniPlayerArtworkPlaceholder(modifier = Modifier.size(46.dp))
                                }
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val y = size.height * (scanProgressState?.value ?: 0.35f)
                                    drawLine(
                                        color = accent.copy(alpha = 0.4f),
                                        start = Offset(0f, y),
                                        end = Offset(size.width, y),
                                        strokeWidth = 1.4.dp.toPx()
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(if (isPlaying) accent else FuturisticHudColors.TextMuted)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isPlaying) "EN VIVO" else "EN PAUSA",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp,
                                        color = accent.copy(alpha = 0.95f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isPlaying) {
                                        LiveEqualizerMini(
                                            isPlaying = motionActive,
                                            barColor = accent,
                                            modifier = Modifier.padding(start = 6.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = cleanedTags.title,
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.2.sp,
                                    color = FuturisticHudColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = cleanedTags.artist.ifBlank { "Artista desconocido" },
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 12.sp,
                                        letterSpacing = 0.2.sp,
                                        color = FuturisticHudColors.TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (currentMedia.folderName.isNotBlank()) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "[${currentMedia.folderName.uppercase()}]",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            letterSpacing = 0.6.sp,
                                            color = accent.copy(alpha = 0.8f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            // Anterior (objetivo táctil 48 dp)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable { onPreviousClick() }
                                    .semantics {
                                        contentDescription = previousDescription
                                        role = Role.Button
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipPrevious,
                                    contentDescription = null,
                                    tint = FuturisticHudColors.TextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            // Play/Pausa con anillo de progreso holográfico y objetivo táctil 48 dp
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .notebookButtonScale(playInteraction)
                                    .clickable(
                                        interactionSource = playInteraction,
                                        indication = null
                                    ) { onPlayPauseClick() }
                                    .semantics {
                                        contentDescription = playDescription
                                        stateDescription = playStateDescription
                                        role = Role.Button
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val stroke = 1.8.dp.toPx()
                                    val inset = stroke / 2f
                                    drawArc(
                                        color = accent.copy(alpha = 0.18f),
                                        startAngle = -90f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = Size(size.width - stroke, size.height - stroke),
                                        style = Stroke(width = stroke)
                                    )
                                    drawArc(
                                        brush = Brush.sweepGradient(
                                            listOf(accent, secondaryAccent, FuturisticHudColors.Magenta, accent)
                                        ),
                                        startAngle = -90f,
                                        sweepAngle = 360f * progressAnim.value.coerceIn(0f, 1f),
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = Size(size.width - stroke, size.height - stroke),
                                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .shadow(4.dp, CircleShape, spotColor = accent.copy(alpha = 0.55f))
                                        .clip(CircleShape)
                                        .background(playBg)
                                        .border(1.5.dp, accent, CircleShape),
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
                                            contentDescription = null,
                                            tint = playTint,
                                            modifier = Modifier
                                                .size(21.dp)
                                                .graphicsLayer { rotationZ = miniIconRot.value }
                                        )
                                    }
                                }
                            }

                            // Siguiente (objetivo táctil 48 dp)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable { onNextClick() }
                                    .semantics {
                                        contentDescription = nextDescription
                                        role = Role.Button
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = null,
                                    tint = FuturisticHudColors.TextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            // Cola de reproducción (objetivo táctil 48 dp)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable { onQueueClick() }
                                    .semantics {
                                        contentDescription = queueDescription
                                        role = Role.Button
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = null,
                                    tint = accent.copy(alpha = 0.95f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Barra de progreso neón con cabeza luminosa
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .semantics {
                                    contentDescription = progressDescription
                                    progressBarRangeInfo = ProgressBarRangeInfo(progressAnim.value.coerceIn(0f, 1f), 0f..1f)
                                }
                        ) {
                            val w = size.width
                            val h = size.height
                            drawRect(Color.White.copy(alpha = 0.08f))
                            drawRect(
                                color = accent.copy(alpha = 0.28f),
                                topLeft = Offset.Zero,
                                size = Size(w * 0.5f, h)
                            )
                            val barW = w * progressAnim.value.coerceIn(0f, 1f)
                            if (barW > 0f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        listOf(accent, secondaryAccent, FuturisticHudColors.Magenta),
                                        startX = 0f,
                                        endX = w
                                    ),
                                    topLeft = Offset.Zero,
                                    size = Size(barW, h)
                                )
                                val headX = barW.coerceIn(0f, w)
                                drawCircle(
                                    color = accent.copy(alpha = 0.32f),
                                    radius = h * 3.4f,
                                    center = Offset(headX, h / 2f)
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = h * 1.25f,
                                    center = Offset(headX, h / 2f)
                                )
                            }
                        }
                    }
                }
            }

            if (showQuickActions) {
                Dialog(onDismissRequest = { showQuickActions = false }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(18.dp, FuturisticCutShape, spotColor = accent.copy(alpha = 0.5f))
                            .clip(FuturisticCutShape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        FuturisticHudColors.PanelElevated,
                                        FuturisticHudColors.Panel,
                                        FuturisticHudColors.Void
                                    )
                                )
                            )
                            .border(
                                1.dp,
                                Brush.linearGradient(
                                    listOf(accent.copy(alpha = 0.85f), secondaryAccent.copy(alpha = 0.7f))
                                ),
                                FuturisticCutShape
                            )
                            .hudCornerBrackets(color = accent, length = 12.dp)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column {
                            Text(
                                text = "ACCIONES RÁPIDAS",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.6.sp,
                                color = accent
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = cleanedTags.title,
                                color = FuturisticHudColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Doble toque: reproducir / pausar",
                                color = FuturisticHudColors.Highlight,
                                fontSize = 12.sp
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MiniQuickActionTile(
                                icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                label = if (isPlaying) "PAUSAR" else "REPRODUCIR",
                                accent = accent,
                                modifier = Modifier.weight(1f)
                            ) {
                                showQuickActions = false
                                onPlayPauseClick()
                            }
                            MiniQuickActionTile(
                                icon = Icons.AutoMirrored.Filled.QueueMusic,
                                label = "VER COLA",
                                accent = accent,
                                modifier = Modifier.weight(1f)
                            ) {
                                showQuickActions = false
                                onQueueClick()
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (onToggleFavorite != null) {
                                MiniQuickActionTile(
                                    icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    label = if (isFavorite) "QUITAR FAVORITO" else "FAVORITO",
                                    accent = if (isFavorite) FuturisticHudColors.Magenta else accent,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    showQuickActions = false
                                    onToggleFavorite()
                                }
                            }
                            MiniQuickActionTile(
                                icon = Icons.Default.Fullscreen,
                                label = "ABRIR",
                                accent = secondaryAccent,
                                modifier = Modifier.weight(1f)
                            ) {
                                showQuickActions = false
                                onClick()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniQuickActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(FuturisticCutShape)
            .background(
                Brush.verticalGradient(
                    listOf(FuturisticHudColors.PanelElevated, FuturisticHudColors.Panel)
                )
            )
            .border(1.dp, accent.copy(alpha = 0.45f), FuturisticCutShape)
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.7.sp,
            color = FuturisticHudColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Placeholder HUD futurista del mini-reproductor: anillos de escaneo y nota musical
 * cuando falta la carátula o falla su carga.
 */
@Composable
private fun MiniPlayerArtworkPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                listOf(FuturisticHudColors.PanelElevated, FuturisticHudColors.Void)
            )
        ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val center = Offset(w * 0.5f, h * 0.5f)
            // Ojo HUD con curvas cuadráticas: firma visual incluso sin carátula
            val eye = Path().apply {
                moveTo(w * 0.10f, h * 0.50f)
                quadraticTo(w * 0.50f, h * 0.10f, w * 0.90f, h * 0.50f)
                quadraticTo(w * 0.50f, h * 0.90f, w * 0.10f, h * 0.50f)
                close()
            }
            drawPath(
                path = eye,
                color = CursedNotebookColors.Crimson.copy(alpha = 0.36f),
                style = Stroke(width = 1.2.dp.toPx())
            )
            drawPath(
                path = eye,
                brush = Brush.linearGradient(
                    listOf(
                        FuturisticHudColors.Cyan.copy(alpha = 0.7f),
                        FuturisticHudColors.Violet.copy(alpha = 0.7f)
                    )
                ),
                style = Stroke(width = 0.9.dp.toPx())
            )
            drawCircle(
                color = FuturisticHudColors.Cyan.copy(alpha = 0.45f),
                radius = w * 0.34f,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )
            drawCircle(
                color = FuturisticHudColors.Violet.copy(alpha = 0.35f),
                radius = w * 0.23f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            drawLine(
                color = FuturisticHudColors.Cyan.copy(alpha = 0.25f),
                start = Offset(w * 0.12f, h * 0.25f),
                end = Offset(w * 0.88f, h * 0.25f),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = FuturisticHudColors.Violet.copy(alpha = 0.25f),
                start = Offset(w * 0.12f, h * 0.75f),
                end = Offset(w * 0.88f, h * 0.75f),
                strokeWidth = 1.dp.toPx()
            )
        }
        Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = null,
            tint = FuturisticHudColors.Cyan,
            modifier = Modifier.size(16.dp)
        )
    }
}
