package com.auraplayer.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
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
import com.auraplayer.R
import com.auraplayer.audio.AuraHaptic
import com.auraplayer.data.model.MediaModel
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.deathnote.DeathNoteHubLogic
import com.auraplayer.ui.deathnote.deathNoteCornerTicks
import com.auraplayer.ui.deathnote.deathNoteGlitchPress
import com.auraplayer.ui.theme.rememberReducedMotion

data class HubToolItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val category: String,
    val isActive: Boolean = false,
    val onClick: () -> Unit
)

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
    val hubPrefs = remember { context.getSharedPreferences("dave_hub_prefs", Context.MODE_PRIVATE) }
    var pinnedToolIds by remember {
        val saved = hubPrefs.getStringSet("pinned_tools", null)
        mutableStateOf(saved ?: setOf("diagnostic", "headphones", "folder_shield", "flip_to_pause"))
    }
    fun togglePin(tool: HubToolItem) {
        val next = if (pinnedToolIds.contains(tool.id)) pinnedToolIds - tool.id else pinnedToolIds + tool.id
        pinnedToolIds = next
        hubPrefs.edit().putStringSet("pinned_tools", next).apply()
        val msg = if (next.contains(tool.id)) {
            context.getString(R.string.hub_pin_added, tool.title)
        } else {
            context.getString(R.string.hub_pin_removed, tool.title)
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    var selectedCategoryIndex by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    val categoryLabels = listOf(
        stringResource(R.string.hub_category_all),
        stringResource(R.string.hub_category_downloads),
        stringResource(R.string.hub_category_audio),
        stringResource(R.string.hub_category_party),
        stringResource(R.string.hub_category_utilities)
    )

    val allTools = listOf(
            // 1. Descargas & Redes
            HubToolItem(
                id = "tiktok",
                title = stringResource(R.string.hub_tiktok_title),
                subtitle = stringResource(R.string.hub_tiktok_subtitle),
                icon = Icons.Default.MusicNote,
                category = DeathNoteHubLogic.CATEGORY_DOWNLOADS,
                onClick = onOpenTikTok
            ),
            HubToolItem(
                id = "instagram",
                title = stringResource(R.string.hub_instagram_title),
                subtitle = stringResource(R.string.hub_instagram_subtitle),
                icon = Icons.Default.CameraAlt,
                category = DeathNoteHubLogic.CATEGORY_DOWNLOADS,
                onClick = onOpenInstagram
            ),
            HubToolItem(
                id = "facebook",
                title = stringResource(R.string.hub_facebook_title),
                subtitle = stringResource(R.string.hub_facebook_subtitle),
                icon = Icons.Default.VideoLibrary,
                category = DeathNoteHubLogic.CATEGORY_DOWNLOADS,
                onClick = onOpenFacebook
            ),
            HubToolItem(
                id = "whatsapp",
                title = stringResource(R.string.hub_whatsapp_title),
                subtitle = stringResource(R.string.hub_whatsapp_subtitle),
                icon = Icons.AutoMirrored.Filled.Chat,
                category = DeathNoteHubLogic.CATEGORY_DOWNLOADS,
                onClick = onOpenWhatsAppStatus
            ),
            HubToolItem(
                id = "extractor",
                title = stringResource(R.string.hub_extractor_title),
                subtitle = stringResource(R.string.hub_extractor_subtitle),
                icon = Icons.Default.Movie,
                category = DeathNoteHubLogic.CATEGORY_DOWNLOADS,
                onClick = onOpenVideoExtractor
            ),

            // 2. Audio Lab
            HubToolItem(
                id = "stem_mixer",
                title = stringResource(R.string.hub_stem_title),
                subtitle = stringResource(R.string.hub_stem_subtitle),
                icon = Icons.Default.Tune,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = onOpenStemMixer
            ),
            HubToolItem(
                id = "viral_studio",
                title = stringResource(R.string.hub_viral_title),
                subtitle = stringResource(R.string.hub_viral_subtitle),
                icon = Icons.Default.GraphicEq,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = onOpenViralStudio
            ),
            HubToolItem(
                id = "zap_dj",
                title = stringResource(R.string.hub_zap_title),
                subtitle = stringResource(R.string.hub_zap_subtitle),
                icon = Icons.Default.Bolt,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = onOpenZap
            ),
            HubToolItem(
                id = "binaural",
                title = stringResource(R.string.hub_binaural_title),
                subtitle = stringResource(R.string.hub_binaural_subtitle),
                icon = Icons.Default.Psychology,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = onOpenBinaural
            ),
            HubToolItem(
                id = "ambience",
                title = stringResource(R.string.hub_ambience_title),
                subtitle = stringResource(R.string.hub_ambience_subtitle),
                icon = Icons.Default.WaterDrop,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = onOpenRelaxAmbience
            ),
            HubToolItem(
                id = "headphones",
                title = stringResource(R.string.hub_headphones_title),
                subtitle = stringResource(R.string.hub_headphones_subtitle),
                icon = Icons.Default.Headphones,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = onOpenHeadphones
            ),
            HubToolItem(
                id = "bpm_workout",
                title = stringResource(R.string.hub_bpm_title),
                subtitle = stringResource(R.string.hub_bpm_subtitle),
                icon = Icons.Default.Timer,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = onOpenBpmWorkout
            ),

            // 3. Fiesta & Juegos
            HubToolItem(
                id = "party_link",
                title = stringResource(R.string.hub_party_title),
                subtitle = stringResource(R.string.hub_party_subtitle),
                icon = Icons.Default.Radio,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = onOpenPartyLink
            ),
            HubToolItem(
                id = "karaoke",
                title = stringResource(R.string.hub_karaoke_title),
                subtitle = stringResource(R.string.hub_karaoke_subtitle),
                icon = Icons.Default.Mic,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = onOpenKaraoke
            ),
            HubToolItem(
                id = "quiz",
                title = stringResource(R.string.hub_quiz_title),
                subtitle = stringResource(R.string.hub_quiz_subtitle),
                icon = Icons.Default.SportsEsports,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = onOpenQuiz
            ),
            HubToolItem(
                id = "roulette",
                title = stringResource(R.string.hub_roulette_title),
                subtitle = stringResource(R.string.hub_roulette_subtitle),
                icon = Icons.Default.Casino,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = onOpenRoulette
            ),
            HubToolItem(
                id = "tournament",
                title = stringResource(R.string.hub_tournament_title),
                subtitle = stringResource(R.string.hub_tournament_subtitle),
                icon = Icons.Default.Casino,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = onOpenTournament
            ),
            HubToolItem(
                id = "mood_wheel",
                title = stringResource(R.string.hub_mood_title),
                subtitle = stringResource(R.string.hub_mood_subtitle),
                icon = Icons.Default.AutoAwesome,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = onOpenMoodWheel
            ),
            HubToolItem(
                id = "flashlight",
                title = stringResource(R.string.hub_flashlight_title),
                subtitle = stringResource(R.string.hub_flashlight_subtitle),
                icon = Icons.Default.FlashlightOn,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                isActive = isFlashlightActive,
                onClick = onToggleFlashlight
            ),
            HubToolItem(
                id = "virtual_dj",
                title = stringResource(R.string.hub_dj_title),
                subtitle = stringResource(R.string.hub_dj_subtitle),
                icon = Icons.Default.RecordVoiceOver,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                isActive = isVirtualDjActive,
                onClick = onToggleVirtualDj
            ),
            HubToolItem(
                id = "jukebox",
                title = stringResource(R.string.hub_jukebox_title),
                subtitle = stringResource(R.string.hub_jukebox_subtitle),
                icon = Icons.Default.AutoAwesome,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = onOpenJukebox
            ),

            // 4. Utilidades
            HubToolItem(
                id = "radar",
                title = stringResource(R.string.hub_radar_title),
                subtitle = stringResource(R.string.hub_radar_subtitle),
                icon = Icons.Default.Radar,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = onOpenRadar
            ),
            HubToolItem(
                id = "insights",
                title = stringResource(R.string.hub_insights_title),
                subtitle = stringResource(R.string.hub_insights_subtitle),
                icon = Icons.Default.GraphicEq,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = onOpenInsights
            ),
            HubToolItem(
                id = "time_capsule",
                title = stringResource(R.string.hub_capsule_title),
                subtitle = stringResource(R.string.hub_capsule_subtitle),
                icon = Icons.Default.AutoAwesome,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = onOpenTimeCapsule
            ),
            HubToolItem(
                id = "alarm",
                title = stringResource(R.string.hub_alarm_title),
                subtitle = stringResource(R.string.hub_alarm_subtitle),
                icon = Icons.Default.NotificationsActive,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = onOpenAlarm
            ),
            HubToolItem(
                id = "covers",
                title = stringResource(R.string.hub_covers_title),
                subtitle = stringResource(R.string.hub_covers_subtitle),
                icon = Icons.Default.Image,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = onOpenBatchCovers
            ),
            HubToolItem(
                id = "diagnostic",
                title = stringResource(R.string.hub_diagnostic_title),
                subtitle = stringResource(R.string.hub_diagnostic_subtitle),
                icon = Icons.Default.Handyman,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = onOpenDiagnostic
            ),
            HubToolItem(
                id = "wifi_server",
                title = stringResource(R.string.hub_wifi_title),
                subtitle = stringResource(R.string.hub_wifi_subtitle),
                icon = Icons.Default.Wifi,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isWifiServerRunning,
                onClick = onToggleWifiServer
            ),
            HubToolItem(
                id = "story_maker",
                title = stringResource(R.string.hub_story_title),
                subtitle = stringResource(R.string.hub_story_subtitle),
                icon = Icons.Default.ContentCut,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = onOpenStoryMaker
            ),
            HubToolItem(
                id = "folder_shield",
                title = stringResource(R.string.hub_shield_title),
                subtitle = stringResource(R.string.hub_shield_subtitle),
                icon = Icons.Default.Security,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = onOpenFolderShield
            ),
            HubToolItem(
                id = "bubble",
                title = stringResource(R.string.hub_bubble_title),
                subtitle = stringResource(R.string.hub_bubble_subtitle),
                icon = Icons.Default.MusicNote,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isBubbleActive,
                onClick = onToggleBubble
            ),
            HubToolItem(
                id = "air_gestures",
                title = stringResource(R.string.hub_air_title),
                subtitle = stringResource(R.string.hub_air_subtitle),
                icon = Icons.Default.Tune,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isAirGesturesActive,
                onClick = onToggleAirGestures
            ),
            HubToolItem(
                id = "shake",
                title = stringResource(R.string.hub_shake_title),
                subtitle = stringResource(R.string.hub_shake_subtitle),
                icon = Icons.Default.Shuffle,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isShakeActive,
                onClick = onToggleShake
            ),
            HubToolItem(
                id = "sleep_sensor",
                title = stringResource(R.string.hub_sleep_title),
                subtitle = stringResource(R.string.hub_sleep_subtitle),
                icon = Icons.Default.Timer,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isSleepSensorActive,
                onClick = onToggleSleepSensor
            ),
            HubToolItem(
                id = "flip_to_pause",
                title = stringResource(R.string.hub_flip_title),
                subtitle = stringResource(R.string.hub_flip_subtitle),
                icon = Icons.Default.ScreenRotation,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isFlipToPauseActive,
                onClick = onToggleFlipToPause
            ),
            HubToolItem(
                id = "themes",
                title = stringResource(R.string.hub_themes_title),
                subtitle = stringResource(R.string.hub_themes_subtitle),
                icon = Icons.Default.Palette,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = onOpenThemes
            ),
            HubToolItem(
                id = "oled_saver",
                title = stringResource(R.string.hub_oled_title),
                subtitle = stringResource(R.string.hub_oled_subtitle),
                icon = Icons.Default.BatteryChargingFull,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = onOpenOledSaver
            )
        )
    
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
                            fontSize = 8.5.sp,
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
                        .size(38.dp)
                        .deathNoteGlitchPress(enabled = !reducedMotion)
                        .clip(closeShape)
                        .background(DeathNoteColors.Panel)
                        .border(1.dp, DeathNoteColors.BloodRed.copy(alpha = 0.7f), closeShape)
                        .deathNoteCornerTicks(
                            color = DeathNoteColors.ColdTeal.copy(alpha = 0.6f),
                            length = 5.dp
                        )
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
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = DeathNoteColors.HoloWhite,
                        modifier = Modifier.size(18.dp)
                    )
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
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
                    modifier = Modifier.weight(1f),
                    decorationBox = { innerTextField ->
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.hub_search_placeholder),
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
                            .size(26.dp)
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
                            tint = DeathNoteColors.Bone,
                            modifier = Modifier.size(14.dp)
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
                    Box(
                        modifier = Modifier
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
                                selectedCategoryIndex = index
                            }
                            .semantics { selected = isSelected }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = categoryLabels[index],
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 9.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.8.sp,
                            color = if (isSelected) DeathNoteColors.Highlight else DeathNoteColors.Bone.copy(alpha = 0.82f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Pinned quick-access strip HUD.
            val pinnedTools = remember(allTools, pinnedToolIds) {
                allTools.filter { pinnedToolIds.contains(it.id) }
            }
            if (searchQuery.isBlank() && pinnedTools.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(10.dp)
                            .background(DeathNoteColors.ColdTeal)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.hub_quick_access),
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = DeathNoteColors.Highlight,
                        letterSpacing = 0.85.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(pinnedTools, key = { "pin_${it.id}" }) { tool ->
                        val pinShape = ChamferShape(6.dp)
                        val pinIconTint = if (tool.isActive) {
                            DeathNoteColors.Highlight
                        } else {
                            DeathNoteColors.ColdTeal
                        }
                        val pinBorder = if (tool.isActive) {
                            DeathNoteColors.BloodRed.copy(alpha = 0.7f)
                        } else {
                            DeathNoteColors.PanelBorder
                        }
                        Row(
                            modifier = Modifier
                                .clip(pinShape)
                                .background(DeathNoteColors.Panel)
                                .border(1.dp, pinBorder, pinShape)
                                .clickable {
                                    AuraHaptic.click(view)
                                    onDismiss()
                                    tool.onClick()
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = null,
                                tint = pinIconTint,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tool.title,
                                fontFamily = DeathNoteBodyFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = DeathNoteColors.HoloWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Tools Grid (2 columns) HUD.
            if (filteredTools.isEmpty()) {
                val emptyShape = ChamferShape(8.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                        .clip(emptyShape)
                        .background(DeathNoteColors.Panel)
                        .border(1.dp, DeathNoteColors.PanelBorder, emptyShape)
                        .padding(horizontal = 14.dp, vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.hub_empty_results, searchQuery),
                        fontFamily = DeathNoteHudFamily,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.6.sp,
                        color = DeathNoteColors.Highlight,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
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
                                onDismiss()
                                tool.onClick()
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

/** Fondo HUD estático (rejilla tenue), sin bucles ni animaciones. */
private fun Modifier.hubBackdrop(): Modifier = drawBehind {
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
private fun HubToolCard(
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
    Box(
        modifier = modifier
            .height(102.dp)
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
            .semantics { role = Role.Button }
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
                        .size(34.dp)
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
                        modifier = Modifier.size(18.dp)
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
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = DeathNoteColors.HoloWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tool.subtitle,
                    fontFamily = DeathNoteBodyFamily,
                    fontSize = 9.8.sp,
                    color = DeathNoteColors.Bone.copy(alpha = 0.86f),
                    lineHeight = 12.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HubBadge(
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
            .padding(horizontal = 5.dp, vertical = 1.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = DeathNoteHudFamily,
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.7.sp,
            color = color,
            maxLines = 1
        )
    }
}

@Composable
private fun DailyArcaneCard(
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
                fontSize = 9.sp,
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
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = DeathNoteColors.HoloWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontFamily = DeathNoteBodyFamily,
                fontSize = 10.5.sp,
                color = DeathNoteColors.Bone.copy(alpha = 0.86f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))
        val playShape = ChamferShape(8.dp)
        Box(
            modifier = Modifier
                .size(40.dp)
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
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
