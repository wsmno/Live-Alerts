package com.coloros.fluidcloud.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.coloros.fluidcloud.R

/**
 * ColorOS long-press quick action popup offering Dismiss, Mute App, and Pin pills.
 */
class QuickActionPopupView(context: Context) : LinearLayout(context) {

    var onDismissClick: (() -> Unit)? = null
    var onMuteClick: (() -> Unit)? = null
    var onPinClick: (() -> Unit)? = null

    private val density = context.resources.displayMetrics.density
    private val pinLabel: TextView

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val hPad = dp(8)
        val vPad = dp(6)
        setPadding(hPad, vPad, hPad, vPad)

        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(Color.parseColor("#EB16191F"))
            setStroke(dp(1), Color.parseColor("#30FFFFFF"))
        }

        val dismissBtn = makeChip(R.drawable.ic_close, "Dismiss", Color.parseColor("#FF5C6C")) {
            onDismissClick?.invoke()
        }
        val muteBtn = makeChip(R.drawable.ic_mute, "Mute App", Color.parseColor("#FFD166")) {
            onMuteClick?.invoke()
        }
        val (pinBtn, pinTextView) = makeChipWithLabel(R.drawable.ic_pin, "Pin", Color.parseColor("#4D9BFF")) {
            onPinClick?.invoke()
        }
        pinLabel = pinTextView

        addView(dismissBtn)
        addView(spacer(dp(6)))
        addView(muteBtn)
        addView(spacer(dp(6)))
        addView(pinBtn)
    }

    fun setPinned(pinned: Boolean) {
        pinLabel.text = if (pinned) "Unpin" else "Pin"
    }

    private fun makeChip(iconRes: Int, label: String, tint: Int, onClick: () -> Unit): View {
        return makeChipWithLabel(iconRes, label, tint, onClick).first
    }

    private fun makeChipWithLabel(
        iconRes: Int,
        label: String,
        tint: Int,
        onClick: () -> Unit
    ): Pair<View, TextView> {
        val chip = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#1AFFFFFF"))
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

        val icon = ImageView(context).apply {
            setImageResource(iconRes)
            setColorFilter(tint)
            layoutParams = LayoutParams(dp(15), dp(15)).apply {
                marginEnd = dp(6)
            }
        }
        val tv = TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            paint.isFakeBoldText = true
        }
        chip.addView(icon)
        chip.addView(tv)
        return chip to tv
    }

    private fun spacer(widthPx: Int): View = View(context).apply {
        layoutParams = LayoutParams(widthPx, 1)
    }

    private fun dp(value: Int): Int = (value * density).toInt()
}
