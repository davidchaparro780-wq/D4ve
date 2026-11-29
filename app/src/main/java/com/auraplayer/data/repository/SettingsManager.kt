package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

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

    var soulseekUsername by mutableStateOf(
        prefs.getString(KEY_SOULSEEK_USERNAME, null) ?: run {
            val generated = "dave_slsk_${(10000..99999).random()}"
            prefs.edit().putString(KEY_SOULSEEK_USERNAME, generated).apply()
            generated
        }
    )
        private set

    var soulseekPassword by mutableStateOf(
        prefs.getString(KEY_SOULSEEK_PASSWORD, null) ?: run {
            val generated = "dave_${(100000..999999).random()}"
            prefs.edit().putString(KEY_SOULSEEK_PASSWORD, generated).apply()
            generated
        }
    )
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
        soulseekUsername = username.trim().ifBlank { soulseekUsername }
        soulseekPassword = password.ifBlank { soulseekPassword }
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

    companion object {
        private const val KEY_FADE_PLAYBACK = "fade_playback"
        private const val KEY_PAUSE_ON_HEADPHONES_DISCONNECT = "pause_on_headphones_disconnect"
        private const val KEY_RESUME_ON_HEADPHONES_CONNECT = "resume_on_headphones_connect"
        private const val KEY_HIDE_SHORT_AUDIO_SEC = "hide_short_audio_sec"
        private const val KEY_HAPTIC_ENABLED = "haptic_enabled"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on_player"
        private const val KEY_DYNAMIC_PALETTE = "dynamic_palette_enabled"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color_enabled"
        private const val KEY_VISUALIZER_SENSITIVITY = "visualizer_sensitivity"
        private const val KEY_NOTIFY_UPDATES = "notify_updates"
        private const val KEY_FLIP_TO_PAUSE = "flip_to_pause_enabled"
        private const val KEY_VOLUME_LONG_PRESS_SKIP = "volume_long_press_skip"
        private const val KEY_AUTO_EQ_BLUETOOTH = "auto_eq_bluetooth"
        private const val KEY_NIGHT_SANCTUARY_AUTO = "night_sanctuary_auto"
        private const val KEY_SOULSEEK_ENABLED = "soulseek_enabled"
        private const val KEY_SOULSEEK_MODE = "soulseek_mode"
        private const val KEY_SOULSEEK_USERNAME = "soulseek_username"
        private const val KEY_SOULSEEK_PASSWORD = "soulseek_password"
        private const val KEY_SLSKD_URL = "slskd_url"
        private const val KEY_SLSKD_API_KEY = "slskd_api_key"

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
