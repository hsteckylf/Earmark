package de.danoeh.antennapod.smartplay;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import androidx.annotation.NonNull;

import de.danoeh.antennapod.smartplay.serviceinterface.EpisodeMetaCollector;
import de.danoeh.antennapod.smartplay.serviceinterface.FeedUrlListener;

public class FeedMoves extends FeedUrlListener {
    private static final String TAG = "FeedMoves";

    private final SmartPlayDatabase database;

    public FeedMoves(@NonNull Context context) {
        this(SmartPlayDatabase.getInstance(context));
    }

    FeedMoves(@NonNull SmartPlayDatabase database) {
        this.database = database;
    }

    @Override
    public void onFeedUrlChanged(String original, String updated) {
        if (original == null || updated == null || original.equals(updated)) {
            return;
        }
        try {
            SQLiteDatabase db = database.getWritableDatabase();
            db.beginTransaction();
            try {
                ContentValues rule = new ContentValues();
                rule.put("source_value", updated);
                db.update(SmartPlayDatabase.TABLE_RULE, rule, "source_type = ? AND source_value = ?",
                        new String[]{SourceType.FEED.name(), original});
                ContentValues feedUrl = new ContentValues();
                feedUrl.put("feed_url", updated);
                db.updateWithOnConflict(SmartPlayDatabase.TABLE_KEEP_LATEST, feedUrl, "feed_url = ?",
                        new String[]{original}, SQLiteDatabase.CONFLICT_REPLACE);
                db.update(SmartPlayDatabase.TABLE_EPISODE_EVENT, feedUrl, "feed_url = ?", new String[]{original});
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        } catch (RuntimeException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
        if (EpisodeMetaCollector.getInstance() instanceof EpisodeNumbers) {
            ((EpisodeNumbers) EpisodeMetaCollector.getInstance()).onFeedMoved(original, updated);
        }
    }
}
