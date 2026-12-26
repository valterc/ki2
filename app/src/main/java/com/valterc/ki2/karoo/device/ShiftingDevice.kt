package com.valterc.ki2.karoo.device

import com.valterc.ki2.data.connection.ConnectionInfo
import com.valterc.ki2.data.connection.ConnectionStatus
import com.valterc.ki2.data.device.BatteryInfo
import com.valterc.ki2.data.device.DeviceId
import com.valterc.ki2.data.device.DeviceType
import com.valterc.ki2.data.preferences.PreferencesView
import com.valterc.ki2.data.preferences.device.DevicePreferencesView
import com.valterc.ki2.data.shifting.ShiftingInfo
import com.valterc.ki2.data.switches.SwitchCommand
import com.valterc.ki2.data.switches.SwitchEvent
import com.valterc.ki2.data.switches.WirelessSwitchesInfo
import com.valterc.ki2.karoo.Ki2ExtensionContext
import com.valterc.ki2.karoo.datatypes.Ki2DataType
import com.valterc.ki2.karoo.shifting.ShiftingGearingHelper
import io.hammerhead.karooext.internal.Emitter
import io.hammerhead.karooext.models.BatteryStatus
import io.hammerhead.karooext.models.ConnectionStatus as KarooConnectionStatus
import io.hammerhead.karooext.models.DataPoint
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.Device
import io.hammerhead.karooext.models.DeviceEvent
import io.hammerhead.karooext.models.OnBatteryStatus
import io.hammerhead.karooext.models.OnConnectionStatus
import io.hammerhead.karooext.models.OnDataPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.Instant
import java.time.Instant.now
import java.util.concurrent.locks.ReentrantLock
import java.util.function.BiConsumer
import java.util.function.Consumer
import kotlin.concurrent.withLock
import kotlin.time.Duration.Companion.milliseconds

/**
 * Karoo device for a Ki2 shifting device.
 *
 * Besides the standard Karoo shifting data types, the device exposes Ki2 data to other extensions
 * through the extension data types in [Ki2DataType.Type] (full data type id
 * `TYPE_EXT::ki2::<type id>`). Karoo only accepts a single value per extension data type, sent in
 * [DataType.Field.SINGLE]. The data types are always registered, but values are only emitted when
 * `Provide data to other extensions` is enabled in Ki2 settings (disabled by default). Values are
 * emitted once the device is connected, on every update, and periodically; Karoo keeps the latest
 * value and delivers it to new listeners.
 *
 * D-Fly channels ([Ki2DataType.Type.dFlyChannel]) are events, encoded as
 * `value = eventCounter * 256 + switchCommand`:
 * - `value % 256` is the switch command number (see [SwitchCommand]): 16 single press,
 *   32 long press down, 48 long press continue, 0 long press up, 64 double press,
 *   240 no switch.
 * - `floor(value / 256)` is a per channel counter that increments on every switch event, so two
 *   identical consecutive presses produce different values. A listener should treat any change of
 *   value as a new event and must not react to an unchanged value. The counter starts at 0 with
 *   command 240 (no switch) when the device connects, which also replaces any stale value kept by
 *   Karoo from a previous connection.
 */
