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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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

/**
 * Envuelve las acciones en una instancia estable que siempre llama a los callbacks más recientes.
 * Permite memorizar el catálogo de 37 herramientas sin capturar lambdas obsoletas.
 */
@Composable
internal fun rememberUpdatedHubActions(actions: HubToolActions): HubToolActions {
    val state = rememberUpdatedState(actions)
    return remember {
        HubToolActions(
        onOpenAlarm = { state.value.onOpenAlarm() },
        onOpenBatchCovers = { state.value.onOpenBatchCovers() },
        onOpenBinaural = { state.value.onOpenBinaural() },
        onOpenBpmWorkout = { state.value.onOpenBpmWorkout() },
        onOpenDiagnostic = { state.value.onOpenDiagnostic() },
        onOpenFacebook = { state.value.onOpenFacebook() },
        onOpenFolderShield = { state.value.onOpenFolderShield() },
        onOpenHeadphones = { state.value.onOpenHeadphones() },
        onOpenInsights = { state.value.onOpenInsights() },
        onOpenInstagram = { state.value.onOpenInstagram() },
        onOpenJukebox = { state.value.onOpenJukebox() },
        onOpenKaraoke = { state.value.onOpenKaraoke() },
        onOpenMoodWheel = { state.value.onOpenMoodWheel() },
        onOpenOledSaver = { state.value.onOpenOledSaver() },
        onOpenPartyLink = { state.value.onOpenPartyLink() },
        onOpenQuiz = { state.value.onOpenQuiz() },
        onOpenRadar = { state.value.onOpenRadar() },
        onOpenRelaxAmbience = { state.value.onOpenRelaxAmbience() },
        onOpenRoulette = { state.value.onOpenRoulette() },
        onOpenStemMixer = { state.value.onOpenStemMixer() },
        onOpenStoryMaker = { state.value.onOpenStoryMaker() },
        onOpenThemes = { state.value.onOpenThemes() },
        onOpenTikTok = { state.value.onOpenTikTok() },
        onOpenTimeCapsule = { state.value.onOpenTimeCapsule() },
        onOpenTournament = { state.value.onOpenTournament() },
        onOpenVideoExtractor = { state.value.onOpenVideoExtractor() },
        onOpenViralStudio = { state.value.onOpenViralStudio() },
        onOpenWhatsAppStatus = { state.value.onOpenWhatsAppStatus() },
        onOpenZap = { state.value.onOpenZap() },
        onToggleAirGestures = { state.value.onToggleAirGestures() },
        onToggleBubble = { state.value.onToggleBubble() },
        onToggleFlashlight = { state.value.onToggleFlashlight() },
        onToggleFlipToPause = { state.value.onToggleFlipToPause() },
        onToggleShake = { state.value.onToggleShake() },
        onToggleSleepSensor = { state.value.onToggleSleepSensor() },
        onToggleVirtualDj = { state.value.onToggleVirtualDj() },
        onToggleWifiServer = { state.value.onToggleWifiServer() }
        )
    }
}

