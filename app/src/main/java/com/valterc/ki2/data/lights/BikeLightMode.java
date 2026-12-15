package com.valterc.ki2.data.lights;

import androidx.annotation.NonNull;

public enum BikeLightMode {

    OFF(0),
    STEADY_HIGH(1),
    STEADY_MEDIUM_HIGH(2),
    STEADY_MEDIUM(3),
    STEADY_LOW(4),
    STEADY_VERY_LOW(5),
    SLOW_FLASH(6),
    FAST_FLASH(7),
    RANDOM_FLASH(8),
    AUTO(9),
    CUSTOM(48),
    UNKNOWN(-1);

    @NonNull
    public static BikeLightMode fromState(int beamState, int modeNumber) {
        if (beamState == 1 || modeNumber == 0) {
            return OFF;
        }

        if (modeNumber >= 48 && modeNumber <= 63) {
            return CUSTOM;
        }

        for (BikeLightMode mode : values()) {
            if (mode.modeNumber == modeNumber) {
                return mode;
            }
        }

        return UNKNOWN;
    }

    private final int modeNumber;

    BikeLightMode(int modeNumber) {
        this.modeNumber = modeNumber;
    }

    public int getModeNumber() {
        return modeNumber;
    }
}
