package com.auraplayer.ui.motion

import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.animateFloat as platformAnimateFloat
import androidx.compose.animation.core.rememberInfiniteTransition as platformRememberInfiniteTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember

/**
 * Reemplazo global de `rememberInfiniteTransition` que respeta [MotionPreferences].
 *
 * Todos los archivos de animación importan `com.auraplayer.ui.motion.rememberInfiniteTransition`
 * en lugar de la versión de AndroidX. Cuando reduced motion está activo, no se crea ninguna
 * transición infinita: `animateFloat` devuelve un State estático con el valor inicial.
 */
class MotionTransition internal constructor(val reducedMotion: Boolean) {

    @Composable
    fun animateFloat(
        initialValue: Float,
        targetValue: Float,
        animationSpec: InfiniteRepeatableSpec<Float>,
        label: String = "FloatAnimation"
    ): State<Float> {
        if (!MotionGate.isInfiniteLoopEnabled(reducedMotion)) {
            return remember(initialValue) { mutableFloatStateOf(initialValue) }
        }
        val transition = platformRememberInfiniteTransition(label)
        return transition.platformAnimateFloat(initialValue, targetValue, animationSpec, label)
    }

    @Composable
    fun animateFloat(
        initialValue: Float,
        targetValue: Float,
        animationSpec: InfiniteRepeatableSpec<Float>
    ): State<Float> = animateFloat(initialValue, targetValue, animationSpec, "FloatAnimation")
}

@Composable
fun rememberInfiniteTransition(label: String = "InfiniteTransition"): MotionTransition {
    val reduced = rememberReducedMotionState()
    return remember(reduced) { MotionTransition(reduced) }
}
