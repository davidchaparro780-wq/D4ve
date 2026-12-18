package com.auraplayer.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Curva editorial seca para entradas "Cursed Notebook": [0.22, 1, 0.36, 1].
 */
val InkSettleEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Detecta si el sistema tiene animaciones reducidas o desactivadas.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) { isReducedMotionActive(context) }
}

fun isReducedMotionActive(context: Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale == 0f
    } catch (_: Throwable) {
        false
    }
}

/**
 * Rastrea si la Activity está en primer plano (ON_RESUME) para detener loops infinitos en segundo plano.
 */
@Composable
fun rememberIsAppInForeground(): Boolean {
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var isForeground by remember(lifecycleOwner) {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        )
    }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> isForeground = true
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE,
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> isForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return isForeground
}

/**
 * #1 Entrance / reveal (vertical): opacity 0->1, translateY 10dp->0, 400ms InkSettleEasing.
 */
fun Modifier.notebookReveal(
    delayMillis: Int = 0,
    offsetYDp: Float = 10f,
    durationMillis: Int = 420
): Modifier = composed {
    val reduced = rememberReducedMotion()
    val alphaAnim = remember { Animatable(0f) }
    val translateAnim = remember { Animatable(if (reduced) 0f else offsetYDp) }

    LaunchedEffect(Unit) {
        if (delayMillis > 0) delay(delayMillis.toLong())
        if (reduced) {
            alphaAnim.animateTo(1f, tween(160, easing = FastOutSlowInEasing))
        } else {
            launch { alphaAnim.animateTo(1f, tween(durationMillis, easing = InkSettleEasing)) }
            translateAnim.animateTo(0f, tween(durationMillis, easing = InkSettleEasing))
        }
    }

    graphicsLayer {
        alpha = alphaAnim.value
        translationY = translateAnim.value.dp.toPx()
    }
}

/**
 * #1 Track row entrance (horizontal like lines written on a page): opacity 0->1, translateX -6dp->0.
 */
fun Modifier.notebookRowReveal(
    index: Int,
    staggerMs: Int = 40
): Modifier = composed {
    val reduced = rememberReducedMotion()
    val clampedDelay = (index.coerceIn(0, 12) * staggerMs).toLong()
    val alphaAnim = remember { Animatable(0f) }
    val translateXAnim = remember { Animatable(if (reduced) 0f else -6f) }

    LaunchedEffect(Unit) {
        if (clampedDelay > 0L) delay(clampedDelay)
        if (reduced) {
            alphaAnim.animateTo(1f, tween(140, easing = FastOutSlowInEasing))
        } else {
            launch { alphaAnim.animateTo(1f, tween(300, easing = InkSettleEasing)) }
            translateXAnim.animateTo(0f, tween(300, easing = InkSettleEasing))
        }
    }

    graphicsLayer {
        alpha = alphaAnim.value
        translationX = translateXAnim.value.dp.toPx()
    }
}

/**
 * #2 Ink-bleed pointer/press glow: expands a soft radial dark-red glow from tap coordinates (180ms)
 * and fades out cleanly on release. Never animates box-shadow.
 */
fun Modifier.inkBleedPressGlow(
    enabled: Boolean = true
): Modifier = composed {
    if (!enabled) return@composed this
    val reduced = rememberReducedMotion()
    var origin by remember { mutableStateOf(Offset.Unspecified) }
    val glowAlpha = remember { Animatable(0f) }
    val glowScale = remember { Animatable(0.3f) }
    val scope = rememberCoroutineScope()

    this
        .pointerInput(reduced) {
            detectTapGestures(
                onPress = { offset ->
                    origin = offset
                    scope.launch {
                        if (reduced) {
                            glowAlpha.animateTo(0.22f, tween(120))
                        } else {
                            glowScale.snapTo(0.35f)
                            launch { glowScale.animateTo(1.35f, tween(180, easing = FastOutSlowInEasing)) }
                            glowAlpha.animateTo(0.28f, tween(180, easing = FastOutSlowInEasing))
                        }
                    }
                    tryAwaitRelease()
                    scope.launch {
                        glowAlpha.animateTo(0f, tween(180, easing = FastOutSlowInEasing))
                    }
                }
            )
        }
        .drawWithContent {
            drawContent()
            if (glowAlpha.value > 0.01f) {
                val center = if (origin != Offset.Unspecified) origin else Offset(size.width / 2f, size.height / 2f)
                val radius = (size.maxDimension * 0.65f * glowScale.value).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CursedNotebookColors.Crimson.copy(alpha = glowAlpha.value),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
            }
        }
}

/**
 * #11 Dry button micro-interaction scale: active press 1->0.97 (80ms), release 1 (120ms).
 */
fun Modifier.notebookButtonScale(interactionSource: InteractionSource): Modifier = composed {
    val reduced = rememberReducedMotion()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }

    LaunchedEffect(pressed, reduced) {
        if (reduced) {
            scale.snapTo(1f)
        } else if (pressed) {
            scale.animateTo(0.97f, tween(80, easing = FastOutSlowInEasing))
        } else {
            scale.animateTo(1f, tween(120, easing = FastOutSlowInEasing))
        }
    }

    graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/**
 * #8 Dry vertical slide label for time / duration updates (150ms each, no odometer bounce).
 */
@Composable
fun InkTimeLabel(
    text: String,
    color: Color = CursedNotebookColors.Bone,
    fontSize: TextUnit = 11.5.sp,
    fontWeight: FontWeight = FontWeight.Medium,
    fontFamily: FontFamily = CursedCondensedFamily,
    letterSpacing: TextUnit = 0.8.sp,
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            if (reduced) {
                fadeIn(tween(120)) togetherWith fadeOut(tween(120))
            } else {
                (slideInVertically(tween(150, easing = FastOutSlowInEasing)) { 12 } + fadeIn(tween(150)))
                    .togetherWith(slideOutVertically(tween(150, easing = FastOutSlowInEasing)) { -12 } + fadeOut(tween(150)))
            }
        },
        label = "ink_time_label",
        modifier = modifier
    ) { value ->
        Text(
            text = value,
            fontFamily = fontFamily,
            fontSize = fontSize,
            fontWeight = fontWeight,
            letterSpacing = letterSpacing,
            color = color,
            maxLines = 1
        )
    }
}
