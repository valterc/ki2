package com.valterc.ki2.data.configuration;

import android.content.Context;

import com.dsi.ant.channel.NetworkKey;
import com.dsi.ant.message.ChannelId;
import com.dsi.ant.message.ChannelType;
import com.dsi.ant.message.LowPrioritySearchTimeout;
import com.valterc.ki2.R;
import com.valterc.ki2.ant.channel.ChannelConfiguration;
import com.valterc.ki2.ant.channel.ScanChannelConfiguration;
import com.valterc.ki2.data.device.DeviceId;
import com.valterc.ki2.data.device.DeviceType;

import java.util.Arrays;
import java.util.Base64;
import java.util.List;

public final class ConfigurationStore {

    private static final int ANT_BIKE_LIGHT_PERIOD = 4084;
    private static final int ANT_PLUS_RF_FREQUENCY = 57;

    private ConfigurationStore() {
    }

    /**
     * Get scan channel configuration.
     *
     * @param context Context of the caller.
     * @return Scan channel configuration.
     */
    public static ScanChannelConfiguration getScanChannelConfiguration(Context context) {
        byte[] networkKey = Base64.getDecoder().decode(context.getString(R.string.network_key));
        return new ScanChannelConfiguration(new NetworkKey(networkKey), 8198, ANT_PLUS_RF_FREQUENCY);
    }

    /**
     * Get all scan channel configurations (Shimano private network and public ANT+ Bike Light network).
     *
     * @param context Context of the caller.
     * @return List of scan channel configurations.
     */
    public static List<ScanChannelConfiguration> getScanChannelConfigurations(Context context) {
        return Arrays.asList(
                getScanChannelConfiguration(context),
                new ScanChannelConfiguration(null, ANT_BIKE_LIGHT_PERIOD, ANT_PLUS_RF_FREQUENCY)
        );
    }

    /**
     * Get channel configuration.
     *
     * @param context  Context of the caller.
     * @param deviceId Device identifier.
     * @return Channel configuration.
     */
    public static ChannelConfiguration getChannelConfiguration(Context context, DeviceId deviceId) {
        if (deviceId.getDeviceType() == DeviceType.ANT_BIKE_LIGHT) {
            return new ChannelConfiguration(
                    new ChannelId(deviceId.getDeviceNumber(), deviceId.getDeviceTypeValue(), deviceId.getTransmissionType()),
                    ChannelType.BIDIRECTIONAL_SLAVE,
                    LowPrioritySearchTimeout.TEN_SECONDS,
                    null,
                    ANT_BIKE_LIGHT_PERIOD,
                    ANT_PLUS_RF_FREQUENCY,
                    8);
        }

        byte[] networkKey = Base64.getDecoder().decode(context.getString(R.string.network_key));
        return new ChannelConfiguration(
                new ChannelId(deviceId.getDeviceNumber(), deviceId.getDeviceTypeValue(), deviceId.getTransmissionType()),
                ChannelType.BIDIRECTIONAL_SLAVE,
                LowPrioritySearchTimeout.TEN_SECONDS,
                new NetworkKey(networkKey),
                8198,
                ANT_PLUS_RF_FREQUENCY,
                9);
    }

}
