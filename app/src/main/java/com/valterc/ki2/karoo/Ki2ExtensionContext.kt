package com.valterc.ki2.karoo

import android.content.Context
import com.valterc.ki2.data.device.DeviceId
import com.valterc.ki2.data.device.DeviceName
import com.valterc.ki2.input.ActionManager
import com.valterc.ki2.karoo.audio.AudioManager
import com.valterc.ki2.karoo.device.KarooSensorDeviceTracking
import com.valterc.ki2.karoo.rainlock.RainLockHandler
import com.valterc.ki2.karoo.service.ServiceClient
import com.valterc.ki2.karoo.shifting.ShiftCountHandler
import io.hammerhead.karooext.KarooSystemService


class Ki2ExtensionContext(val extension: String, val context: Context) {
    val karooSystem: KarooSystemService = KarooSystemService(context)
    val serviceClient: ServiceClient = ServiceClient(context)
    val audioManager: AudioManager = AudioManager(this)
    val rainLockHandler: RainLockHandler = RainLockHandler(this)
    val actionManager: ActionManager = ActionManager(this)
    val shiftCountHandler: ShiftCountHandler = ShiftCountHandler(this)
    val karooDeviceTracking: KarooSensorDeviceTracking = KarooSensorDeviceTracking()

    fun getDeviceName(deviceId: DeviceId): String {
        return serviceClient.getDevicePreferences(deviceId)?.getName(context)
            ?: DeviceName.getDefaultName(context, deviceId)
    }
}