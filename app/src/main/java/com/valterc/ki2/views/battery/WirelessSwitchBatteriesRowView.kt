package com.valterc.ki2.views.battery

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import com.valterc.ki2.R
import com.valterc.ki2.data.switches.SwitchSide
import com.valterc.ki2.data.switches.WirelessSwitchBatteryLevel
import com.valterc.ki2.data.switches.WirelessSwitchInfo
import kotlin.math.roundToInt

/**
 * Compact horizontal row of small battery graphics, one per wireless switch. Batteries are bottom aligned so the row
 * can be given the same height as a larger battery to align with its base.
 */
class WirelessSwitchBatteriesRowView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    LinearLayout(context, attrs) {

    /**
     * Styler applied to each battery graphic after the default battery level style, or null to keep the default style.
     */
    var batteryStyler: BatteryStyler? = null
        set(value) {
            field = value
            bindBatteries()
        }

    /**
     * Border stroke width of each battery graphic, in pixels.
     */
    var batteryBorderStrokeWidth: Float = BATTERY_BORDER_STROKE_WIDTH
        set(value) {
            field = value
            bindBatteries()
        }

    private var sortedSwitches: List<WirelessSwitchInfo> = emptyList()

    private val batteryHeight: Int

    init {
        orientation = HORIZONTAL
        gravity = Gravity.BOTTOM

        val array = context.obtainStyledAttributes(attrs, R.styleable.WirelessSwitchBatteriesRowView)
        try {
            batteryHeight = array.getDimensionPixelSize(R.styleable.WirelessSwitchBatteriesRowView_batteryHeight, dp(BATTERY_HEIGHT_DP))
        } finally {
            array.recycle()
        }
    }

    fun setSwitches(switches: List<WirelessSwitchInfo>) {
        sortedSwitches = switches.sortedWith(compareBy({ it.type }, { sideOrder(it.side) }, { it.slot }))

        while (childCount > sortedSwitches.size) {
            removeViewAt(childCount - 1)
        }
        while (childCount < sortedSwitches.size) {
            addView(createBatteryView(), createBatteryLayoutParams(childCount))
        }

        bindBatteries()
    }

    private fun bindBatteries() {
        sortedSwitches.forEachIndexed { index, switch ->
            (getChildAt(index) as BatteryView).apply {
                setWirelessSwitchBatteryLevel(switch.batteryLevel)
                borderStrokeWidth = batteryBorderStrokeWidth
                batteryStyler?.style(this, switch.batteryLevel)
            }
        }
    }

    private fun createBatteryView(): BatteryView {
        return BatteryView(context, null).apply {
            orientation = BatteryView.Orientation.VERTICAL_TOP
        }
    }

    private fun createBatteryLayoutParams(index: Int): LayoutParams {
        return LayoutParams(dp(BATTERY_WIDTH_DP), batteryHeight).apply {
            gravity = Gravity.BOTTOM
            marginStart = if (index == 0) 0 else dp(BATTERY_SPACING_DP)
        }
    }

    private fun sideOrder(side: SwitchSide): Int = when (side) {
        SwitchSide.LEFT -> 0
        SwitchSide.RIGHT -> 2
        else -> 1
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    /**
     * Customizes the battery graphic of a switch, for example to match the colors of another battery.
     */
    fun interface BatteryStyler {
        fun style(batteryView: BatteryView, level: WirelessSwitchBatteryLevel)
    }

    companion object {
        private const val BATTERY_WIDTH_DP = 5
        // Default battery height, can be changed with the batteryHeight attribute.
        private const val BATTERY_HEIGHT_DP = 12
        private const val BATTERY_SPACING_DP = 2
        private const val BATTERY_BORDER_STROKE_WIDTH = 2f
    }
}
