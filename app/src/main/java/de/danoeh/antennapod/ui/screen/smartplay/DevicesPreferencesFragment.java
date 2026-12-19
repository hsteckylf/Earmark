package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import java.util.List;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.smartplay.AudioDeviceProfiles;
import de.danoeh.antennapod.smartplay.DeviceSpeedSettings;
import de.danoeh.antennapod.ui.preferences.screen.AnimatedPreferenceFragment;
import de.danoeh.antennapod.ui.screen.preferences.PreferenceActivity;

public class DevicesPreferencesFragment extends AnimatedPreferenceFragment {

    static void open(@NonNull Fragment from, @NonNull Fragment page) {
        from.getParentFragmentManager().beginTransaction()
                .replace(from.getId(), page)
                .addToBackStack(null)
                .commit();
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferenceScreen(getPreferenceManager().createPreferenceScreen(requireContext()));
    }

    @Override
    public void onStart() {
        super.onStart();
        ((PreferenceActivity) getActivity()).getSupportActionBar().setTitle(R.string.device_speed_devices);
        showDevices();
    }

    private void showDevices() {
        Context context = requireContext();
        PreferenceScreen screen = getPreferenceScreen();
        screen.removeAll();
        List<AudioDeviceProfiles.Profile> profiles = new AudioDeviceProfiles(context).getAll();
        if (profiles.isEmpty()) {
            Preference empty = new Preference(context);
            empty.setSummary(R.string.device_speed_devices_empty);
            empty.setSelectable(false);
            screen.addPreference(empty);
        }
        for (AudioDeviceProfiles.Profile profile : profiles) {
            Preference device = new Preference(context);
            device.setTitle(profile.displayName);
            device.setSummary(summary(context, profile));
            device.setOnPreferenceClickListener(preference -> {
                open(this, DevicePreferencesFragment.newInstance(profile.key));
                return true;
            });
            screen.addPreference(device);
        }
    }

    private static String summary(Context context, AudioDeviceProfiles.Profile profile) {
        String category = DeviceSpeedSettings.categoryLabel(context, profile.category);
        int percent = DeviceSpeedSettings.percentFor(profile.speedPercent,
                DeviceSpeedSettings.categoryPercent(context, profile.category));
        String summary = context.getString(profile.speedPercent == null ? R.string.device_speed_device_summary
                : R.string.device_speed_device_summary_override, category, percent);
        return profile.categoryGuessed
                ? summary + "\n" + context.getString(R.string.device_speed_type_guessed) : summary;
    }
}
