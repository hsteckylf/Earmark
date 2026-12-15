package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.preference.ListPreference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreferenceCompat;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.ui.preferences.preference.MaterialListPreference;

public final class PlayerPreferences {
    private PlayerPreferences() {
    }

    public static void addTo(@NonNull PreferenceScreen screen) {
        Context context = screen.getContext();
        PreferenceCategory category = new PreferenceCategory(context);
        category.setTitle(R.string.player_settings_title);
        screen.addPreference(category);

        MaterialListPreference layout = list(context, PlayerSettings.KEY_LAYOUT, R.string.player_layout,
                PlayerSettings.LAYOUT_COMPACT,
                new int[]{R.string.player_layout_classic, R.string.player_layout_compact},
                new String[]{PlayerSettings.LAYOUT_CLASSIC, PlayerSettings.LAYOUT_COMPACT});
        MaterialListPreference artwork = list(context, PlayerSettings.KEY_ARTWORK, R.string.player_artwork,
                PlayerSettings.ARTWORK_THUMBNAIL,
                new int[]{R.string.player_artwork_large, R.string.player_artwork_thumbnail,
                    R.string.player_artwork_blurred, R.string.player_artwork_hidden},
                new String[]{PlayerSettings.ARTWORK_LARGE, PlayerSettings.ARTWORK_THUMBNAIL,
                    PlayerSettings.ARTWORK_BLURRED, PlayerSettings.ARTWORK_HIDDEN});
        SwitchPreferenceCompat skip = toggle(context, PlayerSettings.KEY_SKIP_BUTTON, R.string.player_skip_button,
                R.string.player_skip_button_summary, false);
        MaterialListPreference side = list(context, PlayerSettings.KEY_SPEED_SIDE, R.string.player_speed_side,
                PlayerSettings.SIDE_RIGHT, new int[]{R.string.player_side_right, R.string.player_side_left},
                new String[]{PlayerSettings.SIDE_RIGHT, PlayerSettings.SIDE_LEFT});
        SwitchPreferenceCompat number = toggle(context, PlayerSettings.KEY_EPISODE_NUMBER,
                R.string.player_episode_number, R.string.player_episode_number_summary, true);

        category.addPreference(layout);
        category.addPreference(artwork);
        category.addPreference(skip);
        category.addPreference(side);
        category.addPreference(number);
        setEnabled(PlayerSettings.LAYOUT_COMPACT.equals(layout.getValue()), artwork, skip, side, number);
        layout.setOnPreferenceChangeListener((preference, value) -> {
            setEnabled(PlayerSettings.LAYOUT_COMPACT.equals(value), artwork, skip, side, number);
            return true;
        });
    }

    private static MaterialListPreference list(Context context, String key, int title, String defaultValue,
                                               int[] labels, String[] values) {
        MaterialListPreference preference = new MaterialListPreference(context);
        preference.setKey(key);
        preference.setTitle(title);
        CharSequence[] entries = new CharSequence[labels.length];
        for (int i = 0; i < labels.length; i++) {
            entries[i] = context.getString(labels[i]);
        }
        preference.setEntries(entries);
        preference.setEntryValues(values);
        preference.setDefaultValue(defaultValue);
        preference.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());
        return preference;
    }

    private static SwitchPreferenceCompat toggle(Context context, String key, int title, int summary,
                                                 boolean defaultValue) {
        SwitchPreferenceCompat preference = new SwitchPreferenceCompat(context);
        preference.setKey(key);
        preference.setTitle(title);
        preference.setSummary(summary);
        preference.setDefaultValue(defaultValue);
        return preference;
    }

    private static void setEnabled(boolean compact, ListPreference artwork, SwitchPreferenceCompat skip,
                                   ListPreference side, SwitchPreferenceCompat number) {
        artwork.setEnabled(compact);
        skip.setEnabled(compact);
        side.setEnabled(compact);
        number.setEnabled(compact);
    }
}