class ShiftingDevice(
    private val extensionContext: Ki2ExtensionContext,
    val deviceId: DeviceId
) {
    private companion object {
        const val DFLY_EVENT_COUNTER_MULTIPLIER = 256
    }

    private val isEBike = deviceId.deviceType == DeviceType.SHIMANO_EBIKE

    val source by lazy {
        val ki2DataTypes = Ki2DataType.Type.shifting + if (isEBike) Ki2DataType.Type.eBike else emptyList()
        Device(
            extensionContext.extension,
            deviceId.uid,
            listOf(
                DataType.Source.SHIFTING_FRONT_GEAR,
                DataType.Source.SHIFTING_REAR_GEAR,
                DataType.Source.SHIFTING_BATTERY,
            ) + ki2DataTypes.map { DataType.dataTypeId(extensionContext.extension, it) },
            extensionContext.getDeviceName(deviceId)
        )
    }

    private val shiftingGearingHelper =
        ShiftingGearingHelper(extensionContext.context)
    private var preferencesView: PreferencesView? = null
    private var devicePreferencesView: DevicePreferencesView? = null
    private var connectionInfo: ConnectionInfo? = null
    private var batteryStatus: BatteryStatus? = null
    private var batteryInfo: BatteryInfo? = null
    private var wirelessSwitchesInfo: WirelessSwitchesInfo? = null
    private val dFlyChannelCommands = Array(Ki2DataType.Type.DFLY_CHANNELS) { SwitchCommand.NO_SWITCH }
    private val dFlyChannelEventCounters = LongArray(Ki2DataType.Type.DFLY_CHANNELS)

    private val lock: ReentrantLock = ReentrantLock()
    private var timestampLastEmittedDataPoints: Instant? = null

    fun connect(emitter: Emitter<DeviceEvent>) {
        val preferencesListener = Consumer<PreferencesView> { preferences: PreferencesView ->
            lock.withLock {
                val extensionDataEnabled = isExtensionDataEnabled()
                preferencesView = preferences

                if (!extensionDataEnabled && isExtensionDataEnabled()) {
                    emitDataPoints(emitter)
                }
            }
        }

        val devicePreferencesListener =
            BiConsumer<DeviceId, DevicePreferencesView> { deviceId: DeviceId, preferences: DevicePreferencesView ->
                if (this@ShiftingDevice.deviceId != deviceId) {
                    return@BiConsumer
                }

                devicePreferencesView = preferences

                if (!preferences.isEnabled(extensionContext.context)) {
                    emitter.onNext(OnConnectionStatus(KarooConnectionStatus.DISABLED))
                }

                lock.withLock {
                    shiftingGearingHelper.setDevicePreferences(preferences)
                    emitDataPoints(emitter)
                }
            }

        val connectionInfoListener =
            BiConsumer<DeviceId, ConnectionInfo> { deviceId: DeviceId, connectionInfo: ConnectionInfo ->
                if (this@ShiftingDevice.deviceId != deviceId) {
                    return@BiConsumer
                }

                this.connectionInfo = connectionInfo

                devicePreferencesView?.let { devicePreferencesView ->
                    if (!devicePreferencesView.isEnabled(extensionContext.context)) {
                        emitter.onNext(OnConnectionStatus(KarooConnectionStatus.DISABLED))
                        return@BiConsumer
                    }
                }

                when (connectionInfo.connectionStatus) {
                    ConnectionStatus.INVALID -> emitter.onNext(
                        OnConnectionStatus(KarooConnectionStatus.DISCONNECTED)
                    )

                    ConnectionStatus.NEW -> emitter.onNext(
                        OnConnectionStatus(KarooConnectionStatus.SEARCHING)
                    )

                    ConnectionStatus.CONNECTING -> emitter.onNext(
                        OnConnectionStatus(KarooConnectionStatus.SEARCHING)
                    )

                    ConnectionStatus.ESTABLISHED -> emitter.onNext(
                        OnConnectionStatus(KarooConnectionStatus.CONNECTED)
                    )

                    ConnectionStatus.CLOSED -> emitter.onNext(
                        OnConnectionStatus(KarooConnectionStatus.DISCONNECTED)
                    )

                    else -> emitter.onNext(OnConnectionStatus(KarooConnectionStatus.DISCONNECTED))
                }

                if (connectionInfo.connectionStatus == ConnectionStatus.ESTABLISHED) {
                    lock.withLock {
                        emitDataPoints(emitter)
                    }
                }
            }

        val batteryInfoListener =
            BiConsumer<DeviceId, BatteryInfo> { deviceId: DeviceId, batteryInfo: BatteryInfo ->
                if (this@ShiftingDevice.deviceId != deviceId) {
                    return@BiConsumer
                }

                this.batteryInfo = batteryInfo

                val lowLevel = preferencesView?.getBatteryLevelLow(extensionContext.context)
                val criticalLevel =
                    preferencesView?.getBatteryLevelCritical(extensionContext.context)

                batteryStatus = when {
                    batteryInfo.value >= 80 -> BatteryStatus.NEW
                    batteryInfo.value >= 60 -> BatteryStatus.GOOD
                    criticalLevel != null && batteryInfo.value <= criticalLevel -> BatteryStatus.CRITICAL
                    lowLevel != null && batteryInfo.value <= lowLevel -> BatteryStatus.LOW
                    else -> BatteryStatus.OK
                }

                emitDataPoints(emitter)
            }

        val shiftingInfoListener =
            BiConsumer<DeviceId, ShiftingInfo> { deviceId: DeviceId, shiftingInfo: ShiftingInfo ->
                if (this@ShiftingDevice.deviceId != deviceId) {
                    return@BiConsumer
                }

                lock.withLock {
                    shiftingGearingHelper.setShiftingInfo(shiftingInfo)
                    emitDataPoints(emitter)
                }
            }

        val wirelessSwitchesListener =
            BiConsumer<DeviceId, WirelessSwitchesInfo> { deviceId: DeviceId, wirelessSwitchesInfo: WirelessSwitchesInfo ->
                if (this@ShiftingDevice.deviceId != deviceId) {
                    return@BiConsumer
                }

                lock.withLock {
                    this.wirelessSwitchesInfo = wirelessSwitchesInfo
                    emitDataPoints(emitter)
                }
            }

        val switchEventListener =
            BiConsumer<DeviceId, SwitchEvent> { deviceId: DeviceId, switchEvent: SwitchEvent ->
                val channelIndex = switchEvent.channel.value - 1
                if (this@ShiftingDevice.deviceId != deviceId || channelIndex !in dFlyChannelCommands.indices) {
                    return@BiConsumer
                }

                lock.withLock {
                    dFlyChannelCommands[channelIndex] = switchEvent.command
                    dFlyChannelEventCounters[channelIndex]++
                    if (canEmitDataPoints()) {
                        emitDFlyChannel(emitter, channelIndex)
                    }
                }
            }

        Timber.i("[%s] Device connect", deviceId.uid)

        val job = CoroutineScope(Dispatchers.IO).launch {
            emitter.onNext(OnConnectionStatus(KarooConnectionStatus.SEARCHING))
            delay(5_000.milliseconds)
            extensionContext.serviceClient.registerPreferencesWeakListener(preferencesListener)
            extensionContext.serviceClient.registerUnfilteredDevicePreferencesWeakListener(
                devicePreferencesListener
            )
            extensionContext.serviceClient.registerUnfilteredConnectionInfoWeakListener(
                connectionInfoListener
            )
            extensionContext.serviceClient.registerUnfilteredBatteryInfoWeakListener(
                batteryInfoListener
            )
            extensionContext.serviceClient.registerUnfilteredShiftingInfoWeakListener(
                shiftingInfoListener
            )
            extensionContext.serviceClient.registerUnfilteredWirelessSwitchesWeakListener(
                wirelessSwitchesListener
            )
            extensionContext.serviceClient.registerUnfilteredSwitchEventWeakListener(
                switchEventListener
            )

            while (true) {
                lock.withLock {
                    timestampLastEmittedDataPoints?.let { timestampLastEmittedDataPoints ->
                        if (timestampLastEmittedDataPoints.isBefore(now().minusMillis(50_000))) {
                            emitDataPoints(emitter)
                        }
                    }
                }

                delay(10_000.milliseconds)
            }
        }

        emitter.setCancellable {
            Timber.i("[%s] Device disconnect", deviceId.uid)
            job.cancel()
            extensionContext.serviceClient.unregisterPreferencesWeakListener(preferencesListener)
            extensionContext.serviceClient.unregisterUnfilteredDevicePreferencesWeakListener(
                devicePreferencesListener
            )
            extensionContext.serviceClient.unregisterUnfilteredConnectionInfoWeakListener(
                connectionInfoListener
            )
            extensionContext.serviceClient.unregisterUnfilteredBatteryInfoWeakListener(
                batteryInfoListener
            )
            extensionContext.serviceClient.unregisterUnfilteredShiftingInfoWeakListener(
                shiftingInfoListener
            )
            extensionContext.serviceClient.unregisterUnfilteredWirelessSwitchesWeakListener(
                wirelessSwitchesListener
            )
            extensionContext.serviceClient.unregisterUnfilteredSwitchEventWeakListener(
                switchEventListener
            )
        }
    }

    private fun canEmitDataPoints(): Boolean =
        devicePreferencesView?.isEnabled(extensionContext.context) != false && connectionInfo?.isConnected != false

    private fun isExtensionDataEnabled(): Boolean =
        preferencesView?.isExtensionDataEnabled(extensionContext.context) == true

    private fun emitDataPoints(emitter: Emitter<DeviceEvent>) {
        if (!canEmitDataPoints()) {
            return
        }

        timestampLastEmittedDataPoints = now()

        emitKarooDataPoints(emitter)
        emitDi2DataPoints(emitter)
        emitDFlyDataPoints(emitter)
        emitSTEPSDataPoints(emitter)
    }

    /**
     * Emit a Ki2 extension data type value. Karoo drops values received before the device is
     * connected, so values are only emitted once the connection is established. Values are only
     * emitted when providing data to other extensions is enabled in Ki2 settings.
     */
    private fun emitExtensionValue(emitter: Emitter<DeviceEvent>, typeId: String, value: Double) {
        if (connectionInfo?.isConnected != true || !isExtensionDataEnabled()) {
            return
        }

        emitter.onNext(
            OnDataPoint(
                DataPoint(
                    DataType.dataTypeId(extensionContext.extension, typeId),
                    mapOf(DataType.Field.SINGLE to value),
                    source.uid
                )
            )
        )
    }

    private fun emitKarooDataPoints(emitter: Emitter<DeviceEvent>) {
        val frontGearFieldMap = mutableMapOf(
            DataType.Field.SHIFTING_FRONT_GEAR to shiftingGearingHelper.frontGear.toDouble(),
            DataType.Field.SHIFTING_FRONT_GEAR_MAX to shiftingGearingHelper.frontGearMax.toDouble(),
        )

        if (shiftingGearingHelper.hasFrontGearSize()) {
            frontGearFieldMap[DataType.Field.SHIFTING_FRONT_GEAR_TEETH] =
                shiftingGearingHelper.frontGearTeethCount.toDouble()
        }

        val rearGearFieldMap = mutableMapOf(
            DataType.Field.SHIFTING_REAR_GEAR to shiftingGearingHelper.rearGear.toDouble(),
            DataType.Field.SHIFTING_REAR_GEAR_MAX to shiftingGearingHelper.rearGearMax.toDouble(),
        )

        if (shiftingGearingHelper.hasRearGearSize()) {
            rearGearFieldMap[DataType.Field.SHIFTING_REAR_GEAR_TEETH] =
                shiftingGearingHelper.rearGearTeethCount.toDouble()
        }

        emitter.onNext(
            OnDataPoint(
                DataPoint(
                    DataType.Type.SHIFTING_FRONT_GEAR,
                    frontGearFieldMap,
                    source.uid
                )
            )
        )

        emitter.onNext(
            OnDataPoint(
                DataPoint(
                    DataType.Type.SHIFTING_REAR_GEAR,
                    rearGearFieldMap,
                    source.uid
                )
            )
        )

        batteryStatus?.let { batteryStatus ->
            emitter.onNext(OnBatteryStatus(batteryStatus))
            emitter.onNext(
                OnDataPoint(
                    DataPoint(
                        DataType.Type.SHIFTING_BATTERY,
                        mapOf(
                            DataType.Field.SHIFTING_BATTERY_STATUS to batteryStatus.ordinal.toDouble()
                        ),
                        source.uid
                    )
                )
            )
        }
    }

    private fun emitDi2DataPoints(emitter: Emitter<DeviceEvent>) {
        if (shiftingGearingHelper.hasInvalidGearingInfo()) {
            return
        }

        emitExtensionValue(emitter, Ki2DataType.Type.DI2_FRONT_GEAR_INDEX, shiftingGearingHelper.frontGear.toDouble())
        emitExtensionValue(emitter, Ki2DataType.Type.DI2_FRONT_GEAR_MAX, shiftingGearingHelper.frontGearMax.toDouble())
        emitExtensionValue(emitter, Ki2DataType.Type.DI2_REAR_GEAR_INDEX, shiftingGearingHelper.rearGear.toDouble())
        emitExtensionValue(emitter, Ki2DataType.Type.DI2_REAR_GEAR_MAX, shiftingGearingHelper.rearGearMax.toDouble())

        if (shiftingGearingHelper.hasFrontGearSize()) {
            emitExtensionValue(emitter, Ki2DataType.Type.DI2_FRONT_GEAR_TEETH, shiftingGearingHelper.frontGearTeethCount.toDouble())
        }

        if (shiftingGearingHelper.hasRearGearSize()) {
            emitExtensionValue(emitter, Ki2DataType.Type.DI2_REAR_GEAR_TEETH, shiftingGearingHelper.rearGearTeethCount.toDouble())
        }

        batteryInfo?.let { batteryInfo ->
            emitExtensionValue(emitter, Ki2DataType.Type.DI2_BATTERY, batteryInfo.value.toDouble())
        }

        emitExtensionValue(emitter, Ki2DataType.Type.DI2_SHIFTING_MODE, shiftingGearingHelper.shiftingMode.value.toDouble())

        wirelessSwitchesInfo?.switches
            ?.filter { it.slot in 1..Ki2DataType.Type.WIRELESS_SWITCH_SLOTS }
            ?.forEach { switch ->
                emitExtensionValue(emitter, Ki2DataType.Type.di2WirelessSwitchBattery(switch.slot), switch.batteryLevel.value.toDouble())
                emitExtensionValue(emitter, Ki2DataType.Type.di2WirelessSwitchType(switch.slot), switch.type.value.toDouble())
                emitExtensionValue(emitter, Ki2DataType.Type.di2WirelessSwitchSide(switch.slot), switch.side.value.toDouble())
            }
    }

    private fun emitDFlyDataPoints(emitter: Emitter<DeviceEvent>) {
        dFlyChannelCommands.indices.forEach { emitDFlyChannel(emitter, it) }
    }

    private fun emitDFlyChannel(emitter: Emitter<DeviceEvent>, channelIndex: Int) {
        val value = dFlyChannelEventCounters[channelIndex].toDouble() * DFLY_EVENT_COUNTER_MULTIPLIER +
                dFlyChannelCommands[channelIndex].commandNumber
        emitExtensionValue(emitter, Ki2DataType.Type.dFlyChannel(channelIndex + 1), value)
    }

    private fun emitSTEPSDataPoints(emitter: Emitter<DeviceEvent>) {
        if (!isEBike) {
            return
        }

        batteryInfo?.let { batteryInfo ->
            emitExtensionValue(emitter, Ki2DataType.Type.STEPS_BATTERY, batteryInfo.value.toDouble())
        }
    }
}