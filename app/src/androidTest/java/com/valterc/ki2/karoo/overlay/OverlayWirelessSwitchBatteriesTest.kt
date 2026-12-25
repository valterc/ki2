package com.valterc.ki2.karoo.overlay

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.valterc.ki2.R
import com.valterc.ki2.data.connection.ConnectionInfo
import com.valterc.ki2.data.connection.ConnectionStatus
import com.valterc.ki2.data.device.BatteryInfo
import com.valterc.ki2.data.device.DeviceId
import com.valterc.ki2.data.preferences.PreferencesView
import com.valterc.ki2.data.preferences.device.DevicePreferencesView
import com.valterc.ki2.data.shifting.BuzzerType
import com.valterc.ki2.data.shifting.FrontTeethPattern
import com.valterc.ki2.data.shifting.RearTeethPattern
import com.valterc.ki2.data.shifting.ShiftingInfo
import com.valterc.ki2.data.shifting.ShiftingMode
import com.valterc.ki2.data.switches.SwitchSide
import com.valterc.ki2.data.switches.SwitchType
import com.valterc.ki2.data.switches.WirelessSwitchBatteryLevel
import com.valterc.ki2.data.switches.WirelessSwitchInfo
import com.valterc.ki2.data.switches.WirelessSwitchesInfo
import com.valterc.ki2.karoo.Ki2ExtensionContext
import com.valterc.ki2.karoo.overlay.view.builder.OverlayViewBuilderRegistry
import com.valterc.ki2.views.battery.BatteryView
import com.valterc.ki2.views.battery.WirelessSwitchBatteriesRowView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class OverlayWirelessSwitchBatteriesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val deviceId = DeviceId(1, 1, 1)
    private val switches = WirelessSwitchesInfo(
        listOf(
            WirelessSwitchInfo(2, SwitchType.ROAD_SHIFTER, SwitchSide.RIGHT, WirelessSwitchBatteryLevel.MID),
            WirelessSwitchInfo(1, SwitchType.ROAD_SHIFTER, SwitchSide.LEFT, WirelessSwitchBatteryLevel.HIGH)
        )
    )

    @Test
    fun defaultOverlaysShowWirelessSwitchBatteriesAfterMainBattery() {
        val themes = mapOf(
            "default_light_gear_index" to R.color.battery_border_light,
            "default_dark_gear_size_ratio" to R.color.battery_border_dark,
            "simple_light" to R.color.battery_border_light,
            "simple_dark" to R.color.battery_border_dark
        )
        val density = context.resources.displayMetrics.density
        val wirelessSwitchBatteryHeight = (10 * density).roundToInt()
        val spacing = 3 * density
        for ((theme, borderColor) in themes) {
            val view = render(theme, switches)
            val battery = view.findViewById<BatteryView>(R.id.batteryview_karoo_overlay_battery)
            val percentage = view.findViewById<View>(R.id.textview_karoo_overlay_battery)
            val row = view.findViewById<WirelessSwitchBatteriesRowView>(R.id.wirelessswitchbatteriesrowview_karoo_overlay)

            assertEquals("$theme main battery background must be transparent", Color.TRANSPARENT, battery.backgroundColor)
            assertEquals(theme, View.VISIBLE, row.visibility)
            assertEquals(theme, switches.switches.size, row.childCount)

            val percentageRect = screenRect(percentage)
            val batteryRect = screenRect(battery)
            val rowRect = screenRect(row)
            assertEquals("$theme main battery must be right of the battery percentage",
                percentageRect.right + spacing, batteryRect.left.toFloat(), 1f)
            assertEquals("$theme switch batteries must be right of the main battery",
                batteryRect.right + spacing, rowRect.left.toFloat(), 1f)
            assertTrue("$theme switch batteries must fit in the overlay", rowRect.right <= view.width)

            val batteries = (0 until row.childCount).map { row.getChildAt(it) as BatteryView }
            assertEquals(theme, listOf(1f, 0.5f), batteries.map { it.value })
            for ((index, child) in batteries.withIndex()) {
                val childRect = screenRect(child)
                assertEquals("$theme switch batteries must be bottom aligned with the main battery",
                    batteryRect.bottom, childRect.bottom)
                assertTrue("$theme switch batteries must be smaller than the main battery",
                    child.width in 1 until battery.width && child.height in 1 until battery.height)
                assertEquals("$theme switch batteries must be 10dp tall", wirelessSwitchBatteryHeight, child.height)
                assertEquals("$theme switch battery background must be transparent", Color.TRANSPARENT, child.backgroundColor)
                assertEquals("$theme charged switch batteries must use the main battery border color",
                    context.getColor(borderColor), child.borderColor)
                assertEquals("$theme charged switch batteries must use the main battery fill color",
                    context.getColor(R.color.hh_green), child.foregroundColor)
                assertEquals("$theme switch batteries must use the main battery border stroke",
                    battery.borderStrokeWidth, child.borderStrokeWidth)
                if (index > 0) {
                    assertTrue(screenRect(batteries[index - 1]).right < childRect.left)
                }
            }
        }
    }

    @Test
    fun lowWirelessSwitchBatteryUsesCriticalColorsAndUnknownUsesThemeBorder() {
        val lowAndUnknown = WirelessSwitchesInfo(
            listOf(
                WirelessSwitchInfo(1, SwitchType.ROAD_SHIFTER, SwitchSide.LEFT, WirelessSwitchBatteryLevel.LOW),
                WirelessSwitchInfo(2, SwitchType.ROAD_SHIFTER, SwitchSide.RIGHT, WirelessSwitchBatteryLevel.UNKNOWN)
            )
        )
        for ((theme, borderColor) in mapOf(
            "default_light_gear_index" to R.color.battery_border_light,
            "default_dark_gear_index" to R.color.battery_border_dark
        )) {
            val view = render("${theme}_low_unknown", lowAndUnknown, theme)
            val row = view.findViewById<WirelessSwitchBatteriesRowView>(R.id.wirelessswitchbatteriesrowview_karoo_overlay)
            val (low, unknown) = (0 until row.childCount).map { row.getChildAt(it) as BatteryView }

            assertEquals("$theme low switch battery fill must be red", context.getColor(R.color.hh_red), low.foregroundColor)
            assertEquals("$theme low switch battery border must be red like a critical battery",
                context.getColor(R.color.hh_red), low.borderColor)
            assertEquals(theme, 0f, unknown.value)
            assertEquals("$theme unknown switch battery must use the main battery border",
                context.getColor(borderColor), unknown.borderColor)
        }
    }

    @Test
    fun wirelessSwitchBatteriesAreHiddenWithoutSwitches() {
        for (switchesInfo in listOf(null, WirelessSwitchesInfo(emptyList()))) {
            val name = "default_light_gear_index_no_switches_${if (switchesInfo == null) "null" else "empty"}"
            val view = render(name, switchesInfo, "default_light_gear_index")
            val row = view.findViewById<View>(R.id.wirelessswitchbatteriesrowview_karoo_overlay)
            assertEquals(name, View.GONE, row.visibility)
            assertEquals("$name hidden switch batteries must take no space", 0, row.width)
            assertEquals(name, View.VISIBLE, view.findViewById<View>(R.id.batteryview_karoo_overlay_battery).visibility)
        }
    }

    @Test
    fun wirelessSwitchBatteriesAreShownWithoutMainBattery() {
        val view = render("default_dark_gear_index_no_battery", switches, "default_dark_gear_index", batteryInfo = null)
        val row = view.findViewById<WirelessSwitchBatteriesRowView>(R.id.wirelessswitchbatteriesrowview_karoo_overlay)
        assertEquals(View.GONE, view.findViewById<View>(R.id.batteryview_karoo_overlay_battery).visibility)
        assertEquals(View.VISIBLE, row.visibility)
        assertTrue(row.getChildAt(0).height > 0)
    }

    private fun render(
        name: String,
        switchesInfo: WirelessSwitchesInfo?,
        theme: String = name,
        batteryInfo: BatteryInfo? = BatteryInfo(40)
    ): View {
        val detachedContext = object : ContextWrapper(context) {
            override fun bindService(service: Intent, connection: ServiceConnection, flags: Int) = true
            override fun unbindService(connection: ServiceConnection) {}
        }
        val extensionContext = Ki2ExtensionContext("ki2", detachedContext)
        try {
            val entry = OverlayViewBuilderRegistry.getBuilder(theme)
            assertNotNull(theme, entry)
            val parent = FrameLayout(context)
            val view = LayoutInflater.from(context).inflate(entry!!.layoutId, parent, false)
            parent.addView(view)

            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                entry.createOverlayView(extensionContext, PreferencesView(context), view).updateView(
                    ConnectionInfo(ConnectionStatus.ESTABLISHED),
                    DevicePreferencesView(context, deviceId),
                    batteryInfo,
                    ShiftingInfo(BuzzerType.DEFAULT, 2, 2, 5, 11, FrontTeethPattern.P50_34, RearTeethPattern.S11_P11_30, ShiftingMode.SYNCHRONIZED_SHIFT_MODE_2),
                    switchesInfo
                )
            }

            parent.measure(
                View.MeasureSpec.makeMeasureSpec(OVERLAY_WIDTH_PX, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            parent.layout(0, 0, parent.measuredWidth, parent.measuredHeight)

            val bitmap: Bitmap = createBitmap(parent.measuredWidth, parent.measuredHeight).also {
                it.eraseColor(android.graphics.Color.BLACK)
                parent.draw(Canvas(it))
            }
            context.getExternalFilesDir(null)?.let { dir ->
                File(dir, "overlay_wireless_switch_batteries_$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            bitmap.recycle()
            return view
        } finally {
            extensionContext.serviceClient.dispose()
            extensionContext.karooSystem.disconnect()
        }
    }

    private fun screenRect(view: View): Rect {
        var left = view.left
        var top = view.top
        var parent = view.parent
        while (parent is ViewGroup && parent.parent is ViewGroup) {
            left += parent.left
            top += parent.top
            parent = parent.parent
        }
        return Rect(left, top, left + view.width, top + view.height)
    }

    private companion object {
        const val OVERLAY_WIDTH_PX = 470
    }
}
