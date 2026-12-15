package com.valterc.ki2.karoo

import android.content.ComponentName
import android.content.Intent
import com.valterc.ki2.BuildConfig
import com.valterc.ki2.data.device.DeviceId
import com.valterc.ki2.data.device.DeviceType
import com.valterc.ki2.data.lights.BikeLightCommand
import com.valterc.ki2.data.message.ToggleOverlayMessage
import com.valterc.ki2.karoo.battery.BatteryAlertHandler
import com.valterc.ki2.karoo.battery.WirelessSwitchBatteryAlertHandler
import com.valterc.ki2.karoo.datatypes.text.FrontGearIndexDataType
import com.valterc.ki2.karoo.datatypes.text.FrontGearSizeDataType
import com.valterc.ki2.karoo.datatypes.text.FrontShiftCountDataType
import com.valterc.ki2.karoo.datatypes.text.GearRatioDataType
import com.valterc.ki2.karoo.datatypes.text.GearsIndexDataType
import com.valterc.ki2.karoo.datatypes.text.GearsSizeDataType
import com.valterc.ki2.karoo.datatypes.text.RearGearIndexDataType
import com.valterc.ki2.karoo.datatypes.text.RearGearSizeDataType
import com.valterc.ki2.karoo.datatypes.text.RearShiftCountDataType
import com.valterc.ki2.karoo.datatypes.text.ShiftCountDataType
import com.valterc.ki2.karoo.datatypes.text.ShiftingBatteryPercentageDataType
import com.valterc.ki2.karoo.datatypes.text.ShiftingModeDataType
import com.valterc.ki2.karoo.datatypes.text.SwitchBatteryDataType
import com.valterc.ki2.karoo.datatypes.visual.BikeBatteryVisualDataType
import com.valterc.ki2.karoo.datatypes.visual.DrivetrainIndexVisualDataType
import com.valterc.ki2.karoo.datatypes.visual.DrivetrainSizeVisualDataType
import com.valterc.ki2.karoo.datatypes.visual.GearsDetailedVisualDataType
import com.valterc.ki2.karoo.datatypes.visual.GearsIndexVisualDataType
import com.valterc.ki2.karoo.datatypes.visual.GearsSizeVisualDataType
import com.valterc.ki2.karoo.datatypes.visual.SwitchBatteriesVisualDataType
import com.valterc.ki2.karoo.datatypes.visual.SwitchBatteryVisualDataType
import com.valterc.ki2.karoo.fit.FitDeviceInfoHandler
import com.valterc.ki2.karoo.overlay.OverlayWindowHandler
import com.valterc.ki2.karoo.shifting.ShiftingAudioAlertHandler
import com.valterc.ki2.karoo.device.ShiftingDevice
import com.valterc.ki2.karoo.update.UpdateHandler
import io.hammerhead.karooext.extension.KarooExtension
import io.hammerhead.karooext.internal.Emitter
import io.hammerhead.karooext.models.Device
import io.hammerhead.karooext.models.DeviceEvent
import io.hammerhead.karooext.models.FitEffect
import io.hammerhead.karooext.models.RequestAnt
import io.hammerhead.karooext.models.RideState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber
import kotlin.time.Duration.Companion.milliseconds

class Ki2ExtensionService : KarooExtension("ki2", BuildConfig.VERSION_NAME) {

    companion object {
        fun getIntent(): Intent {
            val serviceIntent = Intent()
            serviceIntent.setComponent(
                ComponentName(
                    "com.valterc.ki2",
                    Ki2ExtensionService::class.java.name
                )
            )
            return serviceIntent
        }
    }

    private val extensionContext by lazy {
        return@lazy Ki2ExtensionContext(extension, this)
    }

    private val handlers = mutableListOf<RideHandler>()

    private val fitDeviceInfoHandler by lazy {
        return@lazy FitDeviceInfoHandler(extensionContext)
    }

