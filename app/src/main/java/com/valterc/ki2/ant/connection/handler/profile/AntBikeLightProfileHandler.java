package com.valterc.ki2.ant.connection.handler.profile;

import android.os.Parcelable;

import com.dsi.ant.message.MessageUtils;
import com.dsi.ant.message.Rssi;
import com.dsi.ant.message.fromant.AcknowledgedDataMessage;
import com.dsi.ant.message.fromant.BroadcastDataMessage;
import com.valterc.ki2.ant.connection.IDeviceConnectionListener;
import com.valterc.ki2.ant.connection.handler.transport.ITransportHandler;
import com.valterc.ki2.data.command.CommandType;
import com.valterc.ki2.data.device.BatteryInfo;
import com.valterc.ki2.data.device.DeviceId;
import com.valterc.ki2.data.device.SignalInfo;
import com.valterc.ki2.data.info.DataType;
import com.valterc.ki2.data.info.Manufacturer;
import com.valterc.ki2.data.info.ManufacturerInfoBuilder;
import com.valterc.ki2.data.lights.BikeLightCommand;
import com.valterc.ki2.data.lights.BikeLightInfo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import timber.log.Timber;

public class AntBikeLightProfileHandler implements IDeviceProfileHandler {

    private static final Collection<CommandType> SUPPORTED_COMMANDS =
            Collections.singletonList(CommandType.BIKE_LIGHT_MODE);

    private static final int PAGE_LIGHT_STATES_1 = 0x01;
    private static final int PAGE_LIGHT_CAPABILITIES = 0x02;
    private static final int PAGE_CONNECT_COMMAND = 0x21;
    private static final int PAGE_LIGHT_SETTINGS = 0x22;
    private static final int PAGE_MANUFACTURER_IDENTIFICATION = 0x50;
    private static final int PAGE_PRODUCT_INFORMATION = 0x51;
    private static final int PAGE_BATTERY_STATUS = 0x52;

    private static final int BEAM_OFF = 1;
    private static final int BEAM_NORMAL = 2;
    private static final int BEAM_HIGH = 3;

    private static final int CONTROLLER_ID = 0x4B;
    private static final long CONNECT_HANDSHAKE_RETRY_MS = 5_000L;
    private static final long OPTIMISTIC_COMMAND_GRACE_MS = 1_000L;

    private final DeviceId deviceId;
    @SuppressWarnings("FieldCanBeLocal")
    private final ITransportHandler transportHandler;
    private final IDeviceConnectionListener deviceConnectionListener;
    private final ManufacturerInfoBuilder manufacturerInfoBuilder;
    private final Queue<byte[]> pendingAcknowledgedMessages;

    private volatile int reportedLightIndex;
    private volatile int assignedLightIndex = 1;
    private volatile int lightType = BikeLightInfo.LIGHT_TYPE_HEADLIGHT;
    private volatile boolean radarSupported;
    private volatile int currentBeamState;
    private volatile int currentModeNumber;
    private volatile int lastActiveModeNumber;
    private volatile int supportedStandardModesMask;
    private volatile boolean highLowBeamSupported;
    private volatile boolean hasCommonPageBatteryStatus;
    private volatile long lastConnectHandshakeTimestamp;
    private volatile long lastCommandTimestamp;
    private volatile int lastCommandSequenceNumber = -1;
    private int commandSequenceNumber;

    public AntBikeLightProfileHandler(
            DeviceId deviceId,
            ITransportHandler transportHandler,
            IDeviceConnectionListener deviceConnectionListener) {
        this.deviceId = deviceId;
        this.transportHandler = transportHandler;
        this.deviceConnectionListener = deviceConnectionListener;
        this.pendingAcknowledgedMessages = new ConcurrentLinkedQueue<>();

        this.manufacturerInfoBuilder = new ManufacturerInfoBuilder();
        this.manufacturerInfoBuilder.setComponentId(null);
    }

    private void handleData(byte[] payload) {
        if (payload == null || payload.length < 8) {
            return;
        }

        int pageNumber = payload[0] & 0xFF;
        switch (pageNumber) {
            case PAGE_LIGHT_STATES_1:
                handleLightStatesPage(payload);
                break;

            case PAGE_LIGHT_CAPABILITIES:
                handleLightCapabilitiesPage(payload);
                break;

            case PAGE_MANUFACTURER_IDENTIFICATION:
                handleManufacturerInformation(payload);
                break;

            case PAGE_PRODUCT_INFORMATION:
                handleProductInformation(payload);
                break;

            case PAGE_BATTERY_STATUS:
                handleBatteryStatusPage(payload);
                break;

            default:
                break;
        }
    }

