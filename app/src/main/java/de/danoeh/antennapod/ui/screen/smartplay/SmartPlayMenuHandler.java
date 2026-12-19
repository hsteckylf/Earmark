package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.greenrobot.eventbus.EventBus;

import java.util.List;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.actionbutton.PlayActionButton;
import de.danoeh.antennapod.actionbutton.PlayLocalActionButton;
import de.danoeh.antennapod.actionbutton.StreamActionButton;
import de.danoeh.antennapod.activity.MainActivity;
import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.smartplay.DeviceSpeedImpl;
import de.danoeh.antennapod.smartplay.SmartPlayGenerator;
import de.danoeh.antennapod.smartplay.SmartPlayList;
import de.danoeh.antennapod.smartplay.SmartPlayRepository;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.ui.screen.preferences.PreferenceActivity;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

public class SmartPlayMenuHandler {
    private static final String TAG = "SmartPlayMenuHandler";
    private static final String EXTRA_PLAY = "smartplay_play";

    private SmartPlayMenuHandler() {
    }

    public static void handleIntent(@NonNull MainActivity activity, @NonNull Intent intent) {
        if (intent.getBooleanExtra(EXTRA_PLAY, false)) {
            play(activity);
        }
        String deviceKey = intent.getStringExtra(DeviceSpeedImpl.EXTRA_DEVICE_KEY);
        if (deviceKey != null) {
            intent.removeExtra(DeviceSpeedImpl.EXTRA_DEVICE_KEY);
            activity.startActivity(new Intent(activity, PreferenceActivity.class)
                    .putExtra(PreferenceActivity.OPEN_PLAYBACK_SETTINGS, true)
                    .putExtra(DeviceSpeedImpl.EXTRA_DEVICE_KEY, deviceKey));
        }
    }

    public static boolean onMenuItemClick(@NonNull MainActivity activity, int itemId) {
        if (itemId == R.id.smartplay_edit) {
            activity.loadChildFragment(new SmartPlayListFragment());
            return true;
        } else if (itemId == R.id.smartplay_generate) {
            chooseListAndGenerate(activity);
            return true;
        } else if (itemId == R.id.smartplay_play) {
            play(activity);
            return true;
        } else if (itemId == R.id.episode_history) {
            activity.loadChildFragment(new EpisodeHistoryFragment());
            return true;
        }
        return false;
    }

    private static void play(MainActivity activity) {
        Context context = activity.getApplicationContext();
        Maybe.fromCallable(
                () -> {
                    FeedMedia current = DBReader.getFeedMedia(PlaybackPreferences.getCurrentlyPlayingFeedMediaId());
                    if (current != null && current.getItem() != null) {
                        return current.getItem();
                    }
                    List<FeedItem> queue = DBReader.getQueue();
                    return queue.isEmpty() ? null : queue.get(0);
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(item -> {
                    if (!activity.isFinishing()) {
                        playItem(activity, item);
                    }
                }, SmartPlayMenuHandler::showError, () -> EventBus.getDefault().post(new MessageEvent(
                        context.getString(R.string.smartplay_queue_empty))));
    }

    private static void playItem(MainActivity activity, FeedItem item) {
        if (item.getFeed().isLocalFeed()) {
            new PlayLocalActionButton(item).onClick(activity);
        } else if (item.isDownloaded()) {
            new PlayActionButton(item).onClick(activity);
        } else {
            new StreamActionButton(item).onClick(activity);
        }
    }

    private static void chooseListAndGenerate(MainActivity activity) {
        SmartPlayRepository repository = new SmartPlayRepository(activity);
        Single.fromCallable(repository::getLists)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(lists -> {
                    if (activity.isFinishing() || activity.getSupportFragmentManager().isStateSaved()) {
                        return;
                    }
                    if (lists.isEmpty()) {
                        activity.loadChildFragment(new SmartPlayListFragment());
                    } else if (lists.size() == 1) {
                        generate(activity.getApplicationContext(), repository, lists.get(0));
                    } else {
                        showChooser(activity, repository, lists);
                    }
                }, SmartPlayMenuHandler::showError);
    }

    private static void showChooser(MainActivity activity, SmartPlayRepository repository,
                                    List<SmartPlayList> lists) {
        for (int i = 1; i < lists.size(); i++) {
            if (lists.get(i).isDefault()) {
                lists.add(0, lists.remove(i));
            }
        }
        String[] names = new String[lists.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = lists.get(i).getName();
        }
        Context context = activity.getApplicationContext();
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.smartplay_generate)
                .setItems(names, (dialog, which) -> generate(context, repository, lists.get(which)))
                .setNegativeButton(R.string.cancel_label, null)
                .show();
    }

    private static void generate(Context context, SmartPlayRepository repository, SmartPlayList list) {
        boolean changesSettings = SmartPlayGenerator.hasConflictingSettings();
        Completable.fromAction(() -> SmartPlayGenerator.generate(context, repository, list).get())
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    if (!changesSettings) {
                        EventBus.getDefault().post(new MessageEvent(
                                context.getString(R.string.smartplay_generated, list.getName())));
                    }
                }, SmartPlayMenuHandler::showError);
    }

    private static void showError(Throwable error) {
        Log.e(TAG, Log.getStackTraceString(error));
        EventBus.getDefault().post(new MessageEvent(error.getLocalizedMessage()));
    }
}
