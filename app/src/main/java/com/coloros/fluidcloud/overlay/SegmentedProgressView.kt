package com.coloros.fluidcloud.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/**
 * Segmented Milestone Progress Bar with glowing moving rider indicator
 * for Food Delivery & Ride-hailing cards (Swiggy, Zomato, Uber, Rapido, Blinkit).
 */
class SegmentedProgressView(context: Context) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val inactivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(46, 255, 255, 255)
        style = Paint.Style.FILL
    }
    private val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FC8019")
        style = Paint.Style.FILL
    }
    private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val segRect = RectF()

    private var accentColor = Color.parseColor("#FC8019")
    private var progress = 0.62f
    private var segments = 4

    fun configure(accent: Int, currentProgress: Float, segmentCount: Int = 4) {
        accentColor = accent
        progress = currentProgress.coerceIn(0f, 1f)
        segments = segmentCount.coerceAtLeast(2)
        activePaint.color = accent
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val pad = 10f * density
        val left = pad
        val right = width - pad
        val totalW = (right - left).coerceAtLeast(1f)
        val cy = height * 0.5f
        val barH = 4.5f * density
        val gap = 6f * density
        val segW = ((totalW - gap * (segments - 1)) / segments).coerceAtLeast(4f)
        val activePx = totalW * progress

        for (i in 0 until segments) {
            val sx = left + i * (segW + gap)
            val ex = sx + segW
            segRect.set(sx, cy - barH * 0.5f, ex, cy + barH * 0.5f)
            canvas.drawRoundRect(segRect, barH * 0.5f, barH * 0.5f, inactivePaint)

            val segRelStart = sx - left
            if (activePx > segRelStart) {
                val fillRight = (left + activePx).coerceAtMost(ex)
                segRect.set(sx, cy - barH * 0.5f, fillRight, cy + barH * 0.5f)
                canvas.drawRoundRect(segRect, barH * 0.5f, barH * 0.5f, activePaint)
            }
        }

        // Moving luminous rider marker
        val markerX = left + activePx
        glowPaint.color = Color.argb(95, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        canvas.drawCircle(markerX, cy, 9.5f * density, glowPaint)

        nodePaint.color = Color.WHITE
        canvas.drawCircle(markerX, cy, 5.2f * density, nodePaint)
        nodePaint.color = accentColor
        canvas.drawCircle(markerX, cy, 3.0f * density, nodePaint)
    }
}
