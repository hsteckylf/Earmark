package de.danoeh.antennapod.smartplay;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class SmartPlayRepository {
    private static final String WHERE_ID = "id = ?";

    private final SmartPlayDatabase database;

    public SmartPlayRepository(@NonNull Context context) {
        this(SmartPlayDatabase.getInstance(context));
    }

    SmartPlayRepository(@NonNull SmartPlayDatabase database) {
        this.database = database;
    }

    @NonNull
    SmartPlayDatabase getDatabase() {
        return database;
    }

    @NonNull
    public List<SmartPlayList> getLists() {
        return queryLists(null, null);
    }

    @Nullable
    public SmartPlayList getList(long listId) {
        List<SmartPlayList> lists = queryLists(WHERE_ID, args(listId));
        return lists.isEmpty() ? null : lists.get(0);
    }

    @Nullable
    public SmartPlayList getDefaultList() {
        List<SmartPlayList> lists = getLists();
        for (SmartPlayList list : lists) {
            if (list.isDefault()) {
                return list;
            }
        }
        return lists.isEmpty() ? null : lists.get(0);
    }

    public void insertList(@NonNull SmartPlayList list) {
        runInTransaction(db -> {
            clearOtherDefaults(db, list);
            list.setId(db.insertOrThrow(SmartPlayDatabase.TABLE_LIST, null, toValues(list)));
            for (int i = 0; i < list.getRules().size(); i++) {
                insertRuleAt(db, list.getId(), list.getRules().get(i), i);
            }
        });
    }

    public void updateList(@NonNull SmartPlayList list) {
        runInTransaction(db -> {
            clearOtherDefaults(db, list);
            db.update(SmartPlayDatabase.TABLE_LIST, toValues(list), WHERE_ID, args(list.getId()));
        });
    }

    public void saveList(@NonNull SmartPlayList list) {
        if (list.getId() == 0) {
            insertList(list);
            return;
        }
        runInTransaction(db -> {
            updateList(list);
            db.delete(SmartPlayDatabase.TABLE_RULE, "list_id = ?", args(list.getId()));
            for (int i = 0; i < list.getRules().size(); i++) {
                insertRuleAt(db, list.getId(), list.getRules().get(i), i);
            }
        });
    }

    public void deleteList(long listId) {
        database.getWritableDatabase().delete(SmartPlayDatabase.TABLE_LIST, WHERE_ID, args(listId));
    }

    @NonNull
    public List<SmartPlayRule> getRules(long listId) {
        List<SmartPlayRule> rules = new ArrayList<>();
        try (Cursor cursor = database.getReadableDatabase().query(SmartPlayDatabase.TABLE_RULE, null,
                "list_id = ?", args(listId), null, null, "position")) {
            while (cursor.moveToNext()) {
                rules.add(toRule(cursor));
            }
        }
        return rules;
    }

    public void insertRule(long listId, @NonNull SmartPlayRule rule) {
        runInTransaction(db -> insertRuleAt(db, listId, rule, getRules(listId).size()));
    }

    public void updateRule(@NonNull SmartPlayRule rule) {
        ContentValues values = toValues(rule);
        values.remove("list_id");
        values.remove("position");
        database.getWritableDatabase().update(SmartPlayDatabase.TABLE_RULE, values, WHERE_ID, args(rule.getId()));
    }

    public void deleteRule(@NonNull SmartPlayRule rule) {
        runInTransaction(db -> {
            db.delete(SmartPlayDatabase.TABLE_RULE, WHERE_ID, args(rule.getId()));
            writePositions(db, getRules(rule.getListId()));
        });
    }

    public void moveRule(long listId, int from, int to) {
        runInTransaction(db -> {
            List<SmartPlayRule> rules = getRules(listId);
            rules.add(to, rules.remove(from));
            writePositions(db, rules);
        });
    }

    @NonNull
    public Set<Long> getQueuedBySmartPlay() {
        Set<Long> itemIds = new HashSet<>();
        try (Cursor cursor = database.getReadableDatabase().query(SmartPlayDatabase.TABLE_QUEUED,
                new String[]{"item_id"}, null, null, null, null, null)) {
            while (cursor.moveToNext()) {
                itemIds.add(cursor.getLong(0));
            }
        }
        return itemIds;
    }

    public void setQueuedBySmartPlay(@NonNull Set<Long> itemIds) {
        runInTransaction(db -> {
            db.delete(SmartPlayDatabase.TABLE_QUEUED, null, null);
            for (long itemId : itemIds) {
                ContentValues values = new ContentValues();
                values.put("item_id", itemId);
                db.insertOrThrow(SmartPlayDatabase.TABLE_QUEUED, null, values);
            }
        });
    }

    @NonNull
    public Map<String, Integer> getKeepLatest() {
        Map<String, Integer> keepLatest = new LinkedHashMap<>();
        try (Cursor cursor = database.getReadableDatabase().query(SmartPlayDatabase.TABLE_KEEP_LATEST,
                new String[]{"feed_url", "keep_latest"}, null, null, null, null, "feed_url")) {
            while (cursor.moveToNext()) {
                keepLatest.put(cursor.getString(0), cursor.getInt(1));
            }
        }
        return keepLatest;
    }

    public void setKeepLatest(@NonNull String feedUrl, int keepLatest) {
        ContentValues values = new ContentValues();
        values.put("feed_url", feedUrl);
        values.put("keep_latest", keepLatest);
        database.getWritableDatabase().insertWithOnConflict(SmartPlayDatabase.TABLE_KEEP_LATEST, null, values,
                SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void removeKeepLatest(@NonNull String feedUrl) {
        database.getWritableDatabase().delete(SmartPlayDatabase.TABLE_KEEP_LATEST, "feed_url = ?",
                new String[]{feedUrl});
    }

    void importAll(@NonNull List<SmartPlayList> lists, @NonNull Map<String, Integer> keepLatest) {
        runInTransaction(db -> {
            for (SmartPlayList list : lists) {
                db.delete(SmartPlayDatabase.TABLE_LIST, "name = ?", new String[]{list.getName()});
            }
            for (SmartPlayList list : lists) {
                insertList(list);
            }
            for (Map.Entry<String, Integer> entry : keepLatest.entrySet()) {
                setKeepLatest(entry.getKey(), entry.getValue());
            }
        });
    }

    private List<SmartPlayList> queryLists(@Nullable String selection, @Nullable String[] selectionArgs) {
        List<SmartPlayList> lists = new ArrayList<>();
        try (Cursor cursor = database.getReadableDatabase().query(SmartPlayDatabase.TABLE_LIST, null,
                selection, selectionArgs, null, null, "id")) {
            while (cursor.moveToNext()) {
                SmartPlayList list = new SmartPlayList(cursor.getString(cursor.getColumnIndexOrThrow("name")));
                list.setId(cursor.getLong(cursor.getColumnIndexOrThrow("id")));
                list.setDefault(getBoolean(cursor, "is_default"));
                list.setIncludeInProgress(getBoolean(cursor, "include_in_progress"));
                list.setKeepManualItems(getBoolean(cursor, "keep_manual_items"));
                list.setAutoRegenerate(getBoolean(cursor, "auto_regenerate"));
                list.getRules().addAll(getRules(list.getId()));
                lists.add(list);
            }
        }
        return lists;
    }

    private void runInTransaction(Operation operation) {
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            operation.run(db);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static void clearOtherDefaults(SQLiteDatabase db, SmartPlayList list) {
        if (list.isDefault()) {
            ContentValues values = new ContentValues();
            values.put("is_default", false);
            db.update(SmartPlayDatabase.TABLE_LIST, values, null, null);
        }
    }

    private static void insertRuleAt(SQLiteDatabase db, long listId, SmartPlayRule rule, int position) {
        rule.setListId(listId);
        rule.setPosition(position);
        rule.setId(db.insertOrThrow(SmartPlayDatabase.TABLE_RULE, null, toValues(rule)));
    }

    private static void writePositions(SQLiteDatabase db, List<SmartPlayRule> rules) {
        for (int i = 0; i < rules.size(); i++) {
            ContentValues values = new ContentValues();
            values.put("position", i);
            db.update(SmartPlayDatabase.TABLE_RULE, values, WHERE_ID, args(rules.get(i).getId()));
        }
    }

    private static ContentValues toValues(SmartPlayList list) {
        ContentValues values = new ContentValues();
        values.put("name", list.getName());
        values.put("is_default", list.isDefault());
        values.put("include_in_progress", list.isIncludeInProgress());
        values.put("keep_manual_items", list.isKeepManualItems());
        values.put("auto_regenerate", list.isAutoRegenerate());
        return values;
    }

    private static ContentValues toValues(SmartPlayRule rule) {
        ContentValues values = new ContentValues();
        values.put("list_id", rule.getListId());
        values.put("position", rule.getPosition());
        values.put("source_type", rule.getSourceType().name());
        values.put("source_value", rule.getSourceValue());
        values.put("count", rule.getCount());
        values.put("pick_order", rule.getPickOrder().name());
        values.put("enabled", rule.isEnabled());
        return values;
    }

    private static SmartPlayRule toRule(Cursor cursor) {
        SmartPlayRule rule = new SmartPlayRule(
                SourceType.valueOf(cursor.getString(cursor.getColumnIndexOrThrow("source_type"))),
                cursor.getString(cursor.getColumnIndexOrThrow("source_value")),
                cursor.getInt(cursor.getColumnIndexOrThrow("count")),
                PickOrder.valueOf(cursor.getString(cursor.getColumnIndexOrThrow("pick_order"))));
        rule.setId(cursor.getLong(cursor.getColumnIndexOrThrow("id")));
        rule.setListId(cursor.getLong(cursor.getColumnIndexOrThrow("list_id")));
        rule.setPosition(cursor.getInt(cursor.getColumnIndexOrThrow("position")));
        rule.setEnabled(getBoolean(cursor, "enabled"));
        return rule;
    }

    private static boolean getBoolean(Cursor cursor, String column) {
        return cursor.getInt(cursor.getColumnIndexOrThrow(column)) != 0;
    }

    private static String[] args(long id) {
        return new String[]{String.valueOf(id)};
    }

    private interface Operation {
        void run(SQLiteDatabase db);
    }
}
