package com.auraplayer.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Paint
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.TextUnit
import com.auraplayer.ui.theme.CursedNotebookColors
import com.auraplayer.ui.theme.CursedSerifFamily
import com.auraplayer.ui.theme.rememberReducedMotion
import com.auraplayer.ui.deathnote.CreatorCinematicsLogic
import com.auraplayer.ui.deathnote.DeathNoteLogic
import com.auraplayer.ui.deathnote.DeathNoteTitleFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.sin

/**
 * Sesión de intro: se reproduce una sola vez por proceso/sesión.
 */
object CursedIntroSession {
    @Volatile
    var hasPlayed: Boolean = false
}

private val IntroEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val InkBleedEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/**
 * DaveSplashIntro — Secuencia cinemática "Cursed Notebook" (~3.2s):
 *  1) 0.0s — Negro puro. Línea hueso horizontal de 2px se traza izq->der en 500ms con borde ink-bleed.
 *  2) 0.4s — Pulso rojo radial detrás de la línea (0 -> 0.25 -> 0.05 en 900ms).
 *  3) 0.7s — Tres plumas estilizadas (#3A3A3A) caen suavemente sin cubrir el título central.
 *  4) 1.1s — Nombre de la app letra por letra (serif gótico, 0.18em) + subrayado rojo (500ms).
 *  5) 1.6s — Gota de tinta hueso (4px) cae del centro (scaleY 1->6) y dispara anillo rojo de 140vmax (900ms).
 *  6) 2.0s — La app comienza a revelarse DEBAJO mientras el intro se desvanece (400ms, solapado 200ms).
 *  7) 2.4s — El componente se desmonta limpiamente liberando memoria y listeners.
 *
 * Saltable con toque o tecla (salta directamente al paso 6 sin corte brusco).
 */
