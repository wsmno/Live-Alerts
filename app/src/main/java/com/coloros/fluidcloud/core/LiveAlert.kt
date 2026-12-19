package com.coloros.fluidcloud.core

import android.app.PendingIntent
import android.graphics.Color
import android.os.SystemClock

/**
 * Strict ColorOS priority order (lower rank = higher priority).
 */
enum class AlertPriority(val rank: Int) {
    ACTIVE_CALL(1),
    RECORDER_OR_SCREEN_REC(2),
    NAVIGATION(3),
    TIMER_ALARM_STOPWATCH(4),
    DELIVERY_AND_RIDES(5),
    LIVE_SPORTS(6),
    TRANSIENT_SYSTEM(7),
    MEDIA_PLAYBACK(8),
    ONGOING_NOTIFICATION(9)
}

/**
 * Visual card module category.
 */
enum class AlertCategory {
    MEDIA,
    TIMER,
    DELIVERY,
    RECORDER,
    TRANSIENT_CHARGING,
    NAVIGATION,
    SPORTS,
    CALL,
    OTP,
    ONGOING
}

/**
 * Unified Live Alert model consumed by the Fluid Cloud capsule engine.
 */
data class LiveAlert(
    val id: String,
    val packageName: String,
    val appName: String,
    val category: AlertCategory,
    val priority: AlertPriority,
    val title: String,
    val subtitle: String,
    val compactRightText: String,
    val accentColor: Int,
    val secondaryColor: Int = Color.parseColor("#4D9BFF"),
    val badgeText: String = "",
    val extraMeta: String = "",
    val progress: Float = 0f,
    val milestoneIndex: Int = 0,
    val milestoneCount: Int = 4,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val targetTimeElapsedMs: Long = 0L,
    val isPlaying: Boolean = true,
    val isPinned: Boolean = false,
    val otpCode: String? = null,
    val contentIntent: PendingIntent? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Built-in demo alerts for Milestone 1 interactive testing on-device.
 */
object DemoAlerts {

    fun media(): LiveAlert = LiveAlert(
        id = "demo_media",
        packageName = "com.spotify.music",
        appName = "Spotify",
        category = AlertCategory.MEDIA,
        priority = AlertPriority.MEDIA_PLAYBACK,
        title = "Midnight Horizon",
        subtitle = "Aurora Pulse · Fluid Sessions",
        compactRightText = "",
        accentColor = Color.parseColor("#1DB954"),
        secondaryColor = Color.parseColor("#4D9BFF"),
        badgeText = "Spotify",
        extraMeta = "♪ \"Light bends softly across the midnight glass\"",
        progress = 0.42f,
        durationMs = 234_000L,
        positionMs = 98_000L,
        isPlaying = true
    )

    fun timer(): LiveAlert = LiveAlert(
        id = "demo_timer",
        packageName = "com.google.android.deskclock",
        appName = "Clock",
        category = AlertCategory.TIMER,
        priority = AlertPriority.TIMER_ALARM_STOPWATCH,
        title = "Espresso Timer",
        subtitle = "Countdown active",
        compactRightText = "02:45",
        accentColor = Color.parseColor("#FF9F2E"),
        secondaryColor = Color.parseColor("#FF5722"),
        badgeText = "Timer",
        progress = 0.65f,
        durationMs = 165_000L,
        positionMs = 0L,
        targetTimeElapsedMs = SystemClock.elapsedRealtime() + 165_000L,
        isPlaying = true
    )

    fun delivery(): LiveAlert = LiveAlert(
        id = "demo_delivery",
        packageName = "in.swiggy.android",
        appName = "Swiggy",
        category = AlertCategory.DELIVERY,
        priority = AlertPriority.DELIVERY_AND_RIDES,
        title = "On the way · 12 min away",
        subtitle = "Rohan is picking up your order from Truffles",
        compactRightText = "12 min",
        accentColor = Color.parseColor("#FC8019"),
        secondaryColor = Color.parseColor("#FFAA52"),
        badgeText = "Swiggy",
        extraMeta = "OTP 4821 · KA-05-JM-4821",
        progress = 0.62f,
        milestoneIndex = 2,
        milestoneCount = 4,
        otpCode = "4821"
    )

    fun navigation(): LiveAlert = LiveAlert(
        id = "demo_nav",
        packageName = "com.google.android.apps.maps",
        appName = "Maps",
        category = AlertCategory.NAVIGATION,
        priority = AlertPriority.NAVIGATION,
        title = "Turn right onto MG Road",
        subtitle = "Then continue straight for 2.4 km",
        compactRightText = "250 m",
        accentColor = Color.parseColor("#34A853"),
        secondaryColor = Color.parseColor("#4D9BFF"),
        badgeText = "Maps",
        extraMeta = "ETA 14:28 · 6.8 km remaining",
        progress = 0.48f
    )

    fun charging(): LiveAlert = LiveAlert(
        id = "demo_charging",
        packageName = "android",
        appName = "SuperVOOC",
        category = AlertCategory.TRANSIENT_CHARGING,
        priority = AlertPriority.TRANSIENT_SYSTEM,
        title = "Fast Charging · 82%",
        subtitle = "65W estimated · ~14 min to full",
        compactRightText = "82%",
        accentColor = Color.parseColor("#19D18B"),
        secondaryColor = Color.parseColor("#2BE4FF"),
        badgeText = "Charging",
        extraMeta = "65 W",
        progress = 0.82f
    )

    fun fromPresetKey(key: String): List<LiveAlert> = when (key) {
        "media" -> listOf(media())
        "timer" -> listOf(timer())
        "delivery" -> listOf(delivery())
        "navigation" -> listOf(navigation())
        "charging" -> listOf(charging())
        "split" -> listOf(delivery(), media())
        else -> listOf(media())
    }
}
