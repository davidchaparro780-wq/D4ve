package com.auraplayer.ui.components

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
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.auraplayer.R
import com.auraplayer.ui.deathnote.DeathNoteHubLogic

/** Acciones que el catálogo del Hub conecta con cada herramienta. */
data class HubToolActions(
    val onOpenAlarm: () -> Unit,
    val onOpenBatchCovers: () -> Unit,
    val onOpenBinaural: () -> Unit,
    val onOpenBpmWorkout: () -> Unit,
    val onOpenDiagnostic: () -> Unit,
    val onOpenFacebook: () -> Unit,
    val onOpenFolderShield: () -> Unit,
    val onOpenHeadphones: () -> Unit,
    val onOpenInsights: () -> Unit,
    val onOpenInstagram: () -> Unit,
    val onOpenJukebox: () -> Unit,
    val onOpenKaraoke: () -> Unit,
    val onOpenMoodWheel: () -> Unit,
    val onOpenOledSaver: () -> Unit,
    val onOpenPartyLink: () -> Unit,
    val onOpenQuiz: () -> Unit,
    val onOpenRadar: () -> Unit,
    val onOpenRelaxAmbience: () -> Unit,
    val onOpenRoulette: () -> Unit,
    val onOpenStemMixer: () -> Unit,
    val onOpenStoryMaker: () -> Unit,
    val onOpenThemes: () -> Unit,
    val onOpenTikTok: () -> Unit,
    val onOpenTimeCapsule: () -> Unit,
    val onOpenTournament: () -> Unit,
    val onOpenVideoExtractor: () -> Unit,
    val onOpenViralStudio: () -> Unit,
    val onOpenWhatsAppStatus: () -> Unit,
    val onOpenZap: () -> Unit,
    val onToggleAirGestures: () -> Unit,
    val onToggleBubble: () -> Unit,
    val onToggleFlashlight: () -> Unit,
    val onToggleFlipToPause: () -> Unit,
    val onToggleShake: () -> Unit,
    val onToggleSleepSensor: () -> Unit,
    val onToggleVirtualDj: () -> Unit,
    val onToggleWifiServer: () -> Unit,
)

