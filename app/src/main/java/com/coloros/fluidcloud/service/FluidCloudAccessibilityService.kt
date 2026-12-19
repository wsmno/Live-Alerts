package com.coloros.fluidcloud.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import com.coloros.fluidcloud.core.CalibrationConfig
import com.coloros.fluidcloud.core.CalibrationValues
import com.coloros.fluidcloud.core.DemoAlerts
import com.coloros.fluidcloud.core.LiveAlert
import com.coloros.fluidcloud.overlay.FluidCapsuleView

/**
 * TYPE_ACCESSIBILITY_OVERLAY service hosting the hardware-accelerated Fluid Cloud capsule.
 * - Zero screen-content scraping (canRetrieveWindowContent=false).
 * - Auto-detects camera cutout bounds via WindowInsets.displayCutout.
 * - Supports live cross-window blur behind when expanded (guarded by isCrossWindowBlurEnabled).
 * - Pauses all Choreographer loops when screen turns off for <1% daily battery drain.
 */
class FluidCloudAccessibilityService : AccessibilityService() {

    private lateinit var windowManager: WindowManager
    private lateinit var calibrationConfig: CalibrationConfig
    private var capsuleView: FluidCapsuleView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var isWindowAttached = false
    private var isCurrentlyExpanded = false
    private var hasAutoDetectedCutout = false

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        val values = calibrationConfig.read()
        capsuleView?.applyCalibration(values)
        if (!isCurrentlyExpanded && isWindowAttached) {
            updateWindowBounds(expanded = false, visible = true)
        }
    }

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> capsuleView?.setScreenOff(true)
                Intent.ACTION_SCREEN_ON -> {
                    capsuleView?.setScreenOff(false)
                    updateKeyguardState()
                }
                Intent.ACTION_USER_PRESENT -> capsuleView?.setKeyguardLocked(false)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        calibrationConfig = CalibrationConfig(this)
        calibrationConfig.registerListener(prefListener)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(powerReceiver, filter, Context.RECEIVER_NOT_EXPORTED)

        setupOverlayWindow()
        updateKeyguardState()
    }

    private fun setupOverlayWindow() {
        if (capsuleView != null) return

        val view = FluidCapsuleView(
            context = this,
            onRequestWindowMode = { expanded, visible ->
                updateWindowBounds(expanded, visible)
            },
            onDismissAlert = { _ -> },
            onMutePackage = { pkg ->
                Toast.makeText(this, "Muted $pkg (persists in Milestone 5)", Toast.LENGTH_SHORT).show()
            },
            onTogglePin = { _ -> },
            onLaunchAlertApp = { alert -> launchApp(alert) }
        )
        view.applyCalibration(calibrationConfig.read())
        view.setOnApplyWindowInsetsListener { _, insets ->
            maybeAutoDetectCutout(insets)
            insets
        }
        capsuleView = view

        val params = WindowManager.LayoutParams(
            0,
            0,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        layoutParams = params

        try {
            windowManager.addView(view, params)
            isWindowAttached = true
            view.visibility = View.GONE
        } catch (_: Throwable) {
            isWindowAttached = false
        }
    }

    private fun maybeAutoDetectCutout(insets: WindowInsets) {
        if (hasAutoDetectedCutout) return
        val values = calibrationConfig.read()
        if (!values.autoCutout) return

        val density = resources.displayMetrics.density
        val cutout = insets.displayCutout ?: return
        val rects: List<Rect> = cutout.boundingRects
        val topRect = rects.firstOrNull { it.top <= (48f * density).toInt() } ?: return
        hasAutoDetectedCutout = true

        val screenW = resources.displayMetrics.widthPixels
        val cutoutCenterX = topRect.exactCenterX()
        val offsetXDp = ((cutoutCenterX - screenW * 0.5f) / density).coerceIn(-180f, 180f)
        val offsetYDp = (topRect.top / density).coerceIn(4f, 48f)
        val heightDp = ((topRect.height() / density) + 8f).coerceIn(32f, 38f)

        val updated = values.copy(
            offsetXDp = offsetXDp,
            offsetYDp = offsetYDp,
            heightDp = heightDp,
            cornerRadiusDp = heightDp * 0.5f
        )
        calibrationConfig.save(updated)
    }

    private fun updateWindowBounds(expanded: Boolean, visible: Boolean) {
        val view = capsuleView ?: return
        val params = layoutParams ?: return
        if (!isWindowAttached) return

        isCurrentlyExpanded = expanded
        val density = resources.displayMetrics.density
        val values: CalibrationValues = calibrationConfig.read()

        if (!visible) {
            view.setWindowFullWidth(false)
            view.visibility = View.GONE
            params.width = 0
            params.height = 0
            params.x = 0
            params.y = 0
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            applyBlurFlag(params, enable = false)
        } else if (expanded) {
            view.setWindowFullWidth(true)
            view.visibility = View.VISIBLE
            params.width = WindowManager.LayoutParams.MATCH_PARENT
            params.height = WindowManager.LayoutParams.MATCH_PARENT
            params.x = 0
            params.y = 0
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            applyBlurFlag(params, enable = values.enableBlur)
        } else {
            view.setWindowFullWidth(false)
            view.visibility = View.VISIBLE
            // Tightly hug the pill + detached split bubble zone and shift to match top-left or center cutout
            val compactZoneW = ((values.widthDp + 120f) * density).toInt()
            val compactZoneH = ((values.heightDp + values.offsetYDp + 24f) * density).toInt()
            params.width = compactZoneW.coerceAtMost(resources.displayMetrics.widthPixels)
            params.height = compactZoneH
            params.x = (values.offsetXDp * density).toInt()
            params.y = 0
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            applyBlurFlag(params, enable = false)
        }

        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: Throwable) {
            // Safe guard during service teardown transitions
        }
    }

    private fun applyBlurFlag(params: WindowManager.LayoutParams, enable: Boolean) {
        val canBlur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            windowManager.isCrossWindowBlurEnabled
        } else {
            false
        }
        if (enable && canBlur) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            params.blurBehindRadius = (18f * resources.displayMetrics.density).toInt()
        } else {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            params.blurBehindRadius = 0
        }
    }

    private fun updateKeyguardState() {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        capsuleView?.setKeyguardLocked(km?.isKeyguardLocked == true)
    }

    private fun launchApp(alert: LiveAlert) {
        try {
            if (alert.contentIntent != null) {
                alert.contentIntent.send()
                return
            }
            val launch = packageManager.getLaunchIntentForPackage(alert.packageName)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launch)
            }
        } catch (_: Throwable) {
            // Safe no-op if target demo app isn't installed
        }
    }

    fun triggerDemoPreset(presetKey: String) {
        val alerts = DemoAlerts.fromPresetKey(presetKey)
        capsuleView?.showAlerts(alerts)
    }

    fun hideOverlay() {
        capsuleView?.hideCapsule()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen-state tracking without scraping window content
    }

    override fun onInterrupt() {
        capsuleView?.hideCapsule()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
        try {
            unregisterReceiver(powerReceiver)
        } catch (_: Throwable) {
        }
        try {
            calibrationConfig.unregisterListener(prefListener)
        } catch (_: Throwable) {
        }
        capsuleView?.let {
            if (isWindowAttached) {
                try {
                    windowManager.removeView(it)
                } catch (_: Throwable) {
                }
                isWindowAttached = false
            }
        }
        capsuleView = null
    }

    companion object {
        @Volatile
        var instance: FluidCloudAccessibilityService? = null
            private set

        fun isRunning(): Boolean = instance != null
    }
}
