package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.preference.ListPreference;

import java.util.Arrays;
import java.util.TreeSet;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.smartplay.SmartPlayRepository;
import de.danoeh.antennapod.smartplay.SmartPlayTriggerImpl;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

public class KeepLatestPreference {
    private static final String TAG = "KeepLatestPreference";
    private static final int OFF = 0;

    private KeepLatestPreference() {
    }

    public static void setup(@NonNull ListPreference preference, @NonNull Feed feed) {
        if (feed.isLocalFeed()) {
            preference.setVisible(false);
            return;
        }
        Context context = preference.getContext().getApplicationContext();
        SmartPlayRepository repository = new SmartPlayRepository(context);
        String feedUrl = feed.getDownloadUrl();
        preference.setEnabled(false);
        Single.fromCallable(
                () -> {
                    Integer keepLatest = repository.getKeepLatest().get(feedUrl);
                    return keepLatest == null ? Integer.valueOf(OFF) : keepLatest;
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(keepLatest -> {
                    show(preference, keepLatest);
                    preference.setEnabled(true);
                }, error -> Log.e(TAG, Log.getStackTraceString(error)));
        preference.setOnPreferenceChangeListener((changed, newValue) -> {
            int keepLatest = Integer.parseInt((String) newValue);
            Completable.fromAction(
                    () -> {
                        if (keepLatest == OFF) {
                            repository.removeKeepLatest(feedUrl);
                        } else {
                            repository.setKeepLatest(feedUrl, keepLatest);
                            SmartPlayTriggerImpl.schedule(context);
                        }
                    })
                    .subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread())
                    .subscribe(() -> show(preference, keepLatest),
                            error -> Log.e(TAG, Log.getStackTraceString(error)));
            return false;
        });
    }

    private static void show(ListPreference preference, int keepLatest) {
        Context context = preference.getContext();
        TreeSet<Integer> values = new TreeSet<>(Arrays.asList(OFF, 1, 2, 3, 5, 7, 10));
        values.add(keepLatest);
        String[] entries = new String[values.size()];
        String[] entryValues = new String[values.size()];
        int i = 0;
        for (int value : values) {
            entries[i] = value == OFF ? context.getString(R.string.keep_latest_off)
                    : context.getResources().getQuantityString(R.plurals.num_episodes, value, value);
            entryValues[i] = String.valueOf(value);
            i++;
        }
        preference.setEntries(entries);
        preference.setEntryValues(entryValues);
        preference.setValue(String.valueOf(keepLatest));
        preference.setSummary(keepLatest == OFF ? context.getString(R.string.keep_latest_off)
                : context.getResources().getQuantityString(R.plurals.keep_latest_summary, keepLatest, keepLatest));
    }
}