/** Catálogo completo de herramientas del DaVE Hub, separado de la hoja para poder testearlo y mantenerlo. */
@Composable
internal fun buildHubTools(
    isFlashlightActive: Boolean,
    isVirtualDjActive: Boolean,
    isWifiServerRunning: Boolean,
    isBubbleActive: Boolean,
    isAirGesturesActive: Boolean,
    isShakeActive: Boolean,
    isSleepSensorActive: Boolean,
    isFlipToPauseActive: Boolean,
    actions: HubToolActions
): List<HubToolItem> = listOf(
            // 1. Descargas & Redes
            HubToolItem(
                id = "tiktok",
                title = stringResource(R.string.hub_tiktok_title),
                subtitle = stringResource(R.string.hub_tiktok_subtitle),
                icon = Icons.Default.MusicNote,
                category = DeathNoteHubLogic.CATEGORY_DOWNLOADS,
                onClick = actions.onOpenTikTok
            ),
            HubToolItem(
                id = "instagram",
                title = stringResource(R.string.hub_instagram_title),
                subtitle = stringResource(R.string.hub_instagram_subtitle),
                icon = Icons.Default.CameraAlt,
                category = DeathNoteHubLogic.CATEGORY_DOWNLOADS,
                onClick = actions.onOpenInstagram
            ),
            HubToolItem(
                id = "facebook",
                title = stringResource(R.string.hub_facebook_title),
                subtitle = stringResource(R.string.hub_facebook_subtitle),
                icon = Icons.Default.VideoLibrary,
                category = DeathNoteHubLogic.CATEGORY_DOWNLOADS,
                onClick = actions.onOpenFacebook
            ),
            HubToolItem(
                id = "whatsapp",
                title = stringResource(R.string.hub_whatsapp_title),
                subtitle = stringResource(R.string.hub_whatsapp_subtitle),
                icon = Icons.AutoMirrored.Filled.Chat,
                category = DeathNoteHubLogic.CATEGORY_DOWNLOADS,
                onClick = actions.onOpenWhatsAppStatus
            ),
            HubToolItem(
                id = "extractor",
                title = stringResource(R.string.hub_extractor_title),
                subtitle = stringResource(R.string.hub_extractor_subtitle),
                icon = Icons.Default.Movie,
                category = DeathNoteHubLogic.CATEGORY_DOWNLOADS,
                onClick = actions.onOpenVideoExtractor
            ),

            // 2. Audio Lab
            HubToolItem(
                id = "stem_mixer",
                title = stringResource(R.string.hub_stem_title),
                subtitle = stringResource(R.string.hub_stem_subtitle),
                icon = Icons.Default.Tune,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = actions.onOpenStemMixer
            ),
            HubToolItem(
                id = "viral_studio",
                title = stringResource(R.string.hub_viral_title),
                subtitle = stringResource(R.string.hub_viral_subtitle),
                icon = Icons.Default.GraphicEq,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = actions.onOpenViralStudio
            ),
            HubToolItem(
                id = "zap_dj",
                title = stringResource(R.string.hub_zap_title),
                subtitle = stringResource(R.string.hub_zap_subtitle),
                icon = Icons.Default.Bolt,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = actions.onOpenZap
            ),
            HubToolItem(
                id = "binaural",
                title = stringResource(R.string.hub_binaural_title),
                subtitle = stringResource(R.string.hub_binaural_subtitle),
                icon = Icons.Default.Psychology,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = actions.onOpenBinaural
            ),
            HubToolItem(
                id = "ambience",
                title = stringResource(R.string.hub_ambience_title),
                subtitle = stringResource(R.string.hub_ambience_subtitle),
                icon = Icons.Default.WaterDrop,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = actions.onOpenRelaxAmbience
            ),
            HubToolItem(
                id = "headphones",
                title = stringResource(R.string.hub_headphones_title),
                subtitle = stringResource(R.string.hub_headphones_subtitle),
                icon = Icons.Default.Headphones,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = actions.onOpenHeadphones
            ),
            HubToolItem(
                id = "bpm_workout",
                title = stringResource(R.string.hub_bpm_title),
                subtitle = stringResource(R.string.hub_bpm_subtitle),
                icon = Icons.Default.Timer,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = actions.onOpenBpmWorkout
            ),

            // 3. Fiesta & Juegos
            HubToolItem(
                id = "party_link",
                title = stringResource(R.string.hub_party_title),
                subtitle = stringResource(R.string.hub_party_subtitle),
                icon = Icons.Default.Radio,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = actions.onOpenPartyLink
            ),
            HubToolItem(
                id = "karaoke",
                title = stringResource(R.string.hub_karaoke_title),
                subtitle = stringResource(R.string.hub_karaoke_subtitle),
                icon = Icons.Default.Mic,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = actions.onOpenKaraoke
            ),
            HubToolItem(
                id = "quiz",
                title = stringResource(R.string.hub_quiz_title),
                subtitle = stringResource(R.string.hub_quiz_subtitle),
                icon = Icons.Default.SportsEsports,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = actions.onOpenQuiz
            ),
            HubToolItem(
                id = "roulette",
                title = stringResource(R.string.hub_roulette_title),
                subtitle = stringResource(R.string.hub_roulette_subtitle),
                icon = Icons.Default.Casino,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = actions.onOpenRoulette
            ),
            HubToolItem(
                id = "tournament",
                title = stringResource(R.string.hub_tournament_title),
                subtitle = stringResource(R.string.hub_tournament_subtitle),
                icon = Icons.Default.Casino,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = actions.onOpenTournament
            ),
            HubToolItem(
                id = "mood_wheel",
                title = stringResource(R.string.hub_mood_title),
                subtitle = stringResource(R.string.hub_mood_subtitle),
                icon = Icons.Default.AutoAwesome,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = actions.onOpenMoodWheel
            ),
            HubToolItem(
                id = "flashlight",
                title = stringResource(R.string.hub_flashlight_title),
                subtitle = stringResource(R.string.hub_flashlight_subtitle),
                icon = Icons.Default.FlashlightOn,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                isActive = isFlashlightActive,
                onClick = actions.onToggleFlashlight
            ),
            HubToolItem(
                id = "virtual_dj",
                title = stringResource(R.string.hub_dj_title),
                subtitle = stringResource(R.string.hub_dj_subtitle),
                icon = Icons.Default.RecordVoiceOver,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                isActive = isVirtualDjActive,
                onClick = actions.onToggleVirtualDj
            ),
            HubToolItem(
                id = "jukebox",
                title = stringResource(R.string.hub_jukebox_title),
                subtitle = stringResource(R.string.hub_jukebox_subtitle),
                icon = Icons.Default.AutoAwesome,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = actions.onOpenJukebox
            ),

            // 4. Utilidades
            HubToolItem(
                id = "radar",
                title = stringResource(R.string.hub_radar_title),
                subtitle = stringResource(R.string.hub_radar_subtitle),
                icon = Icons.Default.Radar,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenRadar
            ),
            HubToolItem(
                id = "insights",
                title = stringResource(R.string.hub_insights_title),
                subtitle = stringResource(R.string.hub_insights_subtitle),
                icon = Icons.Default.GraphicEq,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenInsights
            ),
            HubToolItem(
                id = "time_capsule",
                title = stringResource(R.string.hub_capsule_title),
                subtitle = stringResource(R.string.hub_capsule_subtitle),
                icon = Icons.Default.AutoAwesome,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenTimeCapsule
            ),
            HubToolItem(
                id = "alarm",
                title = stringResource(R.string.hub_alarm_title),
                subtitle = stringResource(R.string.hub_alarm_subtitle),
                icon = Icons.Default.NotificationsActive,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenAlarm
            ),
            HubToolItem(
                id = "covers",
                title = stringResource(R.string.hub_covers_title),
                subtitle = stringResource(R.string.hub_covers_subtitle),
                icon = Icons.Default.Image,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenBatchCovers
            ),
            HubToolItem(
                id = "diagnostic",
                title = stringResource(R.string.hub_diagnostic_title),
                subtitle = stringResource(R.string.hub_diagnostic_subtitle),
                icon = Icons.Default.Handyman,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenDiagnostic
            ),
            HubToolItem(
                id = "wifi_server",
                title = stringResource(R.string.hub_wifi_title),
                subtitle = stringResource(R.string.hub_wifi_subtitle),
                icon = Icons.Default.Wifi,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isWifiServerRunning,
                onClick = actions.onToggleWifiServer
            ),
            HubToolItem(
                id = "story_maker",
                title = stringResource(R.string.hub_story_title),
                subtitle = stringResource(R.string.hub_story_subtitle),
                icon = Icons.Default.ContentCut,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenStoryMaker
            ),
            HubToolItem(
                id = "folder_shield",
                title = stringResource(R.string.hub_shield_title),
                subtitle = stringResource(R.string.hub_shield_subtitle),
                icon = Icons.Default.Security,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenFolderShield
            ),
            HubToolItem(
                id = "bubble",
                title = stringResource(R.string.hub_bubble_title),
                subtitle = stringResource(R.string.hub_bubble_subtitle),
                icon = Icons.Default.MusicNote,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isBubbleActive,
                onClick = actions.onToggleBubble
            ),
            HubToolItem(
                id = "air_gestures",
                title = stringResource(R.string.hub_air_title),
                subtitle = stringResource(R.string.hub_air_subtitle),
                icon = Icons.Default.Tune,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isAirGesturesActive,
                onClick = actions.onToggleAirGestures
            ),
            HubToolItem(
                id = "shake",
                title = stringResource(R.string.hub_shake_title),
                subtitle = stringResource(R.string.hub_shake_subtitle),
                icon = Icons.Default.Shuffle,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isShakeActive,
                onClick = actions.onToggleShake
            ),
            HubToolItem(
                id = "sleep_sensor",
                title = stringResource(R.string.hub_sleep_title),
                subtitle = stringResource(R.string.hub_sleep_subtitle),
                icon = Icons.Default.Timer,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isSleepSensorActive,
                onClick = actions.onToggleSleepSensor
            ),
            HubToolItem(
                id = "flip_to_pause",
                title = stringResource(R.string.hub_flip_title),
                subtitle = stringResource(R.string.hub_flip_subtitle),
                icon = Icons.Default.ScreenRotation,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isFlipToPauseActive,
                onClick = actions.onToggleFlipToPause
            ),
            HubToolItem(
                id = "themes",
                title = stringResource(R.string.hub_themes_title),
                subtitle = stringResource(R.string.hub_themes_subtitle),
                icon = Icons.Default.Palette,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenThemes
            ),
            HubToolItem(
                id = "oled_saver",
                title = stringResource(R.string.hub_oled_title),
                subtitle = stringResource(R.string.hub_oled_subtitle),
                icon = Icons.Default.BatteryChargingFull,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenOledSaver
            )
        )

