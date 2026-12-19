package de.danoeh.antennapod.smartplay;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;

public class SmartPlayJson {
    private static final int VERSION = 1;

    private SmartPlayJson() {
    }

    @NonNull
    public static String exportAll(@NonNull SmartPlayRepository repository) throws JSONException {
        JSONArray lists = new JSONArray();
        for (SmartPlayList list : repository.getLists()) {
            lists.put(toJson(list));
        }

        JSONArray feedSpeeds = new JSONArray();
        for (Feed feed : getSubscribedFeeds().values()) {
            float speed = feed.getPreferences().getFeedPlaybackSpeed();
            if (speed != FeedPreferences.SPEED_USE_GLOBAL) {
                feedSpeeds.put(new JSONObject()
                        .put("feedUrl", feed.getDownloadUrl())
                        .put("speed", Double.parseDouble(Float.toString(speed))));
            }
        }

        JSONArray feedKeepLatest = new JSONArray();
        for (Map.Entry<String, Integer> entry : repository.getKeepLatest().entrySet()) {
            feedKeepLatest.put(new JSONObject()
                    .put("feedUrl", entry.getKey())
                    .put("keepLatest", entry.getValue()));
        }

        JSONArray audioDevices = new JSONArray();
        for (AudioDeviceProfiles.Profile profile : new AudioDeviceProfiles(repository.getDatabase()).getAll()) {
            JSONObject device = new JSONObject()
                    .put("deviceKey", profile.key)
                    .put("name", profile.displayName)
                    .put("category", profile.category)
                    .put("speedPercent", profile.speedPercent == null ? JSONObject.NULL : profile.speedPercent);
            if (profile.categoryGuessed) {
                device.put("categoryGuessed", true);
            }
            audioDevices.put(device);
        }

        return new JSONObject()
                .put("version", VERSION)
                .put("lists", lists)
                .put("feedSpeeds", feedSpeeds)
                .put("feedKeepLatest", feedKeepLatest)
                .put("audioDevices", audioDevices)
                .toString(2);
    }

    @NonNull
    public static Set<String> importAll(@NonNull SmartPlayRepository repository, @NonNull String json)
            throws JSONException {
        JSONObject root = new JSONObject(json);
        if (root.getInt("version") != VERSION) {
            throw new JSONException("Unsupported version: " + root.getInt("version"));
        }

        List<SmartPlayList> lists = new ArrayList<>();
        Set<String> feedUrls = new LinkedHashSet<>();
        JSONArray listsJson = root.getJSONArray("lists");
        for (int i = 0; i < listsJson.length(); i++) {
            SmartPlayList list = toList(listsJson.getJSONObject(i));
            lists.add(list);
            for (SmartPlayRule rule : list.getRules()) {
                if (rule.getSourceType() == SourceType.FEED) {
                    feedUrls.add(rule.getSourceValue());
                }
            }
        }

        Map<String, Float> speeds = new LinkedHashMap<>();
        JSONArray speedsJson = optArray(root, "feedSpeeds");
        for (int i = 0; i < speedsJson.length(); i++) {
            JSONObject entry = speedsJson.getJSONObject(i);
            float speed = (float) entry.getDouble("speed");
            if (!(speed > 0) || Float.isInfinite(speed)) {
                throw new JSONException("Invalid speed: " + speed);
            }
            speeds.put(entry.getString("feedUrl"), speed);
        }
        feedUrls.addAll(speeds.keySet());

        Map<String, Integer> keepLatest = new LinkedHashMap<>();
        JSONArray keepLatestJson = optArray(root, "feedKeepLatest");
        for (int i = 0; i < keepLatestJson.length(); i++) {
            JSONObject entry = keepLatestJson.getJSONObject(i);
            int count = entry.getInt("keepLatest");
            if (count < 1) {
                throw new JSONException("Invalid keepLatest: " + count);
            }
            keepLatest.put(entry.getString("feedUrl"), count);
        }
        feedUrls.addAll(keepLatest.keySet());

        List<AudioDeviceProfiles.Profile> devices = new ArrayList<>();
        JSONArray devicesJson = optArray(root, "audioDevices");
        for (int i = 0; i < devicesJson.length(); i++) {
            devices.add(toDevice(devicesJson.getJSONObject(i)));
        }

        repository.importAll(lists, keepLatest);
        AudioDeviceProfiles profiles = new AudioDeviceProfiles(repository.getDatabase());
        for (AudioDeviceProfiles.Profile device : devices) {
            AudioDeviceProfiles.Profile existing = profiles.get(device.key);
            profiles.put(new AudioDeviceProfiles.Profile(device.key, device.displayName, device.category,
                    device.speedPercent, existing == null ? 0 : existing.lastSeen, device.categoryGuessed));
        }
        DeviceSpeedImpl.reload();
        Map<String, Feed> feeds = getSubscribedFeeds();
        for (Map.Entry<String, Float> entry : speeds.entrySet()) {
            Feed feed = feeds.get(entry.getKey());
            if (feed != null) {
                feed.getPreferences().setFeedPlaybackSpeed(entry.getValue());
                DBWriter.setFeedPreferences(feed.getPreferences());
            }
        }
        feedUrls.removeAll(feeds.keySet());
        return feedUrls;
    }

