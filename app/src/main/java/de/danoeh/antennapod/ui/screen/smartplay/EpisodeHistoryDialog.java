package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Collections;
import java.util.List;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.smartplay.EpisodeActivityLogImpl;
import de.danoeh.antennapod.smartplay.EpisodeEvent;
import de.danoeh.antennapod.smartplay.EpisodeHistory;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

public class EpisodeHistoryDialog {
    private static final String TAG = "EpisodeHistoryDialog";

    private EpisodeHistoryDialog() {
    }

    public static boolean onMenuItemClick(@NonNull Fragment fragment, int menuItemId, @NonNull FeedItem item) {
        if (menuItemId != R.id.episode_history_item) {
            return false;
        }
        Context context = fragment.requireContext();
        String key = EpisodeActivityLogImpl.episodeKey(item);
        String feedUrl = item.getFeed() == null ? null : item.getFeed().getDownloadUrl();
        Single.fromCallable(() -> key == null || feedUrl == null ? Collections.<EpisodeEvent>emptyList()
                        : new EpisodeHistory(context).getForEpisode(feedUrl, key))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(events -> {
                    if (fragment.isAdded()) {
                        show(context, item, events);
                    }
                }, error -> Log.e(TAG, Log.getStackTraceString(error)));
        return true;
    }

    private static void show(Context context, FeedItem item, List<EpisodeEvent> events) {
        StringBuilder message = new StringBuilder()
                .append(summary(context, R.string.episode_history_last_downloaded,
                        last(events, EpisodeEvent.DOWNLOADED)))
                .append('\n')
                .append(summary(context, R.string.episode_history_last_played, lastPlayed(events)))
                .append('\n')
                .append(summary(context, R.string.episode_history_last_marked,
                        last(events, EpisodeEvent.MARKED_PLAYED)))
                .append('\n')
                .append(summary(context, R.string.episode_history_last_deleted, last(events, EpisodeEvent.DELETED)));
        for (EpisodeEvent event : events) {
            message.append("\n\n").append(EpisodeHistoryText.detail(context, event, true));
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(item.getTitle())
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private static String summary(Context context, int resId, @Nullable EpisodeEvent event) {
        if (event == null) {
            return context.getString(resId, context.getString(R.string.episode_history_never));
        }
        String text = event.isPlayback() ? EpisodeHistoryText.detail(context, event, true)
                : EpisodeHistoryText.dateTime(context, event.at);
        return context.getString(resId, text);
    }

    @Nullable
    private static EpisodeEvent last(List<EpisodeEvent> events, String type) {
        for (EpisodeEvent event : events) {
            if (type.equals(event.event)) {
                return event;
            }
        }
        return null;
    }

    @Nullable
    private static EpisodeEvent lastPlayed(List<EpisodeEvent> events) {
        for (EpisodeEvent event : events) {
            if (event.isPlayback()) {
                return event;
            }
        }
        return null;
    }
}
