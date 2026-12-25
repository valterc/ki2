package com.valterc.ki2.views.battery

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import com.valterc.ki2.karoo.datatypes.visual.GearsDetailedVisualDataType
import com.valterc.ki2.karoo.views.DrivetrainExtensionView
import com.valterc.ki2.karoo.views.GearsDetailedExtensionView
import com.valterc.ki2.karoo.views.GearsExtensionView
import com.valterc.ki2.karoo.views.Ki2ExtensionView
import io.hammerhead.karooext.models.ViewConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.function.BiConsumer
import java.util.function.Consumer
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class WirelessSwitchBatteriesRowViewTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val deviceId = DeviceId(1, 1, 1)
    private val switches = listOf(
        switch(4, SwitchType.TT_SWITCH, SwitchSide.NONE, WirelessSwitchBatteryLevel.UNKNOWN),
        switch(2, SwitchType.ROAD_SHIFTER, SwitchSide.RIGHT, WirelessSwitchBatteryLevel.HIGH),
        switch(1, SwitchType.ROAD_SHIFTER, SwitchSide.LEFT, WirelessSwitchBatteryLevel.LOW)
    )

    @Test
    fun rowOrdersSwitchesByTypeAndSideAndAppliesLevels() {
        val row = WirelessSwitchBatteriesRowView(context)
        row.setSwitches(switches)

        assertEquals(3, row.childCount)
        val batteries = (0 until row.childCount).map { row.getChildAt(it) as BatteryView }
        assertEquals(listOf(0.15f, 1f, 0f), batteries.map { it.value })
        assertEquals(
            listOf(R.color.hh_red, R.color.hh_success_green_600, R.color.hh_grey).map { context.getColor(it) },
            batteries.map { it.foregroundColor }
        )
        assertTrue(batteries.all { it.orientation == BatteryView.Orientation.VERTICAL_TOP })
    }

    @Test
    fun rowReusesAndTrimsBatteryViewsWhenSwitchesChange() {
        val row = WirelessSwitchBatteriesRowView(context)
        row.setSwitches(switches)
        val first = row.getChildAt(0)

        row.setSwitches(switches.take(1))
        assertEquals(1, row.childCount)
        assertTrue(first === row.getChildAt(0))
        assertEquals(0f, (row.getChildAt(0) as BatteryView).value)

        row.setSwitches(emptyList())
        assertEquals(0, row.childCount)
    }

    @Test
    fun rowAppliesBatteryStyleToExistingAndNewBatteries() {
        val row = WirelessSwitchBatteriesRowView(context)
        row.setSwitches(switches.take(1))
        val first = row.getChildAt(0) as BatteryView
        assertEquals(android.graphics.Color.TRANSPARENT, first.backgroundColor)
        assertEquals(context.getColor(R.color.hh_grey), first.borderColor)
        assertEquals(2f, first.borderStrokeWidth)

        val levelColors = listOf(R.color.hh_red, R.color.hh_success_green_600, R.color.hh_grey).map { context.getColor(it) }
        val border = context.getColor(R.color.battery_border_dark)
        val styledLevels = mutableListOf<WirelessSwitchBatteryLevel>()
        row.batteryBorderStrokeWidth = 1f
        row.batteryStyler = WirelessSwitchBatteriesRowView.BatteryStyler { battery, level ->
            styledLevels.add(level)
            if (level != WirelessSwitchBatteryLevel.LOW) {
                battery.setBorderColor(border)
            }
        }
        assertEquals(border, first.borderColor)
        styledLevels.clear()
        row.setSwitches(switches)

        val batteries = (0 until row.childCount).map { row.getChildAt(it) as BatteryView }
        assertEquals(listOf(WirelessSwitchBatteryLevel.LOW, WirelessSwitchBatteryLevel.HIGH, WirelessSwitchBatteryLevel.UNKNOWN), styledLevels)
        assertEquals(List(switches.size) { android.graphics.Color.TRANSPARENT }, batteries.map { it.backgroundColor })
        assertEquals("Default battery height must be 12dp",
            List(switches.size) { (12 * context.resources.displayMetrics.density).roundToInt() },
            batteries.map { it.layoutParams.height })
        assertEquals(List(switches.size) { 1f }, batteries.map { it.borderStrokeWidth })
        assertEquals(listOf(levelColors[0], border, border), batteries.map { it.borderColor })
        assertEquals("Styler must be applied after the default level style", levelColors, batteries.map { it.foregroundColor })

        row.batteryStyler = null
        assertEquals("Without a styler the level color must be used", levelColors, batteries.map { it.borderColor })
    }

    @Test
    fun gearsViewShowsSmallerWirelessSwitchBatteriesRightOfMainBattery() {
        val view = render("gears") { GearsExtensionView(it) }
        assertWirelessSwitchBatteriesNextTo(view, R.id.batteryview_karoo_gears, R.id.wirelessswitchbatteriesrowview_karoo_gears, R.id.textview_karoo_gears)
    }

    @Test
    fun drivetrainViewShowsSmallerWirelessSwitchBatteriesRightOfMainBattery() {
        val view = render("drivetrain") { DrivetrainExtensionView(it) }
        assertWirelessSwitchBatteriesNextTo(view, R.id.batteryview_karoo_drivetrain, R.id.wirelessswitchbatteriesrowview_karoo_drivetrain, R.id.textview_karoo_drivetrain)
    }

    @Test
    fun gearsDetailedViewShowsSmallerWirelessSwitchBatteriesAfterBatteryPercentage() {
        val view = render("gears_detailed") { GearsDetailedExtensionView(it) }
        val percentage = view.findViewById<TextView>(R.id.textview_karoo_gears_detailed_battery)
        val row = view.findViewById<View>(R.id.wirelessswitchbatteriesrowview_karoo_gears_detailed)
        assertWirelessSwitchBatteriesNextTo(view, R.id.batteryview_karoo_gears_detailed, R.id.wirelessswitchbatteriesrowview_karoo_gears_detailed, null)
        assertEquals("50%", percentage.text.toString())
        assertTrue(screenRect(percentage).right <= screenRect(row).left)
        val gearing = view.findViewById<TextView>(R.id.textview_karoo_gears_detailed)
        assertEquals("Detailed gearing must not be truncated (${gearing.text})", 0, gearing.layout.getEllipsisCount(0))
        assertBaselinesOnBatteryBottom(view, "gears_detailed", R.id.batteryview_karoo_gears_detailed,
            R.id.textview_karoo_gears_detailed_battery, R.id.textview_karoo_gears_detailed)
    }

    @Test
    fun wirelessSwitchBatteriesAreHiddenWithoutSwitchesOrForAnotherDevice() {
        val noSwitches = render("gears_no_switches", switchesInfo = WirelessSwitchesInfo(emptyList())) { GearsExtensionView(it) }
        val row = noSwitches.findViewById<View>(R.id.wirelessswitchbatteriesrowview_karoo_gears)
        assertEquals(View.GONE, row.visibility)
        assertEquals(0, row.width)
        val battery = screenRect(noSwitches.findViewById(R.id.batteryview_karoo_gears))
        val text = screenRect(noSwitches.findViewById(R.id.textview_karoo_gears))
        assertEquals("Hidden switch batteries must take no space",
            (5 * context.resources.displayMetrics.density).toInt().toFloat(), (text.left - battery.right).toFloat(), 1f)
        assertEquals(View.VISIBLE, noSwitches.findViewById<View>(R.id.batteryview_karoo_gears).visibility)
        for (id in listOf(R.id.textview_karoo_gears, R.id.textview_karoo_gears_title)) {
            assertEquals("Without switch batteries the header must be vertically centered",
                battery.exactCenterY(), screenRect(noSwitches.findViewById(id)).exactCenterY(), 1f)
        }

        val otherDevice = render("gears_other_device", switchesDeviceId = DeviceId(2, 2, 2)) { GearsExtensionView(it) }
        assertEquals(View.GONE, otherDevice.findViewById<View>(R.id.wirelessswitchbatteriesrowview_karoo_gears).visibility)
    }

    @Test
    fun halfWidthGearsAndDrivetrainUseSmallerTextThatFitsOnOneLine() {
        val cases = listOf(
            Triple("gears_half", R.id.textview_karoo_gears, R.id.textview_karoo_gears_title) to { c: Ki2ExtensionContext -> GearsExtensionView(c) },
            Triple("gears_size_half", R.id.textview_karoo_gears, R.id.textview_karoo_gears_title) to { c: Ki2ExtensionContext -> GearsExtensionView(c, showGearSize = true) },
            Triple("drivetrain_half", R.id.textview_karoo_drivetrain, R.id.textview_karoo_drivetrain_title) to { c: Ki2ExtensionContext -> DrivetrainExtensionView(c) },
            Triple("drivetrain_size_half", R.id.textview_karoo_drivetrain, R.id.textview_karoo_drivetrain_title) to { c: Ki2ExtensionContext -> DrivetrainExtensionView(c, showGearSize = true) }
        )
        val density = context.resources.displayMetrics.density
        val halfSize = 18 * context.resources.displayMetrics.scaledDensity
        val fullSize = 20 * context.resources.displayMetrics.scaledDensity
        for ((ids, provider) in cases) {
            val (baseName, gearsTextId, titleId) = ids
            for (withSwitches in listOf(true, false)) {
                val name = if (withSwitches) baseName else "${baseName}_no_switches"
                val switchesInfo = WirelessSwitchesInfo(if (withSwitches) switches else emptyList())
                val half = render(name, switchesInfo = switchesInfo, width = 238, height = 150, gridSize = 30 to 30, provider = provider)
                assertEquals("$name title must be hidden", View.GONE, half.findViewById<TextView>(titleId).visibility)
                val gearsText = half.findViewById<TextView>(gearsTextId)
                assertEquals(name, if (withSwitches) halfSize else fullSize, gearsText.textSize, 1f)
                assertEquals("$name gearing must use one line", 1, gearsText.lineCount)
                assertEquals("$name gearing must not be ellipsized", 0, gearsText.layout.getEllipsisCount(0))
                assertTrue("$name gearing must fit", gearsText.layout.getLineWidth(0) <= gearsText.width)
                val batteryId = if (gearsTextId == R.id.textview_karoo_gears) R.id.batteryview_karoo_gears else R.id.batteryview_karoo_drivetrain
                val rowId = if (gearsTextId == R.id.textview_karoo_gears) R.id.wirelessswitchbatteriesrowview_karoo_gears else R.id.wirelessswitchbatteriesrowview_karoo_drivetrain
                if (withSwitches) {
                    val textRight = screenRect(gearsText).left + gearsText.layout.getLineRight(0)
                    assertTrue("$name gearing must be right aligned ($textRight)", textRight <= half.width && textRight >= half.width - 10 * density)
                } else {
                    val textLeft = screenRect(gearsText).left + gearsText.layout.getLineLeft(0)
                    assertEquals("$name gearing must be next to the battery",
                        (screenRect(half.findViewById(batteryId)).right + 5 * density), textLeft, 1f)
                }
                val batteryRect = screenRect(half.findViewById(batteryId))
                val batteryBottom = batteryRect.bottom
                if (withSwitches) {
                    assertEquals("$name gearing baseline must be one pixel above the battery outline bottom",
                        batteryBottom.toFloat() - BASELINE_ABOVE_BATTERY_VIEW_BOTTOM_PX, (screenRect(gearsText).top + gearsText.baseline).toFloat(), 0.5f)
                    assertEquals("$name switch batteries must stay bottom aligned",
                        batteryBottom, screenRect(half.findViewById<ViewGroup>(rowId).getChildAt(0)).bottom)
                    assertEquals("$name switch batteries must keep the full width spacing",
                        3 * density, (screenRect(half.findViewById(rowId)).left - batteryRect.right).toFloat(), 1f)
                } else {
                    assertEquals("$name gearing must be vertically centered on the battery",
                        batteryRect.exactCenterY(), screenRect(gearsText).exactCenterY(), 1f)
                    assertEquals(View.GONE, half.findViewById<View>(rowId).visibility)
                }
            }

            val full = render("${baseName}_full", provider = provider)
            assertEquals(baseName, fullSize, full.findViewById<TextView>(gearsTextId).textSize, 1f)
            val fullBatteryId = if (gearsTextId == R.id.textview_karoo_gears) R.id.batteryview_karoo_gears else R.id.batteryview_karoo_drivetrain
            assertBaselinesOnBatteryBottom(full, "${baseName}_full", fullBatteryId, gearsTextId, titleId)
        }
    }

    @Test
    fun gearsDetailedUsesRegularGearsViewInHalfWidth() {
        val detachedContext = object : ContextWrapper(context) {
            override fun bindService(service: Intent, connection: ServiceConnection, flags: Int) = true
            override fun unbindService(connection: ServiceConnection) {}
        }
        val extensionContext = Ki2ExtensionContext("ki2", detachedContext)
        try {
            val half = GearsDetailedVisualDataType.createExtensionView(
                extensionContext, ViewConfig(gridSize = 30 to 30, viewSize = 238 to 150, textSize = 30, alignment = ViewConfig.Alignment.RIGHT)
            )
            val full = GearsDetailedVisualDataType.createExtensionView(
                extensionContext, ViewConfig(gridSize = 60 to 30, viewSize = 478 to 260, textSize = 30, alignment = ViewConfig.Alignment.RIGHT)
            )
            assertTrue(half is GearsExtensionView)
            assertTrue(full is GearsDetailedExtensionView)
            half.dispose()
            full.dispose()
        } finally {
            extensionContext.serviceClient.dispose()
            extensionContext.karooSystem.disconnect()
        }
    }

    private fun assertBaselinesOnBatteryBottom(view: View, name: String, batteryId: Int, vararg textIds: Int) {
        val batteryBottom = screenRect(view.findViewById(batteryId)).bottom.toFloat()
        for (id in textIds) {
            val text = view.findViewById<TextView>(id)
            if (text.visibility != View.VISIBLE) continue
            assertEquals("$name '${text.text}' baseline must be one pixel above the battery outline bottom",
                batteryBottom - BASELINE_ABOVE_BATTERY_VIEW_BOTTOM_PX, (screenRect(text).top + text.baseline).toFloat(), 0.5f)
        }
    }

    private fun assertWirelessSwitchBatteriesNextTo(view: View, batteryId: Int, rowId: Int, textId: Int?) {
        val battery = view.findViewById<BatteryView>(batteryId)
        val row = view.findViewById<WirelessSwitchBatteriesRowView>(rowId)
        assertEquals(View.VISIBLE, battery.visibility)
        assertEquals(View.VISIBLE, row.visibility)
        assertEquals(switches.size, row.childCount)

        val batteryRect = screenRect(battery)
        val rowRect = screenRect(row)
        assertTrue("Switch batteries must be right of the main battery", batteryRect.right < rowRect.left)

        for (index in 0 until row.childCount) {
            val child = row.getChildAt(index)
            val childRect = screenRect(child)
            assertEquals("Switch batteries must be bottom aligned with the main battery", batteryRect.bottom, childRect.bottom)
            assertTrue(child.width in 1 until battery.width)
            assertTrue(child.height in 1 until battery.height)
            assertTrue("Switch batteries must be thinner than the main battery",
                child.width.toFloat() / child.height < battery.width.toFloat() / battery.height)
            if (index > 0) {
                assertTrue(screenRect(row.getChildAt(index - 1)).right < childRect.left)
            }
        }

        textId?.let { assertTrue(rowRect.right <= screenRect(view.findViewById(it)).left) }
    }

    private fun render(
        name: String,
        switchesInfo: WirelessSwitchesInfo = WirelessSwitchesInfo(switches),
        switchesDeviceId: DeviceId = deviceId,
        width: Int = 478,
        height: Int = 260,
        gridSize: Pair<Int, Int> = 60 to 30,
        provider: (Ki2ExtensionContext) -> Ki2ExtensionView
    ): View {
        val detachedContext = object : ContextWrapper(context) {
            override fun bindService(service: Intent, connection: ServiceConnection, flags: Int) = true
            override fun unbindService(connection: ServiceConnection) {}
        }
        val extensionContext = Ki2ExtensionContext("ki2", detachedContext)
        val extensionView = provider(extensionContext)
        try {
            consumer<DevicePreferencesView>(extensionView, "devicePreferencesConsumer")
                .accept(deviceId, DevicePreferencesView(context, deviceId))
            consumer<ConnectionInfo>(extensionView, "connectionInfoConsumer")
                .accept(deviceId, ConnectionInfo(ConnectionStatus.ESTABLISHED))
            consumer<ShiftingInfo>(extensionView, "shiftingInfoConsumer").accept(
                deviceId,
                ShiftingInfo(BuzzerType.DEFAULT, 1, 2, 11, 11, FrontTeethPattern.P38_28, RearTeethPattern.S11_P11_40, ShiftingMode.NORMAL)
            )
            consumer<BatteryInfo>(extensionView, "batteryInfoConsumer").accept(deviceId, BatteryInfo(50))
            @Suppress("UNCHECKED_CAST")
            (field(extensionView, "preferencesConsumer") as Consumer<PreferencesView>).accept(PreferencesView())
            consumer<WirelessSwitchesInfo>(extensionView, "wirelessSwitchesConsumer").accept(switchesDeviceId, switchesInfo)

            val view = extensionView.createView(
                ViewConfig(gridSize = gridSize, viewSize = width to height, textSize = 30, alignment = ViewConfig.Alignment.RIGHT)
            )
            view.forceLayout()
            view.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, width, height)
            val bitmap: Bitmap = createBitmap(width, height).also {
                it.eraseColor(android.graphics.Color.BLACK)
                view.draw(Canvas(it))
            }
            context.getExternalFilesDir(null)?.let { dir ->
                File(dir, "wireless_switch_batteries_row_$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            bitmap.recycle()
            return view
        } finally {
            extensionView.dispose()
            extensionContext.serviceClient.dispose()
            extensionContext.karooSystem.disconnect()
        }
    }

    private fun screenRect(view: View): android.graphics.Rect {
        var left = view.left
        var top = view.top
        var parent = view.parent
        while (parent is ViewGroup && parent.parent is ViewGroup) {
            left += parent.left
            top += parent.top
            parent = parent.parent
        }
        return android.graphics.Rect(left, top, left + view.width, top + view.height)
    }

    private fun field(view: Ki2ExtensionView, name: String): Any =
        view.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(view)!!

    @Suppress("UNCHECKED_CAST")
    private fun <T> consumer(view: Ki2ExtensionView, name: String): BiConsumer<DeviceId, T> =
        field(view, name) as BiConsumer<DeviceId, T>

    private fun switch(slot: Int, type: SwitchType, side: SwitchSide, level: WirelessSwitchBatteryLevel) =
        WirelessSwitchInfo(slot, type, side, level)

    private companion object {
        // Battery outline inset from the view bottom (1px on the device) plus the 1px the text is placed above it.
        const val BASELINE_ABOVE_BATTERY_VIEW_BOTTOM_PX = 2f
    }
}
