package com.valterc.ki2.data.lights;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

public enum BikeLightCommand implements Parcelable {

    UNKNOWN(0),
    TOGGLE(1),
    STEADY_HIGH(2),
    STEADY_LOW(3),
    FLASH(4),
    CYCLE_MODE(5),
    OFF(6);

    public static final Creator<BikeLightCommand> CREATOR = new Creator<>() {
        @Override
        public BikeLightCommand createFromParcel(Parcel in) {
            return fromValue(in.readInt());
        }

        @Override
        public BikeLightCommand[] newArray(int size) {
            return new BikeLightCommand[size];
        }
    };

    @NonNull
    public static BikeLightCommand fromValue(int value) {
        for (BikeLightCommand command : values()) {
            if (command.value == value) {
                return command;
            }
        }
        return UNKNOWN;
    }

    private final int value;

    BikeLightCommand(int value) {
        this.value = value;
    }

    public int getValue() {
        return value;
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(@NonNull Parcel dest, int flags) {
        dest.writeInt(value);
    }
}
