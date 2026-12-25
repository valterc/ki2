package com.valterc.ki2.karoo.datatypes

class Ki2DataType {

    object Type {
        const val DFLY = "TYPE_DFLY"
        const val DI2 = "TYPE_DI2"
        const val STEPS = "TYPE_STEPS"
    }

    object Field {
        const val DFLY_CHANNEL_1 = "FIELD_DFLY_CHANNEL_1"
        const val DFLY_CHANNEL_2 = "FIELD_DFLY_CHANNEL_2"
        const val DFLY_CHANNEL_3 = "FIELD_DFLY_CHANNEL_3"
        const val DFLY_CHANNEL_4 = "FIELD_DFLY_CHANNEL_4"

        const val DI2_FRONT_GEAR_INDEX = "FIELD_DI2_FRONT_GEAR_INDEX"
        const val DI2_FRONT_GEAR_TEETH = "FIELD_DI2_FRONT_GEAR_TEETH"
        const val DI2_FRONT_GEAR_MAX = "FIELD_DI2_FRONT_GEAR_MAX"
        const val DI2_REAR_GEAR_INDEX = "FIELD_DI2_REAR_GEAR_INDEX"
        const val DI2_REAR_GEAR_TEETH = "FIELD_DI2_REAR_GEAR_TEETH"
        const val DI2_REAR_GEAR_MAX = "FIELD_DI2_REAR_GEAR_MAX"
        const val DI2_BATTERY = "FIELD_DI2_BATTERY"
        const val DI2_SHIFTING_MODE = "FIELD_DI2_SHIFTING_MODE"

        fun di2WirelessSwitchBattery(slot: Int) = "FIELD_DI2_WIRELESS_SWITCH_${slot}_BATTERY"
        fun di2WirelessSwitchType(slot: Int) = "FIELD_DI2_WIRELESS_SWITCH_${slot}_TYPE"
        fun di2WirelessSwitchSide(slot: Int) = "FIELD_DI2_WIRELESS_SWITCH_${slot}_SIDE"

        const val STEPS_BATTERY = "FIELD_STEPS_BATTERY"
    }

}