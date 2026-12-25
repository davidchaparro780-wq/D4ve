package com.auraplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.ui.deathnote.deathNotePanelEntrance
import java.util.Locale

@Composable
internal fun PlayerDetailRow(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(text = value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun PlayerFxPresetButton(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .shadow(
                elevation = if (isSelected) 5.dp else 2.5.dp,
                shape = RoundedCornerShape(12.dp),
                spotColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else Color.Black
            )
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.verticalGradient(
                    if (isSelected) listOf(Color(0xFF263350), Color(0xFF131A2A))
                    else listOf(Color(0xFF1B2236), Color(0xFF0F1524))
                )
            )
            .clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

internal fun PlayerFormatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}


@Composable
internal fun DeathNotePlayerControlCluster(
    metadata: com.auraplayer.data.model.TrackMetadata?,
    fallbackSource: String,
    fallbackBitrate: Int,
    isPlaying: Boolean,
    lMode: Boolean,
    shinigamiEyesEnabled: Boolean,
    isCreator: Boolean,
    sourceCooldownMs: Long = 0L,
    sourceBlocked: Boolean = false,
    onToggleShinigamiEyes: () -> Unit,
    onToggleLMode: () -> Unit
) {
    com.auraplayer.ui.deathnote.DeathNoteHudRow(
        metadata = metadata,
        fallbackSource = fallbackSource,
        fallbackBitrate = fallbackBitrate,
        isPlaying = isPlaying,
        lMode = lMode,
        sourceCooldownMs = sourceCooldownMs,
        sourceBlocked = sourceBlocked,
        modifier = Modifier.deathNotePanelEntrance()
    )
    Spacer(modifier = Modifier.height(5.dp))
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        com.auraplayer.ui.deathnote.ShinigamiEyesToggle(
            enabled = shinigamiEyesEnabled,
            lMode = lMode,
            onToggle = onToggleShinigamiEyes
        )
        Spacer(modifier = Modifier.width(6.dp))
        com.auraplayer.ui.deathnote.DeathNoteChamferButton(
            onClick = onToggleLMode,
            lMode = lMode,
            active = lMode,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 9.dp, vertical = 5.dp)
        ) {
            Text(
                text = "L MODE",
                fontFamily = com.auraplayer.ui.deathnote.DeathNoteHudFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 0.9.sp,
                color = if (lMode) com.auraplayer.ui.deathnote.DeathNoteColors.ColdTeal else com.auraplayer.ui.deathnote.DeathNoteColors.Bone
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = if (lMode) "ON" else "OFF",
                fontFamily = com.auraplayer.ui.deathnote.DeathNoteHudFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = if (lMode) com.auraplayer.ui.deathnote.DeathNoteColors.ColdTeal else com.auraplayer.ui.deathnote.DeathNoteColors.Muted
            )
        }
    }
    if (shinigamiEyesEnabled) {
        Spacer(modifier = Modifier.height(5.dp))
        com.auraplayer.ui.deathnote.DeathNoteMetadataPanel(
            metadata = metadata,
            enabled = true,
            lMode = lMode
        )
    }
    if (isCreator) {
        Spacer(modifier = Modifier.height(5.dp))
        com.auraplayer.ui.deathnote.DeathNoteCreatorBadge(isCreator = true, lMode = lMode)
    }
}
