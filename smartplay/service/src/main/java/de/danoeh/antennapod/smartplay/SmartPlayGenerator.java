package de.danoeh.antennapod.smartplay;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import org.greenrobot.eventbus.EventBus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.Future;

import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.feed.SortOrder;
import de.danoeh.antennapod.smartplay.service.R;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.database.FeedItemPubdateComparator;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;

public class SmartPlayGenerator {
    private static final String TAG = "SmartPlayGenerator";
    private static final String PREF_ENQUEUE_DOWNLOADED = "prefEnqueueDownloaded";
    private static final FeedItemPubdateComparator NEWEST_FIRST = new FeedItemPubdateComparator();
    static final Comparator<FeedItem> LATEST = (lhs, rhs) -> {
        int result = NEWEST_FIRST.compare(lhs, rhs);
        return result != 0 ? result : Long.compare(lhs.getId(), rhs.getId());
    };

    private SmartPlayGenerator() {
    }

    public static Future<?> generate(@NonNull Context context, @NonNull SmartPlayRepository repository,
                                     @NonNull SmartPlayList list) {
        List<FeedItem> oldQueue = DBReader.getQueue();
        Set<Long> manualItems = getManualItems(oldQueue, repository.getQueuedBySmartPlay());
        List<FeedItem> queue = new ArrayList<>();
        Set<Long> queuedBySmartPlay = new HashSet<>();
        for (SmartPlayEpisode episode : loadAndBuildQueue(list, oldQueue, manualItems)) {
            queue.add(episode.item);
            if (!manualItems.contains(episode.item.getId())) {
                queuedBySmartPlay.add(episode.item.getId());
            }
        }
        repository.setQueuedBySmartPlay(queuedBySmartPlay);
        turnOffConflictingSettings(context);
        return DBWriter.setQueue(queue);
    }

    public static boolean hasConflictingSettings() {
        return UserPreferences.isQueueKeepSorted() || UserPreferences.enqueueDownloadedEpisodes();
    }

    private static void turnOffConflictingSettings(Context context) {
        if (!hasConflictingSettings()) {
            return;
        }
        int message = R.string.smartplay_keep_sorted_off;
        if (UserPreferences.enqueueDownloadedEpisodes()) {
            message = UserPreferences.isQueueKeepSorted()
                    ? R.string.smartplay_both_off : R.string.smartplay_enqueue_downloaded_off;
        }
        UserPreferences.setQueueKeepSorted(false);
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean(PREF_ENQUEUE_DOWNLOADED, false).apply();
        EventBus.getDefault().post(new MessageEvent(context.getString(message)));
    }

    @NonNull
    public static List<SmartPlayEpisode> preview(@NonNull SmartPlayRepository repository,
                                                 @NonNull SmartPlayList list) {
        List<FeedItem> queue = DBReader.getQueue();
        return loadAndBuildQueue(list, queue, getManualItems(queue, repository.getQueuedBySmartPlay()));
    }

    private static List<SmartPlayEpisode> loadAndBuildQueue(SmartPlayList list, List<FeedItem> oldQueue,
                                                            Set<Long> manualItems) {
        FeedItemFilter filter = new FeedItemFilter(FeedItemFilter.UNPLAYED, FeedItemFilter.DOWNLOADED,
                FeedItemFilter.INCLUDE_SUBSCRIBED);
        List<FeedItem> candidates = DBReader.getEpisodes(0, Integer.MAX_VALUE, filter, SortOrder.DATE_NEW_OLD);
        FeedMedia currentMedia = DBReader.getFeedMedia(PlaybackPreferences.getCurrentlyPlayingFeedMediaId());
        FeedItem current = currentMedia == null ? null : currentMedia.getItem();
        return buildQueue(list, candidates, current, oldQueue, manualItems, new Random());
    }

    private static Set<Long> getManualItems(List<FeedItem> queue, Set<Long> queuedBySmartPlay) {
        Set<Long> manualItems = new HashSet<>();
        for (FeedItem item : queue) {
            if (!queuedBySmartPlay.contains(item.getId())) {
                manualItems.add(item.getId());
            }
        }
        return manualItems;
    }

    @NonNull
    static List<SmartPlayEpisode> buildQueue(@NonNull SmartPlayList list, @NonNull List<FeedItem> candidates,
                                             @Nullable FeedItem current, @NonNull List<FeedItem> queue,
                                             @NonNull Set<Long> manualItems, @NonNull Random random) {
        List<SmartPlayEpisode> result = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        if (current != null) {
            result.add(new SmartPlayEpisode(current, SmartPlayEpisode.CURRENT));
            seen.add(current.getId());
        }

        for (int i = 0; i < list.getRules().size(); i++) {
            SmartPlayRule rule = list.getRules().get(i);
            if (!rule.isEnabled()) {
                continue;
            }
            List<FeedItem> pool = new ArrayList<>();
            for (FeedItem item : candidates) {
                if (matchesSource(rule, item.getFeed()) && isEligible(list, item) && !seen.contains(item.getId())) {
                    pool.add(item);
                }
            }
            if (pool.isEmpty()) {
                Log.d(TAG, "No episodes for rule " + i);
                continue;
            }
            sort(pool, rule.getPickOrder(), random);
            int count = rule.getCount() == SmartPlayRule.COUNT_ALL
                    ? pool.size() : Math.min(rule.getCount(), pool.size());
            for (FeedItem item : pool.subList(0, count)) {
                result.add(new SmartPlayEpisode(item, i));
                seen.add(item.getId());
            }
        }

        if (list.isKeepManualItems()) {
            for (FeedItem item : queue) {
                if (manualItems.contains(item.getId()) && seen.add(item.getId())) {
                    result.add(new SmartPlayEpisode(item, SmartPlayEpisode.MANUAL));
                }
            }
        }
        return result;
    }

    private static boolean matchesSource(SmartPlayRule rule, Feed feed) {
        if (feed == null || feed.getState() != Feed.STATE_SUBSCRIBED) {
            return false;
        }
        switch (rule.getSourceType()) {
            case FEED:
                return feed.getDownloadUrl() != null && feed.getDownloadUrl().equals(rule.getSourceValue());
            case TAG:
                return feed.getPreferences() != null
                        && feed.getPreferences().getTags().contains(rule.getSourceValue());
            case ALL:
                return true;
            default:
                return false;
        }
    }

    private static boolean isEligible(SmartPlayList list, FeedItem item) {
        return !item.isPlayed() && item.isDownloaded() && (list.isIncludeInProgress() || !item.isInProgress());
    }

    private static void sort(List<FeedItem> pool, PickOrder pickOrder, Random random) {
        switch (pickOrder) {
            case OLDEST:
                Collections.sort(pool, Collections.reverseOrder(LATEST));
                break;
            case RANDOM:
                Collections.shuffle(pool, random);
                break;
            case LATEST:
            default:
                Collections.sort(pool, LATEST);
                break;
        }
    }
}