/** Textos localizados del catálogo, resueltos una vez por composición para memorizar las herramientas. */
@Immutable
data class HubToolTexts(
    val hub_air_subtitle: String,
    val hub_air_title: String,
    val hub_alarm_subtitle: String,
    val hub_alarm_title: String,
    val hub_ambience_subtitle: String,
    val hub_ambience_title: String,
    val hub_binaural_subtitle: String,
    val hub_binaural_title: String,
    val hub_bpm_subtitle: String,
    val hub_bpm_title: String,
    val hub_bubble_subtitle: String,
    val hub_bubble_title: String,
    val hub_capsule_subtitle: String,
    val hub_capsule_title: String,
    val hub_covers_subtitle: String,
    val hub_covers_title: String,
    val hub_diagnostic_subtitle: String,
    val hub_diagnostic_title: String,
    val hub_dj_subtitle: String,
    val hub_dj_title: String,
    val hub_extractor_subtitle: String,
    val hub_extractor_title: String,
    val hub_facebook_subtitle: String,
    val hub_facebook_title: String,
    val hub_flashlight_subtitle: String,
    val hub_flashlight_title: String,
    val hub_flip_subtitle: String,
    val hub_flip_title: String,
    val hub_headphones_subtitle: String,
    val hub_headphones_title: String,
    val hub_insights_subtitle: String,
    val hub_insights_title: String,
    val hub_instagram_subtitle: String,
    val hub_instagram_title: String,
    val hub_jukebox_subtitle: String,
    val hub_jukebox_title: String,
    val hub_karaoke_subtitle: String,
    val hub_karaoke_title: String,
    val hub_mood_subtitle: String,
    val hub_mood_title: String,
    val hub_oled_subtitle: String,
    val hub_oled_title: String,
    val hub_party_subtitle: String,
    val hub_party_title: String,
    val hub_quiz_subtitle: String,
    val hub_quiz_title: String,
    val hub_radar_subtitle: String,
    val hub_radar_title: String,
    val hub_roulette_subtitle: String,
    val hub_roulette_title: String,
    val hub_shake_subtitle: String,
    val hub_shake_title: String,
    val hub_shield_subtitle: String,
    val hub_shield_title: String,
    val hub_sleep_subtitle: String,
    val hub_sleep_title: String,
    val hub_stem_subtitle: String,
    val hub_stem_title: String,
    val hub_story_subtitle: String,
    val hub_story_title: String,
    val hub_themes_subtitle: String,
    val hub_themes_title: String,
    val hub_tiktok_subtitle: String,
    val hub_tiktok_title: String,
    val hub_tournament_subtitle: String,
    val hub_tournament_title: String,
    val hub_viral_subtitle: String,
    val hub_viral_title: String,
    val hub_whatsapp_subtitle: String,
    val hub_whatsapp_title: String,
    val hub_wifi_subtitle: String,
    val hub_wifi_title: String,
    val hub_zap_subtitle: String,
    val hub_zap_title: String
)

