package de.danoeh.antennapod.smartplay;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import androidx.annotation.NonNull;

public class SmartPlayDatabase extends SQLiteOpenHelper {
    public static final String DATABASE_NAME = "SmartPlay.db";
    private static final int VERSION = 4;

    static final String TABLE_LIST = "smartplay_list";
    static final String TABLE_RULE = "smartplay_rule";
    static final String TABLE_QUEUED = "smartplay_queued";
    static final String TABLE_KEEP_LATEST = "feed_keep_latest";
    static final String TABLE_EPISODE_EVENT = "episode_event";
    static final String TABLE_EPISODE_META = "episode_meta";
    static final String TABLE_AUDIO_DEVICE_PROFILE = "audio_device_profile";

    private static final String CREATE_TABLE_LIST = "CREATE TABLE " + TABLE_LIST + " ("
            + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
            + "name TEXT NOT NULL,"
            + "is_default INTEGER NOT NULL DEFAULT 0,"
            + "include_in_progress INTEGER NOT NULL DEFAULT 1,"
            + "keep_manual_items INTEGER NOT NULL DEFAULT 1,"
            + "auto_regenerate INTEGER NOT NULL DEFAULT 1)";
    private static final String CREATE_TABLE_RULE = "CREATE TABLE " + TABLE_RULE + " ("
            + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
            + "list_id INTEGER NOT NULL REFERENCES " + TABLE_LIST + "(id) ON DELETE CASCADE,"
            + "position INTEGER NOT NULL,"
            + "source_type TEXT NOT NULL,"
            + "source_value TEXT,"
            + "count INTEGER NOT NULL DEFAULT 1,"
            + "pick_order TEXT NOT NULL,"
            + "enabled INTEGER NOT NULL DEFAULT 1)";
    private static final String CREATE_INDEX_RULE_LIST =
            "CREATE INDEX smartplay_rule_list ON " + TABLE_RULE + "(list_id, position)";
    private static final String CREATE_TABLE_QUEUED = "CREATE TABLE " + TABLE_QUEUED + " ("
            + "item_id INTEGER PRIMARY KEY)";
    private static final String CREATE_TABLE_KEEP_LATEST = "CREATE TABLE " + TABLE_KEEP_LATEST + " ("
            + "feed_url TEXT PRIMARY KEY,"
            + "keep_latest INTEGER NOT NULL)";
    private static final String CREATE_TABLE_EPISODE_EVENT = "CREATE TABLE " + TABLE_EPISODE_EVENT + " ("
            + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
            + "at INTEGER NOT NULL,"
            + "event TEXT NOT NULL,"
            + "feed_url TEXT NOT NULL,"
            + "episode_key TEXT NOT NULL,"
            + "feed_title TEXT,"
            + "episode_title TEXT,"
            + "reason TEXT,"
            + "audio_route TEXT,"
            + "volume_pct INTEGER,"
            + "listened_ms INTEGER,"
            + "device_name TEXT,"
            + "speed REAL)";
    private static final String CREATE_INDEX_EPISODE_EVENT_AT =
            "CREATE INDEX episode_event_at ON " + TABLE_EPISODE_EVENT + "(at)";
    private static final String CREATE_INDEX_EPISODE_EVENT_EPISODE =
            "CREATE INDEX episode_event_episode ON " + TABLE_EPISODE_EVENT + "(episode_key, event, at)";

    private static SmartPlayDatabase instance;

    private static final String CREATE_TABLE_EPISODE_META = "CREATE TABLE " + TABLE_EPISODE_META + " ("
            + "feed_url TEXT NOT NULL,"
            + "episode_key TEXT NOT NULL,"
            + "episode_number INTEGER,"
            + "season INTEGER,"
            + "PRIMARY KEY (feed_url, episode_key))";

    private static final String CREATE_TABLE_AUDIO_DEVICE_PROFILE = "CREATE TABLE " + TABLE_AUDIO_DEVICE_PROFILE + " ("
            + "device_key TEXT PRIMARY KEY,"
            + "display_name TEXT NOT NULL,"
            + "category TEXT NOT NULL,"
            + "speed_pct INTEGER,"
            + "last_seen INTEGER NOT NULL,"
            + "category_guessed INTEGER NOT NULL DEFAULT 0)";

    SmartPlayDatabase(@NonNull Context context) {
        super(context.getApplicationContext(), DATABASE_NAME, null, VERSION);
    }

    static synchronized SmartPlayDatabase getInstance(@NonNull Context context) {
        if (instance == null) {
            instance = new SmartPlayDatabase(context);
        }
        return instance;
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(CREATE_TABLE_LIST);
        db.execSQL(CREATE_TABLE_RULE);
        db.execSQL(CREATE_INDEX_RULE_LIST);
        db.execSQL(CREATE_TABLE_QUEUED);
        db.execSQL(CREATE_TABLE_KEEP_LATEST);
        db.execSQL(CREATE_TABLE_EPISODE_EVENT);
        db.execSQL(CREATE_INDEX_EPISODE_EVENT_AT);
        db.execSQL(CREATE_INDEX_EPISODE_EVENT_EPISODE);
        db.execSQL(CREATE_TABLE_EPISODE_META);
        db.execSQL(CREATE_TABLE_AUDIO_DEVICE_PROFILE);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL(CREATE_TABLE_EPISODE_META);
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE " + TABLE_EPISODE_EVENT + " ADD COLUMN device_name TEXT");
            db.execSQL("ALTER TABLE " + TABLE_EPISODE_EVENT + " ADD COLUMN speed REAL");
            db.execSQL(CREATE_TABLE_AUDIO_DEVICE_PROFILE);
        } else if (oldVersion < 4) {
            db.execSQL("ALTER TABLE " + TABLE_AUDIO_DEVICE_PROFILE
                    + " ADD COLUMN category_guessed INTEGER NOT NULL DEFAULT 0");
            db.execSQL("UPDATE " + TABLE_AUDIO_DEVICE_PROFILE + " SET category_guessed = 1"
                    + " WHERE device_key LIKE 'bt:%' AND category = 'EARBUDS'");
        }
    }
}
