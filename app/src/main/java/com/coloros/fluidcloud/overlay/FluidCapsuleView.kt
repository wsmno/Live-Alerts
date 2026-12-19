package com.coloros.fluidcloud.overlay

import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.coloros.fluidcloud.R
import com.coloros.fluidcloud.core.AlertCategory
import com.coloros.fluidcloud.core.CalibrationValues
import com.coloros.fluidcloud.core.CapsuleState
import com.coloros.fluidcloud.core.LiveAlert
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Hardware-accelerated 120Hz Fluid Cloud capsule engine.
 * Coordinates all 5 CapsuleStates, SpringAnimation morphing, VelocityTracker flings,
 * Luminous touch bloom, Compact Split secondary bubble, Quick Action popup,
 * and interactive expanded cards.
 */
class FluidCapsuleView(
    context: Context,
    private val onRequestWindowMode: (expanded: Boolean, visible: Boolean) -> Unit,
    private val onDismissAlert: (LiveAlert) -> Unit,
    private val onMutePackage: (String) -> Unit,
    private val onTogglePin: (LiveAlert) -> Unit,
    private val onLaunchAlertApp: (LiveAlert) -> Unit
) : FrameLayout(context) {

    private val density = context.resources.displayMetrics.density
    private val renderer = LuminousAcrylicRenderer(density)
    private val handler = Handler(Looper.getMainLooper())
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()

    // Current calibration & system flags
    private var calibration = CalibrationValues()
    private var isKeyguardLocked = false
    private var isScreenOff = false
    private var isWindowFullWidth = false

    // Alert queue
    private val alerts = mutableListOf<LiveAlert>()
    private var currentState: CapsuleState = CapsuleState.HIDDEN

    // Animated spring dimensions (pixels)
    private var curWidth = dp(132f)
    private var curHeight = dp(34f)
    private var curCornerRadius = dp(17f)
    private var curScale = 1f
    private var curTransX = 0f
    private var curTransY = 0f
    private var curSplitGap = 0f
    private var curExpandFraction = 0f
    private var curRimPulse = 0f
    private var curTouchGlow = 0f

    // Radial luminous touch position (in view coords)
    private var glowTouchX = 0f
    private var glowTouchY = 0f

    // Base anchor top Y in screen-window coordinates
    private var anchorCenterX = 0f
    private var anchorTopY = 0f

    // Spring holders
    private val widthHolder = FloatValueHolder(curWidth)
    private val heightHolder = FloatValueHolder(curHeight)
    private val radiusHolder = FloatValueHolder(curCornerRadius)
    private val scaleHolder = FloatValueHolder(curScale)
    private val transXHolder = FloatValueHolder(curTransX)
    private val transYHolder = FloatValueHolder(curTransY)
    private val splitHolder = FloatValueHolder(curSplitGap)
    private val expandHolder = FloatValueHolder(curExpandFraction)

    private val widthSpring = SpringAnimation(widthHolder)
    private val heightSpring = SpringAnimation(heightHolder)
    private val radiusSpring = SpringAnimation(radiusHolder)
    private val scaleSpring = SpringAnimation(scaleHolder)
    private val transXSpring = SpringAnimation(transXHolder)
    private val transYSpring = SpringAnimation(transYHolder)
    private val splitSpring = SpringAnimation(splitHolder)
    private val expandSpring = SpringAnimation(expandHolder)

    private var rimAnimator: ValueAnimator? = null
    private var glowAnimator: ValueAnimator? = null

    // Touch / gesture tracking
    private var velocityTracker: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var isDraggingGesture = false
    private var longPressTriggered = false
    private var downOnSecondaryBubble = false
    private var downInsideCapsule = false

    private val longPressRunnable = Runnable {
        if (!isDraggingGesture && downInsideCapsule && currentState != CapsuleState.HIDDEN) {
            longPressTriggered = true
            fireHaptic()
            showQuickActions()
        }
    }

    // Live ticker for Timer / Media progress (stopped immediately on hide or screen off)
    private val tickerRunnable = object : Runnable {
        override fun run() {
            if (isScreenOff || currentState == CapsuleState.HIDDEN || alerts.isEmpty()) return
            val primary = alerts.first()
            var needsNextTick = false

            if (primary.category == AlertCategory.TIMER && primary.isPlaying) {
                val remainingMs = (primary.targetTimeElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                val formatted = formatMmSs(remainingMs)
                compactRightMetric.text = formatted
                expandedBigMetric.text = formatted
                val frac = if (primary.durationMs > 0L) (remainingMs.toFloat() / primary.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                timerProgressBar.progress = (frac * 1000).toInt()
                if (remainingMs in 1..10_000L) {
                    compactLeftIcon.setColorFilter(Color.parseColor("#FF4D5E"))
                    expandedBigMetric.setTextColor(Color.parseColor("#FF5C6C"))
                    pulseRim()
                } else {
                    compactLeftIcon.setColorFilter(primary.accentColor)
                    expandedBigMetric.setTextColor(Color.WHITE)
                }
                needsNextTick = remainingMs > 0L
            } else if (primary.category == AlertCategory.MEDIA && primary.isPlaying) {
                val nextPos = (primary.positionMs + 1000L).coerceAtMost(primary.durationMs.coerceAtLeast(1L))
                alerts[0] = primary.copy(positionMs = nextPos)
                val frac = if (primary.durationMs > 0L) nextPos.toFloat() / primary.durationMs.toFloat() else 0f
                seekBarView.setProgress(frac)
                mediaElapsedText.text = formatMmSs(nextPos)
                needsNextTick = nextPos < primary.durationMs
            }

            if (needsNextTick) {
                handler.postDelayed(this, 1000L)
            }
        }
    }

    // Child containers
    private val compactContainer: LinearLayout
    private val compactLeftIcon: ImageView
    private val compactCutoutGap: View
    private val compactRightWaveform: WaveformBarsView
    private val compactRightMetric: TextView

    private val secondaryBubble: FrameLayout
    private val secondaryIcon: ImageView

    private val expandedContainer: LinearLayout
    private val expandedHeaderBadge: TextView
    private val expandedAppName: TextView
    private val expandedCloseBtn: ImageView
    private val expandedArt: ImageView
    private val expandedTitle: TextView
    private val expandedSubtitle: TextView
    private val expandedBigMetric: TextView
    private val expandedExtraLine: TextView
    private val seekBarView: ChasingSeekBarView
    private val mediaTimeRow: LinearLayout
    private val mediaElapsedText: TextView
    private val mediaTotalText: TextView
    private val mediaControlsRow: LinearLayout
    private val playPauseBtn: ImageView
    private val segmentedProgress: SegmentedProgressView
    private val timerProgressBar: ProgressBar
    private val actionChipsRow: LinearLayout
    private val quickActionPopup: QuickActionPopupView

    private var showingQuickActions = false
    private var settleToCompactPending = false

    init {
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false

        // --- Compact Pill Inner Content ---
        compactContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpI(9), 0, dpI(10), 0)
            isClickable = false
            isFocusable = false
        }

        compactLeftIcon = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1AFFFFFF"))
            }
            clipToOutline = true
        }
        compactCutoutGap = View(context)
        compactRightWaveform = WaveformBarsView(context)
        compactRightMetric = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            fontFeatureSettings = "tnum"
            maxLines = 1
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }

        compactContainer.addView(compactLeftIcon, LayoutParams(dpI(20), dpI(20)))
        compactContainer.addView(compactCutoutGap, LayoutParams(dpI(36), 1))
        compactContainer.addView(compactRightWaveform, LayoutParams(dpI(26), dpI(16)))
        compactContainer.addView(compactRightMetric, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(compactContainer, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        // --- Compact Split Secondary Detached Circular Bubble ---
        secondaryBubble = FrameLayout(context).apply {
            visibility = GONE
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.BLACK)
                setStroke(dpI(1), Color.parseColor("#33FFFFFF"))
            }
            isClickable = false
            isFocusable = false
        }
        secondaryIcon = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dpI(7), dpI(7), dpI(7), dpI(7))
        }
        secondaryBubble.addView(secondaryIcon, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(secondaryBubble, LayoutParams(dpI(34), dpI(34)))

        // --- Expanded Card Content (Liquid Acrylic) ---
        expandedContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpI(18), dpI(16), dpI(18), dpI(16))
            visibility = GONE
            alpha = 0f
        }

        // Top badge row
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        expandedHeaderBadge = TextView(context).apply {
            setTextColor(Color.parseColor("#4D9BFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dpI(9), dpI(3), dpI(9), dpI(3))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f)
                setColor(Color.parseColor("#244D9BFF"))
            }
        }
        expandedAppName = TextView(context).apply {
            setTextColor(Color.parseColor("#A8FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dpI(8)
            }
        }
        expandedCloseBtn = ImageView(context).apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(Color.parseColor("#B3FFFFFF"))
            setPadding(dpI(6), dpI(6), dpI(6), dpI(6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#18FFFFFF"))
            }
            setOnClickListener {
                fireHaptic()
                collapseToCompact()
            }
        }
        headerRow.addView(expandedHeaderBadge)
        headerRow.addView(expandedAppName)
        headerRow.addView(expandedCloseBtn, LinearLayout.LayoutParams(dpI(28), dpI(28)))
        expandedContainer.addView(headerRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // Main body row (56dp art + title/subtitle + optional right big metric)
        val mainRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dpI(12)
            }
        }
        expandedArt = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dpI(10), dpI(10), dpI(10), dpI(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16f)
                setColor(Color.parseColor("#24FFFFFF"))
                setStroke(dpI(1), Color.parseColor("#22FFFFFF"))
            }
        }
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dpI(14)
                marginEnd = dpI(8)
            }
        }
        expandedTitle = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1
        }
        expandedSubtitle = TextView(context).apply {
            setTextColor(Color.parseColor("#B3FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 2
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dpI(2)
            }
        }
        textCol.addView(expandedTitle)
        textCol.addView(expandedSubtitle)

        expandedBigMetric = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            fontFeatureSettings = "tnum"
            gravity = Gravity.END
            visibility = GONE
        }

        mainRow.addView(expandedArt, LinearLayout.LayoutParams(dpI(56), dpI(56)))
        mainRow.addView(textCol)
        mainRow.addView(expandedBigMetric)
        expandedContainer.addView(mainRow)

        // Lyric / metadata extra line
        expandedExtraLine = TextView(context).apply {
            setTextColor(Color.parseColor("#CCFFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            fontFeatureSettings = "tnum"
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dpI(10)
            }
            visibility = GONE
        }
        expandedContainer.addView(expandedExtraLine)

        // Luminous chasing-light seek bar (Media)
        seekBarView = ChasingSeekBarView(context).apply {
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dpI(24)).apply {
                topMargin = dpI(10)
            }
            onSeekChanged = { frac ->
                val primary = alerts.firstOrNull()
                if (primary != null && primary.category == AlertCategory.MEDIA) {
                    val newPos = (primary.durationMs * frac).toLong()
                    alerts[0] = primary.copy(positionMs = newPos, progress = frac)
                    mediaElapsedText.text = formatMmSs(newPos)
                }
            }
        }
        expandedContainer.addView(seekBarView)

        // Media time labels
        mediaTimeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        mediaElapsedText = TextView(context).apply {
            setTextColor(Color.parseColor("#99FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            fontFeatureSettings = "tnum"
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        mediaTotalText = TextView(context).apply {
            setTextColor(Color.parseColor("#99FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            fontFeatureSettings = "tnum"
            gravity = Gravity.END
        }
        mediaTimeRow.addView(mediaElapsedText)
        mediaTimeRow.addView(mediaTotalText)
        expandedContainer.addView(mediaTimeRow)

        // Media controls row
        mediaControlsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dpI(10)
            }
        }
        val prevBtn = makeCircleIconButton(R.drawable.ic_skip_prev, 38, Color.parseColor("#1AFFFFFF")) {
            fireHaptic()
            val p = alerts.firstOrNull() ?: return@makeCircleIconButton
            alerts[0] = p.copy(positionMs = 0L, progress = 0f)
            seekBarView.setProgress(0f)
            mediaElapsedText.text = "00:00"
        }
        playPauseBtn = makeCircleIconButton(R.drawable.ic_pause, 46, Color.parseColor("#2EFFFFFF")) {
            fireHaptic()
            toggleMediaPlayPause()
        }
        val nextBtn = makeCircleIconButton(R.drawable.ic_skip_next, 38, Color.parseColor("#1AFFFFFF")) {
            fireHaptic()
            val p = alerts.firstOrNull() ?: return@makeCircleIconButton
            val jumped = ((p.positionMs + 30_000L) % p.durationMs.coerceAtLeast(1L))
            alerts[0] = p.copy(positionMs = jumped, progress = jumped.toFloat() / p.durationMs.coerceAtLeast(1L))
            seekBarView.setProgress(alerts[0].progress)
            mediaElapsedText.text = formatMmSs(jumped)
        }
        val outBtn = makeCircleIconButton(R.drawable.ic_output, 34, Color.parseColor("#14FFFFFF")) {
            fireHaptic()
            Toast.makeText(context, "Audio output selector opens in Milestone 2", Toast.LENGTH_SHORT).show()
        }
        mediaControlsRow.addView(outBtn)
        mediaControlsRow.addView(spacerH(18))
        mediaControlsRow.addView(prevBtn)
        mediaControlsRow.addView(spacerH(18))
        mediaControlsRow.addView(playPauseBtn)
        mediaControlsRow.addView(spacerH(18))
        mediaControlsRow.addView(nextBtn)
        mediaControlsRow.addView(spacerH(52))
        expandedContainer.addView(mediaControlsRow)

        // Delivery Segmented Milestone bar
        segmentedProgress = SegmentedProgressView(context).apply {
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dpI(26)).apply {
                topMargin = dpI(12)
            }
            visibility = GONE
        }
        expandedContainer.addView(segmentedProgress)

        // Timer / Charging progress bar (LayerDrawable with horizontal ClipDrawable)
        timerProgressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progress = 650
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dpI(6)).apply {
                topMargin = dpI(12)
            }
            progressDrawable = buildPillProgressDrawable(Color.parseColor("#FF9F2E"))
            visibility = GONE
        }
        expandedContainer.addView(timerProgressBar)

        // Action pills row (Timer Pause/+1m/Stop, Delivery OTP/Track, Nav Exit)
        actionChipsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dpI(14)
            }
            visibility = GONE
        }
        expandedContainer.addView(actionChipsRow)

        addView(expandedContainer, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        // Long-press quick action popup
        quickActionPopup = QuickActionPopupView(context).apply {
            visibility = GONE
            onDismissClick = {
                hideQuickActions()
                alerts.firstOrNull()?.let { dismissAlert(it) }
            }
            onMuteClick = {
                hideQuickActions()
                alerts.firstOrNull()?.let {
                    onMutePackage(it.packageName)
                    dismissAlert(it)
                }
            }
            onPinClick = {
                hideQuickActions()
                val first = alerts.firstOrNull()
                if (first != null) {
                    val updated = first.copy(isPinned = !first.isPinned)
                    alerts[0] = updated
                    onTogglePin(updated)
                    Toast.makeText(
                        context,
                        if (updated.isPinned) "Pinned ${updated.appName}" else "Unpinned ${updated.appName}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
        addView(quickActionPopup, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        setupSprings()
    }

    private fun setupSprings() {
        widthSpring.addUpdateListener { _, value, _ ->
            curWidth = value
            updateChildPositions()
            invalidate()
        }
        heightSpring.addUpdateListener { _, value, _ ->
            curHeight = value
            updateChildPositions()
            invalidate()
        }
        radiusSpring.addUpdateListener { _, value, _ ->
            curCornerRadius = value
            invalidate()
        }
        scaleSpring.addUpdateListener { _, value, _ ->
            curScale = value
            invalidate()
        }
        transXSpring.addUpdateListener { _, value, _ ->
            curTransX = value
            updateChildPositions()
            invalidate()
        }
        transYSpring.addUpdateListener { _, value, _ ->
            curTransY = value
            updateChildPositions()
            invalidate()
        }
        splitSpring.addUpdateListener { _, value, _ ->
            curSplitGap = value
            updateChildPositions()
            invalidate()
        }
        expandSpring.addUpdateListener { _, value, _ ->
            curExpandFraction = value.coerceIn(0f, 1f)
            val compactAlpha = (1f - curExpandFraction * 2.2f).coerceIn(0f, 1f)
            val expAlpha = ((curExpandFraction - 0.25f) / 0.75f).coerceIn(0f, 1f)
            compactContainer.alpha = compactAlpha
            compactContainer.visibility = if (compactAlpha > 0.02f) VISIBLE else GONE
            expandedContainer.alpha = expAlpha
            expandedContainer.visibility = if (expAlpha > 0.02f) VISIBLE else GONE
            val showSec = alerts.size >= 2 && compactAlpha > 0.02f
            secondaryBubble.alpha = if (showSec) compactAlpha else 0f
            secondaryBubble.visibility = if (showSec) VISIBLE else GONE
            invalidate()
        }
        expandSpring.addEndListener { _, _, value, _ ->
            if (settleToCompactPending && value < 0.05f) {
                settleToCompactPending = false
                if (currentState != CapsuleState.HIDDEN) {
                    onRequestWindowMode(false, true)
                }
            }
        }
    }

    fun setWindowFullWidth(fullWidth: Boolean) {
        isWindowFullWidth = fullWidth
        updateChildPositions()
        invalidate()
    }

    fun applyCalibration(values: CalibrationValues) {
        calibration = values
        if (currentState == CapsuleState.COMPACT_SINGLE ||
            currentState == CapsuleState.COMPACT_SPLIT ||
            currentState == CapsuleState.LOCKSCREEN_CAPSULE
        ) {
            curWidth = dp(values.widthDp)
            curHeight = dp(values.heightDp)
            curCornerRadius = dp(values.cornerRadiusDp)
            widthHolder.value = curWidth
            heightHolder.value = curHeight
            radiusHolder.value = curCornerRadius
            widthSpring.animateToFinalPosition(curWidth)
            heightSpring.animateToFinalPosition(curHeight)
            radiusSpring.animateToFinalPosition(curCornerRadius)
        }
        updateChildPositions()
        invalidate()
    }

    fun setScreenOff(screenOff: Boolean) {
        isScreenOff = screenOff
        compactRightWaveform.setPowerPaused(screenOff)
        seekBarView.setPowerPaused(screenOff)
        if (screenOff) {
            handler.removeCallbacks(tickerRunnable)
        } else {
            restartTickerIfNeeded()
        }
    }

    fun setKeyguardLocked(locked: Boolean) {
        isKeyguardLocked = locked
        if (alerts.isNotEmpty() && currentState != CapsuleState.EXPANDED_CARD && currentState != CapsuleState.HIDDEN) {
            currentState = when {
                locked && calibration.showOnLockScreen -> CapsuleState.LOCKSCREEN_CAPSULE
                locked && !calibration.showOnLockScreen -> CapsuleState.HIDDEN
                alerts.size >= 2 -> CapsuleState.COMPACT_SPLIT
                else -> CapsuleState.COMPACT_SINGLE
            }
            if (currentState == CapsuleState.HIDDEN) {
                onRequestWindowMode(false, false)
            } else {
                onRequestWindowMode(false, true)
            }
        }
    }

    fun showAlerts(newAlerts: List<LiveAlert>) {
        if (newAlerts.isEmpty()) {
            hideCapsule()
            return
        }
        alerts.clear()
        alerts.addAll(newAlerts.sortedBy { it.priority.rank })
        hideQuickActions()
        bindPrimaryAndSecondary()
        pulseRim()

        val targetState = when {
            isKeyguardLocked && calibration.showOnLockScreen -> CapsuleState.LOCKSCREEN_CAPSULE
            alerts.size >= 2 -> CapsuleState.COMPACT_SPLIT
            else -> CapsuleState.COMPACT_SINGLE
        }
        currentState = targetState
        settleToCompactPending = false
        onRequestWindowMode(false, true)
        animateToCompact(startVelocityX = 0f, startVelocityY = 0f)
        restartTickerIfNeeded()
    }

    fun hideCapsule() {
        handler.removeCallbacks(tickerRunnable)
        handler.removeCallbacks(longPressRunnable)
        hideQuickActions()
        currentState = CapsuleState.HIDDEN
        alerts.clear()
        compactRightWaveform.setPowerPaused(true)
        seekBarView.setPowerPaused(true)
        onRequestWindowMode(false, false)
    }

    private fun dismissAlert(alert: LiveAlert) {
        alerts.removeAll { it.id == alert.id }
        onDismissAlert(alert)
        if (alerts.isEmpty()) {
            hideCapsule()
        } else {
            bindPrimaryAndSecondary()
            if (currentState == CapsuleState.EXPANDED_CARD) {
                collapseToCompact()
            } else {
                currentState = if (alerts.size >= 2) CapsuleState.COMPACT_SPLIT else CapsuleState.COMPACT_SINGLE
                animateToCompact(0f, 0f)
            }
        }
    }

    private fun cycleAlerts() {
        if (alerts.size < 2) {
            hideCapsule()
            return
        }
        val first = alerts.removeAt(0)
        alerts.add(first)
        fireHaptic()
        bindPrimaryAndSecondary()
        pulseRim()
        animateToCompact(0f, 0f)
        restartTickerIfNeeded()
    }

    private fun promoteSecondaryAndExpand() {
        if (alerts.size < 2) return
        val secondary = alerts.removeAt(1)
        alerts.add(0, secondary)
        fireHaptic()
        bindPrimaryAndSecondary()
        expandCard(0f)
    }

    private fun bindPrimaryAndSecondary() {
        val primary = alerts.firstOrNull() ?: return

        // Compact Left Icon
        when (primary.category) {
            AlertCategory.MEDIA -> {
                compactLeftIcon.setImageResource(R.drawable.ic_album_demo)
                compactLeftIcon.clearColorFilter()
                compactRightWaveform.visibility = VISIBLE
                compactRightWaveform.setBarColor(primary.accentColor)
                compactRightWaveform.setPlaying(primary.isPlaying)
                compactRightWaveform.setPowerPaused(isScreenOff)
                compactRightMetric.visibility = GONE
            }
            AlertCategory.TIMER -> {
                compactLeftIcon.setImageResource(R.drawable.ic_timer)
                compactLeftIcon.setColorFilter(primary.accentColor)
                compactRightWaveform.visibility = GONE
                compactRightMetric.visibility = VISIBLE
                val rem = (primary.targetTimeElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                compactRightMetric.text = if (rem > 0L) formatMmSs(rem) else primary.compactRightText
                compactRightMetric.setTextColor(Color.parseColor("#FFB555"))
            }
            AlertCategory.DELIVERY -> {
                compactLeftIcon.setImageResource(R.drawable.ic_delivery)
                compactLeftIcon.setColorFilter(primary.accentColor)
                compactRightWaveform.visibility = GONE
                compactRightMetric.visibility = VISIBLE
                compactRightMetric.text = primary.compactRightText
                compactRightMetric.setTextColor(Color.WHITE)
            }
            AlertCategory.NAVIGATION -> {
                compactLeftIcon.setImageResource(R.drawable.ic_navigation)
                compactLeftIcon.setColorFilter(Color.WHITE)
                compactRightWaveform.visibility = GONE
                compactRightMetric.visibility = VISIBLE
                compactRightMetric.text = primary.compactRightText
                compactRightMetric.setTextColor(Color.WHITE)
            }
            AlertCategory.TRANSIENT_CHARGING -> {
                compactLeftIcon.setImageResource(R.drawable.ic_bolt)
                compactLeftIcon.setColorFilter(primary.accentColor)
                compactRightWaveform.visibility = GONE
                compactRightMetric.visibility = VISIBLE
                compactRightMetric.text = primary.compactRightText
                compactRightMetric.setTextColor(primary.accentColor)
            }
            else -> {
                compactLeftIcon.setImageResource(R.drawable.ic_bolt)
                compactLeftIcon.setColorFilter(primary.accentColor)
                compactRightWaveform.visibility = GONE
                compactRightMetric.visibility = VISIBLE
                compactRightMetric.text = primary.compactRightText
                compactRightMetric.setTextColor(Color.WHITE)
            }
        }

        // Secondary bubble for COMPACT_SPLIT
        val secondary = alerts.getOrNull(1)
        if (secondary != null) {
            secondaryBubble.visibility = VISIBLE
            val secIconRes = when (secondary.category) {
                AlertCategory.MEDIA -> R.drawable.ic_album_demo
                AlertCategory.TIMER -> R.drawable.ic_timer
                AlertCategory.DELIVERY -> R.drawable.ic_delivery
                AlertCategory.NAVIGATION -> R.drawable.ic_navigation
                else -> R.drawable.ic_bolt
            }
            secondaryIcon.setImageResource(secIconRes)
            if (secondary.category == AlertCategory.MEDIA) {
                secondaryIcon.clearColorFilter()
            } else {
                secondaryIcon.setColorFilter(secondary.accentColor)
            }
        } else {
            secondaryBubble.visibility = GONE
        }

        // Expanded card binding
        expandedHeaderBadge.text = primary.badgeText.ifEmpty { primary.appName }
        expandedHeaderBadge.setTextColor(primary.accentColor)
        expandedHeaderBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10f)
            setColor(Color.argb(42, Color.red(primary.accentColor), Color.green(primary.accentColor), Color.blue(primary.accentColor)))
        }
        expandedAppName.text = primary.appName
        expandedTitle.text = primary.title
        expandedSubtitle.text = primary.subtitle

        expandedArt.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16f)
            setColor(Color.argb(38, Color.red(primary.accentColor), Color.green(primary.accentColor), Color.blue(primary.accentColor)))
            setStroke(dpI(1), Color.argb(72, Color.red(primary.accentColor), Color.green(primary.accentColor), Color.blue(primary.accentColor)))
        }

        // Reset optional sections
        expandedBigMetric.visibility = GONE
        expandedExtraLine.visibility = GONE
        seekBarView.visibility = GONE
        mediaTimeRow.visibility = GONE
        mediaControlsRow.visibility = GONE
        segmentedProgress.visibility = GONE
        timerProgressBar.visibility = GONE
        actionChipsRow.visibility = GONE
        actionChipsRow.removeAllViews()

        when (primary.category) {
            AlertCategory.MEDIA -> {
                expandedArt.setImageResource(R.drawable.ic_album_demo)
                expandedArt.clearColorFilter()
                if (primary.extraMeta.isNotEmpty()) {
                    expandedExtraLine.visibility = VISIBLE
                    expandedExtraLine.text = primary.extraMeta
                }
                seekBarView.visibility = VISIBLE
                seekBarView.setAccentColor(primary.accentColor)
                seekBarView.setProgress(primary.progress)
                seekBarView.setPlaying(primary.isPlaying)
                mediaTimeRow.visibility = VISIBLE
                mediaElapsedText.text = formatMmSs(primary.positionMs)
                mediaTotalText.text = formatMmSs(primary.durationMs)
                mediaControlsRow.visibility = VISIBLE
                playPauseBtn.setImageResource(if (primary.isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
            }
            AlertCategory.TIMER -> {
                expandedArt.setImageResource(R.drawable.ic_timer)
                expandedArt.setColorFilter(primary.accentColor)
                expandedBigMetric.visibility = VISIBLE
                val rem = (primary.targetTimeElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                expandedBigMetric.text = formatMmSs(rem)
                expandedBigMetric.setTextColor(Color.WHITE)
                timerProgressBar.visibility = VISIBLE
                timerProgressBar.progressDrawable = buildPillProgressDrawable(primary.accentColor)
                actionChipsRow.visibility = VISIBLE
                addActionPill(if (primary.isPlaying) "Pause" else "Resume", Color.parseColor("#26FFFFFF"), Color.WHITE) {
                    toggleTimerPause()
                }
                actionChipsRow.addView(spacerH(8))
                addActionPill("+1 min", Color.parseColor("#28FF9F2E"), Color.parseColor("#FFC47A")) {
                    addOneMinuteToTimer()
                }
                actionChipsRow.addView(spacerH(8))
                addActionPill("Stop", Color.parseColor("#33FF4D5E"), Color.parseColor("#FF7A87")) {
                    dismissAlert(primary)
                }
            }
            AlertCategory.DELIVERY -> {
                expandedArt.setImageResource(R.drawable.ic_delivery)
                expandedArt.setColorFilter(primary.accentColor)
                segmentedProgress.visibility = VISIBLE
                segmentedProgress.configure(primary.accentColor, primary.progress, primary.milestoneCount)
                if (primary.extraMeta.isNotEmpty()) {
                    expandedExtraLine.visibility = VISIBLE
                    expandedExtraLine.text = primary.extraMeta
                }
                actionChipsRow.visibility = VISIBLE
                val otp = primary.otpCode
                if (!otp.isNullOrEmpty()) {
                    addActionPill("Copy OTP $otp", Color.parseColor("#2BFC8019"), Color.parseColor("#FFBA7A")) {
                        copyText("OTP", otp)
                    }
                    actionChipsRow.addView(spacerH(8))
                }
                addActionPill("Track Order", Color.parseColor("#22FFFFFF"), Color.WHITE) {
                    onLaunchAlertApp(primary)
                    collapseToCompact()
                }
            }
            AlertCategory.NAVIGATION -> {
                expandedArt.setImageResource(R.drawable.ic_navigation)
                expandedArt.setColorFilter(Color.WHITE)
                expandedBigMetric.visibility = VISIBLE
                expandedBigMetric.text = primary.compactRightText
                expandedBigMetric.setTextColor(Color.WHITE)
                if (primary.extraMeta.isNotEmpty()) {
                    expandedExtraLine.visibility = VISIBLE
                    expandedExtraLine.text = primary.extraMeta
                }
                actionChipsRow.visibility = VISIBLE
                addActionPill("Exit Navigation", Color.parseColor("#33FF4D5E"), Color.parseColor("#FF7A87")) {
                    dismissAlert(primary)
                }
                actionChipsRow.addView(spacerH(8))
                addActionPill("Open Maps", Color.parseColor("#2434A853"), Color.parseColor("#7CE29B")) {
                    onLaunchAlertApp(primary)
                    collapseToCompact()
                }
            }
            AlertCategory.TRANSIENT_CHARGING -> {
                expandedArt.setImageResource(R.drawable.ic_bolt)
                expandedArt.setColorFilter(primary.accentColor)
                expandedBigMetric.visibility = VISIBLE
                expandedBigMetric.text = primary.compactRightText
                expandedBigMetric.setTextColor(primary.accentColor)
                timerProgressBar.visibility = VISIBLE
                timerProgressBar.progressDrawable = buildPillProgressDrawable(primary.accentColor)
                timerProgressBar.progress = (primary.progress * 1000).toInt()
                if (primary.extraMeta.isNotEmpty()) {
                    expandedExtraLine.visibility = VISIBLE
                    expandedExtraLine.text = "SuperVOOC peak · ${primary.extraMeta}"
                }
            }
            else -> {
                expandedArt.setImageResource(R.drawable.ic_bolt)
                expandedArt.setColorFilter(primary.accentColor)
            }
        }
    }

    private fun toggleMediaPlayPause() {
        val p = alerts.firstOrNull() ?: return
        val next = p.copy(isPlaying = !p.isPlaying)
        alerts[0] = next
        playPauseBtn.setImageResource(if (next.isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
        compactRightWaveform.setPlaying(next.isPlaying)
        seekBarView.setPlaying(next.isPlaying)
        restartTickerIfNeeded()
    }

    private fun toggleTimerPause() {
        val p = alerts.firstOrNull() ?: return
        val now = SystemClock.elapsedRealtime()
        val updated = if (p.isPlaying) {
            val rem = (p.targetTimeElapsedMs - now).coerceAtLeast(0L)
            p.copy(isPlaying = false, positionMs = rem)
        } else {
            p.copy(isPlaying = true, targetTimeElapsedMs = now + p.positionMs)
        }
        alerts[0] = updated
        bindPrimaryAndSecondary()
        restartTickerIfNeeded()
    }

    private fun addOneMinuteToTimer() {
        val p = alerts.firstOrNull() ?: return
        val now = SystemClock.elapsedRealtime()
        val newTarget = if (p.isPlaying) maxOf(p.targetTimeElapsedMs, now) + 60_000L else now + p.positionMs + 60_000L
        val updated = p.copy(
            targetTimeElapsedMs = newTarget,
            positionMs = p.positionMs + 60_000L,
            durationMs = p.durationMs + 60_000L
        )
        alerts[0] = updated
        pulseRim()
        bindPrimaryAndSecondary()
        restartTickerIfNeeded()
    }

    private fun restartTickerIfNeeded() {
        handler.removeCallbacks(tickerRunnable)
        if (!isScreenOff && currentState != CapsuleState.HIDDEN && alerts.isNotEmpty()) {
            handler.post(tickerRunnable)
        }
    }

    private fun expandCard(startVelocityY: Float = 0f) {
        if (alerts.isEmpty()) return
        hideQuickActions()
        currentState = CapsuleState.EXPANDED_CARD
        settleToCompactPending = false
        onRequestWindowMode(true, true)

        val targetW = (resources.displayMetrics.widthPixels - dp(28f)).coerceAtMost(dp(400f))
        val targetH = estimateExpandedHeight()
        val targetR = dp(28f)

        animateSprings(
            targetWidth = targetW,
            targetHeight = targetH,
            targetRadius = targetR,
            targetScale = 1f,
            targetTx = 0f,
            targetTy = dp(10f),
            targetSplit = 0f,
            targetExpand = 1f,
            stiffness = 380f,
            damping = 0.78f,
            velY = startVelocityY
        )
    }

    private fun collapseToCompact(startVelocityX: Float = 0f, startVelocityY: Float = 0f) {
        hideQuickActions()
        if (alerts.isEmpty()) {
            hideCapsule()
            return
        }
        currentState = when {
            isKeyguardLocked && calibration.showOnLockScreen -> CapsuleState.LOCKSCREEN_CAPSULE
            alerts.size >= 2 -> CapsuleState.COMPACT_SPLIT
            else -> CapsuleState.COMPACT_SINGLE
        }
        settleToCompactPending = true
        animateToCompact(startVelocityX, startVelocityY)
    }

    private fun animateToCompact(startVelocityX: Float, startVelocityY: Float) {
        val targetSplit = if (alerts.size >= 2) dp(42f) else 0f
        animateSprings(
            targetWidth = dp(calibration.widthDp),
            targetHeight = dp(calibration.heightDp),
            targetRadius = dp(calibration.cornerRadiusDp),
            targetScale = 1f,
            targetTx = 0f,
            targetTy = 0f,
            targetSplit = targetSplit,
            targetExpand = 0f,
            stiffness = 460f,
            damping = 0.85f,
            velX = startVelocityX,
            velY = startVelocityY
        )
    }

    private fun animateSprings(
        targetWidth: Float,
        targetHeight: Float,
        targetRadius: Float,
        targetScale: Float,
        targetTx: Float,
        targetTy: Float,
        targetSplit: Float,
        targetExpand: Float,
        stiffness: Float,
        damping: Float,
        velX: Float = 0f,
        velY: Float = 0f
    ) {
        configureSpring(widthSpring, stiffness, damping, targetWidth)
        configureSpring(heightSpring, stiffness, damping, targetHeight)
        configureSpring(radiusSpring, stiffness, damping, targetRadius)
        configureSpring(scaleSpring, stiffness, damping, targetScale)
        configureSpring(transXSpring, stiffness, damping, targetTx, velX)
        configureSpring(transYSpring, stiffness, damping, targetTy, velY)
        configureSpring(splitSpring, stiffness, damping, targetSplit)
        configureSpring(expandSpring, stiffness, damping, targetExpand)
    }

    private fun configureSpring(
        spring: SpringAnimation,
        stiffness: Float,
        damping: Float,
        finalPosition: Float,
        startVelocity: Float = Float.NaN
    ) {
        spring.spring = SpringForce(finalPosition).apply {
            this.stiffness = stiffness
            this.dampingRatio = damping
        }
        if (!startVelocity.isNaN()) {
            spring.setStartVelocity(startVelocity)
        }
        spring.animateToFinalPosition(finalPosition)
    }

    private fun pulseRim() {
        rimAnimator?.cancel()
        rimAnimator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 650L
            addUpdateListener {
                curRimPulse = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun triggerTouchGlow(x: Float, y: Float) {
        if (!calibration.enableLuminousGlow) return
        glowTouchX = x
        glowTouchY = y
        glowAnimator?.cancel()
        glowAnimator = ValueAnimator.ofFloat(0.95f, 0f).apply {
            duration = 520L
            addUpdateListener {
                curTouchGlow = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun showQuickActions() {
        val first = alerts.firstOrNull() ?: return
        quickActionPopup.setPinned(first.isPinned)
        quickActionPopup.visibility = VISIBLE
        quickActionPopup.alpha = 0f
        quickActionPopup.scaleX = 0.88f
        quickActionPopup.scaleY = 0.88f
        showingQuickActions = true
        onRequestWindowMode(true, true)
        updateChildPositions()
        quickActionPopup.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(180L)
            .start()
    }

    private fun hideQuickActions() {
        if (!showingQuickActions) return
        showingQuickActions = false
        quickActionPopup.visibility = GONE
    }

    private fun estimateExpandedHeight(): Float {
        val primary = alerts.firstOrNull() ?: return dp(170f)
        return when (primary.category) {
            AlertCategory.MEDIA -> dp(224f)
            AlertCategory.DELIVERY -> dp(198f)
            AlertCategory.TIMER -> dp(192f)
            AlertCategory.NAVIGATION -> dp(188f)
            AlertCategory.TRANSIENT_CHARGING -> dp(164f)
            else -> dp(172f)
        }
    }

    private fun getCapsuleBounds(): FloatArray {
        val vw = width.toFloat()
        val baseCenterX = if (isWindowFullWidth) {
            // Interpolate smoothly from punch-hole (e.g. top-left Oppo F19 Pro) to centered card on expand
            val compactX = vw * 0.5f + dp(calibration.offsetXDp)
            val expandedX = vw * 0.5f
            compactX + (expandedX - compactX) * curExpandFraction
        } else {
            // Compact window itself is positioned at params.x = offsetXDp
            vw * 0.5f
        }
        anchorCenterX = baseCenterX + curTransX
        anchorTopY = dp(calibration.offsetYDp) + curTransY
        val left = anchorCenterX - curWidth * 0.5f
        val right = anchorCenterX + curWidth * 0.5f
        val top = anchorTopY
        val bottom = anchorTopY + curHeight
        return floatArrayOf(left, top, right, bottom)
    }

    private fun getSecondaryBubbleCenter(): Pair<Float, Float> {
        val bounds = getCapsuleBounds()
        val bubbleR = dp(17f)
        val cx = bounds[2] + curSplitGap - bubbleR
        val cy = (bounds[1] + bounds[3]) * 0.5f
        return cx to cy
    }

    private fun updateChildPositions() {
        if (width <= 0 || height <= 0) return
        val bounds = getCapsuleBounds()
        val left = bounds[0]
        val top = bounds[1]
        val w = (bounds[2] - bounds[0]).coerceAtLeast(1f)
        val h = (bounds[3] - bounds[1]).coerceAtLeast(1f)

        compactContainer.measure(
            MeasureSpec.makeMeasureSpec(w.toInt(), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(h.toInt(), MeasureSpec.EXACTLY)
        )
        compactContainer.layout(left.toInt(), top.toInt(), (left + w).toInt(), (top + h).toInt())

        // Keep cutout gap centered nicely inside pill
        val gapW = (w - dp(72f)).coerceIn(dp(18f), dp(64f)).toInt()
        if (compactCutoutGap.layoutParams.width != gapW) {
            compactCutoutGap.layoutParams = compactCutoutGap.layoutParams.apply { width = gapW }
        }

        // Secondary detached split bubble
        if (secondaryBubble.visibility == VISIBLE && alerts.size >= 2) {
            val bubbleSize = dpI(34)
            val (bx, by) = getSecondaryBubbleCenter()
            secondaryBubble.layout(
                (bx - bubbleSize * 0.5f).toInt(),
                (by - bubbleSize * 0.5f).toInt(),
                (bx + bubbleSize * 0.5f).toInt(),
                (by + bubbleSize * 0.5f).toInt()
            )
        }

        // Expanded card content (always centered nicely across the top of the screen)
        val expW = (resources.displayMetrics.widthPixels - dp(28f)).coerceAtMost(dp(400f)).toInt()
        val expH = estimateExpandedHeight().toInt()
        val expCenterX = if (isWindowFullWidth) width * 0.5f else anchorCenterX
        val expLeft = (expCenterX - expW * 0.5f).toInt()
        expandedContainer.measure(
            MeasureSpec.makeMeasureSpec(expW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(expH, MeasureSpec.EXACTLY)
        )
        expandedContainer.layout(expLeft, top.toInt(), expLeft + expW, top.toInt() + expH)

        // Quick action popup positioned gracefully below capsule/card
        if (showingQuickActions) {
            quickActionPopup.measure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST)
            )
            val pw = quickActionPopup.measuredWidth
            val ph = quickActionPopup.measuredHeight
            val px = (anchorCenterX - pw * 0.5f).toInt().coerceIn(dpI(12), (width - pw - dpI(12)).coerceAtLeast(dpI(12)))
            val py = (bounds[3] + dp(10f)).toInt()
            quickActionPopup.layout(px, py, px + pw, py + ph)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateChildPositions()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        updateChildPositions()
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (currentState == CapsuleState.HIDDEN) return
        val primary = alerts.firstOrNull() ?: return
        val bounds = getCapsuleBounds()
        val cx = (bounds[0] + bounds[2]) * 0.5f
        val cy = (bounds[1] + bounds[3]) * 0.5f

        canvas.save()
        canvas.scale(curScale, curScale, cx, cy)
        renderer.drawSurface(
            canvas = canvas,
            left = bounds[0],
            top = bounds[1],
            right = bounds[2],
            bottom = bounds[3],
            cornerRadius = curCornerRadius,
            expandFraction = curExpandFraction,
            rimPulseFraction = curRimPulse,
            accentColor = primary.accentColor,
            enableLuminousGlow = calibration.enableLuminousGlow,
            touchX = glowTouchX,
            touchY = glowTouchY,
            touchGlowAlpha = curTouchGlow
        )
        super.dispatchDraw(canvas)
        canvas.restore()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (currentState == CapsuleState.HIDDEN) return false
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            triggerTouchGlow(ev.x, ev.y)
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (currentState == CapsuleState.HIDDEN) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                downTime = SystemClock.uptimeMillis()
                isDraggingGesture = false
                longPressTriggered = false

                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }

                val bounds = getCapsuleBounds()
                val pad = dp(8f)
                downInsideCapsule =
                    event.x >= bounds[0] - pad && event.x <= bounds[2] + pad &&
                    event.y >= bounds[1] - pad && event.y <= bounds[3] + pad

                downOnSecondaryBubble = false
                if (alerts.size >= 2 && curExpandFraction < 0.25f) {
                    val (bx, by) = getSecondaryBubbleCenter()
                    downOnSecondaryBubble = hypot(event.x - bx, event.y - by) <= dp(24f)
                }

                if (downInsideCapsule || downOnSecondaryBubble) {
                    triggerTouchGlow(event.x, event.y)
                    fireHaptic()
                    configureSpring(scaleSpring, 520f, 0.72f, 0.96f)
                    handler.postDelayed(longPressRunnable, longPressTimeout)
                    return true
                }

                // Tap outside expanded card / popup collapses cleanly
                if (showingQuickActions) {
                    hideQuickActions()
                    if (currentState != CapsuleState.EXPANDED_CARD) {
                        onRequestWindowMode(false, true)
                    }
                    return true
                }
                if (currentState == CapsuleState.EXPANDED_CARD) {
                    collapseToCompact()
                    return true
                }
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                val dx = event.x - downX
                val dy = event.y - downY
                if (!isDraggingGesture && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    isDraggingGesture = true
                    handler.removeCallbacks(longPressRunnable)
                    configureSpring(scaleSpring, 520f, 0.80f, 1f)
                }
                if (isDraggingGesture && downInsideCapsule) {
                    if (currentState == CapsuleState.EXPANDED_CARD) {
                        // Elastic swipe up resistance
                        transYHolder.value = dy.coerceAtMost(dp(24f)) * 0.65f
                        curTransY = transYHolder.value
                        updateChildPositions()
                        invalidate()
                    } else {
                        transXHolder.value = dx * 0.55f
                        curTransX = transXHolder.value
                        updateChildPositions()
                        invalidate()
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                velocityTracker?.addMovement(event)
                velocityTracker?.computeCurrentVelocity(1000)
                val vx = velocityTracker?.xVelocity ?: 0f
                val vy = velocityTracker?.yVelocity ?: 0f
                velocityTracker?.recycle()
                velocityTracker = null

                configureSpring(scaleSpring, 460f, 0.75f, 1f)

                if (longPressTriggered) {
                    return true
                }

                val dx = event.x - downX
                val dy = event.y - downY

                if (downOnSecondaryBubble && !isDraggingGesture) {
                    promoteSecondaryAndExpand()
                    return true
                }

                if (isDraggingGesture && downInsideCapsule) {
                    when (currentState) {
                        CapsuleState.EXPANDED_CARD -> {
                            if (dy < -dp(36f) || vy < -600f) {
                                collapseToCompact(vx, vy)
                            } else {
                                configureSpring(transYSpring, 380f, 0.78f, dp(10f), vy)
                            }
                        }
                        CapsuleState.LOCKSCREEN_CAPSULE -> {
                            if (dy < -dp(26f) || vy < -500f) {
                                expandCard(vy)
                            } else if (dy > dp(34f) || vy > 600f) {
                                hideCapsule()
                            } else {
                                configureSpring(transXSpring, 460f, 0.85f, 0f, vx)
                            }
                        }
                        else -> {
                            if (abs(dx) > dp(46f) || abs(vx) > 700f) {
                                cycleAlerts()
                            } else {
                                configureSpring(transXSpring, 460f, 0.85f, 0f, vx)
                            }
                        }
                    }
                    return true
                }

                if (!isDraggingGesture && downInsideCapsule) {
                    if (showingQuickActions) {
                        hideQuickActions()
                        return true
                    }
                    if (currentState == CapsuleState.EXPANDED_CARD) {
                        alerts.firstOrNull()?.let { onLaunchAlertApp(it) }
                        collapseToCompact()
                    } else {
                        expandCard()
                    }
                    return true
                }
                return false
            }
        }
        return super.onTouchEvent(event)
    }

    private fun fireHaptic() {
        if (calibration.enableHaptics) {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    private fun copyText(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        fireHaptic()
        Toast.makeText(context, "Copied $text", Toast.LENGTH_SHORT).show()
    }

    private fun addActionPill(text: String, bgColor: Int, textColor: Int, onClick: () -> Unit) {
        val tv = TextView(context).apply {
            this.text = text
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dpI(14), dpI(8), dpI(14), dpI(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18f)
                setColor(bgColor)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                fireHaptic()
                onClick()
            }
        }
        actionChipsRow.addView(tv)
    }

    private fun makeCircleIconButton(iconRes: Int, sizeDp: Int, bgColor: Int, onClick: () -> Unit): ImageView {
        return ImageView(context).apply {
            setImageResource(iconRes)
            setColorFilter(Color.WHITE)
            val pad = (sizeDp * 0.24f).toInt()
            setPadding(dpI(pad), dpI(pad), dpI(pad), dpI(pad))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(bgColor)
            }
            layoutParams = LinearLayout.LayoutParams(dpI(sizeDp), dpI(sizeDp))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    }

    private fun spacerH(widthDp: Int): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(dpI(widthDp), 1)
    }

    private fun buildPillProgressDrawable(fillColor: Int): LayerDrawable {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(3f)
            setColor(Color.parseColor("#2BFFFFFF"))
        }
        val fgShape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(3f)
            setColor(fillColor)
        }
        val fg = ClipDrawable(fgShape, Gravity.START, ClipDrawable.HORIZONTAL)
        return LayerDrawable(arrayOf(bg, fg)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }
    }

    private fun formatMmSs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return String.format("%02d:%02d", min, sec)
    }

    private fun dp(value: Float): Float = value * density
    private fun dpI(value: Int): Int = (value * density).toInt()
}
