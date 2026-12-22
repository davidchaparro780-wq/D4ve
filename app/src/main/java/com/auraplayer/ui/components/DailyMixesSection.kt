package com.auraplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.FavoritesManager
import com.auraplayer.data.repository.PlaylistManager
import com.auraplayer.util.DailyMixesLogic
import com.auraplayer.util.MixHistoryStore
import kotlinx.coroutines.delay

/**
 * Carrusel "Para ti": 4 mezclas diarias deterministas con historial de uso.
 * Se coloca en la parte superior de la biblioteca (pestaña Canciones).
 */
@Composable
fun DailyMixesSection(
    songs: List<MediaModel>,
    favoritesManager: FavoritesManager,
    playlistManager: PlaylistManager,
    favoritesRevision: Int,
    themePrimary: Color,
    onPlayQueue: (List<MediaModel>, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (songs.isEmpty()) return
    val context = LocalContext.current
    var historyTick by remember { mutableIntStateOf(0) }
    // Clave del día: las mezclas se mantienen estables hasta medianoche y se renuevan solas.
    var currentDay by remember { mutableLongStateOf(DailyMixesLogic.epochDay(System.currentTimeMillis())) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            val today = DailyMixesLogic.epochDay(System.currentTimeMillis())
            if (today != currentDay) currentDay = today
        }
    }
    val daySeed = remember(currentDay) { currentDay * 86_400_000L }
    val mixes = remember(songs, favoritesRevision, daySeed) {
        DailyMixesLogic.generate(
            songs = songs,
            favoriteIds = favoritesManager.getFavoriteIds(),
            playCounts = playlistManager.getAllPlayCounts(),
            recentlyPlayedIds = playlistManager.getRecentlyPlayedIds(),
            seed = daySeed
        )
    }
    if (mixes.isEmpty()) return
    val byId = remember(songs) { songs.associateBy { it.id } }

    Column(modifier = modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = themePrimary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Para ti · Mezclas de hoy",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            Text(
                text = "Se renuevan cada día",
                fontSize = 10.sp,
                color = Color(0xFF94A3B8)
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(mixes, key = { it.id }) { mix ->
                val mixSongs = remember(mix.songIds, songs) { mix.songIds.mapNotNull { byId[it] } }
                val coverUri = mixSongs.firstOrNull()?.artworkUri
                val playCount = remember(mix.id, historyTick) { MixHistoryStore.playCount(context, mix.id) }
                Box(
                    modifier = Modifier
                        .width(212.dp)
                        .height(112.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, themePrimary.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                        .clickable(enabled = mixSongs.isNotEmpty()) {
                            MixHistoryStore.recordPlayed(context, mix.id)
                            historyTick++
                            onPlayQueue(mixSongs, false)
                        }
                        .semantics {
                            contentDescription = "${mix.title}. ${mix.subtitle}. ${mixSongs.size} canciones. Toca para reproducir."
                        }
                ) {
                    if (coverUri != null) {
                        AsyncImage(
                            model = coverUri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xF00A0E18),
                                        Color(0xC8101728),
                                        themePrimary.copy(alpha = 0.42f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = mix.title,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = mix.subtitle,
                                color = Color(0xFFCBD5E1),
                                fontSize = 10.5.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = buildString {
                                    append("${mixSongs.size} canciones")
                                    if (playCount > 0) append(" · $playCount veces")
                                },
                                color = Color(0xFFE2E8F0),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(themePrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
