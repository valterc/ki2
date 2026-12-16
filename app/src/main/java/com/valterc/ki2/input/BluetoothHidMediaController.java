package com.valterc.ki2.input;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.core.content.ContextCompat;

import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import timber.log.Timber;

@RequiresApi(Build.VERSION_CODES.P)
public class BluetoothHidMediaController {

    public static final byte KEY_PLAY_PAUSE = (byte) 0x01;
    public static final byte KEY_NEXT_TRACK = (byte) 0x02;
    public static final byte KEY_PREVIOUS_TRACK = (byte) 0x04;
    public static final byte KEY_VOLUME_UP = (byte) 0x08;
    public static final byte KEY_VOLUME_DOWN = (byte) 0x10;

    private static final byte REPORT_ID = 1;
    private static final long KEY_RELEASE_DELAY_MS = 35L;

    private static final byte[] HID_CONSUMER_DESCRIPTOR = new byte[]{
            (byte) 0x05, (byte) 0x0C,       // Usage Page (Consumer)
            (byte) 0x09, (byte) 0x01,       // Usage (Consumer Control)
            (byte) 0xA1, (byte) 0x01,       // Collection (Application)
            (byte) 0x85, REPORT_ID,         //   Report ID (1)
            (byte) 0x15, (byte) 0x00,       //   Logical Minimum (0)
            (byte) 0x25, (byte) 0x01,       //   Logical Maximum (1)
            (byte) 0x75, (byte) 0x01,       //   Report Size (1)
            (byte) 0x95, (byte) 0x05,       //   Report Count (5)
            (byte) 0x09, (byte) 0xCD,       //   Usage (Play/Pause)
            (byte) 0x09, (byte) 0xB5,       //   Usage (Scan Next Track)
            (byte) 0x09, (byte) 0xB6,       //   Usage (Scan Previous Track)
            (byte) 0x09, (byte) 0xE9,       //   Usage (Volume Increment)
            (byte) 0x09, (byte) 0xEA,       //   Usage (Volume Decrement)
            (byte) 0x81, (byte) 0x02,       //   Input (Data, Variable, Absolute)
            (byte) 0x75, (byte) 0x03,       //   Report Size (3)
            (byte) 0x95, (byte) 0x01,       //   Report Count (1)
            (byte) 0x81, (byte) 0x03,       //   Input (Constant, Variable, Absolute)
            (byte) 0xC0                     // End Collection
    };

    private final Context context;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService callbackExecutor = Executors.newSingleThreadExecutor();

    private volatile boolean started;
    private volatile boolean appRegistered;
    private volatile boolean keyPressActive;
    @Nullable
    private volatile BluetoothHidDevice hidDevice;
    @Nullable
    private volatile BluetoothDevice connectedHost;

    private final Runnable releaseKeyRunnable = this::releaseActiveKey;

