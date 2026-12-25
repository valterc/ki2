package com.valterc.ki2.karoo.views

import android.annotation.SuppressLint
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.widget.LinearLayoutCompat
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.updateLayoutParams
import com.valterc.ki2.R
import com.valterc.ki2.data.connection.ConnectionInfo
import com.valterc.ki2.data.connection.ConnectionStatus
import com.valterc.ki2.data.device.BatteryInfo
import com.valterc.ki2.data.device.DeviceId
import com.valterc.ki2.data.preferences.PreferencesView
import com.valterc.ki2.data.preferences.device.DevicePreferencesView
import com.valterc.ki2.data.shifting.ShiftingInfo
import com.valterc.ki2.data.switches.WirelessSwitchesInfo
import com.valterc.ki2.karoo.Ki2ExtensionContext
import com.valterc.ki2.karoo.shifting.ShiftingGearingHelper
import com.valterc.ki2.views.DrivetrainView
import com.valterc.ki2.views.battery.BatteryView
import com.valterc.ki2.views.battery.WirelessSwitchBatteriesRowView
import io.hammerhead.karooext.models.ViewConfig
import java.util.function.BiConsumer
import java.util.function.Consumer
import kotlin.math.roundToInt

class DrivetrainExtensionView(context: Ki2ExtensionContext, private val showGearSize: Boolean = false) : Ki2ExtensionView(context) {
    private val devicePreferencesConsumer =
        BiConsumer<DeviceId, DevicePreferencesView> { _: DeviceId?, devicePreferences: DevicePreferencesView? ->
            shiftingGearingHelper.setDevicePreferences(devicePreferences)
            updateView()
        }

    private val connectionInfoConsumer: BiConsumer<DeviceId, ConnectionInfo> =
        BiConsumer<DeviceId, ConnectionInfo> { deviceId: DeviceId?, connectionInfo: ConnectionInfo ->
            connectionDeviceId = deviceId
            connectionStatus = connectionInfo.connectionStatus
            updateView()
        }

    private val shiftingInfoConsumer: BiConsumer<DeviceId, ShiftingInfo> =
        BiConsumer<DeviceId, ShiftingInfo> { _: DeviceId?, shiftingInfo: ShiftingInfo? ->
            shiftingGearingHelper.setShiftingInfo(shiftingInfo)
            updateView()
        }

    private val batteryInfoConsumer: BiConsumer<DeviceId, BatteryInfo> =
        BiConsumer<DeviceId, BatteryInfo> { _: DeviceId?, batteryInfo: BatteryInfo? ->
            this.batteryInfo = batteryInfo
            updateView()
        }

    private val preferencesConsumer: Consumer<PreferencesView> =
        Consumer<PreferencesView> { preferencesView ->
            this.preferencesView = preferencesView
            updateView()
        }

    private val wirelessSwitchesConsumer: BiConsumer<DeviceId, WirelessSwitchesInfo> =
        BiConsumer<DeviceId, WirelessSwitchesInfo> { deviceId: DeviceId?, switchesInfo: WirelessSwitchesInfo? ->
            this.switchesDeviceId = deviceId
            this.switchesInfo = switchesInfo
            updateView()
        }

    private val shiftingGearingHelper = ShiftingGearingHelper(context.context)
    private var connectionDeviceId: DeviceId? = null
    private var connectionStatus: ConnectionStatus? = null
    private var batteryInfo: BatteryInfo? = null
    private var preferencesView: PreferencesView? = null
    private var switchesDeviceId: DeviceId? = null
    private var switchesInfo: WirelessSwitchesInfo? = null

    private var textViewWaitingForData: TextView? = null
    private var drivetrainView: DrivetrainView? = null
    private var batteryView: BatteryView? = null
    private var wirelessSwitchBatteriesRowView: WirelessSwitchBatteriesRowView? = null
    private var textViewGears: TextView? = null
    private var rootView: View? = null
    private var textViewTitle: TextView? = null
    private var headerLayouts: List<LinearLayoutCompat> = emptyList()
    private var halfWidth = false
    private var gearsTextSize = 0f
    private var gearsTextMarginStart = 0

    init {
        serviceClient.registerDevicePreferencesWeakListener(devicePreferencesConsumer)
        serviceClient.registerConnectionInfoWeakListener(connectionInfoConsumer)
        serviceClient.registerShiftingInfoWeakListener(shiftingInfoConsumer)
        serviceClient.registerBatteryInfoWeakListener(batteryInfoConsumer)
        serviceClient.registerPreferencesWeakListener(preferencesConsumer)
        serviceClient.registerWirelessSwitchesWeakListener(wirelessSwitchesConsumer)
    }

