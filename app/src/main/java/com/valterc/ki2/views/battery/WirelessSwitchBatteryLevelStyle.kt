package com.valterc.ki2.views.battery

import com.valterc.ki2.R
import com.valterc.ki2.data.switches.WirelessSwitchBatteryLevel

fun BatteryView.setWirelessSwitchBatteryLevel(level: WirelessSwitchBatteryLevel) {
    value = when (level) {
        WirelessSwitchBatteryLevel.HIGH -> 1f
        WirelessSwitchBatteryLevel.MID -> 0.5f
        WirelessSwitchBatteryLevel.LOW -> 0.15f
        WirelessSwitchBatteryLevel.UNKNOWN -> 0f
    }
    val color = context.getColor(when (level) {
        WirelessSwitchBatteryLevel.HIGH, WirelessSwitchBatteryLevel.MID -> R.color.hh_success_green_600
        WirelessSwitchBatteryLevel.LOW -> R.color.hh_red
        WirelessSwitchBatteryLevel.UNKNOWN -> R.color.hh_grey
    })
    setForegroundColor(color)
    setBorderColor(color)
}
