@file:Suppress("FunctionName")

package com.auraplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.auraplayer.ui.components.HudChip
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.util.LibrarySearchGroups

private const val SEARCH_BACK_ROTATION = 180f

/** Fila de sugerencias de búsqueda (artistas, álbumes y playlists). */
@Composable
fun SearchSuggestionsRow(
    suggestions: List<String>,
    query: String,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "search_suggestions_label") {
            Text(
                text = "SUGERENCIAS",
                fontFamily = DeathNoteHudFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = DeathNoteColors.Muted,
            )
        }
        items(suggestions, key = { "suggestion_$it" }) { suggestion ->
            HudChip(
                label = suggestion,
                selected = query.equals(suggestion, ignoreCase = true),
                onClick = { onPick(suggestion) },
                accent = DeathNoteColors.Highlight,
                contentDescription = "Sugerencia $suggestion",
            )
        }
    }
}

/** Resultados agrupados por categoría dentro del LazyColumn de canciones. */
@Suppress("LongMethod")
fun LazyListScope.groupedSearchResultsSection(
    searchResults: LibrarySearchGroups.Results,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
) {
    if (searchResults.albums.isNotEmpty()) {
        item(key = "search_group_albums_header") {
            SearchGroupHeader(
                title = "ÁLBUMES",
                count = searchResults.albums.size,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
            )
        }
        items(
            items = searchResults.albums,
            key = { "search_album_${it.name}" },
            contentType = { "search_album" },
        ) { album ->
            SearchAlbumRow(album = album, onClick = { onOpenAlbum(album.name) })
        }
    }
    if (searchResults.artists.isNotEmpty()) {
        item(key = "search_group_artists_header") {
            SearchGroupHeader(
                title = "ARTISTAS",
                count = searchResults.artists.size,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
            )
        }
        items(
            items = searchResults.artists,
            key = { "search_artist_${it.name}" },
            contentType = { "search_artist" },
        ) { artist ->
            SearchSimpleRow(
                icon = Icons.Default.Person,
                title = artist.name,
                subtitle = if (artist.trackCount == 1) "1 canción" else "${artist.trackCount} canciones",
                contentDescription = "Abrir artista ${artist.name}",
                onClick = { onOpenArtist(artist.name) },
            )
        }
    }
    if (searchResults.playlists.isNotEmpty()) {
        item(key = "search_group_playlists_header") {
            SearchGroupHeader(
                title = "PLAYLISTS",
                count = searchResults.playlists.size,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
            )
        }
        items(
            items = searchResults.playlists,
            key = { "search_playlist_${it.id}" },
            contentType = { "search_playlist" },
        ) { playlist ->
            SearchSimpleRow(
                icon = Icons.AutoMirrored.Filled.QueueMusic,
                title = playlist.name,
                subtitle = if (playlist.trackCount == 1) "1 pista" else "${playlist.trackCount} pistas",
                contentDescription = "Abrir playlist ${playlist.name}",
                onClick = { onOpenPlaylist(playlist.id) },
            )
        }
    }
}

@Composable
internal fun SearchGroupHeader(
    title: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "// $title",
            fontFamily = DeathNoteHudFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
            color = DeathNoteColors.BloodRed,
        )
        Text(
            text = count.toString(),
            fontFamily = DeathNoteHudFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = DeathNoteColors.Muted,
        )
    }
}

@Suppress("LongMethod")
@Composable
private fun SearchAlbumRow(
    album: LibrarySearchGroups.AlbumResult,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .semantics { contentDescription = "Abrir álbum ${album.name}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(44.dp)
                    .clip(ChamferShape(8.dp))
                    .background(DeathNoteColors.PanelElevated),
            contentAlignment = Alignment.Center,
        ) {
            if (album.artworkUri != null) {
                AsyncImage(
                    model = album.artworkUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Album,
                    contentDescription = null,
                    tint = DeathNoteColors.Highlight,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = album.name,
                fontFamily = DeathNoteBodyFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = DeathNoteColors.Bone,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text =
                    listOf(album.artist, if (album.trackCount == 1) "1 pista" else "${album.trackCount} pistas")
                        .filter { it.isNotBlank() }
                        .joinToString(" • "),
                fontFamily = DeathNoteBodyFamily,
                fontSize = 12.sp,
                color = DeathNoteColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = null,
            tint = DeathNoteColors.Muted,
            modifier =
                Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = SEARCH_BACK_ROTATION },
        )
    }
}

@Composable
private fun SearchSimpleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .semantics { this.contentDescription = contentDescription },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(44.dp)
                    .clip(ChamferShape(8.dp))
                    .background(DeathNoteColors.PanelElevated),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = DeathNoteColors.Highlight,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = DeathNoteBodyFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = DeathNoteColors.Bone,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontFamily = DeathNoteBodyFamily,
                fontSize = 12.sp,
                color = DeathNoteColors.Muted,
                maxLines = 1,
            )
        }
    }
}
