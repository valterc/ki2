package com.valterc.ki2.ant.scanner;

import android.os.Handler;
import android.os.Looper;

import com.dsi.ant.channel.IAntChannelEventHandler;
import com.dsi.ant.message.ChannelId;
import com.dsi.ant.message.ExtendedData;
import com.dsi.ant.message.fromant.BroadcastDataMessage;
import com.dsi.ant.message.fromant.MessageFromAntType;
import com.dsi.ant.message.ipc.AntMessageParcel;
import com.valterc.ki2.ant.AntManager;
import com.valterc.ki2.ant.channel.AntChannelWrapper;
import com.valterc.ki2.ant.channel.ScanChannelConfiguration;
import com.valterc.ki2.data.device.DeviceId;
import com.valterc.ki2.data.device.DeviceType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import timber.log.Timber;

public class AntScanner {

    private static final int TIME_MS_ATTEMPT_START_SCAN = 2000;
    private static final int TIME_MS_MULTIPLEX_SLICE = 2500;

    private final AntManager antManager;
    private final IAntScanListener scanListener;
    private final Handler handler;
    private final List<AntChannelWrapper> antChannelWrappers;
    private List<ScanChannelConfiguration> activeConfigurations;
    private int multiplexIndex;
    private boolean scanEnabled;

    public AntScanner(AntManager antManager, IAntScanListener scanListener) {
        this.antManager = antManager;
        this.scanListener = scanListener;
        this.handler = new Handler(Looper.getMainLooper());
        this.antChannelWrappers = new ArrayList<>();
    }

    public void startScan(ScanChannelConfiguration scanChannelConfiguration) {
        startScan(Collections.singletonList(scanChannelConfiguration));
    }

    public void startScan(List<ScanChannelConfiguration> scanChannelConfigurations) {
        if (scanChannelConfigurations == null || scanChannelConfigurations.isEmpty()) {
            return;
        }

        if (scanEnabled && !antChannelWrappers.isEmpty()) {
            return;
        }

        scanEnabled = true;
        activeConfigurations = new ArrayList<>(scanChannelConfigurations);
        multiplexIndex = 0;
        handler.post(this::startScanInternal);
    }

    private void startScanInternal() {
        if (!scanEnabled || !antChannelWrappers.isEmpty() || activeConfigurations == null || activeConfigurations.isEmpty()) {
            return;
        }

        for (int i = 0; i < activeConfigurations.size(); i++) {
            ScanChannelConfiguration config = activeConfigurations.get(i);
            try {
                AntChannelWrapper wrapper = openScanAntChannel(config);
                antChannelWrappers.add(wrapper);
            } catch (Exception e) {
                Timber.d(e, "Unable to open scan channel %d of %d simultaneously", i + 1, activeConfigurations.size());
            }
        }

        if (antChannelWrappers.isEmpty()) {
            Timber.w("Unable to start any ANT scan channel, retrying...");
            handler.postDelayed(this::startScanInternal, (int) (TIME_MS_ATTEMPT_START_SCAN * (1 + 2 * Math.random())));
            return;
        }

        Timber.i("ANT scan started (%d/%d channels active)", antChannelWrappers.size(), activeConfigurations.size());

        if (antChannelWrappers.size() < activeConfigurations.size()) {
            multiplexIndex = 0;
            handler.postDelayed(this::rotateMultiplexedScanChannel, TIME_MS_MULTIPLEX_SLICE);
        }
    }

    private void rotateMultiplexedScanChannel() {
        if (!scanEnabled || activeConfigurations == null || activeConfigurations.size() <= 1) {
            return;
        }

        disposeChannels();
        multiplexIndex = (multiplexIndex + 1) % activeConfigurations.size();
        ScanChannelConfiguration nextConfig = activeConfigurations.get(multiplexIndex);

        try {
            AntChannelWrapper wrapper = openScanAntChannel(nextConfig);
            antChannelWrappers.add(wrapper);
        } catch (Exception e) {
            Timber.w(e, "Unable to rotate multiplexed ANT scan channel to index %d", multiplexIndex);
        }

        if (scanEnabled) {
            handler.postDelayed(this::rotateMultiplexedScanChannel, TIME_MS_MULTIPLEX_SLICE);
        }
    }

    private AntChannelWrapper openScanAntChannel(ScanChannelConfiguration scanChannelConfiguration) throws Exception {
        final boolean publicAntPlusChannel = scanChannelConfiguration.getNetworkKey() == null;

        return antManager.getScanAntChannel(scanChannelConfiguration, new IAntChannelEventHandler() {
            @Override
            public void onReceiveMessage(MessageFromAntType messageFromAntType, AntMessageParcel antMessageParcel) {
                DeviceId deviceId = processScanResult(messageFromAntType, antMessageParcel);
                if (deviceId == null) {
                    return;
                }

                if (publicAntPlusChannel && deviceId.getDeviceType() != DeviceType.ANT_BIKE_LIGHT) {
                    return;
                }

                scanListener.onAntScanResult(deviceId);
            }

            @Override
            public void onChannelDeath() {
                handler.post(() -> {
                    boolean wasScanning = scanEnabled;
                    List<ScanChannelConfiguration> configs = activeConfigurations;
                    stopScanInternal();

                    if (wasScanning && configs != null && antManager.isAntServiceReady()) {
                        startScan(configs);
                    }
                });
            }
        }, null);
    }

    public void stopScan() {
        scanEnabled = false;
        handler.post(this::stopScanInternal);
    }

    private void stopScanInternal() {
        scanEnabled = false;
        handler.removeCallbacksAndMessages(null);
        boolean hadChannels = !antChannelWrappers.isEmpty();
        disposeChannels();
        if (hadChannels) {
            Timber.i("Scan stopped");
        }
    }

    private void disposeChannels() {
        for (AntChannelWrapper wrapper : antChannelWrappers) {
            if (wrapper != null) {
                wrapper.dispose();
            }
        }
        antChannelWrappers.clear();
    }

    private DeviceId processScanResult(MessageFromAntType messageFromAntType, AntMessageParcel antMessageParcel) {
        if (antMessageParcel == null || messageFromAntType != MessageFromAntType.BROADCAST_DATA) {
            return null;
        }

        BroadcastDataMessage broadcastDataMessage = new BroadcastDataMessage(antMessageParcel);
        if (!broadcastDataMessage.hasExtendedData()) {
            return null;
        }

        ExtendedData extendedData = broadcastDataMessage.getExtendedData();
        if (extendedData == null) {
            return null;
        }

        ChannelId channelId = extendedData.getChannelId();
        if (channelId == null) {
            return null;
        }

        return new DeviceId(channelId.getDeviceNumber(), channelId.getDeviceType(), channelId.getTransmissionType());
    }

}
