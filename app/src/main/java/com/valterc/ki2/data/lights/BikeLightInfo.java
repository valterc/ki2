package com.valterc.ki2.data.lights;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

import java.util.Objects;

public class BikeLightInfo implements Parcelable {

    public static final int LIGHT_TYPE_HEADLIGHT = 0;
    public static final int LIGHT_TYPE_TAILLIGHT = 2;

    private final int lightType;
    private final boolean radarSupported;
    private final int beamState;
    private final int modeNumber;

    public static final Creator<BikeLightInfo> CREATOR = new Creator<>() {
        @Override
        public BikeLightInfo createFromParcel(Parcel in) {
            return new BikeLightInfo(in);
        }

        @Override
        public BikeLightInfo[] newArray(int size) {
            return new BikeLightInfo[size];
        }
    };

    public BikeLightInfo(int lightType, boolean radarSupported, int beamState, int modeNumber) {
        this.lightType = lightType;
        this.radarSupported = radarSupported;
        this.beamState = beamState;
        this.modeNumber = modeNumber;
    }

    private BikeLightInfo(Parcel in) {
        this.lightType = in.readInt();
        this.radarSupported = in.readByte() != 0;
        this.beamState = in.readInt();
        this.modeNumber = in.readInt();
    }

    public int getLightType() {
        return lightType;
    }

    public boolean isRadarSupported() {
        return radarSupported;
    }

    public int getBeamState() {
        return beamState;
    }

    public int getModeNumber() {
        return modeNumber;
    }

    public boolean isActive() {
        return beamState != 1 && modeNumber != 0;
    }

    @NonNull
    public BikeLightMode getMode() {
        return BikeLightMode.fromState(beamState, modeNumber);
    }

    @Override
    public void writeToParcel(@NonNull Parcel dest, int flags) {
        dest.writeInt(lightType);
        dest.writeByte((byte) (radarSupported ? 1 : 0));
        dest.writeInt(beamState);
        dest.writeInt(modeNumber);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        BikeLightInfo that = (BikeLightInfo) o;
        return lightType == that.lightType
                && radarSupported == that.radarSupported
                && beamState == that.beamState
                && modeNumber == that.modeNumber;
    }

    @Override
    public int hashCode() {
        return Objects.hash(lightType, radarSupported, beamState, modeNumber);
    }

    @NonNull
    @Override
    public String toString() {
        return "BikeLightInfo{" +
                "lightType=" + lightType +
                ", radarSupported=" + radarSupported +
                ", beamState=" + beamState +
                ", modeNumber=" + modeNumber +
                ", mode=" + getMode() +
                '}';
    }
}
