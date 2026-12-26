package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.auraplayer.ui.theme.UiTextScale

class SettingsManager private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("dave_settings_prefs", Context.MODE_PRIVATE)

    // State holders for Compose reactivity
    var fadePlayback by mutableStateOf(prefs.getBoolean(KEY_FADE_PLAYBACK, true))
        private set

    var pauseOnHeadphonesDisconnect by mutableStateOf(prefs.getBoolean(KEY_PAUSE_ON_HEADPHONES_DISCONNECT, true))
        private set

    var resumeOnHeadphonesConnect by mutableStateOf(prefs.getBoolean(KEY_RESUME_ON_HEADPHONES_CONNECT, false))
        private set

    var hideShortAudioDurationSec by mutableIntStateOf(prefs.getInt(KEY_HIDE_SHORT_AUDIO_SEC, 30))
        private set

    var hapticFeedbackEnabled by mutableStateOf(prefs.getBoolean(KEY_HAPTIC_ENABLED, true))
        private set

    var playerGesturesEnabled by mutableStateOf(prefs.getBoolean(KEY_PLAYER_GESTURES, true))
        private set

    var keepScreenOnInPlayer by mutableStateOf(prefs.getBoolean(KEY_KEEP_SCREEN_ON, false))
        private set

    var dynamicPaletteEnabled by mutableStateOf(prefs.getBoolean(KEY_DYNAMIC_PALETTE, true))
        private set

    var isDynamicColor by mutableStateOf(prefs.getBoolean(KEY_DYNAMIC_COLOR, false))
        private set

    var visualizerSensitivity by mutableFloatStateOf(prefs.getFloat(KEY_VISUALIZER_SENSITIVITY, 1.0f))
        private set

    var notifyUpdates by mutableStateOf(prefs.getBoolean(KEY_NOTIFY_UPDATES, true))
        private set

    var flipToPause by mutableStateOf(prefs.getBoolean(KEY_FLIP_TO_PAUSE, false))
        private set

    // Mantenimiento: limpieza automática de caché y copias de seguridad semanales
    var autoCleanCacheEnabled by mutableStateOf(prefs.getBoolean(KEY_AUTO_CLEAN_CACHE, true))
        private set

    var cacheLimitMb by mutableIntStateOf(prefs.getInt(KEY_CACHE_LIMIT_MB, 200))
        private set

    var autoBackupEnabled by mutableStateOf(prefs.getBoolean(KEY_AUTO_BACKUP, true))
        private set

    // v7.5.0: accesibilidad, letra en bloqueo, descargas inteligentes, widget, nube y reconocimiento
    // v7.6.13: escala de texto Normal / Grande / Extra grande con migración desde large_text_enabled
    var textScale by mutableStateOf(readTextScale())
        private set

    val largeTextEnabled: Boolean
        get() = textScale != UiTextScale.NORMAL

    var lyricsOnLockScreen by mutableStateOf(prefs.getBoolean(KEY_LYRICS_LOCK, false))
        private set

    var downloadWifiOnly by mutableStateOf(prefs.getBoolean(KEY_DL_WIFI_ONLY, false))
        private set

    var updateWifiOnly by mutableStateOf(prefs.getBoolean(KEY_UPDATE_WIFI_ONLY, false))
        private set

    var maxConcurrentDownloads by mutableIntStateOf(prefs.getInt(KEY_DL_MAX_CONCURRENT, 2))
        private set

    var downloadAutoRetry by mutableStateOf(prefs.getBoolean(KEY_DL_AUTO_RETRY, true))
        private set

    var autoDownloadFavorites by mutableStateOf(prefs.getBoolean(KEY_DL_AUTO_FAV, false))
        private set

    var widgetStyle by mutableStateOf(prefs.getString(KEY_WIDGET_STYLE, "dark") ?: "dark")
        private set

    var cloudBackupTreeUri by mutableStateOf(prefs.getString(KEY_CLOUD_TREE_URI, "") ?: "")
        private set

    var auddToken by mutableStateOf(prefs.getString(KEY_AUDD_TOKEN, "") ?: "")
        private set

    fun updateLargeTextEnabled(enabled: Boolean) {
        updateTextScale(if (enabled) UiTextScale.LARGE else UiTextScale.NORMAL)
    }

    fun updateTextScale(scale: UiTextScale) {
        textScale = scale
        prefs.edit()
            .putString(KEY_TEXT_SCALE, scale.key)
            .putBoolean(KEY_LARGE_TEXT, scale != UiTextScale.NORMAL)
            .apply()
    }

    private fun readTextScale(): UiTextScale {
        val stored = prefs.getString(KEY_TEXT_SCALE, null)
        if (stored != null) return UiTextScale.fromKey(stored)
        return if (prefs.getBoolean(KEY_LARGE_TEXT, false)) UiTextScale.LARGE else UiTextScale.NORMAL
    }

    fun updateLyricsOnLockScreen(enabled: Boolean) {
        lyricsOnLockScreen = enabled
        prefs.edit().putBoolean(KEY_LYRICS_LOCK, enabled).apply()
    }

    fun updateDownloadWifiOnly(enabled: Boolean) {
        downloadWifiOnly = enabled
        prefs.edit().putBoolean(KEY_DL_WIFI_ONLY, enabled).apply()
    }

    fun updateUpdateWifiOnly(enabled: Boolean) {
        updateWifiOnly = enabled
        prefs.edit().putBoolean(KEY_UPDATE_WIFI_ONLY, enabled).apply()
    }

    fun updateMaxConcurrentDownloads(count: Int) {
        maxConcurrentDownloads = count.coerceIn(1, 4)
        prefs.edit().putInt(KEY_DL_MAX_CONCURRENT, maxConcurrentDownloads).apply()
    }

    fun updateDownloadAutoRetry(enabled: Boolean) {
        downloadAutoRetry = enabled
        prefs.edit().putBoolean(KEY_DL_AUTO_RETRY, enabled).apply()
    }

    fun updateAutoDownloadFavorites(enabled: Boolean) {
        autoDownloadFavorites = enabled
        prefs.edit().putBoolean(KEY_DL_AUTO_FAV, enabled).apply()
    }

    fun updateWidgetStyle(style: String) {
        widgetStyle = style
        prefs.edit().putString(KEY_WIDGET_STYLE, style).apply()
    }

    fun updateCloudBackupTreeUri(uri: String) {
        cloudBackupTreeUri = uri
        prefs.edit().putString(KEY_CLOUD_TREE_URI, uri).apply()
    }

    fun updateAuddToken(token: String) {
        auddToken = token.trim()
        prefs.edit().putString(KEY_AUDD_TOKEN, auddToken).apply()
    }

    // Phase 3 Death Note: modo L (paleta fría, arte monocromo, sin sello rojo)
    var lModeEnabled by mutableStateOf(prefs.getBoolean(KEY_L_MODE, false))
        private set

    fun setLMode(enabled: Boolean) {
        lModeEnabled = enabled
        prefs.edit()
            .putBoolean(KEY_L_MODE, enabled)
            .putLong("l_mode_updated_at", System.currentTimeMillis())
            .apply()
        CloudSyncEvents.notifyChanged()
    }

    fun setLModeFromSync(enabled: Boolean, updatedAt: Long) {
        CloudSyncEvents.suppressing {
            lModeEnabled = enabled
            prefs.edit()
                .putBoolean(KEY_L_MODE, enabled)
                .putLong("l_mode_updated_at", updatedAt)
                .apply()
        }
    }

    fun getLModeUpdatedAt(): Long = prefs.getLong("l_mode_updated_at", 0L)

    // Phase 3: Shinigami Eyes (null = preferencia no fijada; creador ON por defecto)
    var shinigamiEyesPreference: Boolean? by mutableStateOf(
        if (prefs.contains(KEY_SHINIGAMI_EYES)) prefs.getBoolean(KEY_SHINIGAMI_EYES, false) else null
    )
        private set

    fun isShinigamiEyesEnabled(isCreator: Boolean): Boolean =
        shinigamiEyesPreference ?: isCreator

    fun setShinigamiEyes(enabled: Boolean) {
        shinigamiEyesPreference = enabled
        prefs.edit()
            .putBoolean(KEY_SHINIGAMI_EYES, enabled)
            .putLong("shinigami_eyes_updated_at", System.currentTimeMillis())
            .apply()
        CloudSyncEvents.notifyChanged()
    }

    fun setShinigamiEyesFromSync(enabled: Boolean?, updatedAt: Long) {
        CloudSyncEvents.suppressing {
            shinigamiEyesPreference = enabled
            val editor = prefs.edit()
            if (enabled != null) {
                editor.putBoolean(KEY_SHINIGAMI_EYES, enabled)
            } else {
                editor.remove(KEY_SHINIGAMI_EYES)
            }
            editor.putLong("shinigami_eyes_updated_at", updatedAt).apply()
        }
    }

    fun getShinigamiEyesUpdatedAt(): Long = prefs.getLong("shinigami_eyes_updated_at", 0L)

    fun setFlipToPauseEnabled(enabled: Boolean) {
        flipToPause = enabled
        prefs.edit().putBoolean(KEY_FLIP_TO_PAUSE, enabled).apply()
    }

    var volumeLongPressSkip by mutableStateOf(prefs.getBoolean(KEY_VOLUME_LONG_PRESS_SKIP, true))
        private set

    fun setVolumeLongPressSkipEnabled(enabled: Boolean) {
        volumeLongPressSkip = enabled
        prefs.edit().putBoolean(KEY_VOLUME_LONG_PRESS_SKIP, enabled).apply()
    }

    var autoEqBluetooth by mutableStateOf(prefs.getBoolean(KEY_AUTO_EQ_BLUETOOTH, true))
        private set

    fun setAutoEqBluetoothEnabled(enabled: Boolean) {
        autoEqBluetooth = enabled
        prefs.edit().putBoolean(KEY_AUTO_EQ_BLUETOOTH, enabled).apply()
    }

    var nightSanctuaryAutoTheme by mutableStateOf(prefs.getBoolean(KEY_NIGHT_SANCTUARY_AUTO, false))
        private set

    fun setNightSanctuaryAutoThemeEnabled(enabled: Boolean) {
        nightSanctuaryAutoTheme = enabled
        prefs.edit().putBoolean(KEY_NIGHT_SANCTUARY_AUTO, enabled).apply()
    }

    var soulseekEnabled by mutableStateOf(prefs.getBoolean(KEY_SOULSEEK_ENABLED, true))
        private set

    var soulseekMode by mutableStateOf(prefs.getString(KEY_SOULSEEK_MODE, "direct") ?: "direct")
        private set

    var soulseekUsername by mutableStateOf(prefs.getString(KEY_SOULSEEK_USERNAME, "").orEmpty())
        private set

    var soulseekPassword by mutableStateOf(prefs.getString(KEY_SOULSEEK_PASSWORD, "").orEmpty())
        private set

    var slskdUrl by mutableStateOf(prefs.getString(KEY_SLSKD_URL, "") ?: "")
        private set

    var slskdApiKey by mutableStateOf(prefs.getString(KEY_SLSKD_API_KEY, "") ?: "")
        private set

    fun setSoulseekIntegrationEnabled(enabled: Boolean) {
        soulseekEnabled = enabled
        prefs.edit().putBoolean(KEY_SOULSEEK_ENABLED, enabled).apply()
    }

    fun updateSoulseekConfig(
        mode: String,
        username: String,
        password: String,
        slskdServerUrl: String,
        slskdKey: String
    ) {
        soulseekMode = mode.ifBlank { "direct" }
        soulseekUsername = username.trim()
        soulseekPassword = password
        slskdUrl = slskdServerUrl.trim().trimEnd('/')
        slskdApiKey = slskdKey.trim()
        prefs.edit()
            .putString(KEY_SOULSEEK_MODE, soulseekMode)
            .putString(KEY_SOULSEEK_USERNAME, soulseekUsername)
            .putString(KEY_SOULSEEK_PASSWORD, soulseekPassword)
            .putString(KEY_SLSKD_URL, slskdUrl)
            .putString(KEY_SLSKD_API_KEY, slskdApiKey)
            .apply()
    }

    fun setFadePlaybackEnabled(enabled: Boolean) {
        fadePlayback = enabled
        prefs.edit().putBoolean(KEY_FADE_PLAYBACK, enabled).apply()
    }

    fun setPauseOnHeadphonesDisconnectEnabled(enabled: Boolean) {
        pauseOnHeadphonesDisconnect = enabled
        prefs.edit().putBoolean(KEY_PAUSE_ON_HEADPHONES_DISCONNECT, enabled).apply()
    }

    fun setResumeOnHeadphonesConnectEnabled(enabled: Boolean) {
        resumeOnHeadphonesConnect = enabled
        prefs.edit().putBoolean(KEY_RESUME_ON_HEADPHONES_CONNECT, enabled).apply()
    }

    fun setHideShortAudioSec(seconds: Int) {
        hideShortAudioDurationSec = seconds
        prefs.edit().putInt(KEY_HIDE_SHORT_AUDIO_SEC, seconds).apply()
    }

    fun setHapticEnabled(enabled: Boolean) {
        hapticFeedbackEnabled = enabled
        prefs.edit().putBoolean(KEY_HAPTIC_ENABLED, enabled).apply()
    }

    fun updatePlayerGesturesEnabled(enabled: Boolean) {
        playerGesturesEnabled = enabled
        prefs.edit().putBoolean(KEY_PLAYER_GESTURES, enabled).apply()
    }

    fun setKeepScreenOnInPlayerEnabled(enabled: Boolean) {
        keepScreenOnInPlayer = enabled
        prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, enabled).apply()
    }

    fun setDynamicPalette(enabled: Boolean) {
        dynamicPaletteEnabled = enabled
        prefs.edit().putBoolean(KEY_DYNAMIC_PALETTE, enabled).apply()
    }

    fun isDynamicColorEnabled(): Boolean = isDynamicColor

    fun setDynamicColorEnabled(enabled: Boolean) {
        isDynamicColor = enabled
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
    }

    fun setVisualizerSensitivityValue(value: Float) {
        visualizerSensitivity = value
        prefs.edit().putFloat(KEY_VISUALIZER_SENSITIVITY, value).apply()
    }

    fun setNotifyUpdatesEnabled(enabled: Boolean) {
        notifyUpdates = enabled
        prefs.edit().putBoolean(KEY_NOTIFY_UPDATES, enabled).apply()
    }

    fun setAutoCleanCache(enabled: Boolean) {
        autoCleanCacheEnabled = enabled
        prefs.edit().putBoolean(KEY_AUTO_CLEAN_CACHE, enabled).apply()
    }

    fun setCacheLimit(mb: Int) {
        cacheLimitMb = mb.coerceIn(50, 4096)
        prefs.edit().putInt(KEY_CACHE_LIMIT_MB, cacheLimitMb).apply()
    }

    fun setAutoBackup(enabled: Boolean) {
        autoBackupEnabled = enabled
        prefs.edit().putBoolean(KEY_AUTO_BACKUP, enabled).apply()
    }

    // v8.1 UI: Ajustes simples, densidad, cuadrícula, enfoque, gestos, contraste y OLED.
    var settingsSimpleMode by mutableStateOf(prefs.getBoolean(KEY_SETTINGS_SIMPLE_MODE, false))
        private set

    var compactDensity by mutableStateOf(prefs.getBoolean(KEY_COMPACT_DENSITY, false))
        private set

    var albumGridView by mutableStateOf(prefs.getBoolean(KEY_ALBUM_GRID_VIEW, false))
        private set

    var focusModeEnabled by mutableStateOf(prefs.getBoolean(KEY_FOCUS_MODE, false))
        private set

    var focusHideArtwork by mutableStateOf(prefs.getBoolean(KEY_FOCUS_HIDE_ART, true))
        private set

    var focusHideLyrics by mutableStateOf(prefs.getBoolean(KEY_FOCUS_HIDE_LYRICS, false))
        private set

    var focusHideSecondaryControls by mutableStateOf(prefs.getBoolean(KEY_FOCUS_HIDE_SECONDARY, true))
        private set

    var gestureVolumeEnabled by mutableStateOf(prefs.getBoolean(KEY_GESTURE_VOLUME, true))
        private set

    var gestureBrightnessEnabled by mutableStateOf(prefs.getBoolean(KEY_GESTURE_BRIGHTNESS, true))
        private set

    var gestureDoubleTapEnabled by mutableStateOf(prefs.getBoolean(KEY_GESTURE_DOUBLE_TAP, true))
        private set

    var gestureSwipeTrackEnabled by mutableStateOf(prefs.getBoolean(KEY_GESTURE_SWIPE_TRACK, true))
        private set

    var highContrastEnabled by mutableStateOf(prefs.getBoolean(KEY_HIGH_CONTRAST, false))
        private set

    var reduceTransparencyEnabled by mutableStateOf(prefs.getBoolean(KEY_REDUCE_TRANSPARENCY, false))
        private set

    var oledPureBlack by mutableStateOf(prefs.getBoolean(KEY_OLED_PURE_BLACK, false))
        private set

    var limitedHudAccentEnabled by mutableStateOf(prefs.getBoolean(KEY_LIMITED_HUD_ACCENT, false))
        private set

    var widgetShowArtwork by mutableStateOf(prefs.getBoolean(KEY_WIDGET_SHOW_ARTWORK, true))
        private set

    var widgetShowSecondaryText by mutableStateOf(prefs.getBoolean(KEY_WIDGET_SHOW_SECONDARY, true))
        private set

    fun updateSettingsSimpleMode(enabled: Boolean) {
        settingsSimpleMode = enabled
        prefs.edit().putBoolean(KEY_SETTINGS_SIMPLE_MODE, enabled).apply()
    }

    fun updateCompactDensity(enabled: Boolean) {
        compactDensity = enabled
        prefs.edit().putBoolean(KEY_COMPACT_DENSITY, enabled).apply()
    }

    fun updateAlbumGridView(enabled: Boolean) {
        albumGridView = enabled
        prefs.edit().putBoolean(KEY_ALBUM_GRID_VIEW, enabled).apply()
    }

    fun updateFocusModeEnabled(enabled: Boolean) {
        focusModeEnabled = enabled
        prefs.edit().putBoolean(KEY_FOCUS_MODE, enabled).apply()
    }

    fun updateFocusHideArtwork(enabled: Boolean) {
        focusHideArtwork = enabled
        prefs.edit().putBoolean(KEY_FOCUS_HIDE_ART, enabled).apply()
    }

    fun updateFocusHideLyrics(enabled: Boolean) {
        focusHideLyrics = enabled
        prefs.edit().putBoolean(KEY_FOCUS_HIDE_LYRICS, enabled).apply()
    }

    fun updateFocusHideSecondaryControls(enabled: Boolean) {
        focusHideSecondaryControls = enabled
        prefs.edit().putBoolean(KEY_FOCUS_HIDE_SECONDARY, enabled).apply()
    }

    fun updateGestureVolumeEnabled(enabled: Boolean) {
        gestureVolumeEnabled = enabled
        prefs.edit().putBoolean(KEY_GESTURE_VOLUME, enabled).apply()
    }

    fun updateGestureBrightnessEnabled(enabled: Boolean) {
        gestureBrightnessEnabled = enabled
        prefs.edit().putBoolean(KEY_GESTURE_BRIGHTNESS, enabled).apply()
    }

    fun updateGestureDoubleTapEnabled(enabled: Boolean) {
        gestureDoubleTapEnabled = enabled
        prefs.edit().putBoolean(KEY_GESTURE_DOUBLE_TAP, enabled).apply()
    }

    fun updateGestureSwipeTrackEnabled(enabled: Boolean) {
        gestureSwipeTrackEnabled = enabled
        prefs.edit().putBoolean(KEY_GESTURE_SWIPE_TRACK, enabled).apply()
    }

    fun updateHighContrastEnabled(enabled: Boolean) {
        highContrastEnabled = enabled
        prefs.edit().putBoolean(KEY_HIGH_CONTRAST, enabled).apply()
    }

    fun updateReduceTransparencyEnabled(enabled: Boolean) {
        reduceTransparencyEnabled = enabled
        prefs.edit().putBoolean(KEY_REDUCE_TRANSPARENCY, enabled).apply()
    }

    fun updateOledPureBlack(enabled: Boolean) {
        oledPureBlack = enabled
        prefs.edit().putBoolean(KEY_OLED_PURE_BLACK, enabled).apply()
    }

    fun updateLimitedHudAccentEnabled(enabled: Boolean) {
        limitedHudAccentEnabled = enabled
        prefs.edit().putBoolean(KEY_LIMITED_HUD_ACCENT, enabled).apply()
    }

    fun updateWidgetShowArtwork(enabled: Boolean) {
        widgetShowArtwork = enabled
        prefs.edit().putBoolean(KEY_WIDGET_SHOW_ARTWORK, enabled).apply()
    }

    fun updateWidgetShowSecondaryText(enabled: Boolean) {
        widgetShowSecondaryText = enabled
        prefs.edit().putBoolean(KEY_WIDGET_SHOW_SECONDARY, enabled).apply()
    }

    companion object {
        private const val KEY_FADE_PLAYBACK = "fade_playback"
        private const val KEY_PAUSE_ON_HEADPHONES_DISCONNECT = "pause_on_headphones_disconnect"
        private const val KEY_RESUME_ON_HEADPHONES_CONNECT = "resume_on_headphones_connect"
        private const val KEY_HIDE_SHORT_AUDIO_SEC = "hide_short_audio_sec"
        private const val KEY_HAPTIC_ENABLED = "haptic_enabled"
        private const val KEY_PLAYER_GESTURES = "player_gestures_enabled"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on_player"
        private const val KEY_DYNAMIC_PALETTE = "dynamic_palette_enabled"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color_enabled"
        private const val KEY_VISUALIZER_SENSITIVITY = "visualizer_sensitivity"
        private const val KEY_NOTIFY_UPDATES = "notify_updates"
        private const val KEY_FLIP_TO_PAUSE = "flip_to_pause_enabled"
        private const val KEY_AUTO_CLEAN_CACHE = "auto_clean_cache_enabled"
        private const val KEY_CACHE_LIMIT_MB = "cache_limit_mb"
        private const val KEY_AUTO_BACKUP = "auto_backup_enabled"
        private const val KEY_L_MODE = "l_mode_enabled"
        private const val KEY_SHINIGAMI_EYES = "shinigami_eyes_enabled"
        private const val KEY_VOLUME_LONG_PRESS_SKIP = "volume_long_press_skip"
        private const val KEY_AUTO_EQ_BLUETOOTH = "auto_eq_bluetooth"
        private const val KEY_NIGHT_SANCTUARY_AUTO = "night_sanctuary_auto"
        private const val KEY_SOULSEEK_ENABLED = "soulseek_enabled"
        private const val KEY_SOULSEEK_MODE = "soulseek_mode"
        private const val KEY_SOULSEEK_USERNAME = "soulseek_username"
        private const val KEY_SOULSEEK_PASSWORD = "soulseek_password"
        private const val KEY_SLSKD_URL = "slskd_url"
        private const val KEY_SLSKD_API_KEY = "slskd_api_key"
        private const val KEY_LARGE_TEXT = "large_text_enabled"
        private const val KEY_TEXT_SCALE = "ui_text_scale"
        private const val KEY_LYRICS_LOCK = "lyrics_on_lock_screen"
        private const val KEY_DL_WIFI_ONLY = "download_wifi_only"
        private const val KEY_UPDATE_WIFI_ONLY = "update_wifi_only"
        private const val KEY_DL_MAX_CONCURRENT = "download_max_concurrent"
        private const val KEY_DL_AUTO_RETRY = "download_auto_retry"
        private const val KEY_DL_AUTO_FAV = "auto_download_favorites"
        private const val KEY_WIDGET_STYLE = "widget_style"
        private const val KEY_CLOUD_TREE_URI = "cloud_backup_tree_uri"
        private const val KEY_AUDD_TOKEN = "audd_api_token"
        private const val KEY_SETTINGS_SIMPLE_MODE = "settings_simple_mode"
        private const val KEY_COMPACT_DENSITY = "compact_density_enabled"
        private const val KEY_ALBUM_GRID_VIEW = "album_grid_view_enabled"
        private const val KEY_FOCUS_MODE = "focus_mode_enabled"
        private const val KEY_FOCUS_HIDE_ART = "focus_hide_artwork"
        private const val KEY_FOCUS_HIDE_LYRICS = "focus_hide_lyrics"
        private const val KEY_FOCUS_HIDE_SECONDARY = "focus_hide_secondary_controls"
        private const val KEY_GESTURE_VOLUME = "gesture_volume_enabled"
        private const val KEY_GESTURE_BRIGHTNESS = "gesture_brightness_enabled"
        private const val KEY_GESTURE_DOUBLE_TAP = "gesture_double_tap_enabled"
        private const val KEY_GESTURE_SWIPE_TRACK = "gesture_swipe_track_enabled"
        private const val KEY_HIGH_CONTRAST = "high_contrast_enabled"
        private const val KEY_REDUCE_TRANSPARENCY = "reduce_transparency_enabled"
        private const val KEY_OLED_PURE_BLACK = "oled_pure_black_enabled"
        private const val KEY_LIMITED_HUD_ACCENT = "limited_hud_accent_enabled"
        private const val KEY_WIDGET_SHOW_ARTWORK = "widget_show_artwork"
        private const val KEY_WIDGET_SHOW_SECONDARY = "widget_show_secondary_text"

        @Volatile
        private var INSTANCE: SettingsManager? = null

        fun getInstance(context: Context): SettingsManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SettingsManager(context.applicationContext).also { INSTANCE = it }
            }
        }

        val instance: SettingsManager?
            get() = INSTANCE
    }
}
