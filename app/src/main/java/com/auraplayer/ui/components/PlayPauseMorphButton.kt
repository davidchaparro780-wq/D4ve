package com.auraplayer.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.auraplayer.ui.theme.CursedNotebookColors
import com.auraplayer.ui.theme.notebookHardShadow

/**
 * Botón Play/Pause "Cursed Notebook":
 * circular, negro (#070707) con anillo rojo sangre (#B31217).
 * Al presionar/activar se invierte a fondo rojo con icono negro.
 * Pulso seco únicamente mientras la música está en reproducción.
 */
@Composable
fun PlayPauseMorphButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 74.dp,
    iconSize: Dp = 38.dp,
    primaryColor: Color = CursedNotebookColors.Crimson,
    secondaryColor: Color = CursedNotebookColors.Bone
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "play_ring_pulse")
    val ringPulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.20f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ringPulseAlpha"
    )

    val ringColor = CursedNotebookColors.Crimson
    val bgColor by animateColorAsState(
        targetValue = if (isPressed) ringColor else CursedNotebookColors.Void,
        animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
        label = "playBg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (isPressed) CursedNotebookColors.Void else CursedNotebookColors.Bone,
        animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
        label = "playTint"
    )

    Box(
        modifier = modifier.size(size + 18.dp),
        contentAlignment = Alignment.Center
    ) {
        // Pulso seco de tensión roja únicamente mientras reproduce
        if (isPlaying) {
            Box(
                modifier = Modifier
                    .size(size + 12.dp)
                    .border(
                        width = 1.dp,
                        color = ringColor.copy(alpha = ringPulseAlpha),
                        shape = CircleShape
                    )
            )
        }

        // Botón circular principal con sombra dura desplazada (#000)
        Box(
            modifier = Modifier
                .size(size)
                .notebookHardShadow(
                    offsetX = if (isPressed) 2.dp else 5.dp,
                    offsetY = if (isPressed) 2.dp else 5.dp,
                    isCircle = true,
                    color = CursedNotebookColors.InkBlack
                )
                .clip(CircleShape)
                .background(bgColor)
                .border(2.dp, ringColor, CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null
                ) {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                },
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = isPlaying,
                transitionSpec = {
                    fadeIn(tween(140, easing = FastOutSlowInEasing))
                        .togetherWith(fadeOut(tween(120, easing = FastOutSlowInEasing)))
                },
                label = "playPauseIcon"
            ) { playing ->
                Icon(
                    imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (playing) "Pausar" else "Reproducir",
                    tint = iconTint,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}
