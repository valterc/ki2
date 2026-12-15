package com.valterc.ki2.input;

import android.media.AudioManager;
import android.os.Build;
import android.os.SystemClock;
import android.view.KeyEvent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.valterc.ki2.karoo.Ki2ExtensionContext;

import io.hammerhead.karooext.models.ReleaseBluetooth;
import io.hammerhead.karooext.models.RequestBluetooth;
import timber.log.Timber;

public class MediaControlHandler {

    private static final String BLUETOOTH_RESOURCE_ID = "ki2-media-hid";

    private final Ki2ExtensionContext extensionContext;
    @Nullable
    private final BluetoothHidMediaController hidController;

    private boolean systemConnected;
    private boolean bluetoothRemoteEnabled;
    private boolean bluetoothRequested;

    public MediaControlHandler(@NonNull Ki2ExtensionContext extensionContext) {
        this.extensionContext = extensionContext;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            this.hidController = new BluetoothHidMediaController(extensionContext.getContext());
        } else {
            this.hidController = null;
        }
    }

    public void setSystemConnected(boolean connected) {
        this.systemConnected = connected;
        syncBluetoothHidState();
    }

    public void setBluetoothRemoteEnabled(boolean enabled) {
        this.bluetoothRemoteEnabled = enabled;
        syncBluetoothHidState();
    }

    public void playPause() {
        if (sendViaBluetoothHid(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? BluetoothHidMediaController.KEY_PLAY_PAUSE : 0)) {
            return;
        }
        dispatchLocalMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
    }

    public void nextTrack() {
        if (sendViaBluetoothHid(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? BluetoothHidMediaController.KEY_NEXT_TRACK : 0)) {
            return;
        }
        dispatchLocalMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT);
    }

    public void previousTrack() {
        if (sendViaBluetoothHid(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? BluetoothHidMediaController.KEY_PREVIOUS_TRACK : 0)) {
            return;
        }
        dispatchLocalMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS);
    }

    public void volumeUp() {
        if (sendViaBluetoothHid(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? BluetoothHidMediaController.KEY_VOLUME_UP : 0)) {
            return;
        }
        adjustLocalMusicVolume(AudioManager.ADJUST_RAISE);
    }

    public void volumeDown() {
        if (sendViaBluetoothHid(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? BluetoothHidMediaController.KEY_VOLUME_DOWN : 0)) {
            return;
        }
        adjustLocalMusicVolume(AudioManager.ADJUST_LOWER);
    }

    public void dispose() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && hidController != null) {
            hidController.dispose();
        }
        releaseHostBluetoothIfNeeded();
        systemConnected = false;
    }

    private boolean sendViaBluetoothHid(byte keyMask) {
        if (!bluetoothRemoteEnabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.P || hidController == null) {
            return false;
        }
        return hidController.sendConsumerKey(keyMask);
    }

    private void dispatchLocalMediaKey(int keyCode) {
        AudioManager audioManager = extensionContext.getContext().getSystemService(AudioManager.class);
        if (audioManager == null) {
            return;
        }

        try {
            long now = SystemClock.uptimeMillis();
            audioManager.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
            audioManager.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0));
        } catch (Exception e) {
            Timber.w(e, "Unable to dispatch local media key %d", keyCode);
        }
    }

    private void adjustLocalMusicVolume(int direction) {
        AudioManager audioManager = extensionContext.getContext().getSystemService(AudioManager.class);
        if (audioManager == null) {
            return;
        }

        try {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI);
        } catch (Exception e) {
            Timber.w(e, "Unable to adjust local music volume");
        }
    }

    private void syncBluetoothHidState() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || hidController == null) {
            return;
        }

        if (systemConnected && bluetoothRemoteEnabled) {
            if (!bluetoothRequested) {
                extensionContext.getKarooSystem().dispatch(new RequestBluetooth(BLUETOOTH_RESOURCE_ID));
                bluetoothRequested = true;
            }
            hidController.start();
        } else {
            hidController.stop();
            releaseHostBluetoothIfNeeded();
        }
    }

    private void releaseHostBluetoothIfNeeded() {
        if (bluetoothRequested && systemConnected) {
            extensionContext.getKarooSystem().dispatch(new ReleaseBluetooth(BLUETOOTH_RESOURCE_ID));
        }
        bluetoothRequested = false;
    }
}
