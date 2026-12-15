package de.danoeh.antennapod.smartplay;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class EpisodeHistory {
    public static final long RETENTION_MS = TimeUnit.DAYS.toMillis(90);
    private static final String[] COLUMNS = {"at", "event", "feed_url", "episode_key", "feed_title",
        "episode_title", "reason", "audio_route", "volume_pct", "listened_ms", "device_name", "speed"};

    private final SmartPlayDatabase database;

    public EpisodeHistory(@NonNull Context context) {
        this(SmartPlayDatabase.getInstance(context));
    }

    EpisodeHistory(@NonNull SmartPlayDatabase database) {
        this.database = database;
    }

    public void add(@NonNull EpisodeEvent event) {
        ContentValues values = new ContentValues();
        values.put("at", event.at);
        values.put("event", event.event);
        values.put("feed_url", event.feedUrl);
        values.put("episode_key", event.episodeKey);
        values.put("feed_title", event.feedTitle);
        values.put("episode_title", event.episodeTitle);
        values.put("reason", event.reason);
        values.put("audio_route", event.audioRoute);
        values.put("volume_pct", event.volumePercent);
        values.put("listened_ms", event.listenedMs);
        values.put("device_name", event.deviceName);
        values.put("speed", event.speed);
        database.getWritableDatabase().insert(SmartPlayDatabase.TABLE_EPISODE_EVENT, null, values);
    }

    @NonNull
    public List<EpisodeEvent> getSince(long since) {
        return query("at >= ?", new String[]{String.valueOf(since)});
    }

    @NonNull
    public List<EpisodeEvent> getForEpisode(@NonNull String feedUrl, @NonNull String episodeKey) {
        return query("feed_url = ? AND episode_key = ?", new String[]{feedUrl, episodeKey});
    }

    public int prune(long now) {
        return database.getWritableDatabase().delete(SmartPlayDatabase.TABLE_EPISODE_EVENT, "at < ?",
                new String[]{String.valueOf(now - RETENTION_MS)});
    }

    @NonNull
    public static List<EpisodeEvent> filter(@NonNull List<EpisodeEvent> events, @NonNull Collection<String> types,
                                            boolean possiblyMissed) {
        List<EpisodeEvent> result = new ArrayList<>();
        for (EpisodeEvent event : events) {
            if (types.contains(event.event) && (!possiblyMissed || event.isPossiblyMissed())) {
                result.add(event);
            }
        }
        return result;
    }

    private List<EpisodeEvent> query(String selection, String[] selectionArgs) {
        List<EpisodeEvent> events = new ArrayList<>();
        try (Cursor cursor = database.getReadableDatabase().query(SmartPlayDatabase.TABLE_EPISODE_EVENT, COLUMNS,
                selection, selectionArgs, null, null, "at DESC, id DESC")) {
            while (cursor.moveToNext()) {
                events.add(new EpisodeEvent(cursor.getLong(0), cursor.getString(1), cursor.getString(2),
                        cursor.getString(3), cursor.getString(4), cursor.getString(5), cursor.getString(6),
                        cursor.getString(7), cursor.isNull(8) ? AudioRoute.UNKNOWN_VOLUME : cursor.getInt(8),
                        cursor.isNull(9) ? 0 : cursor.getLong(9), cursor.getString(10),
                        cursor.isNull(11) ? 0 : cursor.getFloat(11)));
            }
        }
        return events;
    }
}