    private void handleLightStatesPage(byte[] payload) {
        int lightIndex = payload[1] & 0x3F;
        boolean radar = ((payload[2] >> 1) & 0x01) == 1;
        int type = (payload[2] >> 2) & 0x07;
        int batteryWarning = (payload[2] >> 5) & 0x07;
        int echoedSequence = payload[4] & 0xFF;
        int beam = payload[6] & 0x03;
        int mode = (payload[6] >> 2) & 0x3F;

        this.reportedLightIndex = lightIndex;
        this.radarSupported = radar;
        this.lightType = type;

        long now = System.currentTimeMillis();
        boolean awaitingRecentCommandAck = lastCommandSequenceNumber >= 0
                && echoedSequence != lastCommandSequenceNumber
                && (!pendingAcknowledgedMessages.isEmpty() || (now - lastCommandTimestamp) < OPTIMISTIC_COMMAND_GRACE_MS);

        if (!awaitingRecentCommandAck) {
            this.currentBeamState = beam;
            this.currentModeNumber = mode;
            if (beam != BEAM_OFF && mode != 0) {
                this.lastActiveModeNumber = mode;
            }
        }

        if (lightIndex > 0) {
            this.assignedLightIndex = lightIndex;
        } else {
            if (now - lastConnectHandshakeTimestamp >= CONNECT_HANDSHAKE_RETRY_MS
                    && pendingAcknowledgedMessages.isEmpty()) {
                lastConnectHandshakeTimestamp = now;
                pendingAcknowledgedMessages.offer(buildConnectCommandPayload());
            }
        }

        if (!hasCommonPageBatteryStatus) {
            Integer percentage = batteryPercentageFromStatus(batteryWarning);
            if (percentage != null) {
                deviceConnectionListener.onData(deviceId, DataType.BATTERY, new BatteryInfo(percentage));
            }
        }

        deviceConnectionListener.onData(
                deviceId,
                DataType.BIKE_LIGHT,
                new BikeLightInfo(type, radar, this.currentBeamState, this.currentModeNumber));
    }

    private void handleLightCapabilitiesPage(byte[] payload) {
        this.highLowBeamSupported = ((payload[2] >> 1) & 0x01) == 1;
        int mask = ((payload[6] & 0x7F) << 8) | (payload[5] & 0xFF);
        if (mask != 0) {
            this.supportedStandardModesMask = mask;
        }
    }

    private void handleManufacturerInformation(byte[] payload) {
        String hardwareVersion = String.valueOf(MessageUtils.numberFromBytes(payload, 3, 1));
        int manufacturerId = (int) MessageUtils.numberFromBytes(payload, 4, 2);
        String modelNumber = String.valueOf(MessageUtils.numberFromBytes(payload, 6, 2));

        manufacturerInfoBuilder.setHardwareVersion(hardwareVersion);
        manufacturerInfoBuilder.setManufacturer(Manufacturer.fromId(manufacturerId));
        manufacturerInfoBuilder.setModelNumber(modelNumber);

        if (manufacturerInfoBuilder.allSet()) {
            deviceConnectionListener.onData(deviceId, DataType.MANUFACTURER_INFO, manufacturerInfoBuilder.build());
        }
    }

    private void handleProductInformation(byte[] payload) {
        int minorRevision = (int) MessageUtils.numberFromBytes(payload, 2, 1);
        int majorRevision = (int) MessageUtils.numberFromBytes(payload, 3, 1);
        String softwareVersion = softwareVersionFromRevisions(majorRevision, minorRevision);
        long serialNumber = MessageUtils.numberFromBytes(payload, 4, 4);

        if (serialNumber != 0xFFFFFFFFL) {
            manufacturerInfoBuilder.setSerialNumber(Long.toString(serialNumber));
        } else {
            manufacturerInfoBuilder.setSerialNumber(null);
        }

        manufacturerInfoBuilder.setSoftwareVersion(softwareVersion);

        if (manufacturerInfoBuilder.allSet()) {
            deviceConnectionListener.onData(deviceId, DataType.MANUFACTURER_INFO, manufacturerInfoBuilder.build());
        }
    }

