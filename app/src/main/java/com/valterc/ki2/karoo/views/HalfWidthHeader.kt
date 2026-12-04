package com.valterc.ki2.karoo.views

import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.TextView
import androidx.appcompat.widget.LinearLayoutCompat
import com.valterc.ki2.views.battery.BatteryView
import kotlin.math.roundToInt

/**
 * Adapts a gears header for half width views by hiding the title. In compact mode, used when switch batteries are
 * displayed, the gearing text is smaller, aligned to the end of the view and its bottom is aligned with the bottom of
 * the battery graphic. Otherwise the gearing text keeps its regular size and is placed next to the battery, vertically
 * centered, as in full width views. The battery, switch batteries and gearing text must be inside the same horizontal
 * LinearLayoutCompat.
 */
internal class HalfWidthHeader(
    private val battery: BatteryView,
    private val gearingText: TextView,
    title: TextView
) {
    private val container = gearingText.parent as LinearLayoutCompat
    private val regularTextSize = gearingText.textSize
    private val regularSpacing = (gearingText.layoutParams as LinearLayoutCompat.LayoutParams).marginStart
    private val compactSpacing = (COMPACT_SPACING_DP * gearingText.resources.displayMetrics.density).roundToInt()
    private var compact: Boolean? = null

    init {
        title.visibility = View.GONE

        container.isBaselineAligned = false
        container.layoutParams = container.layoutParams.apply { width = LinearLayoutCompat.LayoutParams.MATCH_PARENT }

        gearingText.layoutParams = (gearingText.layoutParams as LinearLayoutCompat.LayoutParams).apply {
            width = 0
            weight = 1f
        }

        setCompact(false)
    }

    /**
     * Use a smaller, end and bottom aligned, gearing text to leave room for the switch batteries, or the regular text
     * placed next to the battery.
     */
    fun setCompact(compact: Boolean) {
        if (this.compact == compact) {
            return
        }
        this.compact = compact

        for (index in 0 until container.childCount) {
            val child = container.getChildAt(index)
            child.layoutParams = (child.layoutParams as LinearLayoutCompat.LayoutParams).apply {
                gravity = if (compact) Gravity.BOTTOM else Gravity.CENTER_VERTICAL
            }
        }

        if (compact) {
            gearingText.setTextSize(TypedValue.COMPLEX_UNIT_SP, COMPACT_TEXT_SIZE_SP)
            gearingText.textAlignment = View.TEXT_ALIGNMENT_VIEW_END
        } else {
            gearingText.setTextSize(TypedValue.COMPLEX_UNIT_PX, regularTextSize)
            gearingText.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }

        // Gearing text has no descenders: in compact mode place its baseline, instead of its bottom, on the battery
        // outline bottom.
        val bottomMargin = if (compact) {
            gearingText.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            batteryOutlineBottomInset().roundToInt() - (gearingText.measuredHeight - gearingText.baseline)
        } else {
            0
        }
        gearingText.layoutParams = (gearingText.layoutParams as LinearLayoutCompat.LayoutParams).apply {
            marginStart = if (compact) compactSpacing else regularSpacing
            this.bottomMargin = bottomMargin
        }
    }

    /**
     * Distance between the bottom of the vertical battery view and the outer edge of its drawn outline. The vertical
     * renderer draws a horizontal battery inset by half the stroke and scales it by height / width when rotating it.
     */
    private fun batteryOutlineBottomInset(): Float {
        val width = battery.layoutParams.width.toFloat()
        val height = battery.layoutParams.height.toFloat()
        if (width <= 0 || height <= 0) {
            return 0f
        }
        return battery.borderStrokeWidth / 2 * (height / width - 1)
    }

    private companion object {
        const val COMPACT_TEXT_SIZE_SP = 18f
        const val COMPACT_SPACING_DP = 3
    }
}
