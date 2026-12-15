package de.danoeh.antennapod.smartplay;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import de.danoeh.antennapod.smartplay.service.R;

public final class DeviceSpeedSettings {
    public static final String KEY_ENABLED = "prefDeviceSpeed";
    public static final String KEY_PERCENT_PREFIX = "prefDeviceSpeedPercent_";
    public static final String EARBUDS = "EARBUDS";
    public static final String SPEAKER = "SPEAKER";
    public static final String BLUETOOTH_SPEAKER = "BLUETOOTH_SPEAKER";
    public static final String CAR = "CAR";
    public static final String[] CATEGORIES = {EARBUDS, SPEAKER, BLUETOOTH_SPEAKER, CAR};
    public static final boolean DEFAULT_ENABLED = true;
    public static final int DEFAULT_PERCENT = 100;
    public static final int MIN_PERCENT = 50;
    public static final int MAX_PERCENT = 150;
    public static final int PERCENT_STEP = 5;
    static final float MIN_SPEED = 0.5f;
    static final float MAX_SPEED = 4.0f;

    private DeviceSpeedSettings() {
    }

    public static boolean isEnabled(@NonNull Context context) {
        return isEnabled(PreferenceManager.getDefaultSharedPreferences(context));
    }

    static boolean isEnabled(@NonNull SharedPreferences prefs) {
        return prefs.getBoolean(KEY_ENABLED, DEFAULT_ENABLED);
    }

    public static int categoryPercent(@NonNull Context context, @NonNull String category) {
        return categoryPercent(PreferenceManager.getDefaultSharedPreferences(context), category);
    }

    static int categoryPercent(@NonNull SharedPreferences prefs, @NonNull String category) {
        try {
            return Integer.parseInt(prefs.getString(KEY_PERCENT_PREFIX + category, String.valueOf(DEFAULT_PERCENT)));
        } catch (NumberFormatException e) {
            return DEFAULT_PERCENT;
        }
    }

    public static int percentFor(@Nullable Integer devicePercent, int categoryPercent) {
        return devicePercent != null ? devicePercent : categoryPercent;
    }

    public static float effectiveSpeed(float baseSpeed, int percent) {
        if (percent == DEFAULT_PERCENT || baseSpeed <= 0) {
            return baseSpeed;
        }
        float speed = Math.round(baseSpeed * percent / 100f * 20f) / 20f;
        return Math.max(MIN_SPEED, Math.min(MAX_SPEED, speed));
    }

    @NonNull
    public static String categoryLabel(@NonNull Context context, @NonNull String category) {
        switch (category) {
            case SPEAKER:
                return context.getString(R.string.device_category_speaker);
            case BLUETOOTH_SPEAKER:
                return context.getString(R.string.device_category_bluetooth_speaker);
            case CAR:
                return context.getString(R.string.device_category_car);
            default:
                return context.getString(R.string.device_category_earbuds);
        }
    }

    @NonNull
    public static String categoryShortLabel(@NonNull Context context, @NonNull String category) {
        switch (category) {
            case SPEAKER:
                return context.getString(R.string.device_category_speaker_short);
            case BLUETOOTH_SPEAKER:
                return context.getString(R.string.device_category_bluetooth_speaker_short);
            case CAR:
                return context.getString(R.string.device_category_car);
            default:
                return context.getString(R.string.device_category_earbuds_short);
        }
    }
}