    override fun dispose() {
        super.dispose()
        serviceClient.unregisterDevicePreferencesWeakListener(devicePreferencesConsumer)
        serviceClient.unregisterConnectionInfoWeakListener(connectionInfoConsumer)
        serviceClient.unregisterShiftingInfoWeakListener(shiftingInfoConsumer)
        serviceClient.unregisterBatteryInfoWeakListener(batteryInfoConsumer)
        serviceClient.unregisterPreferencesWeakListener(preferencesConsumer)
        serviceClient.unregisterWirelessSwitchesWeakListener(wirelessSwitchesConsumer)
    }

    @SuppressLint("InflateParams")
    override fun createView(layoutInflater: LayoutInflater, viewConfig: ViewConfig): View {
        val inflatedView: View = layoutInflater.inflate(R.layout.view_karoo_drivetrain, null)
        rootView = inflatedView

        val params = ConstraintLayout.LayoutParams(
            ConstraintLayout.LayoutParams.MATCH_CONSTRAINT,
            ConstraintLayout.LayoutParams.MATCH_CONSTRAINT
        )
        params.matchConstraintMinWidth = viewConfig.viewSize.first
        params.matchConstraintMinHeight = viewConfig.viewSize.second

        inflatedView.layoutParams = params
        inflatedView.forceLayout()
        inflatedView.measure(
            View.MeasureSpec.makeMeasureSpec(viewConfig.viewSize.first, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(viewConfig.viewSize.second, View.MeasureSpec.EXACTLY)
        )
        inflatedView.layout(
            inflatedView.left,
            inflatedView.top,
            inflatedView.right,
            inflatedView.bottom
        )

        textViewWaitingForData =
            inflatedView.findViewById(R.id.textview_karoo_drivetrain_waiting_for_data)
        drivetrainView =
            inflatedView.findViewById(R.id.drivetrainview_karoo_drivetrain)
        batteryView = inflatedView.findViewById(R.id.batteryview_karoo_drivetrain)
        wirelessSwitchBatteriesRowView = inflatedView.findViewById(R.id.wirelessswitchbatteriesrowview_karoo_drivetrain)
        textViewGears = inflatedView.findViewById(R.id.textview_karoo_drivetrain)
        textViewTitle = inflatedView.findViewById(R.id.textview_karoo_drivetrain_title)
        headerLayouts = listOf(
            inflatedView.findViewById(R.id.linearlayout_karoo_drivetrain_header),
            inflatedView.findViewById(R.id.linearlayout_karoo_drivetrain_header_batteries)
        )

        halfWidth = viewConfig.isHalfWidth
        textViewGears?.let { textViewGears ->
            gearsTextSize = textViewGears.textSize
            gearsTextMarginStart = (textViewGears.layoutParams as ViewGroup.MarginLayoutParams).marginStart
            if (halfWidth) {
                inflatedView.findViewById<View>(R.id.textview_karoo_drivetrain_title).visibility = View.GONE
                headerLayouts.last().updateLayoutParams { width = ViewGroup.LayoutParams.MATCH_PARENT }
                textViewGears.updateLayoutParams<LinearLayoutCompat.LayoutParams> {
                    width = 0
                    weight = 1f
                }
            }
        }

        if (karooTheme == KarooTheme.WHITE) {
            textViewWaitingForData?.setTextColor(context.getColor(R.color.hh_black))
            textViewGears?.setTextColor(context.getColor(R.color.hh_black))
            drivetrainView?.setTextColor(context.getColor(R.color.hh_black))
            drivetrainView?.setChainColor(context.getColor(R.color.hh_black))
        } else {
            textViewWaitingForData?.setTextColor(context.getColor(R.color.white))
            textViewGears?.setTextColor(context.getColor(R.color.white))
            drivetrainView?.setTextColor(context.getColor(R.color.white))
            drivetrainView?.setChainColor(context.getColor(R.color.hh_divider_color))
        }

        updateView()
        return inflatedView
    }

    private fun updateView() {
        val drivetrainView = drivetrainView ?: return
        val batteryView = batteryView ?: return
        val wirelessSwitchBatteriesRowView = wirelessSwitchBatteriesRowView ?: return
        val textViewGears = textViewGears ?: return
        val textViewWaitingForData = textViewWaitingForData ?: return

        if (connectionStatus != ConnectionStatus.ESTABLISHED || shiftingGearingHelper.hasInvalidGearingInfo() || preferencesView == null) {
            drivetrainView.visibility = View.INVISIBLE
            batteryView.visibility = View.INVISIBLE
            wirelessSwitchBatteriesRowView.visibility = View.GONE
            textViewGears.visibility = View.INVISIBLE
            textViewWaitingForData.visibility = View.VISIBLE

            viewUpdated()
            return
        } else {
            textViewWaitingForData.visibility = View.INVISIBLE
            batteryView.visibility = View.VISIBLE
            textViewGears.visibility = View.VISIBLE
            drivetrainView.visibility = View.VISIBLE
        }

        val preferencesView = preferencesView ?: return

        drivetrainView.setGears(
            shiftingGearingHelper.frontGearMax,
            shiftingGearingHelper.frontGear,
            shiftingGearingHelper.rearGearMax,
            shiftingGearingHelper.rearGear
        )

        if (showGearSize) {
            textViewGears.text = context.getString(
                R.string.text_param_gearing,
                shiftingGearingHelper.frontGearTeethCount,
                shiftingGearingHelper.rearGearTeethCount
            )
        } else {
            textViewGears.text = context.getString(
                R.string.text_param_gearing,
                shiftingGearingHelper.frontGear,
                shiftingGearingHelper.rearGear
            )
        }

        drivetrainView.selectedGearColor = preferencesView.getAccentColor(context, karooTheme)

        batteryInfo?.let { batteryInfo ->
            batteryView.value = batteryInfo.value.toFloat() / 100

            val criticalBatteryLevel = preferencesView.getBatteryLevelCritical(context)
            val lowBatteryLevel = preferencesView.getBatteryLevelLow(context)

            if (criticalBatteryLevel != null && batteryInfo.value <= criticalBatteryLevel) {
                batteryView.setForegroundColor(context.getColor(R.color.hh_red))
                batteryView.setBorderColor(context.getColor(R.color.hh_red))
            } else if (lowBatteryLevel != null && batteryInfo.value <= lowBatteryLevel) {
                batteryView.setForegroundColor(context.getColor(R.color.hh_yellow_darker))
                batteryView.setBorderColor(context.getColor(R.color.hh_yellow_darker))
            } else {
                batteryView.setForegroundColor(context.getColor(R.color.hh_success_green_600))
                batteryView.setBorderColor(context.getColor(R.color.hh_success_green_600))
            }
        } ?: run {
            batteryView.setForegroundColor(context.getColor(R.color.battery_background_dark))
            batteryView.setBorderColor(context.getColor(R.color.battery_border_dark))
        }

        val switches = switchesInfo?.takeIf { switchesDeviceId == connectionDeviceId }?.switches.orEmpty()
        wirelessSwitchBatteriesRowView.setSwitches(switches)
        wirelessSwitchBatteriesRowView.visibility = if (switches.isEmpty()) View.GONE else View.VISIBLE
        updateHeaderLayout(switches.isNotEmpty())

        viewUpdated()
    }

    /**
     * When switch batteries are displayed, the header is bottom aligned with the text baseline on the bottom of the
     * battery graphics and, in half width views, the gearing text is smaller and aligned to the end of the view to fit
     * next to them. Otherwise the header is vertically centered.
     */
    private fun updateHeaderLayout(hasWirelessSwitchBatteries: Boolean) {
        val textViewGears = textViewGears ?: return
        val batteryView = batteryView ?: return
        val wirelessSwitchBatteriesRowView = wirelessSwitchBatteriesRowView ?: return

        headerLayouts.forEach {
            it.gravity = if (hasWirelessSwitchBatteries) Gravity.BOTTOM else Gravity.CENTER_VERTICAL
        }

        if (halfWidth) {
            if (hasWirelessSwitchBatteries) {
                textViewGears.setTextSize(TypedValue.COMPLEX_UNIT_SP, HALF_WIDTH_COMPACT_TEXT_SIZE_SP)
                textViewGears.textAlignment = View.TEXT_ALIGNMENT_VIEW_END
            } else {
                textViewGears.setTextSize(TypedValue.COMPLEX_UNIT_PX, gearsTextSize)
                textViewGears.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            }
            textViewGears.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                marginStart = if (hasWirelessSwitchBatteries) {
                    (HALF_WIDTH_COMPACT_MARGIN_DP * context.resources.displayMetrics.density).roundToInt()
                } else {
                    gearsTextMarginStart
                }
            }
        }

        // Raise the battery graphics so the bottom of their outline is on the text baseline, gearing texts have no
        // descenders. The vertical battery outline is inset from the view bottom by half the border stroke, scaled by
        // the battery height / width ratio, minus half the stroke drawn outside of the outline.
        val graphicsBottomMargin = if (hasWirelessSwitchBatteries) {
            textViewGears.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            val belowBaseline = textViewGears.measuredHeight - textViewGears.baseline
            val batteryParams = batteryView.layoutParams
            val outlineInset = batteryView.borderStrokeWidth / 2 * (batteryParams.height.toFloat() / batteryParams.width - 1)
            // Keep the text baseline one pixel above the battery bottom, it looks better aligned.
            belowBaseline - outlineInset.roundToInt() - 1
        } else {
            0
        }
        listOf(batteryView, wirelessSwitchBatteriesRowView).forEach {
            it.updateLayoutParams<ViewGroup.MarginLayoutParams> { bottomMargin = graphicsBottomMargin }
        }

        if (!halfWidth) {
            updateOptionalHeaderTitle(rootView ?: return, textViewTitle ?: return)
        }
    }

    private companion object {
        const val HALF_WIDTH_COMPACT_TEXT_SIZE_SP = 18f
        const val HALF_WIDTH_COMPACT_MARGIN_DP = 3
    }
}