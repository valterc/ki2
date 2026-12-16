package com.valterc.ki2.karoo.overlay

import com.valterc.ki2.data.switches.SwitchSide
import com.valterc.ki2.data.switches.SwitchType
import com.valterc.ki2.data.switches.WirelessSwitchBatteryLevel
import com.valterc.ki2.data.switches.WirelessSwitchInfo
import com.valterc.ki2.data.switches.WirelessSwitchesInfo
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OverlayTriggersTest {

    private val switches = WirelessSwitchesInfo(
        listOf(WirelessSwitchInfo(1, SwitchType.ROAD_SHIFTER, SwitchSide.LEFT, WirelessSwitchBatteryLevel.LOW))
    )

    @Test
    fun `wireless switches info shows overlay with battery trigger`() {
        val triggers = OverlayTriggers(setOf("battery"))
        triggers.onWirelessSwitchesInfo(switches)

        assertTrue(triggers.queryAndClearShouldShowOverlay())
        assertFalse(triggers.queryAndClearShouldShowOverlay())
    }

    @Test
    fun `wireless switches info does not show overlay without battery trigger`() {
        val triggers = OverlayTriggers(setOf("connection", "shifting", "upcoming-synchro-shift", "primary-hidden"))
        triggers.onWirelessSwitchesInfo(switches)

        assertFalse(triggers.queryAndClearShouldShowOverlay())
    }
}
