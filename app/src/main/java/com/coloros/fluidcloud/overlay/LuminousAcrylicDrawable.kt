package com.coloros.fluidcloud.overlay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.max

/**
 * Renders ColorOS 15/16/17 Fluid Design material language:
 * - Compact Pill: Pure #000000 AMOLED black fill with a 0.75dp inner rim (#26FFFFFF)
 *   that subtly brightens on alert updates.
 * - Expanded Card (Liquid Acrylic): Dark frosted obsidian glass (#E6111317) with
 *   28dp corners, 1dp top specular edge highlight (#33FFFFFF), subtle bottom reflection
 *   (#14FFFFFF), and a soft radial Luminous touch glow radiating from finger tap position.
 */
class LuminousAcrylicRenderer(private val density: Float) {

    private val rect = RectF()
    private val rimRect = RectF()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val specularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ambientTintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private var cachedSpecHeight = -1f
    private var cachedSpecColorTop = 0
    private var cachedSpecColorBottom = 0
    private var specularShader: LinearGradient? = null

    fun drawSurface(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        cornerRadius: Float,
        expandFraction: Float,
        rimPulseFraction: Float,
        accentColor: Int,
        enableLuminousGlow: Boolean,
        touchX: Float,
        touchY: Float,
        touchGlowAlpha: Float
    ) {
        val w = right - left
        val h = bottom - top
        if (w <= 1f || h <= 1f) return

        rect.set(left, top, right, bottom)
        val clampedRadius = cornerRadius.coerceIn(0f, minOf(w, h) * 0.5f)

        // Subtle floating depth shadow when expanded
        if (expandFraction > 0.02f) {
            val shadowSpread = 6f * density * expandFraction
            shadowPaint.color = Color.argb((110 * expandFraction).toInt().coerceIn(0, 255), 0, 0, 0)
            rimRect.set(
                left - shadowSpread * 0.3f,
                top + 4f * density * expandFraction,
                right + shadowSpread * 0.3f,
                bottom + shadowSpread
            )
            canvas.drawRoundRect(rimRect, clampedRadius + shadowSpread * 0.25f, clampedRadius + shadowSpread * 0.25f, shadowPaint)
        }

        // Blend AMOLED #000000 (compact) -> Frosted Obsidian #E6111317 (expanded)
        val bgAlpha = lerp(255f, 232f, expandFraction).toInt().coerceIn(0, 255)
        val bgR = lerp(0f, 17f, expandFraction).toInt()
        val bgG = lerp(0f, 19f, expandFraction).toInt()
        val bgB = lerp(0f, 23f, expandFraction).toInt()
        fillPaint.color = Color.argb(bgAlpha, bgR, bgG, bgB)
        canvas.drawRoundRect(rect, clampedRadius, clampedRadius, fillPaint)

        // Soft accent ambient sheen inside expanded card
        if (expandFraction > 0.05f) {
            val tintAlpha = (28f * expandFraction).toInt().coerceIn(0, 60)
            ambientTintPaint.shader = RadialGradient(
                left + w * 0.18f,
                top + h * 0.18f,
                max(w * 0.72f, 40f),
                Color.argb(tintAlpha, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, clampedRadius, clampedRadius, ambientTintPaint)
        }

        // Luminous touch glow (radial bloom radiating from finger tap position)
        if (enableLuminousGlow && touchGlowAlpha > 0.01f) {
            val bloomRadius = max(w, h) * 0.68f
            val centerAlpha = (92f * touchGlowAlpha).toInt().coerceIn(0, 140)
            val edgeAlpha = (24f * touchGlowAlpha).toInt().coerceIn(0, 60)
            glowPaint.shader = RadialGradient(
                touchX,
                touchY,
                bloomRadius,
                intArrayOf(
                    Color.argb(centerAlpha, 255, 255, 255),
                    Color.argb(edgeAlpha, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.36f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, clampedRadius, clampedRadius, glowPaint)
        }

        // Inner rim: 0.75dp #26FFFFFF in compact (brightens gently on update pulse)
        val rimStrokePx = lerp(0.75f * density, 1.0f * density, expandFraction)
        val baseRimAlpha = lerp(38f, 28f, expandFraction)
        val pulseBoost = rimPulseFraction * 125f
        val rimAlpha = (baseRimAlpha + pulseBoost).toInt().coerceIn(0, 220)
        rimRect.set(
            left + rimStrokePx * 0.5f,
            top + rimStrokePx * 0.5f,
            right - rimStrokePx * 0.5f,
            bottom - rimStrokePx * 0.5f
        )
        rimPaint.strokeWidth = rimStrokePx
        rimPaint.color = if (rimPulseFraction > 0.05f && expandFraction < 0.5f) {
            blendColors(
                Color.argb(rimAlpha, 255, 255, 255),
                Color.argb(rimAlpha, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                rimPulseFraction * 0.45f
            )
        } else {
            Color.argb(rimAlpha, 255, 255, 255)
        }
        canvas.drawRoundRect(rimRect, max(0f, clampedRadius - rimStrokePx * 0.5f), max(0f, clampedRadius - rimStrokePx * 0.5f), rimPaint)

        // Expanded card specular gradient border: 1dp top #33FFFFFF -> transparent -> #14FFFFFF bottom reflection
        if (expandFraction > 0.05f) {
            val topAlpha = (51f * expandFraction).toInt().coerceIn(0, 100) // #33FFFFFF = 51
            val bottomAlpha = (20f * expandFraction).toInt().coerceIn(0, 60) // #14FFFFFF = 20
            val topColor = Color.argb(topAlpha, 255, 255, 255)
            val bottomColor = Color.argb(bottomAlpha, 255, 255, 255)

            if (cachedSpecHeight != h || cachedSpecColorTop != topColor || cachedSpecColorBottom != bottomColor) {
                cachedSpecHeight = h
                cachedSpecColorTop = topColor
                cachedSpecColorBottom = bottomColor
                specularShader = LinearGradient(
                    0f,
                    top,
                    0f,
                    bottom,
                    intArrayOf(topColor, Color.TRANSPARENT, Color.TRANSPARENT, bottomColor),
                    floatArrayOf(0f, 0.24f, 0.78f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            specularPaint.strokeWidth = 1.0f * density
            specularPaint.shader = specularShader
            canvas.drawRoundRect(rimRect, max(0f, clampedRadius - rimStrokePx * 0.5f), max(0f, clampedRadius - rimStrokePx * 0.5f), specularPaint)
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

    private fun blendColors(c1: Int, c2: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val a = (Color.alpha(c1) * inv + Color.alpha(c2) * ratio).toInt()
        val r = (Color.red(c1) * inv + Color.red(c2) * ratio).toInt()
        val g = (Color.green(c1) * inv + Color.green(c2) * ratio).toInt()
        val b = (Color.blue(c1) * inv + Color.blue(c2) * ratio).toInt()
        return Color.argb(a, r, g, b)
    }
}
