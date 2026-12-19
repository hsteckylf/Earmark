package de.danoeh.antennapod.smartplay;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

public class AudioDeviceProfiles {
    private static final String[] COLUMNS = {"device_key", "display_name", "category", "speed_pct", "last_seen",
        "category_guessed"};

    public static class Profile {
        @NonNull
        public final String key;
        @NonNull
        public final String displayName;
        @NonNull
        public final String category;
        @Nullable
        public final Integer speedPercent;
        public final long lastSeen;
        public final boolean categoryGuessed;

        public Profile(@NonNull String key, @NonNull String displayName, @NonNull String category,
                       @Nullable Integer speedPercent, long lastSeen, boolean categoryGuessed) {
            this.key = key;
            this.displayName = displayName;
            this.category = category;
            this.speedPercent = speedPercent;
            this.lastSeen = lastSeen;
            this.categoryGuessed = categoryGuessed;
        }
    }

    private final SmartPlayDatabase database;

    public AudioDeviceProfiles(@NonNull Context context) {
        this(SmartPlayDatabase.getInstance(context));
    }

    AudioDeviceProfiles(@NonNull SmartPlayDatabase database) {
        this.database = database;
    }

    @Nullable
    public Profile get(@NonNull String key) {
        List<Profile> profiles = query("device_key = ?", new String[]{key});
        return profiles.isEmpty() ? null : profiles.get(0);
    }

    @NonNull
    public List<Profile> getAll() {
        return query(null, null);
    }

    boolean touch(@NonNull AudioOutput output, long now) {
        SQLiteDatabase db = database.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("display_name", output.name);
        values.put("last_seen", now);
        if (db.update(SmartPlayDatabase.TABLE_AUDIO_DEVICE_PROFILE, values, "device_key = ?",
                new String[]{output.key}) > 0) {
            if (output.categoryKnown) {
                ContentValues identified = new ContentValues();
                identified.put("category", output.category);
                identified.put("category_guessed", false);
                db.update(SmartPlayDatabase.TABLE_AUDIO_DEVICE_PROFILE, identified,
                        "device_key = ? AND category_guessed = 1", new String[]{output.key});
            }
            return false;
        }
        values.put("device_key", output.key);
        values.put("category", output.category);
        values.put("category_guessed", !output.categoryKnown);
        db.insert(SmartPlayDatabase.TABLE_AUDIO_DEVICE_PROFILE, null, values);
        return true;
    }

    public void setCategory(@NonNull String key, @NonNull String category) {
        ContentValues values = new ContentValues();
        values.put("category", category);
        values.put("category_guessed", false);
        update(key, values);
    }

    public void setSpeedPercent(@NonNull String key, @Nullable Integer speedPercent) {
        ContentValues values = new ContentValues();
        values.put("speed_pct", speedPercent);
        update(key, values);
    }

    public void delete(@NonNull String key) {
        database.getWritableDatabase().delete(SmartPlayDatabase.TABLE_AUDIO_DEVICE_PROFILE, "device_key = ?",
                new String[]{key});
    }

    void put(@NonNull Profile profile) {
        ContentValues values = new ContentValues();
        values.put("device_key", profile.key);
        values.put("display_name", profile.displayName);
        values.put("category", profile.category);
        values.put("speed_pct", profile.speedPercent);
        values.put("last_seen", profile.lastSeen);
        values.put("category_guessed", profile.categoryGuessed);
        database.getWritableDatabase().insertWithOnConflict(SmartPlayDatabase.TABLE_AUDIO_DEVICE_PROFILE, null,
                values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    private void update(String key, ContentValues values) {
        database.getWritableDatabase().update(SmartPlayDatabase.TABLE_AUDIO_DEVICE_PROFILE, values,
                "device_key = ?", new String[]{key});
    }

    private List<Profile> query(String selection, String[] selectionArgs) {
        List<Profile> profiles = new ArrayList<>();
        try (Cursor cursor = database.getReadableDatabase().query(SmartPlayDatabase.TABLE_AUDIO_DEVICE_PROFILE,
                COLUMNS, selection, selectionArgs, null, null, "last_seen DESC, device_key")) {
            while (cursor.moveToNext()) {
                profiles.add(new Profile(cursor.getString(0), cursor.getString(1), cursor.getString(2),
                        cursor.isNull(3) ? null : cursor.getInt(3), cursor.getLong(4),
                        cursor.getInt(5) != 0));
            }
        }
        return profiles;
    }
}
