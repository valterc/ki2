package com.valterc.ki2.fragments.settings;

import android.Manifest;
import android.content.res.Resources;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreference;
import androidx.recyclerview.widget.RecyclerView;

import com.valterc.ki2.R;
import com.valterc.ki2.input.BluetoothHidMediaController;

public class SwitchesSettingsFragment extends PreferenceFragmentCompat {

    private SwitchPreference preferenceBluetoothMediaRemote;

    private final ActivityResultLauncher<String> bluetoothPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (Boolean.TRUE.equals(granted)) {
                    if (preferenceBluetoothMediaRemote != null) {
                        preferenceBluetoothMediaRemote.setChecked(true);
                    }
                } else if (getContext() != null) {
                    Toast.makeText(getContext(), R.string.text_bluetooth_permission, Toast.LENGTH_LONG).show();
                }
            });

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.preferences_switches, rootKey);

        preferenceBluetoothMediaRemote = findPreference(getString(R.string.preference_switch_bluetooth_media_remote));
        if (preferenceBluetoothMediaRemote != null) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                preferenceBluetoothMediaRemote.setVisible(false);
            } else {
                if (!BluetoothHidMediaController.hasBluetoothConnectPermission(requireContext())) {
                    preferenceBluetoothMediaRemote.setChecked(false);
                }

                preferenceBluetoothMediaRemote.setOnPreferenceChangeListener((preference, newValue) -> {
                    if (Boolean.TRUE.equals(newValue)
                            && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                            && !BluetoothHidMediaController.hasBluetoothConnectPermission(requireContext())) {
                        bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT);
                        return false;
                    }
                    return true;
                });
            }
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        final RecyclerView recyclerView = getListView();
        final Resources resources = getResources();
        float paddingBottom = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 80, resources.getDisplayMetrics());
        recyclerView.setClipToPadding(false);
        recyclerView.setPadding(0, 0, 0, (int) paddingBottom);
    }

}
