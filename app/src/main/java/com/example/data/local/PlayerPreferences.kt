package com.example.data.local

import android.content.Context
import android.content.SharedPreferences

/**
 * Lightweight user preferences stored in SharedPreferences so existing Room save data
 * (version 1) is never disturbed or destructively migrated.
 */
data class PlayerPrefsState(
    val autoThrottleEnabled: Boolean = false,
    val audioEnabled: Boolean = true,
    val audioVolume: Float = 0.80f,
    val hapticsEnabled: Boolean = true,
    val cameraShakeEnabled: Boolean = true
)

class PlayerPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): PlayerPrefsState = PlayerPrefsState(
        autoThrottleEnabled = prefs.getBoolean(KEY_AUTO_THROTTLE, false),
        audioEnabled = prefs.getBoolean(KEY_AUDIO_ENABLED, true),
        audioVolume = prefs.getFloat(KEY_AUDIO_VOLUME, 0.80f).coerceIn(0f, 1f),
        hapticsEnabled = prefs.getBoolean(KEY_HAPTICS_ENABLED, true),
        cameraShakeEnabled = prefs.getBoolean(KEY_CAMERA_SHAKE, true)
    )

    fun setAutoThrottle(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_THROTTLE, enabled).apply()
    }

    fun setAudioEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUDIO_ENABLED, enabled).apply()
    }

    fun setAudioVolume(volume: Float) {
        prefs.edit().putFloat(KEY_AUDIO_VOLUME, volume.coerceIn(0f, 1f)).apply()
    }

    fun setHapticsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTICS_ENABLED, enabled).apply()
    }

    fun setCameraShakeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CAMERA_SHAKE, enabled).apply()
    }

    companion object {
        private const val PREFS_NAME = "tideforge_player_prefs"
        private const val KEY_AUTO_THROTTLE = "auto_throttle_enabled"
        private const val KEY_AUDIO_ENABLED = "audio_enabled"
        private const val KEY_AUDIO_VOLUME = "audio_volume"
        private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        private const val KEY_CAMERA_SHAKE = "camera_shake_enabled"
    }
}
