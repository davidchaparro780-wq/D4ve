@file:Suppress("FunctionName")

package com.auraplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.data.model.MediaModel
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.RyukAppleIcon

/**
 * Segundo panel para tablet/plegable: muestra la reproducción actual junto a la
 * biblioteca sin tapar la lista. Se oculta en pantallas estrechas.
 */
private val WidePaneGradientTop = Color(0xFF0E1424)
private val WidePaneGradientBottom = Color(0xFF070A12)
private val WidePaneArtworkPlaceholder = Color(0xFF1B2438)

@Suppress("LongMethod")
@Composable
fun WideNowPlayingPane(
    currentMedia: MediaModel?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    isFavorite: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .width(320.dp)
                .fillMaxHeight()
                .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(WidePaneGradientTop, WidePaneGradientBottom),
                    ),
                )
                .border(1.dp, DeathNoteColors.PanelBorder, RoundedCornerShape(18.dp))
                .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "// AHORA SUENA",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = DeathNoteColors.ColdTeal,
                modifier = Modifier.semantics { heading() },
            )
            IconButton(onClick = onOpenQueue, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = "Abrir cola de reproducción",
                    tint = DeathNoteColors.Bone,
                )
            }
        }

        if (currentMedia == null) {
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = DeathNoteColors.Muted,
                        modifier = Modifier.size(42.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Nada en reproducción",
                        color = DeathNoteColors.Bone,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                    )
                    Text(
                        text = "Elige una canción de la biblioteca",
                        color = DeathNoteColors.Muted,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            return@Column
        }

        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(WidePaneArtworkPlaceholder),
            contentAlignment = Alignment.Center,
        ) {
            if (currentMedia.artworkUri != null) {
                coil.compose.AsyncImage(
                    model = currentMedia.artworkUri,
                    contentDescription = "Carátula de ${currentMedia.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = currentMedia.title,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = DeathNoteColors.Bone,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text =
                listOf(currentMedia.artist, currentMedia.album)
                    .filter { it.isNotBlank() }
                    .joinToString(" • "),
            fontSize = 13.sp,
            color = DeathNoteColors.Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(14.dp))

        val safeDuration = durationMs.coerceAtLeast(0L)
        val progress =
            if (safeDuration > 0L) {
                (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.12f)),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(progress)
                        .height(4.dp)
                        .background(DeathNoteColors.ColdTeal),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = com.auraplayer.ui.screens.PlayerFormatTime(positionMs),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = DeathNoteColors.Muted,
            )
            Text(
                text = if (safeDuration > 0L) com.auraplayer.ui.screens.PlayerFormatTime(safeDuration) else "--:--",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = DeathNoteColors.Muted,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(48.dp)) {
                RyukAppleIcon(
                    isFavorite = isFavorite,
                    size = 22.dp,
                    activeColor = DeathNoteColors.BloodRed,
                    inactiveColor = DeathNoteColors.Muted,
                )
            }
            IconButton(onClick = onPrevious, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Default.SkipPrevious,
                    contentDescription = "Canción anterior",
                    tint = DeathNoteColors.Bone,
                )
            }
            IconButton(
                onClick = onPlayPause,
                modifier =
                    Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(30.dp))
                        .background(DeathNoteColors.BloodRed.copy(alpha = 0.2f))
                        .border(1.dp, DeathNoteColors.BloodRed.copy(alpha = 0.55f), RoundedCornerShape(30.dp))
                        .semantics {
                            contentDescription = if (isPlaying) "Pausar" else "Reproducir"
                        },
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = DeathNoteColors.Bone,
                    modifier = Modifier.size(30.dp),
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = "Siguiente canción",
                    tint = DeathNoteColors.Bone,
                )
            }
            Spacer(modifier = Modifier.size(48.dp))
        }

        Spacer(modifier = Modifier.weight(1f))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(DeathNoteColors.ColdTeal.copy(alpha = 0.16f))
                    .border(1.dp, DeathNoteColors.ColdTeal.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenPlayer)
                    .semantics { contentDescription = "Abrir reproductor a pantalla completa" },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "ABRIR REPRODUCTOR",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = DeathNoteColors.ColdTeal,
            )
        }
    }
}
