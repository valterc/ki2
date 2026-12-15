package com.valterc.ki2.views.preference;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.provider.Settings;
import android.util.AttributeSet;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.ListPreference;

import com.valterc.ki2.R;
import com.valterc.ki2.data.message.AudioAlertMessage;
import com.valterc.ki2.input.InputManager;
import com.valterc.ki2.karoo.extensions.KarooBonusActionDiscovery;
import com.valterc.ki2.services.IKi2Service;
import com.valterc.ki2.services.Ki2Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import timber.log.Timber;

@SuppressWarnings("unused")
public class SwitchListPreference extends ListPreference {

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = IKi2Service.Stub.asInterface(binder);
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
        }
    };

    private IKi2Service service;
    private boolean serviceBound;
    private CharSequence[] baseEntries;
    private CharSequence[] baseEntryValues;

    public SwitchListPreference(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
    }

    public SwitchListPreference(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public SwitchListPreference(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public SwitchListPreference(@NonNull Context context) {
        super(context);
    }

    private void populateDynamicExtensionActions() {
        if (baseEntries == null || baseEntryValues == null) {
            CharSequence[] currentEntries = getEntries();
            CharSequence[] currentValues = getEntryValues();
            if (currentEntries == null || currentValues == null) {
                return;
            }
            baseEntries = Arrays.copyOf(currentEntries, currentEntries.length);
            baseEntryValues = Arrays.copyOf(currentValues, currentValues.length);
        }

        boolean isHoldPreference = false;
        for (CharSequence val : baseEntryValues) {
            if ("hold_short_single_toggle_overlay".contentEquals(val)) {
                isHoldPreference = true;
                break;
            }
        }

        List<KarooBonusActionDiscovery.DiscoveredExtensionAction> discovered =
                KarooBonusActionDiscovery.discoverActions(getContext());

        List<CharSequence> entriesList = new ArrayList<>(Arrays.asList(baseEntries));
        List<CharSequence> valuesList = new ArrayList<>(Arrays.asList(baseEntryValues));

        for (KarooBonusActionDiscovery.DiscoveredExtensionAction action : discovered) {
            String value;
            String label;
            if (isHoldPreference) {
                value = (action.isBroadcastAction()
                        ? InputManager.PREFIX_HOLD_EXT_BROADCAST
                        : InputManager.PREFIX_HOLD_BONUS_ACTION) + action.getPayloadValue();
                label = getContext().getString(R.string.text_param_hold_single_action, action.getEntryLabel());
            } else {
                value = (action.isBroadcastAction()
                        ? InputManager.PREFIX_PRESS_EXT_BROADCAST
                        : InputManager.PREFIX_PRESS_BONUS_ACTION) + action.getPayloadValue();
                label = action.getEntryLabel();
            }
            entriesList.add(label);
            valuesList.add(value);
        }

        String savedValue = getValue();
        if (savedValue != null && !valuesList.contains(savedValue) && isDynamicExtensionValue(savedValue)) {
            entriesList.add(formatMissingExtensionLabel(savedValue));
            valuesList.add(savedValue);
        }

        setEntries(entriesList.toArray(new CharSequence[0]));
        setEntryValues(valuesList.toArray(new CharSequence[0]));
    }

    private static boolean isDynamicExtensionValue(@NonNull String value) {
        return value.startsWith(InputManager.PREFIX_PRESS_BONUS_ACTION)
                || value.startsWith(InputManager.PREFIX_HOLD_BONUS_ACTION)
                || value.startsWith(InputManager.PREFIX_PRESS_EXT_BROADCAST)
                || value.startsWith(InputManager.PREFIX_HOLD_EXT_BROADCAST);
    }

    @NonNull
    private String formatMissingExtensionLabel(@NonNull String value) {
        int colon = value.lastIndexOf(':');
        String suffix = (colon >= 0 && colon < value.length() - 1) ? value.substring(colon + 1) : value;
        return getContext().getString(R.string.text_param_extension_action_unavailable, suffix);
    }

    @Override
    public void setValue(String value) {
        super.setValue(value);

        if (value != null && (value.equals("press_toggle_rain_lock")
                || value.equals("press_enable_rain_lock")
                || value.equals("hold_short_single_toggle_rain_lock")
                || value.equals("hold_short_single_enable_rain_lock"))) {
            if (!Settings.canDrawOverlays(getContext())) {
                Toast.makeText(getContext(), getContext().getText(R.string.text_overlay_permission), Toast.LENGTH_LONG).show();
                Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(intent);
            }
        }

        try {
            if (service != null && value != null) {
                switch (value) {
                    case "press_single_beep":
                    case "hold_short_single_single_beep":
                    case "hold_continuous_single_beep":
                        service.sendMessage(new AudioAlertMessage("custom_single_beep", false));
                        break;
                    case "press_double_beep":
                    case "hold_short_single_double_beep":
                        service.sendMessage(new AudioAlertMessage("custom_double_beep", false));
                        break;
                    case "press_bell_old":
                    case "hold_short_single_bell_old":
                    case "hold_continuous_bell_old":
                        service.sendMessage(new AudioAlertMessage("karoo_bell_old", false));
                        break;
                    case "press_bell_new" :
                    case "hold_short_single_bell_new":
                    case "hold_continuous_bell_new":
                        service.sendMessage(new AudioAlertMessage("karoo_bell_new", false));
                        break;
                }
            }
        } catch (Exception e) {
            Timber.w(e, "Unable to send message");
        }
    }

    @Override
    public void onAttached() {
        super.onAttached();
        populateDynamicExtensionActions();
        serviceBound = getContext().bindService(Ki2Service.getIntent(), serviceConnection, Context.BIND_AUTO_CREATE);
    }

    @Override
    public void onDetached() {
        super.onDetached();

        if (serviceBound) {
            serviceBound = false;
            try {
                getContext().unbindService(serviceConnection);
            } catch (Exception e) {
                // ignore
            }
        }
    }
}