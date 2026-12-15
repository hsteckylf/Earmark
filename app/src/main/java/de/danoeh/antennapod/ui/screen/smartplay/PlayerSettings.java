package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

public final class PlayerSettings {
    public static final String KEY_LAYOUT = "prefPlayerLayout";
    public static final String KEY_ARTWORK = "prefPlayerArtwork";
    public static final String KEY_SKIP_BUTTON = "prefPlayerSkipButton";
    public static final String KEY_SPEED_SIDE = "prefPlayerSpeedSide";
    public static final String KEY_EPISODE_NUMBER = "prefPlayerEpisodeNumber";
    public static final String LAYOUT_CLASSIC = "classic";
    public static final String LAYOUT_COMPACT = "compact";
    public static final String ARTWORK_LARGE = "large";
    public static final String ARTWORK_THUMBNAIL = "thumbnail";
    public static final String ARTWORK_BLURRED = "blurred";
    public static final String ARTWORK_HIDDEN = "hidden";
    public static final String SIDE_RIGHT = "right";
    public static final String SIDE_LEFT = "left";

    private PlayerSettings() {
    }

    private static SharedPreferences prefs(@NonNull Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    public static boolean isCompact(@NonNull Context context) {
        return LAYOUT_COMPACT.equals(prefs(context).getString(KEY_LAYOUT, LAYOUT_COMPACT));
    }

    @NonNull
    public static String artwork(@NonNull Context context) {
        return prefs(context).getString(KEY_ARTWORK, ARTWORK_THUMBNAIL);
    }

    public static boolean showSkipButton(@NonNull Context context) {
        return prefs(context).getBoolean(KEY_SKIP_BUTTON, false);
    }

    public static boolean speedOnLeft(@NonNull Context context) {
        return SIDE_LEFT.equals(prefs(context).getString(KEY_SPEED_SIDE, SIDE_RIGHT));
    }

    public static boolean showEpisodeNumber(@NonNull Context context) {
        return prefs(context).getBoolean(KEY_EPISODE_NUMBER, true);
    }
}
