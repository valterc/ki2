package com.valterc.ki2.fragments.devices.details;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.TextViewCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.switchmaterial.SwitchMaterial;
import com.valterc.ki2.R;
import com.valterc.ki2.activities.devices.gearing.DeviceGearingActivity;
import com.valterc.ki2.data.device.DeviceId;
import com.valterc.ki2.data.device.DeviceType;
import com.valterc.ki2.data.input.KarooKey;
import com.valterc.ki2.data.lights.BikeLightCommand;
import com.valterc.ki2.data.lights.BikeLightInfo;
import com.valterc.ki2.data.preferences.device.DevicePreferences;
import com.valterc.ki2.data.shifting.FrontTeethPattern;
import com.valterc.ki2.data.shifting.RearTeethPattern;
import com.valterc.ki2.data.shifting.ShiftingInfo;
import com.valterc.ki2.data.switches.SwitchChannel;
import com.valterc.ki2.data.switches.WirelessSwitchBatteryLevel;
import com.valterc.ki2.data.switches.WirelessSwitchInfo;
import com.valterc.ki2.data.switches.WirelessSwitchName;
import com.valterc.ki2.data.switches.WirelessSwitchesInfo;
import com.valterc.ki2.fragments.IKarooKeyListener;
import com.valterc.ki2.services.Ki2Service;
import com.valterc.ki2.views.DrivetrainView;

import timber.log.Timber;

public class DeviceDetailsFragment extends Fragment implements IKarooKeyListener {

    private static final int ENABLE_REMOVE_BUTTON_DELAY_MS = 1000;
    private static final int SWITCH_AUTO_CLEAR_DELAY_MS = 1000;

    private final Handler handler = new Handler();
    private boolean serviceBound;
    private DeviceDetailsViewModel viewModel;
    private long timestampSwitchCH1;
    private long timestampSwitchCH2;
    private long timestampSwitchCH3;
    private long timestampSwitchCH4;

    public static DeviceDetailsFragment newInstance(DeviceId deviceId) {
        DeviceDetailsFragment deviceDetailsFragment = new DeviceDetailsFragment();

        Bundle bundle = new Bundle();
        bundle.putParcelable(DeviceId.class.getSimpleName(), deviceId);
        deviceDetailsFragment.setArguments(bundle);

        return deviceDetailsFragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        DeviceId deviceId = requireArguments().getParcelable(DeviceId.class.getSimpleName());

        if (deviceId == null) {
            throw new IllegalStateException(DeviceId.class.getSimpleName() + " not present in fragment arguments");
        }

        viewModel = new ViewModelProvider(this).get(DeviceDetailsViewModel.class);
        viewModel.setDeviceId(deviceId);
    }