@Composable
fun DaveSplashIntro(
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    isCreator: Boolean = false
) {
    val reducedMotion = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    var isSkipping by remember { mutableStateOf(false) }

    val lineProgress = remember { Animatable(0f) }
    val pulseAlpha = remember { Animatable(0f) }
    val feather0 = remember { Animatable(0f) }
    val feather1 = remember { Animatable(0f) }
    val feather2 = remember { Animatable(0f) }
    val appTitle = "DaVE PLAYER"
    val letterAlphas = remember { List(appTitle.length) { Animatable(0f) } }
    val underlineProgress = remember { Animatable(0f) }
    val dropProgress = remember { Animatable(0f) }
    val rippleProgress = remember { Animatable(0f) }
    val overlayAlpha = remember { Animatable(1f) }
    val glyphRainProgress = remember { Animatable(0f) }
    val creatorFlashAlpha = remember { Animatable(0f) }
    val creatorBurstProgress = remember { Animatable(0f) }
    val density = LocalDensity.current
    val glyphTextSizePx = remember(density) { with(density) { 11.sp.toPx() } }
    val glyphPaint = remember(glyphTextSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = glyphTextSizePx
            typeface = android.graphics.Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }
    }
    val creatorStampPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    fun finishGracefully() {
        if (isSkipping) return
        isSkipping = true
        CursedIntroSession.hasPlayed = true
        scope.launch {
            overlayAlpha.animateTo(0f, tween(if (reducedMotion) 180 else 400, easing = IntroEase))
            onFinish()
        }
    }

    LaunchedEffect(Unit) {
        if (CursedIntroSession.hasPlayed) {
            onFinish()
            return@LaunchedEffect
        }
        if (reducedMotion) {
            lineProgress.snapTo(1f)
            letterAlphas.forEach { it.snapTo(1f) }
            underlineProgress.snapTo(1f)
            delay(420L)
            finishGracefully()
            return@LaunchedEffect
        }

        // 1) 0.0s — Thin bone line draws left->right in 500ms with ink-bleed glow
        launch {
            lineProgress.animateTo(1f, tween(500, easing = InkBleedEase))
        }

        // 2) 0.4s — Heartbeat radial red pulse behind line (0 -> 0.25 -> 0.05 over 900ms)
        launch {
            delay(400L)
            pulseAlpha.animateTo(0.25f, tween(340, easing = FastOutSlowInEasing))
            pulseAlpha.animateTo(0.05f, tween(560, easing = IntroEase))
        }

        // 3) 0.7s — Three stylized dark-bone feathers (#3A3A3A) drift down (0/120/240ms)
        launch {
            delay(700L)
            launch { feather0.animateTo(1f, tween(1600, easing = FastOutSlowInEasing)) }
            launch { delay(120L); feather1.animateTo(1f, tween(1600, easing = FastOutSlowInEasing)) }
            launch { delay(240L); feather2.animateTo(1f, tween(1600, easing = FastOutSlowInEasing)) }
        }

        // 4) 1.1s — App name letter-by-letter (40ms stagger) + thin red underline (500ms)
        launch {
            delay(1100L)
            launch { underlineProgress.animateTo(1f, tween(500, easing = InkBleedEase)) }
            letterAlphas.forEachIndexed { idx, anim ->
                launch {
                    delay(idx * 40L)
                    anim.animateTo(1f, tween(320, easing = IntroEase))
                }
            }
        }

        // 5) 1.6s — Single bone ink drop falls & triggers screen-wide 1px crimson ring (140vmax)
        launch {
            delay(1600L)
            dropProgress.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
            rippleProgress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }

        // 5b) 1.5s — Faint edge glyph rain (alpha 0.08, 1.2s) during ink ripple; never covers center
        launch {
            delay(1500L)
            glyphRainProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(DeathNoteLogic.GLYPH_RAIN_MS.toInt(), easing = LinearEasing)
            )
        }

        // 5c) Creator: "Creador Oficial" flash + burst Shinigami (800ms) once UI reveal begins
        if (isCreator) {
            launch {
                delay(1950L)
                creatorBurstProgress.snapTo(0f)
                launch { creatorBurstProgress.animateTo(1f, tween(760, easing = LinearEasing)) }
                creatorFlashAlpha.animateTo(1f, tween(160, easing = FastOutSlowInEasing))
                delay(320L)
                creatorFlashAlpha.animateTo(0f, tween(320, easing = IntroEase))
            }
        }

        // 6) 2.0s — Reveal main UI beneath the ripple (fade out over 400ms, overlapped)
        delay(2000L)
        if (!isSkipping) {
            isSkipping = true
            CursedIntroSession.hasPlayed = true
            overlayAlpha.animateTo(0f, tween(400, easing = IntroEase))
            // El flash de creador (800ms) termina de desvanecerse sobre la UI ya revelada
            if (isCreator) delay(480L)
            onFinish()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onKeyEvent {
                finishGracefully()
                true
            }
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                finishGracefully()
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = overlayAlpha.value }
                .background(Color(0xFF000000)),
            contentAlignment = Alignment.Center
        ) {
        // Background effects: pulse, feathers, center line, drop, screen-wide ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f

            // Step 2: Heartbeat crimson radial glow behind center line
            if (pulseAlpha.value > 0.005f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CursedNotebookColors.Crimson.copy(alpha = pulseAlpha.value),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = w * 0.65f
                    ),
                    radius = w * 0.65f,
                    center = Offset(cx, cy)
                )
            }

            // Step 3: Three stylized feathers (#3A3A3A) keeping clear of center title
            drawDriftingFeather(
                progress = feather0.value,
                startX = w * 0.14f,
                height = h,
                baseAngle = -8f,
                scale = 1.0f
            )
            drawDriftingFeather(
                progress = feather1.value,
                startX = w * 0.85f,
                height = h,
                baseAngle = 4f,
                scale = 0.88f
            )
            drawDriftingFeather(
                progress = feather2.value,
                startX = w * 0.24f,
                height = h,
                baseAngle = -3f,
                scale = 0.72f
            )

            // Step 1: Thin horizontal bone line (2px) drawing left->right with ink-bleed edge
            val lineLen = w * 0.68f
            val lineLeft = cx - lineLen / 2f
            val lineY = cy + 28.dp.toPx()
            val lp = lineProgress.value
            if (lp > 0.01f) {
                clipRect(left = lineLeft, top = lineY - 8.dp.toPx(), right = lineLeft + lineLen * lp, bottom = lineY + 8.dp.toPx()) {
                    // Ink-bleed soft duplicate beneath
                    drawLine(
                        color = CursedNotebookColors.Bone.copy(alpha = 0.22f),
                        start = Offset(lineLeft, lineY),
                        end = Offset(lineLeft + lineLen, lineY),
                        strokeWidth = 6.dp.toPx()
                    )
                    drawLine(
                        color = CursedNotebookColors.Bone,
                        start = Offset(lineLeft, lineY),
                        end = Offset(lineLeft + lineLen, lineY),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }

            // Step 4: Thin red underline beneath title (left->right)
            val ul = underlineProgress.value
            if (ul > 0.01f) {
                val uLen = minOf(w * 0.56f, 240.dp.toPx())
                val uLeft = cx - uLen / 2f
                val uY = cy + 24.dp.toPx()
                drawLine(
                    color = CursedNotebookColors.Crimson,
                    start = Offset(uLeft, uY),
                    end = Offset(uLeft + uLen * ul, uY),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Square
                )
            }

            // Step 5: Falling bone ink drop (4px, stretches scaleY 1 -> 6)
            val dpProg = dropProgress.value
            if (dpProg in 0.01f..0.99f) {
                val dropStartY = cy + 24.dp.toPx()
                val dropY = dropStartY + (dpProg * 72.dp.toPx())
                val stretchY = 1f + sin(dpProg * Math.PI).toFloat() * 5f
                val dotSize = 4.dp.toPx()
                val dropAlpha = (1f - dpProg * 0.4f).coerceIn(0f, 1f)
                drawOval(
                    color = CursedNotebookColors.Bone.copy(alpha = dropAlpha),
                    topLeft = Offset(cx - dotSize / 2f, dropY - (dotSize * stretchY) / 2f),
                    size = Size(dotSize, dotSize * stretchY)
                )
            }

            // Step 5: Screen-wide 1px crimson ripple expanding to 140vmax
            val rp = rippleProgress.value
            if (rp in 0.01f..0.99f) {
                val maxV = max(w, h) * 1.4f
                drawCircle(
                    color = CursedNotebookColors.Crimson.copy(alpha = (1f - rp) * 0.85f),
                    radius = maxV * rp,
                    center = Offset(cx, cy + 96.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            // Step 5b: Faint edge glyph rain (alpha 0.08, 1.2s) strictly on left/right edges
            val gp = glyphRainProgress.value
            val rainAlpha = DeathNoteLogic.glyphRainAlpha(gp, reducedMotion)
            if (rainAlpha > 0.001f) {
                val glyphs = "0123456789ABCDEFΣΔΛΞΨΩ<>/\\|".toCharArray()
                val columns = 10
                val step = 22.dp.toPx()
                val baseScroll = gp * h * 3.2f
                glyphPaint.color = android.graphics.Color.argb(
                    (rainAlpha * 255f).toInt().coerceIn(0, 255),
                    230, 223, 211
                )
                glyphPaint.textSize = 11.dp.toPx()
                for (col in 0 until columns) {
                    val x = if (col < columns / 2) {
                        w * (0.04f + col * 0.028f)
                    } else {
                        w * (0.84f + (col - columns / 2) * 0.028f)
                    }
                    val offset = (baseScroll + col * 37.dp.toPx()) % step
                    var y = offset
                    var row = 0
                    while (y < h) {
                        val idx = ((col * 13 + row * 7 + (gp * 31).toInt()) % glyphs.size)
                        drawContext.canvas.nativeCanvas.drawText(glyphs[idx].toString(), x, y, glyphPaint)
                        y += step
                        row++
                    }
                }
            }
        }

        // Step 4: Gothic serif title letter-by-letter fade + translateY 8dp -> 0
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                appTitle.forEachIndexed { idx, ch ->
                    val a = letterAlphas[idx].value
                    Text(
                        text = ch.toString(),
                        fontFamily = CursedSerifFamily,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 4.5.sp,
                        color = CursedNotebookColors.Bone,
                        modifier = Modifier.graphicsLayer {
                            alpha = a
                            translationY = (1f - a) * 8.dp.toPx()
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(34.dp))
        }
        }

        // Post-reveal: "Creador Oficial" + burst Shinigami (800ms) then fade
        if (isCreator && creatorFlashAlpha.value > 0.01f) {
            val cf = creatorFlashAlpha.value
            val bp = creatorBurstProgress.value
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val cy = h / 2f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CursedNotebookColors.Crimson.copy(alpha = 0.26f * cf),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = w * 0.55f
                    ),
                    radius = w * 0.55f,
                    center = Offset(cx, cy)
                )
                val ts = minOf(w, h) * 0.50f
                creatorStampPaint.textSize = ts
                creatorStampPaint.color = CursedNotebookColors.Crimson.copy(alpha = 0.30f * cf).toArgb()
                drawContext.canvas.nativeCanvas.drawText("死", cx, cy + ts * 0.30f, creatorStampPaint)
                val ringR = CreatorCinematicsLogic.welcomeRingRadius(bp, minOf(w, h) * 0.44f)
                val ringA = CreatorCinematicsLogic.welcomeRingAlpha(bp) * cf
                if (ringA > 0.01f) {
                    drawCircle(
                        color = CursedNotebookColors.Crimson.copy(alpha = (0.65f * ringA).coerceIn(0f, 1f)),
                        radius = ringR,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.8.dp.toPx())
                    )
                    drawCircle(
                        color = CursedNotebookColors.Bone.copy(alpha = (0.35f * ringA).coerceIn(0f, 1f)),
                        radius = ringR * 1.12f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.dp.toPx())
                    )
                    for (i in 0 until 8) {
                        val a = Math.toRadians(i * 45.0 + bp * 120.0)
                        val r1 = ringR * 1.18f
                        val r2 = ringR * (if (i % 2 == 0) 1.30f else 1.24f)
                        drawLine(
                            color = CursedNotebookColors.Crimson.copy(alpha = (0.55f * ringA).coerceIn(0f, 1f)),
                            start = Offset(
                                cx + kotlin.math.cos(a).toFloat() * r1,
                                cy + kotlin.math.sin(a).toFloat() * r1
                            ),
                            end = Offset(
                                cx + kotlin.math.cos(a).toFloat() * r2,
                                cy + kotlin.math.sin(a).toFloat() * r2
                            ),
                            strokeWidth = 1.2.dp.toPx()
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        translationY = 44.dp.toPx() + (1f - creatorFlashAlpha.value) * 6.dp.toPx()
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = DeathNoteLogic.CREATOR_SPLASH_TEXT,
                    fontFamily = DeathNoteTitleFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.4.sp,
                    color = CursedNotebookColors.Bone.copy(alpha = creatorFlashAlpha.value)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "SYS://ACCESS // PROTOCOLO CREADOR",
                    fontFamily = DeathNoteTitleFamily,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                    color = CursedNotebookColors.Crimson.copy(alpha = creatorFlashAlpha.value)
                )
            }
        }
    }
}

