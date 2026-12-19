package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.smartplay.AudioDeviceProfiles;
import de.danoeh.antennapod.smartplay.DeviceSpeedImpl;
import de.danoeh.antennapod.smartplay.DeviceSpeedSettings;
import de.danoeh.antennapod.ui.preferences.preference.MaterialListPreference;
import de.danoeh.antennapod.ui.preferences.screen.AnimatedPreferenceFragment;
import de.danoeh.antennapod.ui.screen.preferences.PreferenceActivity;

public class DevicePreferencesFragment extends AnimatedPreferenceFragment {
    private static final String ARG_KEY = "key";
    private static final String SAME_AS_TYPE = "";

    private AudioDeviceProfiles profiles;

    public static DevicePreferencesFragment newInstance(@NonNull String key) {
        Bundle arguments = new Bundle();
        arguments.putString(ARG_KEY, key);
        DevicePreferencesFragment fragment = new DevicePreferencesFragment();
        fragment.setArguments(arguments);
        return fragment;
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        profiles = new AudioDeviceProfiles(requireContext());
        setPreferenceScreen(getPreferenceManager().createPreferenceScreen(requireContext()));
    }

    @Override
    public void onStart() {
        super.onStart();
        showDevice();
    }

    private void showDevice() {
        AudioDeviceProfiles.Profile profile = profiles.get(requireArguments().getString(ARG_KEY));
        if (profile == null) {
            getParentFragmentManager().popBackStack();
            return;
        }
        ((PreferenceActivity) getActivity()).getSupportActionBar().setTitle(profile.displayName);
        PreferenceScreen screen = getPreferenceScreen();
        screen.removeAll();
        screen.addPreference(typePreference(requireContext(), profile));
        screen.addPreference(speedPreference(requireContext(), profile));
        screen.addPreference(forgetPreference(requireContext(), profile));
    }

    private Preference typePreference(Context context, AudioDeviceProfiles.Profile profile) {
        String[] categories = DeviceSpeedSettings.CATEGORIES;
        CharSequence[] labels = new CharSequence[categories.length];
        for (int i = 0; i < categories.length; i++) {
            labels[i] = DeviceSpeedSettings.categoryLabel(context, categories[i]);
        }
        String label = DeviceSpeedSettings.categoryLabel(context, profile.category);
        MaterialListPreference type = list(context, R.string.device_speed_type, labels, categories, profile.category,
                profile.categoryGuessed ? label + "\n" + context.getString(R.string.device_speed_type_guessed) : label);
        type.setOnPreferenceChangeListener((preference, value) -> {
            profiles.setCategory(profile.key, (String) value);
            onChanged();
            return false;
        });
        return type;
    }

    private Preference speedPreference(Context context, AudioDeviceProfiles.Profile profile) {
        int count = (DeviceSpeedSettings.MAX_PERCENT - DeviceSpeedSettings.MIN_PERCENT)
                / DeviceSpeedSettings.PERCENT_STEP + 1;
        CharSequence[] labels = new CharSequence[count + 1];
        CharSequence[] values = new CharSequence[count + 1];
        labels[0] = context.getString(R.string.device_speed_use_category,
                DeviceSpeedSettings.categoryPercent(context, profile.category));
        values[0] = SAME_AS_TYPE;
        for (int i = 1; i <= count; i++) {
            int percent = DeviceSpeedSettings.MIN_PERCENT + (i - 1) * DeviceSpeedSettings.PERCENT_STEP;
            labels[i] = context.getString(R.string.device_speed_percent, percent);
            values[i] = String.valueOf(percent);
        }
        MaterialListPreference speed = list(context, R.string.device_speed_speed, labels, values,
                profile.speedPercent == null ? SAME_AS_TYPE : String.valueOf(profile.speedPercent),
                profile.speedPercent == null ? labels[0]
                        : context.getString(R.string.device_speed_percent, profile.speedPercent));
        speed.setOnPreferenceChangeListener((preference, value) -> {
            profiles.setSpeedPercent(profile.key, SAME_AS_TYPE.equals(value) ? null : Integer.valueOf((String) value));
            onChanged();
            return false;
        });
        return speed;
    }

    private Preference forgetPreference(Context context, AudioDeviceProfiles.Profile profile) {
        Preference forget = new Preference(context);
        forget.setTitle(R.string.device_speed_forget);
        forget.setSummary(R.string.device_speed_forget_summary);
        forget.setOnPreferenceClickListener(preference -> {
            new MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.device_speed_forget)
                    .setMessage(R.string.device_speed_forget_summary)
                    .setPositiveButton(R.string.device_speed_forget, (dialog, which) -> {
                        profiles.delete(profile.key);
                        onChanged();
                    })
                    .setNegativeButton(R.string.cancel_label, null)
                    .show();
            return true;
        });
        return forget;
    }

    private static MaterialListPreference list(Context context, int title, CharSequence[] labels,
                                               CharSequence[] values, String value, CharSequence summary) {
        MaterialListPreference preference = new MaterialListPreference(context);
        preference.setPersistent(false);
        preference.setTitle(title);
        preference.setEntries(labels);
        preference.setEntryValues(values);
        preference.setValue(value);
        preference.setSummaryProvider(ignored -> summary);
        return preference;
    }

    private void onChanged() {
        DeviceSpeedImpl.reload();
        if (isAdded() && !isStateSaved()) {
            showDevice();
        }
    }
}
