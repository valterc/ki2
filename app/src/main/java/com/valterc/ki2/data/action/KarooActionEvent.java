package com.valterc.ki2.data.action;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Objects;

public class KarooActionEvent implements Parcelable {

    private final KarooAction action;
    private final int repeat;
    private final int replicate;
    @Nullable
    private final String payload;

    public static final Parcelable.Creator<KarooActionEvent> CREATOR = new Parcelable.Creator<>() {
        public KarooActionEvent createFromParcel(Parcel in) {
            return new KarooActionEvent(in);
        }

        public KarooActionEvent[] newArray(int size) {
            return new KarooActionEvent[size];
        }
    };

    private KarooActionEvent(Parcel in) {
        action = KarooAction.fromOrdinal(in.readInt());
        repeat = in.readInt();
        replicate = in.readInt();
        payload = in.readString();
    }

    public KarooActionEvent(KarooActionEvent actionEvent, int replicate)
    {
        this(actionEvent.action, actionEvent.repeat, replicate, actionEvent.payload);
    }

    public KarooActionEvent(KarooAction action, int repeat)
    {
        this(action, repeat, 1, null);
    }

    public KarooActionEvent(KarooAction action, int repeat, int replicate)
    {
        this(action, repeat, replicate, null);
    }

    public KarooActionEvent(KarooAction action, int repeat, int replicate, @Nullable String payload)
    {
        this.action = action;
        this.repeat = repeat;
        this.replicate = replicate;
        this.payload = payload;
    }

    @Override
    public void writeToParcel(Parcel out, int flags) {
        out.writeInt(action.ordinal());
        out.writeInt(repeat);
        out.writeInt(replicate);
        out.writeString(payload);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public KarooAction getAction() {
        return action;
    }

    public int getRepeat() {
        return repeat;
    }

    public int getReplicate() {
        return replicate;
    }

    @Nullable
    public String getPayload() {
        return payload;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        KarooActionEvent that = (KarooActionEvent) o;

        if (repeat != that.repeat) return false;
        if (replicate != that.replicate) return false;
        if (action != that.action) return false;
        return Objects.equals(payload, that.payload);
    }

    @Override
    public int hashCode() {
        int result = action != null ? action.hashCode() : 0;
        result = 31 * result + repeat;
        result = 31 * result + replicate;
        result = 31 * result + (payload != null ? payload.hashCode() : 0);
        return result;
    }

    @NonNull
    @Override
    public String toString() {
        return "KarooActionEvent{" +
                "action=" + action +
                ", repeat=" + repeat +
                ", replicate=" + replicate +
                ", payload=" + payload +
                '}';
    }
}
