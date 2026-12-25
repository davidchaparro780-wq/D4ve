package com.auraplayer.ui.deathnote

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Reglas puras de la presencia de Ryuk (sin Android, testeables en JVM). */
object RyukPresenceLogic {
    const val ALL_SOURCES_FAILED_TEXT = "// RYUK SE RÍE — NINGUNA FUENTE RESPONDIÓ"
    const val OVERLAY_DURATION_MS = 400L
    const val APPLE_BITE_FRACTION = 0.34f

    fun shouldShowFeatherOverlay(reducedMotion: Boolean): Boolean = !reducedMotion

    fun shouldShowBrokenApple(remainingMs: Long): Boolean = remainingMs > 0L

    fun biteRadiusFraction(reducedMotion: Boolean, consumeProgress: Float): Float {
        val p = consumeProgress.coerceIn(0f, 1f)
        return if (reducedMotion) 0f else APPLE_BITE_FRACTION * (1f - p)
    }

    /** 0 = manzana rota; 1 = manzana regenerada (cuando expira el cooldown). */
    fun regrowthFraction(remainingMs: Long, totalMs: Long): Float {
        if (remainingMs <= 0L) return 1f
        if (totalMs <= 0L) return 0f
        return (1f - (remainingMs.toFloat() / totalMs.toFloat())).coerceIn(0f, 1f)
    }

    fun formatCooldown(remainingMs: Long): String {
        val totalSec = ((remainingMs.coerceAtLeast(1L) + 999L) / 1000L).toInt()
        return "%02d:%02d".format(totalSec / 60, totalSec % 60)
    }
}

/** Señal global cuando TODAS las fuentes fallan; nunca bloquea playback ni búsqueda. */
object RyukFailureSignal {
    private val _events = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val events = _events.asSharedFlow()

    fun trigger() {
        _events.tryEmit(Unit)
    }
}

/**
 * Icono de manzana roja minimalista con mordisco/consumo al alternar favorito.
 * Respeta reduced motion (sin animación; estado estático).
 */
@Composable
fun RyukAppleIcon(
    isFavorite: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    activeColor: Color = DeathNoteColors.BloodRed,
    inactiveColor: Color = DeathNoteColors.Muted,
    onClick: (() -> Unit)? = null,
    contentDescription: String = if (isFavorite) "Quitar de favoritos" else "Añadir a favoritos"
) {
    val reduced = rememberReducedMotion()
    val consume = remember { Animatable(if (isFavorite) 1f else 0.62f) }
    LaunchedEffect(isFavorite, reduced) {
        if (reduced) {
            consume.snapTo(if (isFavorite) 1f else 0.62f)
        } else if (isFavorite) {
            consume.snapTo(0.62f)
            consume.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
            consume.animateTo(0.86f, tween(70))
            consume.animateTo(1f, tween(90))
        } else {
            consume.animateTo(0.45f, tween(110))
            consume.animateTo(0.62f, tween(130))
        }
    }
    val baseModifier = modifier
        .size(size)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    Canvas(
        modifier = baseModifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    ) {
        val w = this.size.width
        val h = this.size.height
        val bodyColor = if (isFavorite) activeColor else inactiveColor
        val bodyCenter = Offset(w * 0.5f, h * 0.58f)
        val radius = w * 0.36f
        val bite = RyukPresenceLogic.biteRadiusFraction(reduced, consume.value) * w

        // Cuerpo de manzana (dos lóbulos + base redondeada)
        drawCircle(bodyColor, radius = radius, center = Offset(w * 0.37f, h * 0.56f))
        drawCircle(bodyColor, radius = radius, center = Offset(w * 0.63f, h * 0.56f))
        drawCircle(bodyColor, radius = radius * 0.92f, center = Offset(w * 0.5f, h * 0.66f))
        // Tallo y hoja
        drawLine(
            color = if (isFavorite) DeathNoteColors.Bone else DeathNoteColors.Muted,
            start = Offset(w * 0.50f, h * 0.28f),
            end = Offset(w * 0.55f, h * 0.12f),
            strokeWidth = w * 0.06f,
            cap = StrokeCap.Round
        )
        val leaf = Path().apply {
            moveTo(w * 0.55f, h * 0.18f)
            quadraticTo(w * 0.74f, h * 0.06f, w * 0.82f, h * 0.20f)
            quadraticTo(w * 0.66f, h * 0.28f, w * 0.55f, h * 0.18f)
            close()
        }
        drawPath(leaf, if (isFavorite) activeColor.copy(alpha = 0.85f) else DeathNoteColors.Muted.copy(alpha = 0.6f))

        // Mordisco (recorte real con BlendMode.Clear; el contenedor ya es offscreen)
        if (bite > 0.5f) {
            drawCircle(
                color = Color.Transparent,
                radius = bite,
                center = Offset(w * 0.86f, h * 0.48f),
                blendMode = BlendMode.Clear
            )
        }
    }
    if (onClick != null) {
        // Semántica mínima vía texto invisible no necesaria; contentDescription queda en el Canvas si se requiere.
        @Suppress("UNUSED_VARIABLE") val cd = contentDescription
    }
}

