package com.auraplayer.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.data.preferences.HubPreferencesStore
import com.auraplayer.R
import com.auraplayer.audio.AuraHaptic
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.deathnote.DeathNoteHubLogic
import com.auraplayer.ui.deathnote.deathNoteCornerTicks
import com.auraplayer.ui.deathnote.deathNoteGlitchPress
import com.auraplayer.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaveMagicHubSheet(
    onDismiss: () -> Unit,
    // Social / Downloaders
    onOpenTikTok: () -> Unit,
    onOpenInstagram: () -> Unit,
    onOpenFacebook: () -> Unit,
    onOpenWhatsAppStatus: () -> Unit,
    onOpenVideoExtractor: () -> Unit,
    // Audio Lab
    onOpenStemMixer: () -> Unit,
    onOpenViralStudio: () -> Unit,
    onOpenZap: () -> Unit,
    onOpenBinaural: () -> Unit,
    onOpenRelaxAmbience: () -> Unit,
    onOpenHeadphones: () -> Unit,
    onOpenBpmWorkout: () -> Unit = {},
    // Fiesta & Juegos
    onOpenPartyLink: () -> Unit,
    onOpenKaraoke: () -> Unit,
    onOpenQuiz: () -> Unit,
    onOpenRoulette: () -> Unit,
    onOpenTournament: () -> Unit,
    onOpenMoodWheel: () -> Unit = {},
    isFlashlightActive: Boolean,
    onToggleFlashlight: () -> Unit,
    isVirtualDjActive: Boolean,
    onToggleVirtualDj: () -> Unit,
    onOpenJukebox: () -> Unit,
    onOpenOracle: () -> Unit,
    // Utilidades
    onOpenRadar: () -> Unit,
    onOpenInsights: () -> Unit = {},
    onOpenTimeCapsule: () -> Unit = {},
    onOpenAlarm: () -> Unit = {},
    onOpenBatchCovers: () -> Unit,
    onOpenDiagnostic: () -> Unit,
    isWifiServerRunning: Boolean,
    onToggleWifiServer: () -> Unit,
    onOpenStoryMaker: () -> Unit,
    onOpenFolderShield: () -> Unit,
    isBubbleActive: Boolean = false,
    onToggleBubble: () -> Unit = {},
    isAirGesturesActive: Boolean = false,
    onToggleAirGestures: () -> Unit = {},
    isShakeActive: Boolean = false,
    onToggleShake: () -> Unit = {},
    isSleepSensorActive: Boolean = false,
    onToggleSleepSensor: () -> Unit = {},
    isFlipToPauseActive: Boolean = false,
    onToggleFlipToPause: () -> Unit = {},
    onOpenThemes: () -> Unit,
    onOpenOledSaver: () -> Unit,
    dailySong: com.auraplayer.data.model.MediaModel? = null,
    onPlayDailySong: (com.auraplayer.data.model.MediaModel) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val view = LocalView.current
    val context = LocalContext.current
    val hubStore = remember(context) { HubPreferencesStore(context) }
    val scope = rememberCoroutineScope()

    var pinnedToolIds by remember { mutableStateOf(DeathNoteHubLogic.DEFAULT_PINNED_IDS) }
    var selectedCategoryIndex by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var recentToolIds by remember { mutableStateOf(emptyList<String>()) }

    // La fuente de verdad es DataStore (con migración desde dave_hub_prefs).
    LaunchedEffect(hubStore) {
        hubStore.preferences.collect { prefs ->
            pinnedToolIds = prefs.pinnedOrder
            recentToolIds = prefs.recentIds
            selectedCategoryIndex = prefs.lastCategory
        }
    }

    fun togglePin(tool: HubToolItem) {
        val next = DeathNoteHubLogic.togglePinned(pinnedToolIds, tool.id)
        pinnedToolIds = next
        scope.launch { hubStore.setPinnedOrder(next) }
        val msg = if (next.contains(tool.id)) {
            context.getString(R.string.hub_pin_added, tool.title)
        } else {
            context.getString(R.string.hub_pin_removed, tool.title)
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun reorderPin(tool: HubToolItem) {
        val next = DeathNoteHubLogic.rotatePinned(pinnedToolIds, tool.id)
        if (next == pinnedToolIds) return
        pinnedToolIds = next
        scope.launch { hubStore.setPinnedOrder(next) }
        Toast.makeText(context, context.getString(R.string.hub_pin_moved, tool.title), Toast.LENGTH_SHORT).show()
    }

    fun selectCategory(index: Int) {
        selectedCategoryIndex = index
        scope.launch { hubStore.setLastCategory(index) }
    }

    fun clearFilters() {
        searchQuery = ""
        selectCategory(0)
    }

    fun clearRecents() {
        recentToolIds = emptyList()
        scope.launch { hubStore.clearRecents() }
    }

    fun openTool(tool: HubToolItem) {
        val next = DeathNoteHubLogic.recordRecent(recentToolIds, tool.id)
        recentToolIds = next
        scope.launch { hubStore.setRecents(next) }
        onDismiss()
        tool.onClick()
    }

    val categoryLabels = listOf(
        stringResource(R.string.hub_category_all),
        stringResource(R.string.hub_category_downloads),
        stringResource(R.string.hub_category_audio),
        stringResource(R.string.hub_category_party),
        stringResource(R.string.hub_category_utilities)
    )

    val toolActions = HubToolActions(
        onOpenAlarm = onOpenAlarm,
        onOpenBatchCovers = onOpenBatchCovers,
        onOpenBinaural = onOpenBinaural,
        onOpenBpmWorkout = onOpenBpmWorkout,
        onOpenDiagnostic = onOpenDiagnostic,
        onOpenFacebook = onOpenFacebook,
        onOpenFolderShield = onOpenFolderShield,
        onOpenHeadphones = onOpenHeadphones,
        onOpenInsights = onOpenInsights,
        onOpenInstagram = onOpenInstagram,
        onOpenJukebox = onOpenJukebox,
        onOpenKaraoke = onOpenKaraoke,
        onOpenMoodWheel = onOpenMoodWheel,
        onOpenOledSaver = onOpenOledSaver,
        onOpenPartyLink = onOpenPartyLink,
        onOpenQuiz = onOpenQuiz,
        onOpenRadar = onOpenRadar,
        onOpenRelaxAmbience = onOpenRelaxAmbience,
        onOpenRoulette = onOpenRoulette,
        onOpenStemMixer = onOpenStemMixer,
        onOpenStoryMaker = onOpenStoryMaker,
        onOpenThemes = onOpenThemes,
        onOpenTikTok = onOpenTikTok,
        onOpenTimeCapsule = onOpenTimeCapsule,
        onOpenTournament = onOpenTournament,
        onOpenVideoExtractor = onOpenVideoExtractor,
        onOpenViralStudio = onOpenViralStudio,
        onOpenWhatsAppStatus = onOpenWhatsAppStatus,
        onOpenZap = onOpenZap,
        onToggleAirGestures = onToggleAirGestures,
        onToggleBubble = onToggleBubble,
        onToggleFlashlight = onToggleFlashlight,
        onToggleFlipToPause = onToggleFlipToPause,
        onToggleShake = onToggleShake,
        onToggleSleepSensor = onToggleSleepSensor,
        onToggleVirtualDj = onToggleVirtualDj,
        onToggleWifiServer = onToggleWifiServer
    )
    val stableActions = rememberUpdatedHubActions(toolActions)
    val toolTexts = rememberHubToolTexts()
    val allTools = remember(
        isFlashlightActive,
        isVirtualDjActive,
        isWifiServerRunning,
        isBubbleActive,
        isAirGesturesActive,
        isShakeActive,
        isSleepSensorActive,
        isFlipToPauseActive,
        toolTexts,
        stableActions
    ) {
        buildHubTools(
            isFlashlightActive = isFlashlightActive,
            isVirtualDjActive = isVirtualDjActive,
            isWifiServerRunning = isWifiServerRunning,
            isBubbleActive = isBubbleActive,
            isAirGesturesActive = isAirGesturesActive,
            isShakeActive = isShakeActive,
            isSleepSensorActive = isSleepSensorActive,
            isFlipToPauseActive = isFlipToPauseActive,
            texts = toolTexts,
            actions = stableActions
        )
    }

    val filteredTools = remember(allTools, selectedCategoryIndex, searchQuery) {
        DeathNoteHubLogic.filterTools(
            items = allTools,
            categoryOf = { it.category },
            titleOf = { it.title },
            subtitleOf = { it.subtitle },
            selectedCategoryIndex = selectedCategoryIndex,
            query = searchQuery
        )
    }
    val recentTools = remember(allTools, recentToolIds) {
        DeathNoteHubLogic.orderByIds(allTools, recentToolIds) { it.id }
    }
    val pinnedTools = remember(allTools, pinnedToolIds) {
        DeathNoteHubLogic.orderByIds(allTools, pinnedToolIds) { it.id }
    }
    val categoryCounts = remember(allTools) {
        DeathNoteHubLogic.categoryCounts(allTools) { it.category }
    }

    val reducedMotion = rememberReducedMotion()


    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DeathNoteColors.Void,
        contentColor = DeathNoteColors.Bone,
        scrimColor = DeathNoteColors.InkBlack.copy(alpha = 0.78f),
        shape = ChamferShape(
            cut = 16.dp,
            cutTopStart = true,
            cutTopEnd = true,
            cutBottomEnd = false,
            cutBottomStart = false
        ),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(46.dp)
                    .height(3.dp)
                    .clip(ChamferShape(1.5.dp))
                    .background(DeathNoteColors.BloodRed.copy(alpha = 0.75f))
            )
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .hubBackdrop()
                .padding(horizontal = 14.dp)
        ) {
            // Header HUD: emblema chamferado + título monoespaciado + cierre HUD.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val emblemShape = ChamferShape(7.dp)
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(emblemShape)
                            .background(DeathNoteColors.Panel)
                            .border(1.dp, DeathNoteColors.BloodRed.copy(alpha = 0.6f), emblemShape)
                            .deathNoteCornerTicks(
                                color = DeathNoteColors.ColdTeal.copy(alpha = 0.55f),
                                length = 5.dp
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = DeathNoteColors.Highlight,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.hub_header_title),
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp,
                            color = DeathNoteColors.HoloWhite,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = stringResource(R.string.hub_header_subtitle),
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.9.sp,
                            color = DeathNoteColors.Highlight,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))
                val closeShape = ChamferShape(6.dp)
                val closeDescription = stringResource(R.string.hub_close)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(closeShape)
                        .clickable {
                            AuraHaptic.click(view)
                            onDismiss()
                        }
                        .semantics {
                            contentDescription = closeDescription
                            role = Role.Button
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .deathNoteGlitchPress(enabled = !reducedMotion)
                            .clip(closeShape)
                            .background(DeathNoteColors.Panel)
                            .border(1.dp, DeathNoteColors.BloodRed.copy(alpha = 0.7f), closeShape)
                            .deathNoteCornerTicks(
                                color = DeathNoteColors.ColdTeal.copy(alpha = 0.6f),
                                length = 5.dp
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = DeathNoteColors.HoloWhite,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Carta del Día: tarjeta HUD oscura, sello rúnico y botón de reproducción con anillo rojo.
            val daily = dailySong
            if (daily != null) {
                val lunar = remember { com.auraplayer.audio.LunarPhaseManager.getCurrentPhase() }
                DailyArcaneCard(
                    song = daily,
                    label = DeathNoteHubLogic.dailyCardLabel(lunar.illuminationPercent),
                    subtitle = DeathNoteHubLogic.dailyCardSubtitle(daily.artist, lunar.phaseName),
                    rune = lunar.runeSymbol,
                    reducedMotion = reducedMotion,
                    playDescription = stringResource(R.string.hub_play_daily_cd, daily.title),
                    onPlay = {
                        AuraHaptic.heavy(view)
                        onPlayDailySong(daily)
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Search bar HUD.
            val inputShape = ChamferShape(8.dp)
            val clearDescription = stringResource(R.string.hub_clear_search)
            val searchHint = stringResource(R.string.hub_search_placeholder)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(inputShape)
                    .background(DeathNoteColors.Panel)
                    .border(1.dp, DeathNoteColors.ColdTeal.copy(alpha = 0.34f), inputShape)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = DeathNoteColors.ColdTeal,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = DeathNoteColors.HoloWhite,
                        fontFamily = DeathNoteBodyFamily,
                        fontSize = 13.sp
                    ),
                    cursorBrush = SolidColor(DeathNoteColors.BloodRed),
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = searchHint },
                    decorationBox = { innerTextField ->
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = searchHint,
                                fontFamily = DeathNoteBodyFamily,
                                color = DeathNoteColors.Bone.copy(alpha = 0.68f),
                                fontSize = 12.5.sp
                            )
                        }
                        innerTextField()
                    }
                )
                if (searchQuery.isNotEmpty()) {
                    val clearShape = ChamferShape(4.dp)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(clearShape)
                            .background(DeathNoteColors.PanelElevated)
                            .border(1.dp, DeathNoteColors.PanelBorder, clearShape)
                            .clickable {
                                AuraHaptic.click(view)
                                searchQuery = ""
                            }
                            .semantics {
                                contentDescription = clearDescription
                                role = Role.Button
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = DeathNoteColors.HoloWhite,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(9.dp))

            // Category chips HUD sin emojis.
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(DeathNoteHubLogic.categoryKeys.indices.toList()) { index ->
                    val isSelected = selectedCategoryIndex == index
                    val chipShape = ChamferShape(5.dp)
                    val categoryCount = categoryCounts.getOrElse(index) { 0 }
                    val chipLabel = "${categoryLabels[index]} · $categoryCount"
                    val chipA11y = pluralStringResource(
                        R.plurals.hub_category_chip,
                        categoryCount,
                        categoryLabels[index],
                        categoryCount
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(chipShape)
                            .background(
                                if (isSelected) DeathNoteColors.BloodRed.copy(alpha = 0.16f)
                                else DeathNoteColors.Panel
                            )
                            .border(
                                1.dp,
                                if (isSelected) DeathNoteColors.BloodRed
                                else DeathNoteColors.PanelBorderSoft,
                                chipShape
                            )
                            .clickable {
                                AuraHaptic.click(view)
                                selectCategory(index)
                            }
                            .semantics {
                                contentDescription = chipA11y
                                selected = isSelected
                                role = Role.Button
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = chipLabel,
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.8.sp,
                            color = if (isSelected) DeathNoteColors.Highlight else DeathNoteColors.Bone.copy(alpha = 0.82f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Pinned quick-access strip HUD.
            if (searchQuery.isBlank() && pinnedTools.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HubSectionLabel(
                        text = stringResource(R.string.hub_quick_access),
                        accent = DeathNoteColors.ColdTeal,
                        modifier = Modifier.weight(1f)
                    )
                    if (pinnedTools.size > 1) {
                        Text(
                            text = stringResource(R.string.hub_pinned_hint),
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 12.sp,
                            letterSpacing = 0.5.sp,
                            color = DeathNoteColors.Bone.copy(alpha = 0.68f),
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(pinnedTools, key = { "pin_${it.id}" }) { tool ->
                        HubQuickToolChip(
                            tool = tool,
                            onClick = {
                                AuraHaptic.click(view)
                                openTool(tool)
                            },
                            onLongClick = if (pinnedTools.size > 1) {
                                {
                                    AuraHaptic.heavy(view)
                                    reorderPin(tool)
                                }
                            } else null
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (searchQuery.isBlank() && recentTools.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HubSectionLabel(
                        text = stringResource(R.string.hub_recents),
                        accent = DeathNoteColors.ColdTeal,
                        modifier = Modifier.weight(1f)
                    )
                    val clearRecentsLabel = stringResource(R.string.hub_clear_recents)
                    val clearRecentsDesc = stringResource(R.string.hub_clear_recents_cd)
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(ChamferShape(5.dp))
                            .clickable {
                                AuraHaptic.click(view)
                                clearRecents()
                            }
                            .semantics {
                                contentDescription = clearRecentsDesc
                                role = Role.Button
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = clearRecentsLabel,
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = DeathNoteColors.Highlight
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(recentTools, key = { "recent_${it.id}" }) { tool ->
                        HubQuickToolChip(
                            tool = tool,
                            onClick = {
                                AuraHaptic.click(view)
                                openTool(tool)
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Tools Grid (2 columns) HUD.
            if (filteredTools.isEmpty()) {
                val emptyShape = ChamferShape(8.dp)
                val clearLabel = stringResource(R.string.hub_clear_filters)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                        .clip(emptyShape)
                        .background(DeathNoteColors.Panel)
                        .border(1.dp, DeathNoteColors.PanelBorder, emptyShape)
                        .padding(horizontal = 14.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.hub_empty_results, searchQuery),
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 12.sp,
                        letterSpacing = 0.6.sp,
                        color = DeathNoteColors.Highlight,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    val clearShape = ChamferShape(5.dp)
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(clearShape)
                            .background(DeathNoteColors.BloodRed.copy(alpha = 0.16f))
                            .border(1.dp, DeathNoteColors.BloodRed, clearShape)
                            .clickable {
                                AuraHaptic.click(view)
                                clearFilters()
                            }
                            .semantics {
                                contentDescription = clearLabel
                                role = Role.Button
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = clearLabel,
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = DeathNoteColors.Highlight
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(bottom = 34.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredTools, key = { it.id }) { tool ->
                        HubToolCard(
                            tool = tool,
                            isPinned = pinnedToolIds.contains(tool.id),
                            onItemClick = {
                                AuraHaptic.click(view)
                                openTool(tool)
                            },
                            onItemLongClick = {
                                AuraHaptic.heavy(view)
                                togglePin(tool)
                            }
                        )
                    }
                }
            }
        }
    }
}
