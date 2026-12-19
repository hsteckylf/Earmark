package de.danoeh.antennapod.ui.screen.smartplay;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.smartplay.AudioOutput;
import de.danoeh.antennapod.smartplay.DeviceSpeedImpl;
import de.danoeh.antennapod.smartplay.DeviceSpeedSettings;
import de.danoeh.antennapod.ui.preferences.preference.MaterialListPreference;

public final class DeviceSpeedPreferences {
    private DeviceSpeedPreferences() {
    }

    public static void addTo(@NonNull PreferenceFragmentCompat fragment) {
        Context context = fragment.requireContext();
        PreferenceCategory category = new PreferenceCategory(context);
        category.setTitle(R.string.device_speed_title);
        fragment.getPreferenceScreen().addPreference(category);

        SwitchPreferenceCompat enabled = new SwitchPreferenceCompat(context);
        enabled.setKey(DeviceSpeedSettings.KEY_ENABLED);
        enabled.setTitle(R.string.device_speed_enabled);
        enabled.setSummary(R.string.device_speed_enabled_summary);
        enabled.setDefaultValue(DeviceSpeedSettings.DEFAULT_ENABLED);
        category.addPreference(enabled);

        Preference permission = new Preference(context);
        permission.setTitle(R.string.device_speed_permission_row);
        permission.setSummary(R.string.device_speed_permission_row_summary);
        permission.setVisible(AudioOutput.needsBluetoothPermission(context));
        ActivityResultLauncher<String> launcher = fragment.registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> permission.setVisible(AudioOutput.needsBluetoothPermission(context)));
        permission.setOnPreferenceClickListener(preference -> {
            askForBluetooth(context, launcher);
            return true;
        });
        category.addPreference(permission);
        permission.setDependency(DeviceSpeedSettings.KEY_ENABLED);

        int count = (DeviceSpeedSettings.MAX_PERCENT - DeviceSpeedSettings.MIN_PERCENT)
                / DeviceSpeedSettings.PERCENT_STEP + 1;
        CharSequence[] labels = new CharSequence[count];
        CharSequence[] values = new CharSequence[count];
        for (int i = 0; i < count; i++) {
            int percent = DeviceSpeedSettings.MIN_PERCENT + i * DeviceSpeedSettings.PERCENT_STEP;
            labels[i] = context.getString(R.string.device_speed_percent, percent);
            values[i] = String.valueOf(percent);
        }
        for (String type : DeviceSpeedSettings.CATEGORIES) {
            MaterialListPreference percent = new MaterialListPreference(context);
            percent.setKey(DeviceSpeedSettings.KEY_PERCENT_PREFIX + type);
            percent.setTitle(DeviceSpeedSettings.categoryLabel(context, type));
            percent.setEntries(labels);
            percent.setEntryValues(values);
            percent.setDefaultValue(String.valueOf(DeviceSpeedSettings.DEFAULT_PERCENT));
            percent.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());
            category.addPreference(percent);
            percent.setDependency(DeviceSpeedSettings.KEY_ENABLED);
        }

        Preference devices = new Preference(context);
        devices.setTitle(R.string.device_speed_devices);
        devices.setSummary(R.string.device_speed_devices_summary);
        devices.setOnPreferenceClickListener(preference -> {
            DevicesPreferencesFragment.open(fragment, new DevicesPreferencesFragment());
            return true;
        });
        category.addPreference(devices);
        devices.setDependency(DeviceSpeedSettings.KEY_ENABLED);

        enabled.setOnPreferenceChangeListener((preference, value) -> {
            if (Boolean.TRUE.equals(value) && AudioOutput.needsBluetoothPermission(context)) {
                askForBluetooth(context, launcher);
            }
            return true;
        });

        Intent intent = fragment.requireActivity().getIntent();
        String deviceKey = intent.getStringExtra(DeviceSpeedImpl.EXTRA_DEVICE_KEY);
        if (deviceKey != null) {
            intent.removeExtra(DeviceSpeedImpl.EXTRA_DEVICE_KEY);
            DevicesPreferencesFragment.open(fragment, new DevicesPreferencesFragment());
            DevicesPreferencesFragment.open(fragment, DevicePreferencesFragment.newInstance(deviceKey));
        }
    }

    private static void askForBluetooth(Context context, ActivityResultLauncher<String> launcher) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return;
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.device_speed_permission_title)
                .setMessage(R.string.device_speed_permission_message)
                .setPositiveButton(R.string.device_speed_permission_allow,
                        (dialog, which) -> launcher.launch(Manifest.permission.BLUETOOTH_CONNECT))
                .setNegativeButton(R.string.cancel_label, null)
                .show();
    }
}
