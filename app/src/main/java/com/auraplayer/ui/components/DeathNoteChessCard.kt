package com.auraplayer.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.material3.Text
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.data.repository.ListeningHistoryItem
import com.auraplayer.ui.deathnote.ChessSide
import com.auraplayer.ui.deathnote.DeathNoteChess
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.deathnote.DeathNoteTitleFamily
import com.auraplayer.ui.deathnote.deathNoteCornerTicks
import com.auraplayer.ui.motion.MotionGate
import com.auraplayer.ui.motion.rememberInfiniteTransition
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion

/**
 * Partida Kira (blancas) vs L (negras) derivada del historial de escucha.
 * Minimalista, sin recursos con copyright y con animación de jaque mate gated
 * por MotionGate (sin pulso con reduced motion o en segundo plano).
 */
@Composable
fun DeathNoteChessCard(
    history: List<ListeningHistoryItem>,
    modifier: Modifier = Modifier,
    startExpanded: Boolean = false
) {
    val state = remember(history) { DeathNoteChess.derive(history) }
    var expanded by remember { mutableStateOf(startExpanded) }
    val reduced = rememberReducedMotion()
    val foreground = rememberIsAppInForeground()
    val pulseActive = state.isCheckmate &&
        MotionGate.isLoopActive(MotionGate.AMBIENT, reduced || !foreground)
    val transition = rememberInfiniteTransition(label = "chess_checkmate")
    val pulse by transition.animateFloat(
        initialValue = 0.70f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(520, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "chess_checkmate_alpha"
    )
    val checkmateAlpha = if (pulseActive) pulse else 1f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(com.auraplayer.ui.deathnote.ChamferShape(cut = 8.dp))
            .background(DeathNoteColors.Panel.copy(alpha = 0.96f))
            .border(
                1.dp,
                if (state.isCheckmate) DeathNoteColors.BloodRed.copy(alpha = 0.55f)
                else DeathNoteColors.PanelBorder,
                com.auraplayer.ui.deathnote.ChamferShape(cut = 8.dp)
            )
            .deathNoteCornerTicks(color = DeathNoteColors.Bone.copy(alpha = 0.32f), length = 5.dp)
            .clickable { expanded = !expanded }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "PARTIDA//KIRA VS L",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.3.sp,
                    color = DeathNoteColors.ColdTeal
                )
                Text(
                    text = state.statusText,
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (state.isCheckmate) DeathNoteColors.BloodRed else DeathNoteColors.Bone,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer { alpha = if (state.isCheckmate) checkmateAlpha else 1f }
                )
            }
            Text(
                text = if (expanded) "OCULTAR" else "TABLERO",
                fontFamily = DeathNoteHudFamily,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = DeathNoteColors.Muted
            )
        }

        if (state.isCheckmate) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = checkmateAlpha }
                    .background(DeathNoteColors.BloodRed.copy(alpha = 0.16f))
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "JAQUE MATE",
                    fontFamily = DeathNoteTitleFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.4.sp,
                    color = DeathNoteColors.BloodRed
                )
            }
        }

        if (state.notation.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                state.notation.forEach { line ->
                    Text(
                        text = line,
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.6.sp,
                        color = DeathNoteColors.Bone.copy(alpha = 0.9f)
                    )
                }
            }
        }

        if (expanded) {
            Spacer(modifier = Modifier.height(2.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .border(1.dp, DeathNoteColors.PanelBorder, com.auraplayer.ui.deathnote.ChamferShape(cut = 4.dp))
            ) {
                state.board.forEachIndexed { rowIndex, row ->
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        row.forEachIndexed { colIndex, piece ->
                            val isLight = (rowIndex + colIndex) % 2 == 0
                            val squareColor = if (isLight) DeathNoteColors.Bone.copy(alpha = 0.88f) else Color(0xFF1A1A1E)
                            val pieceColor = when {
                                piece == null -> Color.Transparent
                                piece.side == ChessSide.KIRA_WHITE -> if (isLight) DeathNoteColors.InkBlack else DeathNoteColors.HoloWhite
                                else -> if (isLight) DeathNoteColors.InkBlack else DeathNoteColors.ColdTeal
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .background(squareColor),
                                contentAlignment = Alignment.Center
                            ) {
                                if (piece != null) {
                                    Text(
                                        text = piece.glyph,
                                        fontSize = 15.sp,
                                        color = pieceColor,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
            state.lastTrack?.let { track ->
                Text(
                    text = "ÚLTIMA PISTA: ${track.title} — ${track.artist}",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    color = DeathNoteColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            state.lastTrack?.let { track ->
                Text(
                    text = "// ${track.title} — ${track.artist}",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 8.5.sp,
                    color = DeathNoteColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