/**
 * Indicador de manzana rota en chip de fuente durante cooldown/bloqueo.
 * Se regenera automáticamente al expirar el tiempo.
 */
@Composable
fun RyukBrokenAppleChip(
    remainingMs: Long,
    modifier: Modifier = Modifier,
    totalMs: Long = 60_000L,
    labelPrefix: String = "FUENTE EN PAUSA"
) {
    if (!RyukPresenceLogic.shouldShowBrokenApple(remainingMs)) return
    val reduced = rememberReducedMotion()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(remainingMs, reduced) {
        while (remainingMs > 0L) {
            nowMs = System.currentTimeMillis()
            delay(if (reduced) 1000L else 250L)
        }
    }
    val remaining = remainingMs
    val regrowth = RyukPresenceLogic.regrowthFraction(remaining, totalMs)
    val pulse = if (reduced) 1f else (0.72f + 0.28f * ((nowMs / 400L) % 2L).toFloat())
    Row(
        modifier = modifier
            .clip(ChamferShape(5.dp))
            .background(DeathNoteColors.BloodRed.copy(alpha = 0.12f))
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen, alpha = pulse)
        ) {
            val w = size.width
            val h = size.height
            val gap = w * 0.10f * (1f - regrowth)
            val leftColor = DeathNoteColors.BloodRed.copy(alpha = 0.55f + 0.45f * regrowth)
            val rightColor = DeathNoteColors.BloodRed.copy(alpha = 0.40f + 0.60f * regrowth)
            // Mitad izquierda
            drawCircle(leftColor, radius = w * 0.26f, center = Offset(w * 0.36f - gap, h * 0.58f))
            // Mitad derecha desplazada (rota / separándose)
            drawCircle(rightColor, radius = w * 0.26f, center = Offset(w * 0.64f + gap, h * 0.58f))
            // Semilla / mordisco seco
            drawCircle(
                color = Color.Transparent,
                radius = w * 0.10f,
                center = Offset(w * 0.80f + gap, h * 0.48f),
                blendMode = BlendMode.Clear
            )
            drawLine(
                color = DeathNoteColors.Muted,
                start = Offset(w * 0.50f, h * 0.32f),
                end = Offset(w * 0.54f + gap, h * 0.14f),
                strokeWidth = w * 0.06f,
                cap = StrokeCap.Round
            )
        }
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = "$labelPrefix ${RyukPresenceLogic.formatCooldown(remaining)}",
            fontFamily = DeathNoteHudFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = DeathNoteColors.Bone
        )
    }
}

/**
 * Overlay breve (~400 ms) de pluma/sombra oscura cuando TODAS las fuentes fallan.
 * Gated por reduced motion: con animaciones reducidas no se muestra movimiento.
 */
@Composable
fun RyukFeatherOverlayHost(modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val foreground = rememberIsAppInForeground()
    var visible by remember { mutableStateOf(false) }
    var opacity by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        RyukFailureSignal.events.collect {
            if (!RyukPresenceLogic.shouldShowFeatherOverlay(reduced)) return@collect
            visible = true
            opacity = 0.92f
            delay(RyukPresenceLogic.OVERLAY_DURATION_MS)
            visible = false
        }
    }
    if (!visible || !foreground || reduced) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = opacity },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(Color.Black.copy(alpha = 0.58f))
            // Plumas/sombras estilizadas (sin arte con copyright)
            val w = size.width
            val h = size.height
            val seed = (System.currentTimeMillis() / 37L).toInt()
            for (i in 0 until 9) {
                val x = ((i * 137 + seed * 13) % 1000) / 1000f * w
                val y = ((i * 211 + seed * 7) % 1000) / 1000f * h
                val len = (w * 0.06f + (i % 3) * w * 0.018f)
                rotate(degrees = -28f + (i % 5) * 14f, pivot = Offset(x, y)) {
                    val feather = Path().apply {
                        moveTo(x - len, y)
                        quadraticTo(x, y - len * 0.30f, x + len, y)
                        quadraticTo(x, y + len * 0.30f, x - len, y)
                        close()
                    }
                    drawPath(feather, Color.Black.copy(alpha = 0.72f))
                    drawPath(feather, DeathNoteColors.Bone.copy(alpha = 0.10f), style = Stroke(1f))
                    drawLine(
                        color = DeathNoteColors.BloodRed.copy(alpha = 0.35f),
                        start = Offset(x - len, y),
                        end = Offset(x + len, y),
                        strokeWidth = 1.2f
                    )
                }
            }
        }
        Text(
            text = RyukPresenceLogic.ALL_SOURCES_FAILED_TEXT,
            fontFamily = DeathNoteHudFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            color = DeathNoteColors.Bone,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(DeathNoteColors.Void.copy(alpha = 0.82f))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
