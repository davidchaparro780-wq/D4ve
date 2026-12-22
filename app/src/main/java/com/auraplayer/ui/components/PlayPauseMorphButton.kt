package com.auraplayer.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import com.auraplayer.ui.motion.rememberInfiniteTransition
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.auraplayer.ui.theme.CursedNotebookColors
import com.auraplayer.ui.theme.notebookHardShadow
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Botón Play/Pause "Cursed Notebook":
 * - #3 Ink drop ripple: anillo desde el centro a 2.2x y fade out (420ms ease-out),
 *   solo una onda activa a la vez (clicks nuevos la reinician).
 * - #3 Pulso del anillo rojo mientras reproduce: scale 1 -> 1.03 -> 1, 1.4s infinite.
 *   Se detiene inmediatamente al pausar (no corre rememberInfiniteTransition en pausa).
 * - #11 Micro-interacción: scale 0.97 (80ms) al presionar, icono rota 90° con cross-fade (140ms).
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
    val reducedMotion = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val coroutineScope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    // Single restartable ink-drop ripple job
    val rippleScale = remember { Animatable(1f) }
    val rippleAlpha = remember { Animatable(0f) }
    val rippleJobHolder = remember { arrayOfNulls<Job>(1) }

    // #3 Subtle red ring pulse ONLY while playing in foreground (stops immediately on pause/background)
    // El estado animado se lee dentro de graphicsLayer para no recomponer el botón a 60 fps.
    val ringScaleState = if (isPlaying && inForeground && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "play_ring_pulse")
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.03f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ringPulseScale"
        )
    } else null

    val ringColor = primaryColor
    val bgColor by animateColorAsState(
        targetValue = if (isPressed) ringColor else CursedNotebookColors.Void,
        animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
        label = "playBg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (isPressed) CursedNotebookColors.Void else secondaryColor,
        animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
        label = "playTint"
    )
    val pressScale = remember { Animatable(1f) }
    androidx.compose.runtime.LaunchedEffect(isPressed, reducedMotion) {
        if (reducedMotion) pressScale.snapTo(1f)
        else pressScale.animateTo(if (isPressed) 0.96f else 1f, tween(if (isPressed) 80 else 120, easing = FastOutSlowInEasing))
    }

    // #11 90-degree icon swap rotation
    val iconRotation = remember { Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(isPlaying, reducedMotion) {
        if (reducedMotion) {
            iconRotation.snapTo(0f)
        } else {
            iconRotation.snapTo(-90f)
            iconRotation.animateTo(0f, tween(140, easing = FastOutSlowInEasing))
        }
    }

    Box(
        modifier = modifier.size(size + 24.dp),
        contentAlignment = Alignment.Center
    ) {
        // #3 Single ink-drop ripple ring (scale 1 -> 2.2, alpha -> 0, 420ms ease-out)
        if (rippleAlpha.value > 0.01f) {
            Box(
                modifier = Modifier
                    .size(size)
                    .graphicsLayer {
                        scaleX = rippleScale.value
                        scaleY = rippleScale.value
                        alpha = rippleAlpha.value
                    }
                    .border(width = 1.5.dp, color = ringColor, shape = CircleShape)
            )
        }

        // #3 Pulsing red ring strictly while playing
        if (isPlaying) {
            Box(
                modifier = Modifier
                    .size(size + 10.dp)
                    .graphicsLayer {
                        val ringScale = ringScaleState?.value ?: 1f
                        scaleX = ringScale
                        scaleY = ringScale
                    }
                    .border(
                        width = 1.dp,
                        color = ringColor.copy(alpha = 0.45f),
                        shape = CircleShape
                    )
            )
        }

        // Main circular button with hard black offset shadow
        Box(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = pressScale.value
                    scaleY = pressScale.value
                }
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
                    if (!reducedMotion) {
                        rippleJobHolder[0]?.cancel()
                        rippleJobHolder[0] = coroutineScope.launch {
                            rippleScale.snapTo(1f)
                            rippleAlpha.snapTo(0.75f)
                            launch { rippleScale.animateTo(2.2f, tween(420, easing = FastOutSlowInEasing)) }
                            rippleAlpha.animateTo(0f, tween(420, easing = FastOutSlowInEasing))
                        }
                    }
                    onClick()
                },
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = isPlaying,
                transitionSpec = {
                    fadeIn(tween(140, easing = FastOutSlowInEasing))
                        .togetherWith(fadeOut(tween(140, easing = FastOutSlowInEasing)))
                },
                label = "playPauseIcon"
            ) { playing ->
                Icon(
                    imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (playing) "Pausar" else "Reproducir",
                    tint = iconTint,
                    modifier = Modifier
                        .size(iconSize)
                        .graphicsLayer { rotationZ = iconRotation.value }
                )
            }
        }
    }
}