@Composable
internal fun rememberHubToolTexts(): HubToolTexts = HubToolTexts(
        hub_air_subtitle = stringResource(R.string.hub_air_subtitle),
        hub_air_title = stringResource(R.string.hub_air_title),
        hub_alarm_subtitle = stringResource(R.string.hub_alarm_subtitle),
        hub_alarm_title = stringResource(R.string.hub_alarm_title),
        hub_ambience_subtitle = stringResource(R.string.hub_ambience_subtitle),
        hub_ambience_title = stringResource(R.string.hub_ambience_title),
        hub_binaural_subtitle = stringResource(R.string.hub_binaural_subtitle),
        hub_binaural_title = stringResource(R.string.hub_binaural_title),
        hub_bpm_subtitle = stringResource(R.string.hub_bpm_subtitle),
        hub_bpm_title = stringResource(R.string.hub_bpm_title),
        hub_bubble_subtitle = stringResource(R.string.hub_bubble_subtitle),
        hub_bubble_title = stringResource(R.string.hub_bubble_title),
        hub_capsule_subtitle = stringResource(R.string.hub_capsule_subtitle),
        hub_capsule_title = stringResource(R.string.hub_capsule_title),
        hub_covers_subtitle = stringResource(R.string.hub_covers_subtitle),
        hub_covers_title = stringResource(R.string.hub_covers_title),
        hub_diagnostic_subtitle = stringResource(R.string.hub_diagnostic_subtitle),
        hub_diagnostic_title = stringResource(R.string.hub_diagnostic_title),
        hub_dj_subtitle = stringResource(R.string.hub_dj_subtitle),
        hub_dj_title = stringResource(R.string.hub_dj_title),
        hub_extractor_subtitle = stringResource(R.string.hub_extractor_subtitle),
        hub_extractor_title = stringResource(R.string.hub_extractor_title),
        hub_facebook_subtitle = stringResource(R.string.hub_facebook_subtitle),
        hub_facebook_title = stringResource(R.string.hub_facebook_title),
        hub_flashlight_subtitle = stringResource(R.string.hub_flashlight_subtitle),
        hub_flashlight_title = stringResource(R.string.hub_flashlight_title),
        hub_flip_subtitle = stringResource(R.string.hub_flip_subtitle),
        hub_flip_title = stringResource(R.string.hub_flip_title),
        hub_headphones_subtitle = stringResource(R.string.hub_headphones_subtitle),
        hub_headphones_title = stringResource(R.string.hub_headphones_title),
        hub_insights_subtitle = stringResource(R.string.hub_insights_subtitle),
        hub_insights_title = stringResource(R.string.hub_insights_title),
        hub_instagram_subtitle = stringResource(R.string.hub_instagram_subtitle),
        hub_instagram_title = stringResource(R.string.hub_instagram_title),
        hub_jukebox_subtitle = stringResource(R.string.hub_jukebox_subtitle),
        hub_jukebox_title = stringResource(R.string.hub_jukebox_title),
        hub_karaoke_subtitle = stringResource(R.string.hub_karaoke_subtitle),
        hub_karaoke_title = stringResource(R.string.hub_karaoke_title),
        hub_mood_subtitle = stringResource(R.string.hub_mood_subtitle),
        hub_mood_title = stringResource(R.string.hub_mood_title),
        hub_oled_subtitle = stringResource(R.string.hub_oled_subtitle),
        hub_oled_title = stringResource(R.string.hub_oled_title),
        hub_party_subtitle = stringResource(R.string.hub_party_subtitle),
        hub_party_title = stringResource(R.string.hub_party_title),
        hub_quiz_subtitle = stringResource(R.string.hub_quiz_subtitle),
        hub_quiz_title = stringResource(R.string.hub_quiz_title),
        hub_radar_subtitle = stringResource(R.string.hub_radar_subtitle),
        hub_radar_title = stringResource(R.string.hub_radar_title),
        hub_roulette_subtitle = stringResource(R.string.hub_roulette_subtitle),
        hub_roulette_title = stringResource(R.string.hub_roulette_title),
        hub_shake_subtitle = stringResource(R.string.hub_shake_subtitle),
        hub_shake_title = stringResource(R.string.hub_shake_title),
        hub_shield_subtitle = stringResource(R.string.hub_shield_subtitle),
        hub_shield_title = stringResource(R.string.hub_shield_title),
        hub_sleep_subtitle = stringResource(R.string.hub_sleep_subtitle),
        hub_sleep_title = stringResource(R.string.hub_sleep_title),
        hub_stem_subtitle = stringResource(R.string.hub_stem_subtitle),
        hub_stem_title = stringResource(R.string.hub_stem_title),
        hub_story_subtitle = stringResource(R.string.hub_story_subtitle),
        hub_story_title = stringResource(R.string.hub_story_title),
        hub_themes_subtitle = stringResource(R.string.hub_themes_subtitle),
        hub_themes_title = stringResource(R.string.hub_themes_title),
        hub_tiktok_subtitle = stringResource(R.string.hub_tiktok_subtitle),
        hub_tiktok_title = stringResource(R.string.hub_tiktok_title),
        hub_tournament_subtitle = stringResource(R.string.hub_tournament_subtitle),
        hub_tournament_title = stringResource(R.string.hub_tournament_title),
        hub_viral_subtitle = stringResource(R.string.hub_viral_subtitle),
        hub_viral_title = stringResource(R.string.hub_viral_title),
        hub_whatsapp_subtitle = stringResource(R.string.hub_whatsapp_subtitle),
        hub_whatsapp_title = stringResource(R.string.hub_whatsapp_title),
        hub_wifi_subtitle = stringResource(R.string.hub_wifi_subtitle),
        hub_wifi_title = stringResource(R.string.hub_wifi_title),
        hub_zap_subtitle = stringResource(R.string.hub_zap_subtitle),
        hub_zap_title = stringResource(R.string.hub_zap_title)
)

