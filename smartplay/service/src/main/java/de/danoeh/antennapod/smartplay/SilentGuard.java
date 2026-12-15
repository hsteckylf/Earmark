package de.danoeh.antennapod.smartplay;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public final class SilentGuard {
    public static final String KEY_MODE = "prefSilentGuard";
    public static final String KEY_THRESHOLD = "prefSilentGuardThreshold";
    public static final String KEY_ON_RESUME = "prefSilentGuardOnResume";
    public static final String KEY_MID_EPISODE = "prefSilentGuardMidEpisode";
    public static final String MODE_OFF = "off";
    public static final String MODE_SPEAKER = "speaker";
    public static final String MODE_ANY = "any";
    public static final String DEFAULT_MODE = MODE_SPEAKER;
    public static final String DEFAULT_THRESHOLD = "0";
    public static final String[] THRESHOLDS = {"0", "5", "10"};

    private SilentGuard() {
    }

    public static boolean shouldPause(@Nullable String mode, @NonNull String route, int volumePercent,
                                      int threshold) {
        if (volumePercent < 0 || volumePercent > threshold) {
            return false;
        } else if (MODE_ANY.equals(mode)) {
            return true;
        }
        return MODE_SPEAKER.equals(mode) && AudioRoute.SPEAKER.equals(route);
    }

    @NonNull
    static String mode(@NonNull SharedPreferences prefs) {
        return prefs.getString(KEY_MODE, DEFAULT_MODE);
    }

    static int threshold(@NonNull SharedPreferences prefs) {
        try {
            return Integer.parseInt(prefs.getString(KEY_THRESHOLD, DEFAULT_THRESHOLD));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