    private void handleBatteryStatusPage(byte[] payload) {
        int batteryStatus = (payload[7] >> 4) & 0x07;
        Integer percentage = batteryPercentageFromStatus(batteryStatus);
        if (percentage != null) {
            hasCommonPageBatteryStatus = true;
            deviceConnectionListener.onData(deviceId, DataType.BATTERY, new BatteryInfo(percentage));
        }
    }

    private static Integer batteryPercentageFromStatus(int status) {
        return switch (status) {
            case 1, 6 -> 100; // New / Charging
            case 2 -> 80;     // Good
            case 3 -> 60;     // OK
            case 4 -> 15;     // Low (<20% warning threshold)
            case 5 -> 5;      // Critical (<10% critical threshold)
            default -> null;
        };
    }

    private static String softwareVersionFromRevisions(int majorRevision, int minorRevision) {
        if (minorRevision == 255) {
            return String.valueOf((float) majorRevision / 10);
        }
        return String.valueOf((float) ((majorRevision * 100) + minorRevision) / 1000);
    }

    private byte[] buildConnectCommandPayload() {
        byte[] data = new byte[8];
        int deviceNumber = deviceId.getDeviceNumber();
        data[0] = (byte) PAGE_CONNECT_COMMAND;
        data[1] = (byte) 0x01; // Assign primary Light Index 1
        data[2] = (byte) 0xFF; // Standalone connection (no secondary shared channel count)
        data[3] = (byte) CONTROLLER_ID;
        data[4] = (byte) ((lightType & 0x07) << 5); // Preserve current light state & type
        data[5] = (byte) (deviceNumber & 0xFF);
        data[6] = (byte) ((deviceNumber >> 8) & 0xFF);
        data[7] = (byte) (deviceId.getTransmissionType() & 0xFF);
        return data;
    }

    private synchronized byte[] buildLightSettingsPayload(int targetBeam, int targetModeNumber) {
        commandSequenceNumber = (commandSequenceNumber + 1) & 0xFF;
        if (commandSequenceNumber == 0 || commandSequenceNumber == 0xFF) {
            commandSequenceNumber = 1;
        }
        lastCommandSequenceNumber = commandSequenceNumber;
        lastCommandTimestamp = System.currentTimeMillis();

        int targetLightIndex = assignedLightIndex > 0 ? assignedLightIndex : 1;

        byte[] data = new byte[8];
        data[0] = (byte) PAGE_LIGHT_SETTINGS;
        data[1] = (byte) (targetLightIndex & 0x3F);
        data[2] = (byte) 0xF8; // Address main light + sub-lights without reconfiguring light type
        data[3] = (byte) commandSequenceNumber;
        data[4] = (byte) CONTROLLER_ID;
        data[5] = (byte) 0x00; // Preserve auto-intensity and brake-override settings
        data[6] = (byte) (((targetModeNumber & 0x3F) << 2) | (targetBeam & 0x03));
        data[7] = (byte) 0xFF; // Do not alter beam focus / custom percentage
        return data;
    }

    private boolean isStandardModeSupported(int modeNumber) {
        int mask = this.supportedStandardModesMask;
        if (mask == 0 || modeNumber < 0 || modeNumber > 14) {
            return true;
        }
        return (mask & (1 << modeNumber)) != 0;
    }

    private int firstSupportedMode(int[] candidates, int fallback) {
        for (int candidate : candidates) {
            if (isStandardModeSupported(candidate)) {
                return candidate;
            }
        }
        return fallback;
    }

    private int resolveSteadyHighMode() {
        return firstSupportedMode(new int[]{1, 2, 3, 4, 5}, 1);
    }

    private int resolveSteadyLowMode() {
        return firstSupportedMode(new int[]{4, 5, 3, 2, 1}, 4);
    }

    private int resolveFlashMode() {
        return firstSupportedMode(new int[]{7, 6, 8}, 7);
    }

    private int resolveDefaultOnMode() {
        int lastMode = this.lastActiveModeNumber;
        if (lastMode > 0) {
            return lastMode;
        }
        if (this.lightType == BikeLightInfo.LIGHT_TYPE_TAILLIGHT) {
            return resolveFlashMode();
        }
        return resolveSteadyHighMode();
    }

