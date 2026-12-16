package de.danoeh.antennapod.smartplay;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import de.danoeh.antennapod.smartplay.service.R;
import de.danoeh.antennapod.storage.preferences.UserPreferences;

public final class AppSettingsImport {
    private static final String KEY = "appSettings";
    private static final int[] REFRESH_MINUTES = {0, 60, 120, 240, 480, 720, 1440, 4320};
    private static final int[] REFRESH_LABELS = {R.string.feed_refresh_never, R.string.feed_every_hour,
        R.string.feed_every_2_hours, R.string.feed_every_4_hours, R.string.feed_every_8_hours,
        R.string.feed_every_12_hours, R.string.feed_every_24_hours, R.string.feed_every_72_hours};
    private static final int[] EPISODE_LIMITS = {5, 10, 25, 50, 100, 500,
        UserPreferences.EPISODE_CACHE_SIZE_UNLIMITED};
    private static final int[] SKIP_SECONDS = {5, 10, 15, 20, 30, 45, 60};

    public enum Setting {
        REFRESH_INTERVAL("refreshIntervalMinutes"),
        PLAYBACK_SPEED("playbackSpeed"),
        SPEED_PRESETS("playbackSpeedPresets"),
        PAUSE_ON_HEADSET_DISCONNECT("pauseOnHeadsetDisconnect"),
        MOBILE_FEED_REFRESH("mobileFeedRefresh"),
        MOBILE_EPISODE_DOWNLOAD("mobileEpisodeDownload"),
        MOBILE_AUTO_DOWNLOAD("mobileAutoDownload"),
        AUTO_DOWNLOAD("autoDownload"),
        AUTO_DOWNLOAD_ON_BATTERY("autoDownloadOnBattery"),
        EPISODE_LIMIT("episodeLimit"),
        FAST_FORWARD("fastForwardSeconds"),
        REWIND("rewindSeconds");

        final String key;

        Setting(String key) {
            this.key = key;
        }
    }

    public static final class Change {
        public final Setting setting;
        public final Object current;
        public final Object value;

        Change(Setting setting, Object current, Object value) {
            this.setting = setting;
            this.current = current;
            this.value = value;
        }
    }

    private AppSettingsImport() {
    }

    @NonNull
    public static List<Change> read(@NonNull String json) throws JSONException {
        List<Change> changes = new ArrayList<>();
        JSONObject settings = new JSONObject(json).optJSONObject(KEY);
        if (settings == null) {
            return changes;
        }
        for (Setting setting : Setting.values()) {
            if (settings.has(setting.key)) {
                Object current = current(setting);
                Object value = parse(setting, settings);
                if (!value.equals(current)) {
                    changes.add(new Change(setting, current, value));
                }
            }
        }
        return changes;
    }

