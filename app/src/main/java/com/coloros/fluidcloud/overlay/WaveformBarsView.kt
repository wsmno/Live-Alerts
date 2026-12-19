package com.coloros.fluidcloud.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.Choreographer
import android.view.View
import kotlin.math.abs
import kotlin.math.sin

/**
 * 5-bar Palette-tinted live audio waveform View.
 * Smoothly flattens when paused and stops its Choreographer loop when detached,
 * hidden, or when the screen turns off for near-zero battery drain.
 */
class WaveformBarsView(context: Context) : View(context), Choreographer.FrameCallback {

    private val density = context.resources.displayMetrics.density
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1DB954")
        style = Paint.Style.FILL
    }
    private val barRect = RectF()
    private val barHeights = FloatArray(5) { 0.25f }
    private val phases = floatArrayOf(0.0f, 1.3f, 2.5f, 0.7f, 3.1f)
    private val speeds = floatArrayOf(4.2f, 5.4f, 6.1f, 4.9f, 5.8f)

    private var isPlaying = true
    private var isAnimating = false
    private var startTimeNs = 0L
    private var amplitudeEnvelope = 1f

    fun setBarColor(color: Int) {
        barPaint.color = color
        invalidate()
    }

    fun setPlaying(playing: Boolean) {
        if (isPlaying == playing) return
        isPlaying = playing
        ensureLoopState()
    }

    fun setPowerPaused(paused: Boolean) {
        if (paused) {
            stopLoop()
        } else {
            ensureLoopState()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ensureLoopState()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopLoop()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) {
            ensureLoopState()
        } else {
            stopLoop()
        }
    }

    private fun ensureLoopState() {
        if (!isAttachedToWindow || visibility != VISIBLE) {
            stopLoop()
            return
        }
        if (!isAnimating) {
            isAnimating = true
            startTimeNs = System.nanoTime()
            Choreographer.getInstance().postFrameCallback(this)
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
        val elapsedSec = (frameTimeNanos - startTimeNs) / 1_000_000_000f

        val targetAmp = if (isPlaying) 1f else 0f
        amplitudeEnvelope += (targetAmp - amplitudeEnvelope) * 0.14f

        for (i in 0 until 5) {
            val wave = 0.25f + 0.72f * abs(sin(elapsedSec * speeds[i] + phases[i]))
            val idle = 0.18f
            barHeights[i] = idle + (wave - idle) * amplitudeEnvelope
        }

        invalidate()

        if (!isPlaying && amplitudeEnvelope < 0.02f) {
            amplitudeEnvelope = 0f
            for (i in 0 until 5) barHeights[i] = 0.18f
            invalidate()
            stopLoop()
        } else {
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val count = 5
        val gap = 1.8f * density
        val totalGap = gap * (count - 1)
        val barWidth = ((w - totalGap) / count).coerceAtLeast(2f * density)
        val startX = (w - (barWidth * count + totalGap)) * 0.5f
        val radius = barWidth * 0.5f

        for (i in 0 until count) {
            val bh = (h * barHeights[i]).coerceAtLeast(barWidth)
            val x = startX + i * (barWidth + gap)
            val top = (h - bh) * 0.5f
            barRect.set(x, top, x + barWidth, top + bh)
            canvas.drawRoundRect(barRect, radius, radius, barPaint)
        }
    }
}
