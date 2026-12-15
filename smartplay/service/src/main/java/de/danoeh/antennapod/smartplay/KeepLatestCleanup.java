package de.danoeh.antennapod.smartplay;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.model.feed.SortOrder;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;

class KeepLatestCleanup {
    private static final String TAG = "KeepLatestCleanup";

    private KeepLatestCleanup() {
    }

    static void run(@NonNull Context context, @NonNull SmartPlayRepository repository, @NonNull EpisodeHistory history)
            throws ExecutionException, InterruptedException {
        Map<String, Integer> keepLatest = repository.getKeepLatest();
        if (keepLatest.isEmpty()) {
            return;
        }
        List<FeedItem> downloaded = DBReader.getEpisodes(0, Integer.MAX_VALUE,
                new FeedItemFilter(FeedItemFilter.DOWNLOADED, FeedItemFilter.INCLUDE_SUBSCRIBED),
                SortOrder.DATE_NEW_OLD);
        for (Map.Entry<String, Integer> entry : keepLatest.entrySet()) {
            for (FeedItem item : select(downloaded, entry.getKey(), entry.getValue())) {
                if (!isReplayed(history, item)) {
                    delete(context, item);
                }
            }
        }
    }

    @NonNull
    static List<FeedItem> select(@NonNull List<FeedItem> downloaded, @NonNull String feedUrl, int keepLatest) {
        List<FeedItem> episodes = new ArrayList<>();
        for (FeedItem item : downloaded) {
            Feed feed = item.getFeed();
            if (item.isDownloaded() && feed != null && feed.getState() == Feed.STATE_SUBSCRIBED
                    && !feed.isLocalFeed() && feedUrl.equals(feed.getDownloadUrl())) {
                episodes.add(item);
            }
        }
        if (keepLatest < 1 || episodes.size() <= keepLatest) {
            return Collections.emptyList();
        }
        Collections.sort(episodes, SmartPlayGenerator.LATEST);
        List<FeedItem> result = new ArrayList<>();
        for (FeedItem item : episodes.subList(keepLatest, episodes.size())) {
            if (!item.isTagged(FeedItem.TAG_FAVORITE)) {
                result.add(item);
            }
        }
        return result;
    }

    static boolean isReplayed(@NonNull EpisodeHistory history, @NonNull FeedItem item) {
        String key = EpisodeActivityLogImpl.episodeKey(item);
        if (item.isPlayed() || key == null) {
            return false;
        }
        for (EpisodeEvent event : history.getForEpisode(item.getFeed().getDownloadUrl(), key)) {
            if (EpisodeEvent.MARKED_PLAYED.equals(event.event)) {
                return false;
            } else if (EpisodeEvent.MARKED_UNPLAYED.equals(event.event)) {
                return EpisodeEvent.REASON_MANUAL.equals(event.reason);
            }
        }
        return false;
    }

    private static void delete(Context context, FeedItem item) throws ExecutionException, InterruptedException {
        if (item.getMedia().getId() == PlaybackPreferences.getCurrentlyPlayingFeedMediaId()) {
            return;
        }
        Log.d(TAG, "Deleting " + item.getTitle());
        if (!item.isPlayed()) {
            DBWriter.markItemsPlayed(FeedItem.PLAYED, false, Collections.singletonList(item)).get();
        }
        DBWriter.removeQueueItem(context, false, item).get();
        DBWriter.deleteFeedMediaOfItem(context, item.getMedia()).get();
    }
}