    @SuppressWarnings("unchecked")
    public static void apply(@NonNull Context context, @NonNull List<Change> changes) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        for (Change change : changes) {
            switch (change.setting) {
                case REFRESH_INTERVAL:
                    UserPreferences.setUpdateInterval((Integer) change.value);
                    break;
                case PLAYBACK_SPEED:
                    UserPreferences.setPlaybackSpeed((Float) change.value);
                    break;
                case SPEED_PRESETS:
                    UserPreferences.setPlaybackSpeedArray((List<Float>) change.value);
                    break;
                case PAUSE_ON_HEADSET_DISCONNECT:
                    prefs.edit().putBoolean(UserPreferences.PREF_PAUSE_ON_HEADSET_DISCONNECT,
                            (Boolean) change.value).apply();
                    break;
                case MOBILE_FEED_REFRESH:
                    UserPreferences.setAllowMobileFeedRefresh((Boolean) change.value);
                    break;
                case MOBILE_EPISODE_DOWNLOAD:
                    UserPreferences.setAllowMobileEpisodeDownload((Boolean) change.value);
                    break;
                case MOBILE_AUTO_DOWNLOAD:
                    UserPreferences.setAllowMobileAutoDownload((Boolean) change.value);
                    break;
                case AUTO_DOWNLOAD:
                    prefs.edit().putBoolean(UserPreferences.PREF_AUTODL_GLOBAL, (Boolean) change.value).apply();
                    break;
                case AUTO_DOWNLOAD_ON_BATTERY:
                    prefs.edit().putBoolean(UserPreferences.PREF_ENABLE_AUTODL_ON_BATTERY,
                            (Boolean) change.value).apply();
                    break;
                case EPISODE_LIMIT:
                    prefs.edit().putString(UserPreferences.PREF_EPISODE_CACHE_SIZE,
                            String.valueOf(change.value)).apply();
                    break;
                case FAST_FORWARD:
                    UserPreferences.setFastForwardSecs((Integer) change.value);
                    break;
                case REWIND:
                    UserPreferences.setRewindSecs((Integer) change.value);
                    break;
                default:
                    break;
            }
        }
    }

    public static boolean changesRefreshInterval(@NonNull List<Change> changes) {
        for (Change change : changes) {
            if (change.setting == Setting.REFRESH_INTERVAL) {
                return true;
            }
        }
        return false;
    }

    @NonNull
    public static String describe(@NonNull Context context, @NonNull List<Change> changes) {
        List<String> lines = new ArrayList<>();
        for (Change change : changes) {
            lines.add(context.getString(R.string.smartplay_import_settings_line, title(context, change.setting),
                    format(context, change.setting, change.current), format(context, change.setting, change.value)));
        }
        return String.join("\n", lines);
    }

    private static Object current(Setting setting) {
        switch (setting) {
            case REFRESH_INTERVAL:
                return (int) UserPreferences.getUpdateInterval();
            case PLAYBACK_SPEED:
                return UserPreferences.getPlaybackSpeed();
            case SPEED_PRESETS:
                return UserPreferences.getPlaybackSpeedArray();
            case PAUSE_ON_HEADSET_DISCONNECT:
                return UserPreferences.isPauseOnHeadsetDisconnect();
            case MOBILE_FEED_REFRESH:
                return UserPreferences.isAllowMobileFeedRefresh();
            case MOBILE_EPISODE_DOWNLOAD:
                return UserPreferences.isAllowMobileEpisodeDownload();
            case MOBILE_AUTO_DOWNLOAD:
                return UserPreferences.isAllowMobileAutoDownload();
            case AUTO_DOWNLOAD:
                return UserPreferences.isEnableAutodownloadGlobal();
            case AUTO_DOWNLOAD_ON_BATTERY:
                return UserPreferences.isEnableAutodownloadOnBattery();
            case EPISODE_LIMIT:
                return UserPreferences.getEpisodeCacheSize();
            case FAST_FORWARD:
                return UserPreferences.getFastForwardSecs();
            default:
                return UserPreferences.getRewindSecs();
        }
    }

    private static Object parse(Setting setting, JSONObject settings) throws JSONException {
        switch (setting) {
            case REFRESH_INTERVAL:
                return oneOf(setting, settings.getInt(setting.key), REFRESH_MINUTES);
            case EPISODE_LIMIT:
                return oneOf(setting, settings.getInt(setting.key), EPISODE_LIMITS);
            case FAST_FORWARD:
            case REWIND:
                return oneOf(setting, settings.getInt(setting.key), SKIP_SECONDS);
            case PLAYBACK_SPEED:
                return speed(settings.getDouble(setting.key));
            case SPEED_PRESETS:
                return presets(settings.getJSONArray(setting.key));
            default:
                return settings.getBoolean(setting.key);
        }
    }

    private static Integer oneOf(Setting setting, int value, int[] allowed) throws JSONException {
        for (int option : allowed) {
            if (option == value) {
                return value;
            }
        }
        throw new JSONException("Invalid " + setting.key + ": " + value);
    }

    private static Float speed(double value) throws JSONException {
        if (!(value >= DeviceSpeedSettings.MIN_SPEED && value <= DeviceSpeedSettings.MAX_SPEED)) {
            throw new JSONException("Invalid speed: " + value);
        }
        return Math.round(value * 100) / 100f;
    }

    private static List<Float> presets(JSONArray json) throws JSONException {
        List<Float> result = new ArrayList<>(UserPreferences.getPlaybackSpeedArray());
        for (int i = 0; i < json.length(); i++) {
            float speed = speed(json.getDouble(i));
            boolean present = false;
            for (float existing : result) {
                present |= Math.round(existing * 100) == Math.round(speed * 100);
            }
            if (!present) {
                result.add(speed);
            }
        }
        if (result.size() == UserPreferences.getPlaybackSpeedArray().size()) {
            return UserPreferences.getPlaybackSpeedArray();
        }
        Collections.sort(result);
        return result;
    }

    private static String title(Context context, Setting setting) {
        switch (setting) {
            case REFRESH_INTERVAL:
                return context.getString(R.string.feed_refresh_title);
            case PLAYBACK_SPEED:
                return context.getString(R.string.playback_speed);
            case SPEED_PRESETS:
                return context.getString(R.string.smartplay_import_settings_presets);
            case PAUSE_ON_HEADSET_DISCONNECT:
                return context.getString(R.string.smartplay_import_settings_pause);
            case MOBILE_FEED_REFRESH:
                return context.getString(R.string.smartplay_import_settings_mobile,
                        context.getString(R.string.pref_mobileUpdate_refresh));
            case MOBILE_EPISODE_DOWNLOAD:
                return context.getString(R.string.smartplay_import_settings_mobile,
                        context.getString(R.string.pref_mobileUpdate_episode_download));
            case MOBILE_AUTO_DOWNLOAD:
                return context.getString(R.string.smartplay_import_settings_mobile,
                        context.getString(R.string.pref_automatic_download_title));
            case AUTO_DOWNLOAD:
                return context.getString(R.string.pref_automatic_download_title);
            case AUTO_DOWNLOAD_ON_BATTERY:
                return context.getString(R.string.pref_automatic_download_on_battery_title);
            case EPISODE_LIMIT:
                return context.getString(R.string.pref_episode_cache_title);
            case FAST_FORWARD:
                return context.getString(R.string.pref_fast_forward);
            default:
                return context.getString(R.string.pref_rewind);
        }
    }

    @SuppressWarnings("unchecked")
    private static String format(Context context, Setting setting, Object value) {
        switch (setting) {
            case REFRESH_INTERVAL:
                for (int i = 0; i < REFRESH_MINUTES.length; i++) {
                    if (REFRESH_MINUTES[i] == (Integer) value) {
                        return context.getString(REFRESH_LABELS[i]);
                    }
                }
                return String.valueOf(value);
            case PLAYBACK_SPEED:
                return formatSpeed((Float) value);
            case SPEED_PRESETS:
                List<String> speeds = new ArrayList<>();
                for (float speed : (List<Float>) value) {
                    speeds.add(formatSpeed(speed));
                }
                return String.join(", ", speeds);
            case EPISODE_LIMIT:
                return (Integer) value == UserPreferences.EPISODE_CACHE_SIZE_UNLIMITED
                        ? context.getString(R.string.pref_episode_cache_unlimited) : String.valueOf(value);
            case FAST_FORWARD:
            case REWIND:
                return context.getResources().getQuantityString(R.plurals.time_seconds_quantified,
                        (Integer) value, (Integer) value);
            default:
                return context.getString((Boolean) value ? R.string.enabled : R.string.disabled);
        }
    }

    private static String formatSpeed(float speed) {
        return String.format(Locale.getDefault(), "%.2fx", speed);
    }
}