    private final BluetoothHidDevice.Callback hidCallback = new BluetoothHidDevice.Callback() {
        @Override
        @SuppressLint("MissingPermission")
        public void onAppStatusChanged(BluetoothDevice pluggedDevice, boolean registered) {
            appRegistered = registered;
            Timber.i("Bluetooth HID media remote registered: %s", registered);

            if (!registered || !started) {
                connectedHost = null;
                return;
            }

            BluetoothHidDevice deviceProxy = hidDevice;
            if (deviceProxy == null || !hasBluetoothConnectPermission(context)) {
                return;
            }

            if (pluggedDevice != null && isPhoneCandidate(pluggedDevice)) {
                deviceProxy.connect(pluggedDevice);
            } else {
                connectToBondedPhoneIfNeeded();
            }
        }

        @Override
        public void onConnectionStateChanged(BluetoothDevice device, int state) {
            if (state == BluetoothProfile.STATE_CONNECTED) {
                connectedHost = device;
                Timber.i("Bluetooth HID media remote connected to phone");
            } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                if (device != null && device.equals(connectedHost)) {
                    connectedHost = null;
                }
                Timber.i("Bluetooth HID media remote disconnected");
            }
        }
    };

    private final BluetoothProfile.ServiceListener profileListener = new BluetoothProfile.ServiceListener() {
        @Override
        @SuppressLint("MissingPermission")
        public void onServiceConnected(int profile, BluetoothProfile proxy) {
            if (profile != BluetoothProfile.HID_DEVICE || !(proxy instanceof BluetoothHidDevice hidProxy)) {
                return;
            }

            if (!started || !hasBluetoothConnectPermission(context)) {
                BluetoothAdapter adapter = getBluetoothAdapter();
                if (adapter != null) {
                    adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy);
                }
                return;
            }

            hidDevice = hidProxy;
            BluetoothHidDeviceAppSdpSettings sdpSettings = new BluetoothHidDeviceAppSdpSettings(
                    "Ki2 Di2 Media Remote",
                    "Shimano Di2 Media Control",
                    "Ki2",
                    BluetoothHidDevice.SUBCLASS1_COMBO,
                    HID_CONSUMER_DESCRIPTOR
            );

            try {
                hidProxy.registerApp(sdpSettings, null, null, callbackExecutor, hidCallback);
            } catch (Exception e) {
                Timber.w(e, "Unable to register Bluetooth HID media app");
            }
        }

        @Override
        public void onServiceDisconnected(int profile) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hidDevice = null;
                appRegistered = false;
                connectedHost = null;
            }
        }
    };

    public BluetoothHidMediaController(@NonNull Context context) {
        this.context = context.getApplicationContext();
    }

    public static boolean hasBluetoothConnectPermission(@NonNull Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    public synchronized void start() {
        if (started) {
            connectToBondedPhoneIfNeeded();
            return;
        }

        if (!hasBluetoothConnectPermission(context)) {
            Timber.w("Bluetooth connect permission not granted for HID media remote");
            return;
        }

        BluetoothAdapter adapter = getBluetoothAdapter();
        if (adapter == null) {
            return;
        }

        started = true;
        try {
            adapter.getProfileProxy(context, profileListener, BluetoothProfile.HID_DEVICE);
        } catch (Exception e) {
            started = false;
            Timber.w(e, "Unable to acquire Bluetooth HID profile proxy");
        }
    }

    @SuppressLint("MissingPermission")
    public synchronized void stop() {
        started = false;
        keyPressActive = false;
        mainHandler.removeCallbacksAndMessages(null);

        BluetoothHidDevice proxy = hidDevice;
        hidDevice = null;
        connectedHost = null;

        if (proxy != null) {
            try {
                if (appRegistered && hasBluetoothConnectPermission(context)) {
                    proxy.unregisterApp();
                }
            } catch (Exception e) {
                Timber.w(e, "Error unregistering Bluetooth HID media app");
            }

            BluetoothAdapter adapter = getBluetoothAdapter();
            if (adapter != null) {
                adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy);
            }
        }

        appRegistered = false;
    }

    public void dispose() {
        stop();
        callbackExecutor.shutdownNow();
    }

    @SuppressLint("MissingPermission")
    public boolean sendConsumerKey(byte keyMask) {
        if (!started || !hasBluetoothConnectPermission(context)) {
            return false;
        }

        BluetoothHidDevice proxy = hidDevice;
        BluetoothDevice host = connectedHost;
        if (proxy == null || !appRegistered) {
            return false;
        }

        if (host == null) {
            connectToBondedPhoneIfNeeded();
            return false;
        }

        try {
            mainHandler.removeCallbacks(releaseKeyRunnable);
            if (keyPressActive) {
                keyPressActive = false;
                proxy.sendReport(host, REPORT_ID, new byte[]{0});
            }

            boolean pressed = proxy.sendReport(host, REPORT_ID, new byte[]{keyMask});
            if (pressed) {
                keyPressActive = true;
                mainHandler.postDelayed(releaseKeyRunnable, KEY_RELEASE_DELAY_MS);
                return true;
            }
        } catch (Exception e) {
            Timber.w(e, "Unable to send Bluetooth HID media key");
        }

        return false;
    }

    @SuppressLint("MissingPermission")
    private void releaseActiveKey() {
        keyPressActive = false;
        BluetoothHidDevice activeProxy = hidDevice;
        BluetoothDevice activeHost = connectedHost;
        if (activeProxy != null && activeHost != null && hasBluetoothConnectPermission(context)) {
            try {
                activeProxy.sendReport(activeHost, REPORT_ID, new byte[]{0});
            } catch (Exception e) {
                Timber.w(e, "Unable to send HID key release");
            }
        }
    }

    @SuppressLint("MissingPermission")
    private void connectToBondedPhoneIfNeeded() {
        if (!started || !appRegistered || connectedHost != null || !hasBluetoothConnectPermission(context)) {
            return;
        }

        BluetoothHidDevice proxy = hidDevice;
        BluetoothAdapter adapter = getBluetoothAdapter();
        if (proxy == null || adapter == null || !adapter.isEnabled()) {
            return;
        }

        Set<BluetoothDevice> bondedDevices = adapter.getBondedDevices();
        if (bondedDevices == null || bondedDevices.isEmpty()) {
            return;
        }

        BluetoothDevice fallbackCandidate = null;
        for (BluetoothDevice device : bondedDevices) {
            BluetoothClass btClass = device.getBluetoothClass();
            int majorClass = btClass != null ? btClass.getMajorDeviceClass() : BluetoothClass.Device.Major.UNCATEGORIZED;
            if (majorClass == BluetoothClass.Device.Major.PHONE) {
                proxy.connect(device);
                return;
            }
            if (fallbackCandidate == null && isPhoneCandidate(device)) {
                fallbackCandidate = device;
            }
        }

        if (fallbackCandidate != null) {
            proxy.connect(fallbackCandidate);
        }
    }

    @SuppressLint("MissingPermission")
    private static boolean isPhoneCandidate(@NonNull BluetoothDevice device) {
        BluetoothClass btClass = device.getBluetoothClass();
        if (btClass == null) {
            return true;
        }
        int major = btClass.getMajorDeviceClass();
        return major == BluetoothClass.Device.Major.PHONE
                || major == BluetoothClass.Device.Major.COMPUTER
                || major == BluetoothClass.Device.Major.UNCATEGORIZED;
    }

    @Nullable
    private BluetoothAdapter getBluetoothAdapter() {
        BluetoothManager manager = context.getSystemService(BluetoothManager.class);
        return manager != null ? manager.getAdapter() : null;
    }
}
