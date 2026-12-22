package com.auraplayer.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.R
import com.auraplayer.data.model.MediaModel
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.deathnote.DeathNoteHubLogic
import com.auraplayer.ui.deathnote.deathNoteCornerTicks
import com.auraplayer.ui.deathnote.deathNoteGlitchPress

@Immutable
data class HubToolItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val category: String,
    val isActive: Boolean = false,
    val onClick: () -> Unit
)

/** Fondo HUD estático (rejilla tenue), sin bucles ni animaciones. */
internal fun Modifier.hubBackdrop(): Modifier = drawBehind {
    val spacing = 44.dp.toPx()
    val lineColor = DeathNoteColors.Bone.copy(alpha = 0.022f)
    var x = spacing
    while (x < size.width) {
        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), 1f)
        x += spacing
    }
    var y = spacing
    while (y < size.height) {
        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), 1f)
        y += spacing
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HubQuickToolChip(
    tool: HubToolItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null
) {
    val shape = ChamferShape(6.dp)
    val active = tool.isActive
    val activeLabel = stringResource(R.string.hub_a11y_active)
    val iconTint = if (active) DeathNoteColors.Highlight else DeathNoteColors.ColdTeal
    val borderColor = if (active) {
        DeathNoteColors.BloodRed.copy(alpha = 0.7f)
    } else {
        DeathNoteColors.PanelBorder
    }
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(DeathNoteColors.Panel)
            .border(1.dp, borderColor, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics {
                role = Role.Button
                if (active) stateDescription = activeLabel
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = tool.icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = tool.title,
            fontFamily = DeathNoteBodyFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = DeathNoteColors.HoloWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HubToolCard(
    tool: HubToolItem,
    isPinned: Boolean = false,
    onItemClick: () -> Unit,
    onItemLongClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val shape = ChamferShape(8.dp)
    val borderColor = when {
        tool.isActive -> DeathNoteColors.BloodRed.copy(alpha = 0.82f)
        isPinned -> DeathNoteColors.ColdTeal.copy(alpha = 0.55f)
        else -> DeathNoteColors.PanelBorder
    }
    val backgroundColor = if (tool.isActive) {
        DeathNoteColors.BloodRed.copy(alpha = 0.09f)
    } else {
        DeathNoteColors.Panel
    }
    val iconTint = when {
        tool.isActive -> DeathNoteColors.Highlight
        isPinned -> DeathNoteColors.ColdTeal
        else -> DeathNoteColors.HoloWhite
    }
    val cardDescription = stringResource(R.string.hub_a11y_tool, tool.title, tool.subtitle)
    val activeLabel = stringResource(R.string.hub_a11y_active)
    val pinnedLabel = stringResource(R.string.hub_a11y_pinned)
    val stateText = listOfNotNull(
        activeLabel.takeIf { tool.isActive },
        pinnedLabel.takeIf { isPinned }
    ).joinToString(" // ")
    Box(
        modifier = modifier
            .heightIn(min = 112.dp)
            .clip(shape)
            .background(backgroundColor)
            .border(1.dp, borderColor, shape)
            .deathNoteCornerTicks(
                color = if (tool.isActive) {
                    DeathNoteColors.BloodRed.copy(alpha = 0.7f)
                } else {
                    DeathNoteColors.Bone.copy(alpha = 0.22f)
                },
                length = 5.dp
            )
            .combinedClickable(
                onClick = onItemClick,
                onLongClick = onItemLongClick
            )
            .semantics {
                contentDescription = cardDescription
                stateDescription = stateText
                role = Role.Button
            }
            .padding(10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val tileShape = ChamferShape(6.dp)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(tileShape)
                        .background(DeathNoteColors.PanelElevated)
                        .border(
                            1.dp,
                            if (tool.isActive) {
                                DeathNoteColors.BloodRed.copy(alpha = 0.55f)
                            } else {
                                DeathNoteColors.PanelBorderSoft
                            },
                            tileShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = tool.icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DeathNoteHubLogic.pinBadge(isPinned)?.let { badge ->
                        HubBadge(text = badge, color = DeathNoteColors.ColdTeal)
                    }
                    DeathNoteHubLogic.activeBadge(tool.isActive)?.let { badge ->
                        HubBadge(text = badge, color = DeathNoteColors.Highlight)
                    }
                }
            }

            Column {
                Text(
                    text = tool.title,
                    fontFamily = DeathNoteBodyFamily,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = DeathNoteColors.HoloWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tool.subtitle,
                    fontFamily = DeathNoteBodyFamily,
                    fontSize = 10.5.sp,
                    color = DeathNoteColors.Bone.copy(alpha = 0.86f),
                    lineHeight = 13.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun HubBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val shape = ChamferShape(3.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.7f), shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = DeathNoteHudFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.7.sp,
            color = color,
            maxLines = 1
        )
    }
}

@Composable
internal fun DailyArcaneCard(
    song: MediaModel,
    label: String,
    subtitle: String,
    rune: String,
    reducedMotion: Boolean,
    playDescription: String,
    onPlay: () -> Unit
) {
    val shape = ChamferShape(
        cut = 10.dp,
        cutTopStart = true,
        cutTopEnd = false,
        cutBottomEnd = true,
        cutBottomStart = false
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .deathNoteGlitchPress(enabled = !reducedMotion)
            .clip(shape)
            .background(DeathNoteColors.Panel)
            .border(
                1.dp,
                DeathNoteColors.BloodRed.copy(alpha = if (reducedMotion) 0.55f else 0.68f),
                shape
            )
            .deathNoteCornerTicks(
                color = DeathNoteColors.ColdTeal.copy(alpha = 0.55f),
                length = 7.dp
            )
            .clickable(onClick = onPlay)
            .semantics {
                contentDescription = playDescription
                role = Role.Button
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val runeShape = ChamferShape(8.dp)
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(runeShape)
                .background(DeathNoteColors.PanelElevated)
                .border(1.dp, DeathNoteColors.ColdTeal.copy(alpha = 0.45f), runeShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = rune,
                fontFamily = DeathNoteHudFamily,
                color = DeathNoteColors.Highlight,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontFamily = DeathNoteHudFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.15.sp,
                color = DeathNoteColors.Highlight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = song.title,
                fontFamily = DeathNoteBodyFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = DeathNoteColors.HoloWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontFamily = DeathNoteBodyFamily,
                fontSize = 11.5.sp,
                color = DeathNoteColors.Bone.copy(alpha = 0.86f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))
        val playShape = ChamferShape(8.dp)
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(playShape)
                .background(DeathNoteColors.BloodRed.copy(alpha = 0.12f))
                .border(1.5.dp, DeathNoteColors.BloodRed, playShape)
                .deathNoteCornerTicks(
                    color = DeathNoteColors.Bone.copy(alpha = 0.45f),
                    length = 4.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = DeathNoteColors.Highlight,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
internal fun HubSectionLabel(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(11.dp)
                .background(accent)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            fontFamily = DeathNoteHudFamily,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = DeathNoteColors.Highlight,
            letterSpacing = 0.85.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
