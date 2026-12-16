package de.danoeh.antennapod.smartplay;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.smartplay.serviceinterface.EpisodeMetaCollector;

public class EpisodeNumbers extends EpisodeMetaCollector {
    private static final String TAG = "EpisodeNumbers";
    static final String EPISODE = "episode";
    static final String SEASON = "season";
    private static final int BATCH = 200;
    private static final Pattern DIGITS = Pattern.compile("\\d{1,9}");
    private static final Pattern[] TITLE_PATTERNS = {
        Pattern.compile("#\\s?(\\d{1,6})\\b"),
        Pattern.compile("\\b(?:Ep\\.?|Episode)\\s*(\\d{1,6})\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("^\\s*(?:\\p{L}[\\p{L}\\p{N}]*\\s+)?(\\d{3,4})\\b"),
        Pattern.compile("\\b(\\d{3,4})\\s*$")};
    private static final int YEAR_PATTERNS_FROM = 2;

    private static final class Row {
        final FeedItem item;
        Long number;
        Long season;

        Row(FeedItem item) {
            this.item = item;
        }
    }

    private static final class Resolved {
        final String feedUrl;
        final String key;
        final Long number;
        final Long season;

        Resolved(String feedUrl, String key, Long number, Long season) {
            this.feedUrl = feedUrl;
            this.key = key;
            this.number = number;
            this.season = season;
        }
    }

    private final SmartPlayDatabase database;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Map<Feed, Row> current = new IdentityHashMap<>();
    private final List<Resolved> resolved = new ArrayList<>();
    private final Map<String, String> moved = new HashMap<>();

    public EpisodeNumbers(@NonNull Context context) {
        this(SmartPlayDatabase.getInstance(context));
    }

    EpisodeNumbers(@NonNull SmartPlayDatabase database) {
        this.database = database;
    }

    @Override
    public synchronized void onItunesElement(String localName, String content, FeedItem item) {
        try {
            boolean episode = EPISODE.equals(localName);
            if ((!episode && !SEASON.equals(localName)) || item == null || item.getFeed() == null
                    || content == null || !DIGITS.matcher(content.trim()).matches()) {
                return;
            }
            Row row = current.get(item.getFeed());
            if (row == null || row.item != item) {
                if (row != null) {
                    finish(row);
                }
                row = new Row(item);
                current.put(item.getFeed(), row);
            }
            long value = Long.parseLong(content.trim());
            if (episode) {
                row.number = value;
            } else {
                row.season = value;
            }
            if (resolved.size() >= BATCH) {
                write();
            }
        } catch (RuntimeException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

    public synchronized void flush() {
        for (Row row : current.values()) {
            finish(row);
        }
        current.clear();
        write();
    }

    public synchronized void onFeedMoved(String original, String updated) {
        moved.put(original, updated);
        for (int i = 0; i < resolved.size(); i++) {
            Resolved row = resolved.get(i);
            if (original.equals(row.feedUrl)) {
                resolved.set(i, new Resolved(updated, row.key, row.number, row.season));
            }
        }
        executor.execute(() -> rename(original, updated));
    }

    void drain() throws ExecutionException, InterruptedException {
        executor.submit(() -> { }).get();
    }

    private void finish(Row row) {
        String key = EpisodeActivityLogImpl.episodeKey(row.item);
        if (key != null && row.number != null) {
            String feedUrl = currentUrl(row.item.getFeed().getDownloadUrl());
            resolved.add(new Resolved(feedUrl, key, row.number, row.season));
        }
    }

    private String currentUrl(String url) {
        for (int i = 0; i < moved.size() && moved.containsKey(url); i++) {
            url = moved.get(url);
        }
        return url;
    }

    private void rename(String original, String updated) {
        try {
            ContentValues values = new ContentValues();
            values.put("feed_url", updated);
            database.getWritableDatabase().updateWithOnConflict(SmartPlayDatabase.TABLE_EPISODE_META, values,
                    "feed_url = ?", new String[]{original}, SQLiteDatabase.CONFLICT_REPLACE);
        } catch (RuntimeException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

    private void write() {
        if (resolved.isEmpty()) {
            return;
        }
        List<Resolved> rows = new ArrayList<>(resolved);
        resolved.clear();
        executor.execute(() -> store(rows));
    }

    private void store(List<Resolved> rows) {
        try {
            SQLiteDatabase db = database.getWritableDatabase();
            db.beginTransaction();
            try {
                for (Resolved row : rows) {
                    ContentValues values = new ContentValues();
                    values.put("feed_url", row.feedUrl);
                    values.put("episode_key", row.key);
                    values.put("episode_number", row.number);
                    values.put("season", row.season);
                    db.insertWithOnConflict(SmartPlayDatabase.TABLE_EPISODE_META, null, values,
                            SQLiteDatabase.CONFLICT_REPLACE);
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        } catch (RuntimeException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

    @Nullable
    public static String find(@NonNull Context context, @Nullable FeedItem item) {
        return find(SmartPlayDatabase.getInstance(context), item);
    }

    @Nullable
    static String find(@NonNull SmartPlayDatabase database, @Nullable FeedItem item) {
        if (item == null) {
            return null;
        }
        String key = EpisodeActivityLogImpl.episodeKey(item);
        if (key != null) {
            try (Cursor cursor = database.getReadableDatabase().query(SmartPlayDatabase.TABLE_EPISODE_META,
                    new String[]{"episode_number"}, "feed_url = ? AND episode_key = ?",
                    new String[]{item.getFeed().getDownloadUrl(), key}, null, null, null)) {
                if (cursor.moveToFirst() && !cursor.isNull(0)) {
                    return String.valueOf(cursor.getLong(0));
                }
            }
        }
        return fromTitle(item.getTitle());
    }

    @Nullable
    public static String fromTitle(@Nullable String title) {
        if (title == null) {
            return null;
        }
        for (int i = 0; i < TITLE_PATTERNS.length; i++) {
            Matcher matcher = TITLE_PATTERNS[i].matcher(title);
            if (matcher.find()) {
                String number = matcher.group(1);
                if (i >= YEAR_PATTERNS_FROM && isYear(number)) {
                    continue;
                }
                return String.valueOf(Long.parseLong(number));
            }
        }
        return null;
    }

    private static boolean isYear(String number) {
        int value = Integer.parseInt(number);
        return value >= 1900 && value <= 2099;
    }
}
