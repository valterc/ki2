package com.valterc.ki2.karoo.overlay.manager

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.valterc.ki2.data.connection.ConnectionInfo
import com.valterc.ki2.data.connection.ConnectionStatus
import com.valterc.ki2.data.device.DeviceId
import com.valterc.ki2.data.switches.SwitchSide
import com.valterc.ki2.data.switches.SwitchType
import com.valterc.ki2.data.switches.WirelessSwitchBatteryLevel
import com.valterc.ki2.data.switches.WirelessSwitchInfo
import com.valterc.ki2.data.switches.WirelessSwitchesInfo
import com.valterc.ki2.karoo.Ki2ExtensionContext
import com.valterc.ki2.karoo.overlay.OverlayPreferences
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import java.util.function.BiConsumer

@RunWith(AndroidJUnit4::class)
class BaseOverlayManagerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val extensionContext = Ki2ExtensionContext("ki2", object : ContextWrapper(context) {
        override fun bindService(service: Intent, connection: ServiceConnection, flags: Int) = true
        override fun unbindService(connection: ServiceConnection) {}
    })

    // The overlay is disabled, so no overlay window is created.
    private val manager = object : BaseOverlayManager(extensionContext) {
        override fun getOverlayTriggersSet(): Set<String> = emptySet()
        override fun getOverlayDuration() = 0
        override fun isOverlayEnabled() = false
        override fun getOverlayPositionY() = 0
        override fun getOverlayPositionX() = 0
        override fun getOverlayTheme() = "default_light_gear_index"
        override fun getOverlayPreferences(): OverlayPreferences? = null
    }

    private val bikeWithSwitches = DeviceId(1, 1, 1)
    private val bikeWithoutSwitches = DeviceId(2, 2, 2)
    private val switches = WirelessSwitchesInfo(
        listOf(WirelessSwitchInfo(1, SwitchType.ROAD_SHIFTER, SwitchSide.LEFT, WirelessSwitchBatteryLevel.HIGH))
    )

    @After
    fun tearDown() {
        manager.dispose()
        extensionContext.serviceClient.dispose()
        extensionContext.karooSystem.disconnect()
    }

    @Test
    fun switchesOfPreviousDeviceAreNotUsedAfterChangingDevice() {
        val connection = listener<ConnectionInfo>("connectionInfoListener")
        val wirelessSwitches = listener<WirelessSwitchesInfo>("wirelessSwitchesListener")

        connection.accept(bikeWithSwitches, ConnectionInfo(ConnectionStatus.ESTABLISHED))
        wirelessSwitches.accept(bikeWithSwitches, switches)
        assertSame(switches, manager.currentWirelessSwitchesInfo)

        // The router does not push switches info when the new device has none.
        connection.accept(bikeWithoutSwitches, ConnectionInfo(ConnectionStatus.ESTABLISHED))
        assertNull(manager.currentWirelessSwitchesInfo)

        val otherSwitches = WirelessSwitchesInfo(emptyList())
        wirelessSwitches.accept(bikeWithoutSwitches, otherSwitches)
        assertSame(otherSwitches, manager.currentWirelessSwitchesInfo)
    }

    @Test
    fun switchesAreNotUsedBeforeDeviceConnectionIsKnown() {
        listener<WirelessSwitchesInfo>("wirelessSwitchesListener").accept(bikeWithSwitches, switches)
        assertNull(manager.currentWirelessSwitchesInfo)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> listener(name: String): BiConsumer<DeviceId, T> =
        BaseOverlayManager::class.java.getDeclaredField(name).apply { isAccessible = true }.get(manager) as BiConsumer<DeviceId, T>
}
