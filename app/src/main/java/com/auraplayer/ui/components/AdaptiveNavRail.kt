package com.auraplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.ui.theme.CursedCondensedFamily
import com.auraplayer.ui.theme.CursedCutShape
import com.auraplayer.ui.theme.CursedNotebookColors

private data class RailDestination(val tab: Int, val label: String, val icon: ImageVector)

private val railDestinations = listOf(
    RailDestination(0, "BIBLIOTECA", Icons.Default.MusicNote),
    RailDestination(1, "EXPLORAR", Icons.Default.Explore),
    RailDestination(2, "VIDEOS", Icons.Default.VideoLibrary),
    RailDestination(3, "ECUALIZADOR", Icons.Default.Equalizer)
)

/**
 * Navegación lateral para tablets, plegables y landscape ancho (>= 700dp).
 * Mantiene el lenguaje visual Cursed Notebook y respeta el modo restringido.
 */
@Composable
fun AdaptiveNavRail(
    selectedTab: Int,
    restricted: Boolean,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onOpenGlobalSearch: () -> Unit = {}
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(CursedNotebookColors.Void)
            .border(
                width = 1.dp,
                color = CursedNotebookColors.InkStroke,
                shape = RoundedCornerShape(0.dp)
            )
    ) {
        NavigationRail(
            containerColor = CursedNotebookColors.Panel,
            contentColor = CursedNotebookColors.Bone,
            modifier = Modifier.clip(CursedCutShape).border(0.5.dp, CursedNotebookColors.InkStroke, CursedCutShape)
        ) {
            Box(modifier = Modifier.weight(0.6f))
            NavigationRailItem(
                selected = false,
                enabled = !restricted,
                onClick = onOpenGlobalSearch,
                icon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = if (restricted) "Búsqueda global (no disponible en modo restringido)" else "Búsqueda global",
                        modifier = Modifier
                    )
                },
                label = {
                    Text(
                        text = "BUSCAR",
                        fontFamily = CursedCondensedFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 9.sp,
                        letterSpacing = 0.6.sp
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    unselectedIconColor = CursedNotebookColors.Bone,
                    unselectedTextColor = CursedNotebookColors.Bone
                )
            )
            railDestinations.forEach { dest ->
                val allowed = com.auraplayer.util.AppLockLogic.isTabAllowed(dest.tab, restricted)
                NavigationRailItem(
                    selected = selectedTab == dest.tab,
                    enabled = allowed,
                    onClick = { onSelectTab(dest.tab) },
                    icon = {
                        Icon(
                            imageVector = dest.icon,
                            contentDescription = if (allowed) dest.label else "${dest.label} (no disponible en modo restringido)",
                            modifier = Modifier
                        )
                    },
                    label = {
                        Text(
                            text = dest.label,
                            fontFamily = CursedCondensedFamily,
                            fontWeight = if (selectedTab == dest.tab) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 9.sp,
                            letterSpacing = 0.6.sp
                        )
                    },
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = CursedNotebookColors.Crimson,
                        selectedTextColor = CursedNotebookColors.Bone,
                        unselectedIconColor = CursedNotebookColors.Ash,
                        unselectedTextColor = CursedNotebookColors.Ash,
                        indicatorColor = CursedNotebookColors.Crimson.copy(alpha = 0.16f)
                    )
                )
            }
            Box(modifier = Modifier.weight(1f))
        }
    }
}
