package com.coloros.fluidcloud.core

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists live cutout calibration values and visual preferences with instant
 * listener dispatch so dragging sliders updates the floating capsule at 120Hz.
 */
data class CalibrationValues(
    val offsetXDp: Float = 0f,
    val offsetYDp: Float = 6f,
    val widthDp: Float = 132f,
    val heightDp: Float = 34f,
    val cornerRadiusDp: Float = 17f,
    val autoCutout: Boolean = true,
    val enableBlur: Boolean = true,
    val enableLuminousGlow: Boolean = true,
    val enableHaptics: Boolean = true,
    val showOnLockScreen: Boolean = true,
    val cutoutPreset: String = "auto"
)

class CalibrationConfig(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun read(): CalibrationValues = CalibrationValues(
        offsetXDp = prefs.getFloat(KEY_OFFSET_X, 0f),
        offsetYDp = prefs.getFloat(KEY_OFFSET_Y, 6f),
        widthDp = prefs.getFloat(KEY_WIDTH, 132f),
        heightDp = prefs.getFloat(KEY_HEIGHT, 34f),
        cornerRadiusDp = prefs.getFloat(KEY_CORNER_RADIUS, 17f),
        autoCutout = prefs.getBoolean(KEY_AUTO_CUTOUT, true),
        enableBlur = prefs.getBoolean(KEY_ENABLE_BLUR, true),
        enableLuminousGlow = prefs.getBoolean(KEY_ENABLE_GLOW, true),
        enableHaptics = prefs.getBoolean(KEY_ENABLE_HAPTICS, true),
        showOnLockScreen = prefs.getBoolean(KEY_LOCKSCREEN, true),
        cutoutPreset = prefs.getString(KEY_PRESET, "auto") ?: "auto"
    )

    fun save(values: CalibrationValues) {
        prefs.edit()
            .putFloat(KEY_OFFSET_X, values.offsetXDp)
            .putFloat(KEY_OFFSET_Y, values.offsetYDp)
            .putFloat(KEY_WIDTH, values.widthDp)
            .putFloat(KEY_HEIGHT, values.heightDp)
            .putFloat(KEY_CORNER_RADIUS, values.cornerRadiusDp)
            .putBoolean(KEY_AUTO_CUTOUT, values.autoCutout)
            .putBoolean(KEY_ENABLE_BLUR, values.enableBlur)
            .putBoolean(KEY_ENABLE_GLOW, values.enableLuminousGlow)
            .putBoolean(KEY_ENABLE_HAPTICS, values.enableHaptics)
            .putBoolean(KEY_LOCKSCREEN, values.showOnLockScreen)
            .putString(KEY_PRESET, values.cutoutPreset)
            .apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        private const val PREFS_NAME = "fluid_cloud_calibration"
        const val KEY_OFFSET_X = "offset_x_dp"
        const val KEY_OFFSET_Y = "offset_y_dp"
        const val KEY_WIDTH = "width_dp"
        const val KEY_HEIGHT = "height_dp"
        const val KEY_CORNER_RADIUS = "corner_radius_dp"
        const val KEY_AUTO_CUTOUT = "auto_cutout"
        const val KEY_ENABLE_BLUR = "enable_blur"
        const val KEY_ENABLE_GLOW = "enable_glow"
        const val KEY_ENABLE_HAPTICS = "enable_haptics"
        const val KEY_LOCKSCREEN = "show_on_lockscreen"
        const val KEY_PRESET = "cutout_preset"

        const val PRESET_AUTO = "auto"
        const val PRESET_CENTER = "center"
        const val PRESET_TOP_LEFT = "top_left"
        const val PRESET_WIDE_PILL = "wide_pill"
    }
}
