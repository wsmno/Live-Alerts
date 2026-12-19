package com.coloros.fluidcloud.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View

/**
 * Luminous chasing-light interactive seek bar for the Media / Spotify expanded card.
 * Features a glowing shimmer wave chasing across the active track and smooth scrubbing.
 */
class ChasingSeekBarView(context: Context) : View(context), Choreographer.FrameCallback {

    private val density = context.resources.displayMetrics.density
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(46, 255, 255, 255)
        style = Paint.Style.FILL
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val thumbGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val trackRect = RectF()
    private val fillRect = RectF()

    private var accentColor: Int = Color.parseColor("#1DB954")
    private var progress: Float = 0.42f
    private var isPlaying: Boolean = true
    private var isDragging: Boolean = false
    private var shimmerPhase: Float = 0f
    private var isAnimating: Boolean = false
    private var lastTimeNs: Long = 0L

    var onSeekChanged: ((Float) -> Unit)? = null

    fun setAccentColor(color: Int) {
        accentColor = color
        invalidate()
    }

    fun setProgress(value: Float) {
        if (!isDragging) {
            progress = value.coerceIn(0f, 1f)
            invalidate()
        }
    }

    fun setPlaying(playing: Boolean) {
        isPlaying = playing
        ensureLoop()
    }

    fun setPowerPaused(paused: Boolean) {
        if (paused) stopLoop() else ensureLoop()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ensureLoop()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopLoop()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) ensureLoop() else stopLoop()
    }

    private fun ensureLoop() {
        if (isAttachedToWindow && visibility == VISIBLE && isPlaying && !isAnimating) {
            isAnimating = true
            lastTimeNs = System.nanoTime()
            Choreographer.getInstance().postFrameCallback(this)
        } else if (!isPlaying) {
            stopLoop()
        }
    }

    private fun stopLoop() {
        if (isAnimating) {
            isAnimating = false
            Choreographer.getInstance().removeFrameCallback(this)
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!isAnimating) return
        val dt = ((frameTimeNanos - lastTimeNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastTimeNs = frameTimeNanos
        shimmerPhase = (shimmerPhase + dt * 0.65f) % 1.4f
        invalidate()
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val horizontalPad = 8f * density
        val usableWidth = (width - horizontalPad * 2f).coerceAtLeast(1f)
        return when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isDragging = true
                parent?.requestDisallowInterceptTouchEvent(true)
                progress = ((event.x - horizontalPad) / usableWidth).coerceIn(0f, 1f)
                onSeekChanged?.invoke(progress)
                invalidate()
                true
            }
            MotionEvent.ACTION_MOVE -> {
                progress = ((event.x - horizontalPad) / usableWidth).coerceIn(0f, 1f)
                onSeekChanged?.invoke(progress)
                invalidate()
                true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                true
            }
            else -> super.onTouchEvent(event)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val pad = 8f * density
        val trackHeight = (if (isDragging) 6f else 4f) * density
        val cy = height * 0.5f
        val left = pad
        val right = width - pad
        val activeRight = left + (right - left) * progress

        trackRect.set(left, cy - trackHeight * 0.5f, right, cy + trackHeight * 0.5f)
        canvas.drawRoundRect(trackRect, trackHeight * 0.5f, trackHeight * 0.5f, trackPaint)

        if (activeRight > left + 1f) {
            val shimmerStart = left + (activeRight - left) * (shimmerPhase - 0.35f)
            val shimmerEnd = shimmerStart + (right - left) * 0.32f
            val brightColor = Color.rgb(
                (Color.red(accentColor) + 110).coerceAtMost(255),
                (Color.green(accentColor) + 110).coerceAtMost(255),
                (Color.blue(accentColor) + 110).coerceAtMost(255)
            )
            fillPaint.shader = LinearGradient(
                shimmerStart,
                0f,
                shimmerEnd,
                0f,
                intArrayOf(accentColor, brightColor, Color.WHITE, accentColor),
                floatArrayOf(0f, 0.42f, 0.6f, 1f),
                Shader.TileMode.CLAMP
            )
            fillRect.set(left, cy - trackHeight * 0.5f, activeRight, cy + trackHeight * 0.5f)
            canvas.drawRoundRect(fillRect, trackHeight * 0.5f, trackHeight * 0.5f, fillPaint)
        }

        val glowRadius = (if (isDragging) 11f else 7.5f) * density
        thumbGlowPaint.color = Color.argb(
            if (isDragging) 105 else 68,
            Color.red(accentColor),
            Color.green(accentColor),
            Color.blue(accentColor)
        )
        canvas.drawCircle(activeRight, cy, glowRadius, thumbGlowPaint)

        val thumbRadius = (if (isDragging) 6f else 4.5f) * density
        canvas.drawCircle(activeRight, cy, thumbRadius, thumbPaint)
    }
}