    private int resolveNextCycleMode() {
        List<Integer> modes = new ArrayList<>();
        int mask = this.supportedStandardModesMask;
        if (mask != 0) {
            for (int m = 1; m <= 9; m++) {
                if ((mask & (1 << m)) != 0) {
                    modes.add(m);
                }
            }
        }

        if (modes.isEmpty()) {
            modes.add(1);
            modes.add(4);
            modes.add(6);
            modes.add(7);
        }

        boolean active = this.currentBeamState != BEAM_OFF && this.currentModeNumber != 0;
        if (!active) {
            return modes.get(0);
        }

        int current = this.currentModeNumber;
        for (int m : modes) {
            if (m > current) {
                return m;
            }
        }
        return modes.get(0);
    }

    private void applyBikeLightCommand(BikeLightCommand command) {
        if (command == null || command == BikeLightCommand.UNKNOWN) {
            return;
        }

        int targetBeam;
        int targetMode;

        switch (command) {
            case TOGGLE:
                boolean isCurrentlyOn = this.currentBeamState != BEAM_OFF && this.currentModeNumber != 0;
                if (isCurrentlyOn) {
                    targetBeam = BEAM_OFF;
                    targetMode = 0;
                } else {
                    targetMode = resolveDefaultOnMode();
                    targetBeam = (highLowBeamSupported && targetMode == 1) ? BEAM_HIGH : BEAM_NORMAL;
                }
                break;

            case STEADY_HIGH:
                targetMode = resolveSteadyHighMode();
                targetBeam = (highLowBeamSupported && targetMode == 1) ? BEAM_HIGH : BEAM_NORMAL;
                break;

            case STEADY_LOW:
                targetMode = resolveSteadyLowMode();
                targetBeam = BEAM_NORMAL;
                break;

            case FLASH:
                targetMode = resolveFlashMode();
                targetBeam = BEAM_NORMAL;
                break;

            case CYCLE_MODE:
                targetMode = resolveNextCycleMode();
                targetBeam = (highLowBeamSupported && targetMode == 1) ? BEAM_HIGH : BEAM_NORMAL;
                break;

            case OFF:
                targetBeam = BEAM_OFF;
                targetMode = 0;
                break;

            default:
                return;
        }

        // Optimistically update local state so rapid consecutive presses respond deterministically
        this.currentBeamState = targetBeam;
        this.currentModeNumber = targetMode;
        if (targetBeam != BEAM_OFF && targetMode != 0) {
            this.lastActiveModeNumber = targetMode;
        }

        if (this.reportedLightIndex == 0) {
            lastConnectHandshakeTimestamp = System.currentTimeMillis();
            pendingAcknowledgedMessages.offer(buildConnectCommandPayload());
        }

        pendingAcknowledgedMessages.offer(buildLightSettingsPayload(targetBeam, targetMode));
        deviceConnectionListener.onData(
                deviceId,
                DataType.BIKE_LIGHT,
                new BikeLightInfo(this.lightType, this.radarSupported, targetBeam, targetMode));
        Timber.i("[%s] Queued ANT+ Bike Light command %s (beam=%d, mode=%d)", deviceId, command, targetBeam, targetMode);
    }

    @Override
    public byte[] getAcknowledgedData() {
        return pendingAcknowledgedMessages.poll();
    }

    @Override
    public byte[] getBroadcastData() {
        return null;
    }

    @Override
    public void onRssi(Rssi rssi) {
        deviceConnectionListener.onData(deviceId, DataType.SIGNAL, new SignalInfo(rssi.getRssiValue()));
    }

    @Override
    public void onAcknowledgedData(AcknowledgedDataMessage acknowledgedDataMessage) {
        handleData(acknowledgedDataMessage.getPayload());
    }

    @Override
    public void onBroadcastData(BroadcastDataMessage broadcastDataMessage) {
        handleData(broadcastDataMessage.getPayload());
    }

    @Override
    public Collection<CommandType> getSupportedCommands() {
        return SUPPORTED_COMMANDS;
    }

    @Override
    public void sendCommand(CommandType commandType, Parcelable data) {
        if (commandType == CommandType.BIKE_LIGHT_MODE && data instanceof BikeLightCommand bikeLightCommand) {
            applyBikeLightCommand(bikeLightCommand);
            return;
        }

        throw new RuntimeException("Unsupported command: " + commandType);
    }
}
