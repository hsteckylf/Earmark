package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.preference.ListPreference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreferenceCompat;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.smartplay.SilentGuard;
import de.danoeh.antennapod.ui.preferences.preference.MaterialListPreference;

public final class SilentGuardPreferences {
    private SilentGuardPreferences() {
    }

    public static void addTo(@NonNull PreferenceScreen screen) {
        Context context = screen.getContext();
        PreferenceCategory category = new PreferenceCategory(context);
        category.setTitle(R.string.silent_guard_title);
        screen.addPreference(category);

        MaterialListPreference mode = new MaterialListPreference(context);
        mode.setKey(SilentGuard.KEY_MODE);
        mode.setTitle(R.string.silent_guard_mode);
        mode.setEntries(new CharSequence[]{context.getString(R.string.silent_guard_mode_off),
                context.getString(R.string.silent_guard_mode_speaker),
                context.getString(R.string.silent_guard_mode_any)});
        mode.setEntryValues(new CharSequence[]{SilentGuard.MODE_OFF, SilentGuard.MODE_SPEAKER, SilentGuard.MODE_ANY});
        mode.setDefaultValue(SilentGuard.DEFAULT_MODE);
        mode.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());

        MaterialListPreference threshold = new MaterialListPreference(context);
        threshold.setKey(SilentGuard.KEY_THRESHOLD);
        threshold.setTitle(R.string.silent_guard_threshold);
        CharSequence[] labels = new CharSequence[SilentGuard.THRESHOLDS.length];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = context.getString(R.string.silent_guard_percent, Integer.parseInt(SilentGuard.THRESHOLDS[i]));
        }
        threshold.setEntries(labels);
        threshold.setEntryValues(SilentGuard.THRESHOLDS);
        threshold.setDefaultValue(SilentGuard.DEFAULT_THRESHOLD);
        threshold.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());

        SwitchPreferenceCompat onResume = new SwitchPreferenceCompat(context);
        onResume.setKey(SilentGuard.KEY_ON_RESUME);
        onResume.setTitle(R.string.silent_guard_on_resume);
        onResume.setDefaultValue(false);

        SwitchPreferenceCompat midEpisode = new SwitchPreferenceCompat(context);
        midEpisode.setKey(SilentGuard.KEY_MID_EPISODE);
        midEpisode.setTitle(R.string.silent_guard_mid_episode);
        midEpisode.setSummary(R.string.silent_guard_mid_episode_summary);
        midEpisode.setDefaultValue(false);

        category.addPreference(mode);
        category.addPreference(threshold);
        category.addPreference(onResume);
        category.addPreference(midEpisode);
        setEnabled(!SilentGuard.MODE_OFF.equals(mode.getValue()), threshold, onResume, midEpisode);
        mode.setOnPreferenceChangeListener((preference, value) -> {
            setEnabled(!SilentGuard.MODE_OFF.equals(value), threshold, onResume, midEpisode);
            return true;
        });
    }

    private static void setEnabled(boolean enabled, ListPreference threshold, SwitchPreferenceCompat onResume,
                                   SwitchPreferenceCompat midEpisode) {
        threshold.setEnabled(enabled);
        onResume.setEnabled(enabled);
        midEpisode.setEnabled(enabled);
    }
}