    private static AudioDeviceProfiles.Profile toDevice(JSONObject json) throws JSONException {
        String category = json.getString("category");
        if (!Arrays.asList(DeviceSpeedSettings.CATEGORIES).contains(category)) {
            throw new JSONException("Invalid category: " + category);
        }
        Integer percent = json.isNull("speedPercent") ? null : json.getInt("speedPercent");
        if (percent != null
                && (percent < DeviceSpeedSettings.MIN_PERCENT || percent > DeviceSpeedSettings.MAX_PERCENT)) {
            throw new JSONException("Invalid speedPercent: " + percent);
        }
        return new AudioDeviceProfiles.Profile(json.getString("deviceKey"), json.getString("name"), category,
                percent, 0, json.optBoolean("categoryGuessed"));
    }

    private static Map<String, Feed> getSubscribedFeeds() {
        Map<String, Feed> feeds = new LinkedHashMap<>();
        for (Feed feed : DBReader.getFeedList()) {
            if (feed.getState() == Feed.STATE_SUBSCRIBED) {
                feeds.put(feed.getDownloadUrl(), feed);
            }
        }
        return feeds;
    }

    private static JSONObject toJson(SmartPlayList list) throws JSONException {
        JSONArray rules = new JSONArray();
        for (SmartPlayRule rule : list.getRules()) {
            JSONObject ruleJson = new JSONObject()
                    .put("sourceType", rule.getSourceType().name())
                    .put("sourceValue", rule.getSourceValue() == null ? JSONObject.NULL : rule.getSourceValue())
                    .put("count", rule.getCount())
                    .put("pickOrder", rule.getPickOrder().name());
            if (!rule.isEnabled()) {
                ruleJson.put("enabled", false);
            }
            rules.put(ruleJson);
        }
        return new JSONObject()
                .put("name", list.getName())
                .put("isDefault", list.isDefault())
                .put("includeInProgress", list.isIncludeInProgress())
                .put("keepManualItems", list.isKeepManualItems())
                .put("autoRegenerate", list.isAutoRegenerate())
                .put("rules", rules);
    }

    private static SmartPlayList toList(JSONObject json) throws JSONException {
        SmartPlayList list = new SmartPlayList(json.getString("name"));
        list.setDefault(json.optBoolean("isDefault", false));
        list.setIncludeInProgress(json.optBoolean("includeInProgress", true));
        list.setKeepManualItems(json.optBoolean("keepManualItems", true));
        list.setAutoRegenerate(json.optBoolean("autoRegenerate", true));
        JSONArray rules = json.getJSONArray("rules");
        for (int i = 0; i < rules.length(); i++) {
            list.getRules().add(toRule(rules.getJSONObject(i)));
        }
        return list;
    }

    private static SmartPlayRule toRule(JSONObject json) throws JSONException {
        SourceType sourceType = toEnum(SourceType.class, json.getString("sourceType"));
        String sourceValue = sourceType == SourceType.ALL ? null : json.getString("sourceValue");
        if (sourceType != SourceType.ALL && json.isNull("sourceValue")) {
            throw new JSONException("Missing sourceValue for " + sourceType);
        }
        int count = json.getInt("count");
        if (count < 0) {
            throw new JSONException("Invalid count: " + count);
        }
        SmartPlayRule rule = new SmartPlayRule(sourceType, sourceValue, count,
                toEnum(PickOrder.class, json.getString("pickOrder")));
        rule.setEnabled(json.optBoolean("enabled", true));
        return rule;
    }

    private static <T extends Enum<T>> T toEnum(Class<T> type, String value) throws JSONException {
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException e) {
            throw new JSONException("Unknown " + type.getSimpleName() + ": " + value);
        }
    }

    private static JSONArray optArray(JSONObject json, String key) throws JSONException {
        return json.has(key) ? json.getJSONArray(key) : new JSONArray();
    }
}
