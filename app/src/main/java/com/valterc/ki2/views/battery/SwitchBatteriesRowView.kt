package com.valterc.ki2.views.battery

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import com.valterc.ki2.data.switches.SwitchSide
import com.valterc.ki2.data.switches.WirelessSwitchInfo
import kotlin.math.roundToInt

/**
 * Compact horizontal row of small battery graphics, one per wireless switch. Batteries are bottom aligned so the row
 * can be given the same height as a larger battery to align with its base.
 */
class SwitchBatteriesRowView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    LinearLayout(context, attrs) {

    init {
        orientation = HORIZONTAL
        gravity = Gravity.BOTTOM
    }

    fun setSwitches(switches: List<WirelessSwitchInfo>) {
        val sortedSwitches = switches.sortedWith(compareBy({ it.type }, { sideOrder(it.side) }, { it.slot }))

        while (childCount > sortedSwitches.size) {
            removeViewAt(childCount - 1)
        }
        while (childCount < sortedSwitches.size) {
            addView(createBatteryView(), createBatteryLayoutParams(childCount))
        }

        sortedSwitches.forEachIndexed { index, switch ->
            (getChildAt(index) as BatteryView).setSwitchBatteryLevel(switch.batteryLevel)
        }
    }

    private fun createBatteryView(): BatteryView {
        return BatteryView(context, null).apply {
            orientation = BatteryView.Orientation.VERTICAL_TOP
            borderStrokeWidth = BATTERY_BORDER_STROKE_WIDTH
        }
    }

    private fun createBatteryLayoutParams(index: Int): LayoutParams {
        return LayoutParams(dp(BATTERY_WIDTH_DP), dp(BATTERY_HEIGHT_DP)).apply {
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

    companion object {
        private const val BATTERY_WIDTH_DP = 5
        private const val BATTERY_HEIGHT_DP = 12
        private const val BATTERY_SPACING_DP = 2
        private const val BATTERY_BORDER_STROKE_WIDTH = 2f
    }
}
