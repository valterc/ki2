package com.valterc.ki2.karoo.datatypes

/**
 * Device data types exposed by Ki2 to other Karoo extensions.
 *
 * Karoo only accepts a single value ([io.hammerhead.karooext.models.DataType.Field.SINGLE]) per
 * extension data type, so each value is exposed as its own data type.
 */
class Ki2DataType {

    object Type {
        const val DFLY_CHANNELS = 4
        const val WIRELESS_SWITCH_SLOTS = 4

        const val DI2_FRONT_GEAR_INDEX = "TYPE_DI2_FRONT_GEAR_INDEX"
        const val DI2_FRONT_GEAR_TEETH = "TYPE_DI2_FRONT_GEAR_TEETH"
        const val DI2_FRONT_GEAR_MAX = "TYPE_DI2_FRONT_GEAR_MAX"
        const val DI2_REAR_GEAR_INDEX = "TYPE_DI2_REAR_GEAR_INDEX"
        const val DI2_REAR_GEAR_TEETH = "TYPE_DI2_REAR_GEAR_TEETH"
        const val DI2_REAR_GEAR_MAX = "TYPE_DI2_REAR_GEAR_MAX"
        const val DI2_BATTERY = "TYPE_DI2_BATTERY"
        const val DI2_SHIFTING_MODE = "TYPE_DI2_SHIFTING_MODE"

        fun dFlyChannel(channel: Int) = "TYPE_DFLY_CHANNEL_$channel"

        fun di2WirelessSwitchBattery(slot: Int) = "TYPE_DI2_WIRELESS_SWITCH_${slot}_BATTERY"
        fun di2WirelessSwitchType(slot: Int) = "TYPE_DI2_WIRELESS_SWITCH_${slot}_TYPE"
        fun di2WirelessSwitchSide(slot: Int) = "TYPE_DI2_WIRELESS_SWITCH_${slot}_SIDE"

        const val STEPS_BATTERY = "TYPE_STEPS_BATTERY"

        /**
         * Data types provided by all shifting devices.
         */
        val shifting: List<String> = listOf(
            DI2_FRONT_GEAR_INDEX,
            DI2_FRONT_GEAR_TEETH,
            DI2_FRONT_GEAR_MAX,
            DI2_REAR_GEAR_INDEX,
            DI2_REAR_GEAR_TEETH,
            DI2_REAR_GEAR_MAX,
            DI2_BATTERY,
            DI2_SHIFTING_MODE,
        ) + (1..WIRELESS_SWITCH_SLOTS).flatMap {
            listOf(di2WirelessSwitchBattery(it), di2WirelessSwitchType(it), di2WirelessSwitchSide(it))
        } + (1..DFLY_CHANNELS).map { dFlyChannel(it) }

        /**
         * Data types only provided by STEPS (e-bike) devices.
         */
        val eBike: List<String> = listOf(STEPS_BATTERY)
    }

}