private fun DrawScope.drawDriftingFeather(
    progress: Float,
    startX: Float,
    height: Float,
    baseAngle: Float,
    scale: Float
) {
    if (progress <= 0.01f || progress >= 0.99f) return
    val y = -40.dp.toPx() + progress * (height + 80.dp.toPx())
    val swayX = sin(progress * Math.PI * 2.0).toFloat() * 14.dp.toPx()
    val rot = baseAngle + sin(progress * Math.PI * 2.0).toFloat() * 6f
    val alpha = when {
        progress < 0.12f -> progress / 0.12f
        progress > 0.72f -> (1f - progress) / 0.28f
        else -> 1f
    }.coerceIn(0f, 1f) * 0.75f

    val featherH = 44.dp.toPx() * scale
    val featherW = 14.dp.toPx() * scale
    val color = Color(0xFF3A3A3A).copy(alpha = alpha)

    translate(left = startX + swayX, top = y) {
        rotate(degrees = rot, pivot = Offset.Zero) {
            val path = Path().apply {
                moveTo(0f, -featherH / 2f)
                cubicTo(featherW, -featherH * 0.15f, featherW * 0.7f, featherH * 0.28f, 0f, featherH / 2f)
                cubicTo(-featherW * 0.7f, featherH * 0.28f, -featherW, -featherH * 0.15f, 0f, -featherH / 2f)
                close()
            }
            drawPath(path, color = color)
            drawLine(
                color = CursedNotebookColors.Bone.copy(alpha = alpha * 0.45f),
                start = Offset(0f, -featherH * 0.55f),
                end = Offset(0f, featherH * 0.65f),
                strokeWidth = 0.8.dp.toPx()
            )
        }
    }
}