/** Catálogo completo de herramientas del DaVE Hub, separado de la hoja para poder testearlo y mantenerlo. */
internal fun buildHubTools(
    isFlashlightActive: Boolean,
    isVirtualDjActive: Boolean,
    isWifiServerRunning: Boolean,
    isBubbleActive: Boolean,
    isAirGesturesActive: Boolean,
    isShakeActive: Boolean,
    isSleepSensorActive: Boolean,
    isFlipToPauseActive: Boolean,
    texts: HubToolTexts,
    actions: HubToolActions
): List<HubToolItem> = listOf(
            // 1. Descargas & Redes
            HubToolItem(
                id = "tiktok",
                title = texts.hub_tiktok_title,
                subtitle = texts.hub_tiktok_subtitle,
                icon = Icons.Default.MusicNote,
                category = DeathNoteHubLogic.CATEGORY_DOWNLOADS,
                onClick = actions.onOpenTikTok
            ),
            HubToolItem(
                id = "instagram",
                title = texts.hub_instagram_title,
                subtitle = texts.hub_instagram_subtitle,
                icon = Icons.Default.CameraAlt,
                category = DeathNoteHubLogic.CATEGORY_DOWNLOADS,
                onClick = actions.onOpenInstagram
            ),
            HubToolItem(
                id = "facebook",
                title = texts.hub_facebook_title,
                subtitle = texts.hub_facebook_subtitle,
                icon = Icons.Default.VideoLibrary,
                category = DeathNoteHubLogic.CATEGORY_DOWNLOADS,
                onClick = actions.onOpenFacebook
            ),
            HubToolItem(
                id = "whatsapp",
                title = texts.hub_whatsapp_title,
                subtitle = texts.hub_whatsapp_subtitle,
                icon = Icons.AutoMirrored.Filled.Chat,
                category = DeathNoteHubLogic.CATEGORY_DOWNLOADS,
                onClick = actions.onOpenWhatsAppStatus
            ),
            HubToolItem(
                id = "extractor",
                title = texts.hub_extractor_title,
                subtitle = texts.hub_extractor_subtitle,
                icon = Icons.Default.Movie,
                category = DeathNoteHubLogic.CATEGORY_DOWNLOADS,
                onClick = actions.onOpenVideoExtractor
            ),

            // 2. Audio Lab
            HubToolItem(
                id = "stem_mixer",
                title = texts.hub_stem_title,
                subtitle = texts.hub_stem_subtitle,
                icon = Icons.Default.Tune,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = actions.onOpenStemMixer
            ),
            HubToolItem(
                id = "viral_studio",
                title = texts.hub_viral_title,
                subtitle = texts.hub_viral_subtitle,
                icon = Icons.Default.GraphicEq,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = actions.onOpenViralStudio
            ),
            HubToolItem(
                id = "zap_dj",
                title = texts.hub_zap_title,
                subtitle = texts.hub_zap_subtitle,
                icon = Icons.Default.Bolt,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = actions.onOpenZap
            ),
            HubToolItem(
                id = "binaural",
                title = texts.hub_binaural_title,
                subtitle = texts.hub_binaural_subtitle,
                icon = Icons.Default.Psychology,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = actions.onOpenBinaural
            ),
            HubToolItem(
                id = "ambience",
                title = texts.hub_ambience_title,
                subtitle = texts.hub_ambience_subtitle,
                icon = Icons.Default.WaterDrop,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = actions.onOpenRelaxAmbience
            ),
            HubToolItem(
                id = "headphones",
                title = texts.hub_headphones_title,
                subtitle = texts.hub_headphones_subtitle,
                icon = Icons.Default.Headphones,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = actions.onOpenHeadphones
            ),
            HubToolItem(
                id = "bpm_workout",
                title = texts.hub_bpm_title,
                subtitle = texts.hub_bpm_subtitle,
                icon = Icons.Default.Timer,
                category = DeathNoteHubLogic.CATEGORY_AUDIO,
                onClick = actions.onOpenBpmWorkout
            ),

            // 3. Fiesta & Juegos
            HubToolItem(
                id = "party_link",
                title = texts.hub_party_title,
                subtitle = texts.hub_party_subtitle,
                icon = Icons.Default.Radio,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = actions.onOpenPartyLink
            ),
            HubToolItem(
                id = "karaoke",
                title = texts.hub_karaoke_title,
                subtitle = texts.hub_karaoke_subtitle,
                icon = Icons.Default.Mic,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = actions.onOpenKaraoke
            ),
            HubToolItem(
                id = "quiz",
                title = texts.hub_quiz_title,
                subtitle = texts.hub_quiz_subtitle,
                icon = Icons.Default.SportsEsports,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = actions.onOpenQuiz
            ),
            HubToolItem(
                id = "roulette",
                title = texts.hub_roulette_title,
                subtitle = texts.hub_roulette_subtitle,
                icon = Icons.Default.Casino,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = actions.onOpenRoulette
            ),
            HubToolItem(
                id = "tournament",
                title = texts.hub_tournament_title,
                subtitle = texts.hub_tournament_subtitle,
                icon = Icons.Default.Casino,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = actions.onOpenTournament
            ),
            HubToolItem(
                id = "mood_wheel",
                title = texts.hub_mood_title,
                subtitle = texts.hub_mood_subtitle,
                icon = Icons.Default.AutoAwesome,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = actions.onOpenMoodWheel
            ),
            HubToolItem(
                id = "flashlight",
                title = texts.hub_flashlight_title,
                subtitle = texts.hub_flashlight_subtitle,
                icon = Icons.Default.FlashlightOn,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                isActive = isFlashlightActive,
                onClick = actions.onToggleFlashlight
            ),
            HubToolItem(
                id = "virtual_dj",
                title = texts.hub_dj_title,
                subtitle = texts.hub_dj_subtitle,
                icon = Icons.Default.RecordVoiceOver,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                isActive = isVirtualDjActive,
                onClick = actions.onToggleVirtualDj
            ),
            HubToolItem(
                id = "jukebox",
                title = texts.hub_jukebox_title,
                subtitle = texts.hub_jukebox_subtitle,
                icon = Icons.Default.AutoAwesome,
                category = DeathNoteHubLogic.CATEGORY_PARTY,
                onClick = actions.onOpenJukebox
            ),

            // 4. Utilidades
            HubToolItem(
                id = "radar",
                title = texts.hub_radar_title,
                subtitle = texts.hub_radar_subtitle,
                icon = Icons.Default.Radar,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenRadar
            ),
            HubToolItem(
                id = "insights",
                title = texts.hub_insights_title,
                subtitle = texts.hub_insights_subtitle,
                icon = Icons.Default.GraphicEq,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenInsights
            ),
            HubToolItem(
                id = "time_capsule",
                title = texts.hub_capsule_title,
                subtitle = texts.hub_capsule_subtitle,
                icon = Icons.Default.AutoAwesome,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenTimeCapsule
            ),
            HubToolItem(
                id = "alarm",
                title = texts.hub_alarm_title,
                subtitle = texts.hub_alarm_subtitle,
                icon = Icons.Default.NotificationsActive,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenAlarm
            ),
            HubToolItem(
                id = "covers",
                title = texts.hub_covers_title,
                subtitle = texts.hub_covers_subtitle,
                icon = Icons.Default.Image,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenBatchCovers
            ),
            HubToolItem(
                id = "diagnostic",
                title = texts.hub_diagnostic_title,
                subtitle = texts.hub_diagnostic_subtitle,
                icon = Icons.Default.Handyman,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenDiagnostic
            ),
            HubToolItem(
                id = "wifi_server",
                title = texts.hub_wifi_title,
                subtitle = texts.hub_wifi_subtitle,
                icon = Icons.Default.Wifi,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isWifiServerRunning,
                onClick = actions.onToggleWifiServer
            ),
            HubToolItem(
                id = "story_maker",
                title = texts.hub_story_title,
                subtitle = texts.hub_story_subtitle,
                icon = Icons.Default.ContentCut,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenStoryMaker
            ),
            HubToolItem(
                id = "folder_shield",
                title = texts.hub_shield_title,
                subtitle = texts.hub_shield_subtitle,
                icon = Icons.Default.Security,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenFolderShield
            ),
            HubToolItem(
                id = "bubble",
                title = texts.hub_bubble_title,
                subtitle = texts.hub_bubble_subtitle,
                icon = Icons.Default.MusicNote,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isBubbleActive,
                onClick = actions.onToggleBubble
            ),
            HubToolItem(
                id = "air_gestures",
                title = texts.hub_air_title,
                subtitle = texts.hub_air_subtitle,
                icon = Icons.Default.Tune,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isAirGesturesActive,
                onClick = actions.onToggleAirGestures
            ),
            HubToolItem(
                id = "shake",
                title = texts.hub_shake_title,
                subtitle = texts.hub_shake_subtitle,
                icon = Icons.Default.Shuffle,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isShakeActive,
                onClick = actions.onToggleShake
            ),
            HubToolItem(
                id = "sleep_sensor",
                title = texts.hub_sleep_title,
                subtitle = texts.hub_sleep_subtitle,
                icon = Icons.Default.Timer,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isSleepSensorActive,
                onClick = actions.onToggleSleepSensor
            ),
            HubToolItem(
                id = "flip_to_pause",
                title = texts.hub_flip_title,
                subtitle = texts.hub_flip_subtitle,
                icon = Icons.Default.ScreenRotation,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                isActive = isFlipToPauseActive,
                onClick = actions.onToggleFlipToPause
            ),
            HubToolItem(
                id = "themes",
                title = texts.hub_themes_title,
                subtitle = texts.hub_themes_subtitle,
                icon = Icons.Default.Palette,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenThemes
            ),
            HubToolItem(
                id = "oled_saver",
                title = texts.hub_oled_title,
                subtitle = texts.hub_oled_subtitle,
                icon = Icons.Default.BatteryChargingFull,
                category = DeathNoteHubLogic.CATEGORY_UTILITIES,
                onClick = actions.onOpenOledSaver
            )
        )