    @Override
    public void onResume() {
        super.onResume();
        serviceBound = requireContext().bindService(Ki2Service.getIntent(), viewModel.getServiceConnection(), Context.BIND_AUTO_CREATE);
        if (!serviceBound) {
            Toast.makeText(getContext(), R.string.text_unable_to_communicate_with_service, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onStop() {
        super.onStop();
        if (serviceBound) {
            viewModel.stopDataFlow();
            requireContext().unbindService(viewModel.getServiceConnection());
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_device_details, container, false);
    }

    @SuppressLint("SetTextI18n")
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        ImageView imageViewIcon = view.findViewById(R.id.imageview_device_details_icon);
        switch (viewModel.getDeviceId().getDeviceType()) {
            case SHIMANO_SHIFTING:
                imageViewIcon.setImageResource(R.drawable.ic_di2);
                break;

            case SHIMANO_EBIKE:
                imageViewIcon.setImageResource(R.drawable.ic_steps);
                break;

            case ANT_BIKE_LIGHT:
                imageViewIcon.setImageResource(R.drawable.ic_light);
                break;

            case MOCK_SHIFTING:
                imageViewIcon.setImageResource(R.drawable.ic_mock);
                break;

            case UNKNOWN:
            default:
                imageViewIcon.setImageResource(R.drawable.ic_memory);
                break;
        }

        TextView textViewName = view.findViewById(R.id.textview_device_details_name);
        textViewName.setText(viewModel.getDevicePreferences(requireContext()).getName());

        TextView textViewConnectionStatus = view.findViewById(R.id.textview_device_details_connection_status);
        textViewConnectionStatus.setText(R.string.text_connecting);

        Button buttonReconnect = view.findViewById(R.id.button_device_details_reconnect);
        buttonReconnect.setOnClickListener(v -> {
            try {
                viewModel.reconnect();
                buttonReconnect.setEnabled(false);
                textViewConnectionStatus.setText(R.string.text_connecting);
                textViewConnectionStatus.setTextColor(requireContext().getColor(R.color.ki2_text_secondary));
            } catch (Exception e) {
                Timber.e(e, "Unable to reconnect");
                Toast.makeText(requireContext(), R.string.text_unable_to_connect, Toast.LENGTH_SHORT).show();
            }
        });

        TextView textViewSignal = view.findViewById(R.id.textview_device_details_signal);

        LinearLayout linearLayoutData = view.findViewById(R.id.linearlayout_device_details_data);

        LinearLayout linearLayoutWaitingForDataBattery = view.findViewById(R.id.linearlayout_device_details_waiting_data_battery);
        TextView textViewBattery = view.findViewById(R.id.textview_device_details_battery);
        LinearLayout linearLayoutWirelessSwitchBatteries = view.findViewById(R.id.linearlayout_device_details_wireless_switch_batteries);

        LinearLayout linearLayoutWaitingForDataManufacturer = view.findViewById(R.id.linearlayout_device_details_waiting_data_manufacturer);
        TextView textViewManufacturer = view.findViewById(R.id.textview_device_details_manufacturer_name);
        TextView textViewSerialNumber = view.findViewById(R.id.textview_device_details_serial_number);
        TextView textViewModel = view.findViewById(R.id.textview_device_details_model);
        TextView textViewSoftwareVersion = view.findViewById(R.id.textview_device_details_software_version);
        TextView textViewHardwareVersion = view.findViewById(R.id.textview_device_details_hardware_version);

        LinearLayout linearLayoutWaitingForDataShifting = view.findViewById(R.id.linearlayout_device_details_waiting_data_shifting);
        DrivetrainView drivetrainViewGears = view.findViewById(R.id.drivetrainview_device_details_gears);
        TextView textViewRearGear = view.findViewById(R.id.textview_device_details_rear_gear);
        TextView textViewFrontGear = view.findViewById(R.id.textview_device_details_front_gear);
        TextView textViewShiftingMode = view.findViewById(R.id.textview_device_details_shifting_mode);
        Button buttonChangeShiftingMode = view.findViewById(R.id.button_device_details_change_shifting_mode);
        buttonChangeShiftingMode.setOnClickListener(v -> {
            try {
                viewModel.changeShiftingMode();
            } catch (Exception e) {
                Timber.e(e, "Unable to change shifting mode");
                Toast.makeText(requireContext(), R.string.text_unable_to_change_shifting_mode, Toast.LENGTH_SHORT).show();
            }
        });

        TextView textViewSwitchCH1 = view.findViewById(R.id.textview_device_details_switch_ch1);
        TextView textViewSwitchCH2 = view.findViewById(R.id.textview_device_details_switch_ch2);
        TextView textViewSwitchCH3 = view.findViewById(R.id.textview_device_details_switch_ch3);
        TextView textViewSwitchCH4 = view.findViewById(R.id.textview_device_details_switch_ch4);

        Button buttonRemove = view.findViewById(R.id.button_device_details_remove);
        buttonRemove.setOnClickListener(v -> new AlertDialog.Builder(requireContext(), R.style.AlertDialogStyle)
                .setTitle(R.string.text_remove)
                .setMessage(getString(R.string.text_param_question_remove, viewModel.getDevicePreferences(requireContext()).getName()))
                .setIcon(R.drawable.ic_delete)
                .setPositiveButton(R.string.text_yes, (dialog, whichButton) ->
                {
                    try {
                        viewModel.remove();
                        requireActivity().finish();
                    } catch (Exception e) {
                        Timber.e(e, "Unable to remove");
                        Toast.makeText(getContext(), R.string.text_unable_to_remove, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(android.R.string.no, null).show());
        handler.postDelayed(() -> buttonRemove.setEnabled(true), ENABLE_REMOVE_BUTTON_DELAY_MS);

        Button buttonRename = view.findViewById(R.id.button_device_details_rename);
        buttonRename.setOnClickListener(v -> {
            View dialogView = getLayoutInflater().inflate(R.layout.dialog_device_rename, null);
            final EditText editText = dialogView.findViewById(R.id.edittext_dialog_device_name);
            editText.setText(viewModel.getDevicePreferences(requireContext()).getName());
            editText.setSelection(editText.getText().length());

            new AlertDialog.Builder(requireContext(), R.style.AlertDialogStyle)
                    .setTitle(R.string.text_rename)
                    .setIcon(R.drawable.ic_edit)
                    .setView(dialogView)
                    .setNegativeButton(R.string.text_cancel, null)
                    .setPositiveButton(R.string.text_ok, (dialog, whichButton) -> {
                        String newName = editText.getText().toString();
                        viewModel.getDevicePreferences(requireContext()).setName(newName);
                        textViewName.setText(viewModel.getDevicePreferences(requireContext()).getName());
                    }).show();
        });

        DevicePreferences devicePreferences = viewModel.getDevicePreferences(requireContext());

        SwitchMaterial checkBoxEnabled = view.findViewById(R.id.checkbox_device_details_enabled);
        checkBoxEnabled.setChecked(devicePreferences.isEnabled());
        checkBoxEnabled.setOnCheckedChangeListener((checkBox, isChecked) -> {
            if (isChecked) {
                viewModel.getDevicePreferences(requireContext()).setEnabled(true);
            } else {
                new AlertDialog.Builder(requireContext(), R.style.AlertDialogStyle)
                        .setTitle(R.string.text_question_device_disable)
                        .setMessage(getString(R.string.text_device_disable))
                        .setPositiveButton(R.string.text_disable, (dialog, whichButton) ->
                        {
                            viewModel.getDevicePreferences(requireContext()).setEnabled(false);

                            textViewConnectionStatus.setText(R.string.text_disabled);
                            textViewConnectionStatus.setTextColor(requireContext().getColor(R.color.ki2_disconnected));
                            textViewSignal.setText(R.string.text_na);
                            buttonReconnect.setEnabled(false);
                            linearLayoutData.setVisibility(View.GONE);
                        })
                        .setNegativeButton(R.string.text_cancel, (dialog, whichButton) ->
                                checkBox.setChecked(true))
                        .setOnCancelListener(dialog -> checkBox.setChecked(true)).show();
            }
        });

        SwitchMaterial checkBoxSwitchEventsOnly = view.findViewById(R.id.checkbox_device_details_switch_only);
        checkBoxSwitchEventsOnly.setChecked(devicePreferences.isSwitchEventsOnly());
        checkBoxSwitchEventsOnly.setOnCheckedChangeListener((checkBox, isChecked) -> {
            if (!isChecked) {
                viewModel.getDevicePreferences(requireContext()).setSwitchEventsOnly(false);
            } else {
                new AlertDialog.Builder(requireContext(), R.style.AlertDialogStyle)
                        .setTitle(R.string.text_switches_only)
                        .setMessage(getString(R.string.text_device_switches_only))
                        .setPositiveButton(android.R.string.ok, (dialog, whichButton) ->
                                viewModel.getDevicePreferences(requireContext()).setSwitchEventsOnly(true))
                        .setNegativeButton(R.string.text_cancel, (dialog, whichButton) ->
                                checkBox.setChecked(false))
                        .setOnCancelListener(dialog -> checkBox.setChecked(false)).show();
            }
        });

        View viewGearing = view.findViewById(R.id.constrainglayout_device_details_gearing);
        viewGearing.setOnClickListener(v -> startActivity(new Intent(requireContext(), DeviceGearingActivity.class)
                .putExtra(DeviceId.class.getSimpleName(), viewModel.getDeviceId())));

        TextView textViewGearing = view.findViewById(R.id.textview_device_details_gearing);
        setGearingText(textViewGearing, devicePreferences, null);

        boolean isBikeLight = viewModel.getDeviceId().getDeviceType() == DeviceType.ANT_BIKE_LIGHT;
        if (isBikeLight) {
            view.findViewById(R.id.linearlayout_device_details_settings_section).setVisibility(View.GONE);
            view.findViewById(R.id.divider_device_details_shifting).setVisibility(View.GONE);
            view.findViewById(R.id.constraintlayout_device_details_shifting).setVisibility(View.GONE);
            view.findViewById(R.id.linearlayout_device_details_dfly_section).setVisibility(View.GONE);
            view.findViewById(R.id.linearlayout_device_details_bike_light_section).setVisibility(View.VISIBLE);

            TextView textViewBatteryLabel = view.findViewById(R.id.textview_device_details_battery_label);
            textViewBatteryLabel.setText(R.string.text_battery);

            setupBikeLightControls(view);
        }

        if (!devicePreferences.isEnabled()) {
            textViewConnectionStatus.setText(R.string.text_disabled);
            textViewConnectionStatus.setTextColor(requireContext().getColor(R.color.ki2_disconnected));
            textViewSignal.setText(R.string.text_na);
            buttonReconnect.setEnabled(false);
            linearLayoutData.setVisibility(View.GONE);
        }

        viewModel.getService().observe(getViewLifecycleOwner(), service -> {
            if (service == null) {
                textViewConnectionStatus.setText(R.string.text_failed);
                Toast.makeText(requireContext(), R.string.text_unable_to_communicate_with_service, Toast.LENGTH_SHORT).show();
            } else {
                try {
                    viewModel.startDataFlow();
                } catch (Exception e) {
                    Timber.e(e, "Unable to start data flow");
                    textViewConnectionStatus.setText(R.string.text_failed);
                    Toast.makeText(requireContext(), R.string.text_unable_to_communicate_with_service, Toast.LENGTH_SHORT).show();
                }
            }
        });

        viewModel.getConnectionStatus().observe(getViewLifecycleOwner(), connectionStatus -> {
            switch (connectionStatus) {

                case INVALID:
                    textViewConnectionStatus.setText(R.string.text_failed);
                    textViewConnectionStatus.setTextColor(requireContext().getColor(R.color.ki2_battery_critical));
                    break;

                case NEW:
                case CONNECTING:
                    buttonReconnect.setEnabled(false);
                    textViewConnectionStatus.setText(R.string.text_connecting);
                    textViewConnectionStatus.setTextColor(requireContext().getColor(R.color.ki2_text_secondary));
                    textViewSignal.setText(R.string.text_na);
                    break;

                case ESTABLISHED:
                    buttonReconnect.setEnabled(false);
                    textViewConnectionStatus.setText(R.string.text_connected);
                    textViewConnectionStatus.setTextColor(requireContext().getColor(R.color.ki2_connected));
                    linearLayoutData.setVisibility(View.VISIBLE);
                    break;

                case CLOSED:
                    if (viewModel.getDevicePreferences(requireContext()).isEnabled()) {
                        textViewConnectionStatus.setText(R.string.text_not_found);
                        textViewConnectionStatus.setTextColor(requireContext().getColor(R.color.ki2_battery_critical));
                        textViewSignal.setText(R.string.text_na);
                        buttonReconnect.setEnabled(true);
                    } else {
                        textViewConnectionStatus.setText(R.string.text_disabled);
                        textViewConnectionStatus.setTextColor(requireContext().getColor(R.color.ki2_disconnected));
                        textViewSignal.setText(R.string.text_na);
                        buttonReconnect.setEnabled(false);
                        linearLayoutData.setVisibility(View.GONE);
                    }
                    break;

            }
        });

        viewModel.getSignalInfo().observe(getViewLifecycleOwner(), signalInfo -> textViewSignal.setText(getString(R.string.text_param_dbm, signalInfo.getValue())));

        viewModel.getBatteryInfo().observe(getViewLifecycleOwner(), batteryInfo -> {
            int batteryValue = batteryInfo.getValue();
            textViewBattery.setText(getString(R.string.text_param_percentage, batteryValue));

            setBatteryPercentageIcon(textViewBattery, batteryValue);
            linearLayoutWaitingForDataBattery.setVisibility(View.GONE);
        });

        Transformations.distinctUntilChanged(viewModel.getWirelessSwitchesInfo()).observe(getViewLifecycleOwner(), wirelessSwitchesInfo ->
                setWirelessSwitchBatteries(linearLayoutWirelessSwitchBatteries, wirelessSwitchesInfo));

        viewModel.getManufacturerInfo().observe(getViewLifecycleOwner(), manufacturerInfo -> {
            textViewManufacturer.setText(manufacturerInfo.getManufacturer().getName());
            textViewSerialNumber.setText(manufacturerInfo.getSerialNumber());
            textViewModel.setText(manufacturerInfo.getModelNumber());
            textViewSoftwareVersion.setText(manufacturerInfo.getSoftwareVersion());
            textViewHardwareVersion.setText(manufacturerInfo.getHardwareVersion());
            linearLayoutWaitingForDataManufacturer.setVisibility(View.GONE);
        });

        viewModel.getShiftingInfo().observe(getViewLifecycleOwner(), shiftingInfo -> {
            drivetrainViewGears.setRearGearMax(shiftingInfo.getRearGearMax());
            drivetrainViewGears.setFrontGearMax(shiftingInfo.getFrontGearMax());
            drivetrainViewGears.setRearGear(shiftingInfo.getRearGear());
            drivetrainViewGears.setFrontGear(shiftingInfo.getFrontGear());

            textViewRearGear.setText(shiftingInfo.getRearGear() + "/" + shiftingInfo.getRearGearMax());
            textViewFrontGear.setText(shiftingInfo.getFrontGear() + "/" + shiftingInfo.getFrontGearMax());
            textViewShiftingMode.setText(shiftingInfo.getShiftingMode().getMode());
            linearLayoutWaitingForDataShifting.setVisibility(View.GONE);

            setGearingText(textViewGearing, viewModel.getDevicePreferences(requireContext()), shiftingInfo);
        });

        viewModel.getSwitchEvent().observe(getViewLifecycleOwner(), switchEvent -> {
            TextView textViewSwitch;

            if (switchEvent.getChannel() == SwitchChannel.D_FLY_CH1) {
                textViewSwitch = textViewSwitchCH1;
                timestampSwitchCH1 = System.currentTimeMillis();
            } else if (switchEvent.getChannel() == SwitchChannel.D_FLY_CH2) {
                textViewSwitch = textViewSwitchCH2;
                timestampSwitchCH2 = System.currentTimeMillis();
            } else if (switchEvent.getChannel() == SwitchChannel.D_FLY_CH3) {
                textViewSwitch = textViewSwitchCH3;
                timestampSwitchCH3 = System.currentTimeMillis();
            } else if (switchEvent.getChannel() == SwitchChannel.D_FLY_CH4) {
                textViewSwitch = textViewSwitchCH4;
                timestampSwitchCH4 = System.currentTimeMillis();
            } else {
                return;
            }

            boolean autoClear = false;

            switch (switchEvent.getCommand()) {
                case LONG_PRESS_UP:
                case NO_SWITCH:
                    textViewSwitch.setText(R.string.dash);
                    break;

                case SINGLE_CLICK:
                    textViewSwitch.setText(R.string.text_single_press);
                    autoClear = true;
                    break;

                case DOUBLE_CLICK:
                    textViewSwitch.setText(R.string.text_double_press);
                    autoClear = true;
                    break;

                case LONG_PRESS_DOWN:
                case LONG_PRESS_CONTINUE:
                    textViewSwitch.setText(R.string.text_holding);
                    break;
            }

            if (autoClear) {
                handler.postDelayed(() -> {
                    if (switchEvent.getChannel() == SwitchChannel.D_FLY_CH1) {
                        if (System.currentTimeMillis() - timestampSwitchCH1 > SWITCH_AUTO_CLEAR_DELAY_MS * 0.8) {
                            textViewSwitchCH1.setText(R.string.dash);
                        }
                    } else if (switchEvent.getChannel() == SwitchChannel.D_FLY_CH2) {
                        if (System.currentTimeMillis() - timestampSwitchCH2 > SWITCH_AUTO_CLEAR_DELAY_MS * 0.8) {
                            textViewSwitchCH2.setText(R.string.dash);
                        }
                    } else if (switchEvent.getChannel() == SwitchChannel.D_FLY_CH3) {
                        if (System.currentTimeMillis() - timestampSwitchCH3 > SWITCH_AUTO_CLEAR_DELAY_MS * 0.8) {
                            textViewSwitchCH3.setText(R.string.dash);
                        }
                    } else if (switchEvent.getChannel() == SwitchChannel.D_FLY_CH4) {
                        if (System.currentTimeMillis() - timestampSwitchCH4 > SWITCH_AUTO_CLEAR_DELAY_MS * 0.8) {
                            textViewSwitchCH4.setText(R.string.dash);
                        }
                    }
                }, SWITCH_AUTO_CLEAR_DELAY_MS);
            }

        });

    }

    @Override
    public boolean onKarooKeyPressed(KarooKey karooKey) {
        return false;
    }

    private static void setBatteryPercentageIcon(TextView textView, int percentage) {
        int drawableId;
        if (percentage >= 80) {
            drawableId = R.drawable.ic_battery_5;
        } else if (percentage >= 60) {
            drawableId = R.drawable.ic_battery_4;
        } else if (percentage >= 40) {
            drawableId = R.drawable.ic_battery_3;
        } else if (percentage >= 20) {
            drawableId = R.drawable.ic_battery_2;
        } else if (percentage >= 10) {
            drawableId = R.drawable.ic_battery_1;
        } else {
            drawableId = R.drawable.ic_battery_0;
        }

        int colorId;
        if (percentage < 10) {
            colorId = R.color.ki2_battery_critical;
        } else if (percentage < 20) {
            colorId = R.color.ki2_battery_low;
        } else {
            colorId = R.color.ki2_battery_ok;
        }

        setBatteryIcon(textView, drawableId, colorId);
    }

    private static void setBatteryIcon(TextView textView, @DrawableRes int drawableId, @ColorRes int colorId) {
        int resolvedColor = textView.getContext().getColor(colorId);
        textView.setTextColor(resolvedColor);
        TextViewCompat.setCompoundDrawablesRelativeWithIntrinsicBounds(textView, 0, 0, drawableId, 0);
        TextViewCompat.setCompoundDrawableTintList(textView, ColorStateList.valueOf(resolvedColor));
    }

    private static void setWirelessSwitchBatteryLevel(TextView textView, WirelessSwitchBatteryLevel level) {
        switch (level) {
            case LOW:
                textView.setText(R.string.text_battery_low);
                setBatteryIcon(textView, R.drawable.ic_battery_1, R.color.ki2_battery_critical);
                break;

            case MID:
                textView.setText(R.string.text_battery_mid);
                setBatteryIcon(textView, R.drawable.ic_battery_3, R.color.ki2_battery_ok);
                break;

            case HIGH:
                textView.setText(R.string.text_battery_high);
                setBatteryIcon(textView, R.drawable.ic_battery_5, R.color.ki2_battery_ok);
                break;

            case UNKNOWN:
            default:
                textView.setText(R.string.text_unknown);
                textView.setTextColor(textView.getContext().getColor(R.color.ki2_text_secondary));
                TextViewCompat.setCompoundDrawablesRelativeWithIntrinsicBounds(textView, 0, 0, 0, 0);
                break;
        }
    }

    private void setWirelessSwitchBatteries(LinearLayout linearLayout, WirelessSwitchesInfo wirelessSwitchesInfo) {
        linearLayout.removeAllViews();

        for (WirelessSwitchInfo wirelessSwitchInfo : wirelessSwitchesInfo.getSwitches()) {
            View viewSwitchBattery = getLayoutInflater().inflate(R.layout.view_item_device_details_wireless_switch_battery, linearLayout, false);

            TextView textViewName = viewSwitchBattery.findViewById(R.id.textview_wireless_switch_battery_name);
            textViewName.setText(getWirelessSwitchBatteryName(wirelessSwitchInfo));

            TextView textViewLevel = viewSwitchBattery.findViewById(R.id.textview_wireless_switch_battery_level);
            setWirelessSwitchBatteryLevel(textViewLevel, wirelessSwitchInfo.getBatteryLevel());

            linearLayout.addView(viewSwitchBattery);
        }
    }

    private String getWirelessSwitchBatteryName(WirelessSwitchInfo wirelessSwitchInfo) {
        return getString(R.string.text_param_switch_battery, WirelessSwitchName.getName(requireContext(), wirelessSwitchInfo));
    }

    private void setGearingText(TextView textView, DevicePreferences devicePreferences, ShiftingInfo shiftingInfo) {
        if (devicePreferences.isGearingDetectedAutomatically()) {
            if (shiftingInfo == null) {
                textView.setText(R.string.text_detect_automatically);
            } else {
                FrontTeethPattern frontTeethPattern = shiftingInfo.getFrontTeethPattern();
                RearTeethPattern rearTeethPattern = shiftingInfo.getRearTeethPattern();
                textView.setText(getString(R.string.text_param_gearing_detect_automatically,
                        frontTeethPattern.getName(), rearTeethPattern.getName()));
            }
        } else {
            int[] frontGearing = devicePreferences.getCustomGearingFront();
            int[] rearGearing = devicePreferences.getCustomGearingRear();
            String frontGearingString;
            String rearGearingString;

            if (frontGearing != null) {
                frontGearingString = frontGearing.length == 1 ? String.valueOf(frontGearing[0]) :  frontGearing[frontGearing.length - 1] + "-" + frontGearing[0];
            } else {
                frontGearingString = getString(R.string.text_unknown);
            }

            if (rearGearing != null) {
                rearGearingString = rearGearing.length == 1 ? String.valueOf(rearGearing[0]) : rearGearing[rearGearing.length - 1] + "-" + rearGearing[0];
            } else {
                rearGearingString = getString(R.string.text_unknown);
            }

            textView.setText(getString(R.string.text_param_gearing_custom,
                    frontGearingString, rearGearingString));
        }
    }

    private void setupBikeLightControls(@NonNull View view) {
        TextView textViewLightMode = view.findViewById(R.id.textview_device_details_light_mode);
        TextView textViewLightType = view.findViewById(R.id.textview_device_details_light_type);

        bindBikeLightButton(view.findViewById(R.id.button_device_details_light_toggle), BikeLightCommand.TOGGLE);
        bindBikeLightButton(view.findViewById(R.id.button_device_details_light_flash), BikeLightCommand.FLASH);
        bindBikeLightButton(view.findViewById(R.id.button_device_details_light_steady), BikeLightCommand.STEADY_HIGH);
        bindBikeLightButton(view.findViewById(R.id.button_device_details_light_off), BikeLightCommand.OFF);

        viewModel.getBikeLightInfo().observe(getViewLifecycleOwner(), lightInfo -> {
            if (lightInfo == null) {
                return;
            }
            textViewLightMode.setText(getLightModeDisplayResId(lightInfo));
            textViewLightType.setText(getLightTypeDisplayResId(lightInfo));
        });
    }

    private void bindBikeLightButton(@NonNull Button button, @NonNull BikeLightCommand command) {
        button.setOnClickListener(v -> {
            try {
                viewModel.sendBikeLightCommand(command);
            } catch (Exception e) {
                Timber.e(e, "Unable to send bike light command %s", command);
                Toast.makeText(requireContext(), R.string.text_no_bike_light_connected, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private static int getLightModeDisplayResId(@NonNull BikeLightInfo lightInfo) {
        return switch (lightInfo.getMode()) {
            case OFF -> R.string.text_bike_lights_status_off;
            case STEADY_HIGH, STEADY_MEDIUM_HIGH -> R.string.text_bike_lights_status_steady_high;
            case STEADY_MEDIUM, STEADY_LOW, STEADY_VERY_LOW -> R.string.text_bike_lights_status_steady_low;
            case SLOW_FLASH -> R.string.text_light_mode_night_flash;
            case FAST_FLASH, RANDOM_FLASH -> R.string.text_bike_lights_status_flash;
            case AUTO -> R.string.text_light_mode_auto;
            case CUSTOM -> R.string.text_light_mode_custom;
            default -> R.string.text_unknown;
        };
    }

    private static int getLightTypeDisplayResId(@NonNull BikeLightInfo lightInfo) {
        if (lightInfo.isRadarSupported()) {
            return R.string.text_light_type_radar_taillight;
        }
        return switch (lightInfo.getLightType()) {
            case BikeLightInfo.LIGHT_TYPE_HEADLIGHT -> R.string.text_light_type_headlight;
            case BikeLightInfo.LIGHT_TYPE_TAILLIGHT -> R.string.text_light_type_taillight;
            default -> R.string.text_bike_lights;
        };
    }
}