    override val types by lazy {
        listOf(
            ShiftingBatteryPercentageDataType(extensionContext),
            SwitchBatteryDataType(extensionContext),
            ShiftingModeDataType(extensionContext),
            GearRatioDataType(extensionContext),
            GearsIndexDataType(extensionContext),
            GearsSizeDataType(extensionContext),
            FrontGearIndexDataType(extensionContext),
            FrontGearSizeDataType(extensionContext),
            RearGearIndexDataType(extensionContext),
            RearGearSizeDataType(extensionContext),
            ShiftCountDataType(extensionContext),
            FrontShiftCountDataType(extensionContext),
            RearShiftCountDataType(extensionContext),

            SwitchBatteriesVisualDataType(extensionContext),
            SwitchBatteryVisualDataType(extensionContext),
            GearsIndexVisualDataType(extensionContext),
            GearsSizeVisualDataType(extensionContext),
            GearsDetailedVisualDataType(extensionContext),
            DrivetrainIndexVisualDataType(extensionContext),
            DrivetrainSizeVisualDataType(extensionContext),
            BikeBatteryVisualDataType(extensionContext),
        )
    }

    override fun onCreate() {
        super.onCreate()
        extensionContext.let {
            Timber.i("Ki2 Extension initialized")
            extensionContext.rainLockHandler.attachService(this)

            extensionContext.karooSystem.connect { connected ->
                Timber.i("Connected to Karoo System: $connected")
                extensionContext.actionManager.setSystemConnected(connected)

                if (connected) {
                    extensionContext.karooSystem.dispatch(RequestAnt(extension))
                    if (handlers.isEmpty()) {
                        extensionContext.karooSystem.addConsumer { rideState: RideState ->
                            if (rideState is RideState.Idle) {
                                extensionContext.rainLockHandler.disable(false)
                            }
                        }
                        handlers.add(UpdateHandler(extensionContext))
                        handlers.add(OverlayWindowHandler(this, extensionContext))
                        handlers.add(ShiftingAudioAlertHandler(extensionContext))
                        handlers.add(BatteryAlertHandler(extensionContext))
                        handlers.add(WirelessSwitchBatteryAlertHandler(extensionContext))
                        handlers.add(fitDeviceInfoHandler)
                    }
                }
            }
        }
    }

    override fun startScan(emitter: Emitter<Device>) {
        val job = CoroutineScope(Dispatchers.IO).launch {
            delay(1000.milliseconds)
            extensionContext.serviceClient.savedDevices?.let {
                for (device: DeviceId in it) {
                    if (device.deviceType == DeviceType.ANT_BIKE_LIGHT) {
                        continue
                    }
                    val shiftingDevice = ShiftingDevice(extensionContext, device).source
                    emitter.onNext(shiftingDevice)
                }
            }
        }

        emitter.setCancellable {
            job.cancel()
        }
    }

    override fun connectDevice(uid: String, emitter: Emitter<DeviceEvent>) {
        Timber.i("[%s] Device connect", uid)
        val deviceId = DeviceId(uid)
        if (deviceId.deviceType == DeviceType.ANT_BIKE_LIGHT) {
            return
        }
        extensionContext.karooDeviceTracking.deviceConnect(deviceId)
        ShiftingDevice(extensionContext, deviceId).connect(emitter)
    }

    override fun onBonusAction(actionId: String) {
        Timber.i("Executing Ki2 BonusAction: %s", actionId)
        val lightHandler = extensionContext.actionManager.bikeLightAndExtensionHandler
        when (actionId) {
            "toggle-bike-lights" -> lightHandler.handleBikeLightCommand(BikeLightCommand.TOGGLE)
            "bike-lights-steady" -> lightHandler.handleBikeLightCommand(BikeLightCommand.STEADY_HIGH)
            "bike-lights-flash" -> lightHandler.handleBikeLightCommand(BikeLightCommand.FLASH)
            "bike-lights-off" -> lightHandler.handleBikeLightCommand(BikeLightCommand.OFF)
            "toggle-rain-lock" -> extensionContext.rainLockHandler.toggle()
            "toggle-overlay" -> extensionContext.serviceClient.sendMessage(ToggleOverlayMessage())
        }
    }

    override fun startFit(emitter: Emitter<FitEffect>) {
        Timber.i("FIT started")
        fitDeviceInfoHandler.start(emitter)
    }

    override fun onDestroy() {
        extensionContext.rainLockHandler.dispose()
        extensionContext.actionManager.dispose()
        extensionContext.karooSystem.disconnect()
        extensionContext.serviceClient.dispose()
        super.onDestroy()
    }
}