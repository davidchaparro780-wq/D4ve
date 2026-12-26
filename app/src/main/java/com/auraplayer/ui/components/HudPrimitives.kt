package com.auraplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.deathnote.DeathNoteTitleFamily
import com.auraplayer.ui.theme.LocalHighContrast
import com.auraplayer.ui.theme.LocalLimitedHudAccent
import com.auraplayer.ui.theme.LocalReduceTransparency
import com.auraplayer.ui.deathnote.deathNoteChamferPanel
import com.auraplayer.ui.deathnote.deathNoteCornerTicks

/**
 * Primitivas HUD Death Note compartidas por toda la app:
 * cabecera, panel chamferado, chip, botón de acción y estado vacío.
 * Todas mantienen bordes de 1 dp, esquinas recortadas, superficies oscuras,
 * resalte ámbar, texto mínimo de 12 sp y objetivos táctiles de al menos 48 dp.
 */
@Composable
fun HudScreenHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    accent: Color = DeathNoteColors.ColdTeal,
    titleColor: Color = DeathNoteColors.Bone,
    titleFontFamily: FontFamily = DeathNoteTitleFamily,
    subtitleFontFamily: FontFamily = DeathNoteHudFamily,
    titleLetterSpacing: TextUnit = 1.4.sp,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .semantics { heading() }
        ) {
            Text(
                text = title,
                fontFamily = titleFontFamily,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = titleLetterSpacing,
                color = titleColor
            )
            Spacer(modifier = Modifier.heightIn(min = 2.dp))
            Text(
                text = subtitle,
                fontFamily = subtitleFontFamily,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                color = accent
            )
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun HudPanel(
    modifier: Modifier = Modifier,
    background: Color = DeathNoteColors.Panel.copy(alpha = 0.96f),
    borderColor: Color = DeathNoteColors.PanelBorder,
    cut: Dp = 9.dp,
    hardShadow: Dp = 3.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val reduceTransparency = LocalReduceTransparency.current
    val highContrast = LocalHighContrast.current
    val resolvedBackground = if (reduceTransparency) background.copy(alpha = 1f) else background
    val resolvedBorder = if (highContrast) DeathNoteColors.HoloWhite.copy(alpha = 0.75f) else borderColor
    val tickColor = resolvedBorder.copy(alpha = if (highContrast) 0.95f else 0.55f)
    Column(
        modifier = modifier
            .deathNoteChamferPanel(
                cut = cut,
                background = resolvedBackground,
                borderColor = resolvedBorder,
                hardShadow = hardShadow
            )
            .deathNoteCornerTicks(color = tickColor, length = 5.dp)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun HudChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = DeathNoteColors.Highlight,
    icon: ImageVector? = null,
    contentDescription: String? = null
) {
    val shape = ChamferShape(6.dp)
    val limitedAccent = LocalLimitedHudAccent.current
    val stateText = if (selected) "Seleccionado" else "No seleccionado"
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.20f) else DeathNoteColors.PanelElevated)
            .border(1.dp, if (selected) accent else DeathNoteColors.PanelBorder, shape)
            .deathNoteCornerTicks(
                color = if (selected) accent.copy(alpha = 0.75f) else DeathNoteColors.Bone.copy(alpha = 0.20f),
                length = 4.dp
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                stateDescription = stateText
                if (!contentDescription.isNullOrBlank()) {
                    this.contentDescription = contentDescription
                }
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    selected -> accent
                    limitedAccent -> DeathNoteColors.HoloWhite.copy(alpha = 0.75f)
                    else -> DeathNoteColors.Highlight
                },
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label.uppercase(),
            fontFamily = DeathNoteBodyFamily,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) accent else DeathNoteColors.HoloWhite,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun HudActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = DeathNoteColors.Highlight,
    filled: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val shape = ChamferShape(8.dp)
    val limitedAccent = LocalLimitedHudAccent.current
    val resolvedAccent = if (limitedAccent && !filled) DeathNoteColors.Bone.copy(alpha = 0.55f) else accent
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (filled) accent.copy(alpha = 0.22f) else DeathNoteColors.PanelElevated)
            .border(1.dp, resolvedAccent.copy(alpha = if (enabled) 0.80f else 0.35f), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                if (!enabled) disabled()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) resolvedAccent else DeathNoteColors.Muted,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = label.uppercase(),
            fontFamily = DeathNoteHudFamily,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = if (enabled) DeathNoteColors.HoloWhite else DeathNoteColors.Muted,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun HudEmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color = DeathNoteColors.ColdTeal,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                heading()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (icon != null) {
            val shape = ChamferShape(10.dp)
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(shape)
                    .background(DeathNoteColors.Panel)
                    .border(1.dp, accent.copy(alpha = 0.55f), shape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Text(
            text = title,
            fontFamily = DeathNoteTitleFamily,
            fontSize = 16.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.Bold,
            color = DeathNoteColors.Bone,
            textAlign = TextAlign.Center
        )
        Text(
            text = message,
            fontFamily = DeathNoteBodyFamily,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = DeathNoteColors.Muted,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            HudActionButton(
                label = actionLabel,
                onClick = onAction,
                accent = accent,
                filled = true
            )
        }
        if (secondaryLabel != null && onSecondaryAction != null) {
            HudActionButton(
                label = secondaryLabel,
                onClick = onSecondaryAction,
                accent = accent,
                filled = false
            )
        }
    }
}

@Composable
fun HudNotice(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color = DeathNoteColors.Highlight,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .deathNoteChamferPanel(
                cut = 9.dp,
                background = DeathNoteColors.Panel.copy(alpha = 0.96f),
                borderColor = accent.copy(alpha = 0.80f),
                hardShadow = 3.dp
            )
            .deathNoteCornerTicks(color = accent.copy(alpha = 0.55f), length = 5.dp)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                heading()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                val shape = ChamferShape(8.dp)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(shape)
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.dp, accent.copy(alpha = 0.55f), shape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = title,
                fontFamily = DeathNoteHudFamily,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = accent,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = message,
            fontFamily = DeathNoteBodyFamily,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = DeathNoteColors.Bone
        )
        if (actionLabel != null && onAction != null) {
            HudActionButton(
                label = actionLabel,
                onClick = onAction,
                accent = accent,
                filled = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (secondaryLabel != null && onSecondaryAction != null) {
            HudActionButton(
                label = secondaryLabel,
                onClick = onSecondaryAction,
                accent = accent,
                filled = false,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
