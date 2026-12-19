package com.coloros.fluidcloud.core

import android.app.Notification

/**
 * Safe reflection compatibility helper for Android 16+ (API 36)
 * Notification.ProgressStyle extras while compiling cleanly against compileSdk = 35.
 */
object NotificationCompatExt {

    data class ProgressStyleSnapshot(
        val progress: Int,
        val maxProgress: Int,
        val trackerIconPresent: Boolean,
        val isStyledProgress: Boolean
    )

    fun extractProgressStyle(notification: Notification): ProgressStyleSnapshot? {
        val extras = notification.extras ?: return null
        val template = extras.getString(Notification.EXTRA_TEMPLATE) ?: ""
        val isProgressStyle = template.contains("ProgressStyle", ignoreCase = true)
        if (!isProgressStyle) return null

        val progress = extras.getInt("android.progress", extras.getInt(Notification.EXTRA_PROGRESS, 0))
        val max = extras.getInt("android.progressMax", extras.getInt(Notification.EXTRA_PROGRESS_MAX, 100))
        val trackerPresent = try {
            extras.containsKey("android.progressTrackerIcon")
        } catch (_: Throwable) {
            false
        }

        return ProgressStyleSnapshot(
            progress = progress.coerceAtLeast(0),
            maxProgress = max.coerceAtLeast(1),
            trackerIconPresent = trackerPresent,
            isStyledProgress = true
        )
    }

    /**
     * Safely probes whether the runtime OS exposes android.app.Notification$ProgressStyle.
     */
    fun isProgressStyleSupportedOnDevice(): Boolean {
        return try {
            Class.forName("android.app.Notification\$ProgressStyle")
            true
        } catch (_: ClassNotFoundException) {
            false
        }
    }
}
