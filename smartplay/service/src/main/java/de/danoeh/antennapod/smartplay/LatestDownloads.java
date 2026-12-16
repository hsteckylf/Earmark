package de.danoeh.antennapod.smartplay;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.model.feed.SortOrder;
import de.danoeh.antennapod.storage.database.DBReader;

public class LatestDownloads {
    private LatestDownloads() {
    }

    @NonNull
    public static List<FeedItem> find(@NonNull SmartPlayRepository repository) {
        Map<String, Integer> keepLatest = repository.getKeepLatest();
        List<FeedItem> result = new ArrayList<>();
        if (keepLatest.isEmpty()) {
            return result;
        }
        for (Feed feed : DBReader.getFeedList()) {
            Integer count = keepLatest.get(feed.getDownloadUrl());
            if (count == null || count < 1 || feed.getState() != Feed.STATE_SUBSCRIBED || feed.isLocalFeed()) {
                continue;
            }
            result.addAll(select(DBReader.getFeedItemList(feed, FeedItemFilter.unfiltered(),
                    SortOrder.DATE_NEW_OLD, 0, count), count));
        }
        return result;
    }

    @NonNull
    static List<FeedItem> select(@NonNull List<FeedItem> episodes, int keepLatest) {
        List<FeedItem> newest = new ArrayList<>(episodes);
        Collections.sort(newest, SmartPlayGenerator.LATEST);
        List<FeedItem> result = new ArrayList<>();
        for (FeedItem item : newest.subList(0, Math.max(0, Math.min(keepLatest, newest.size())))) {
            if (item.hasMedia() && !item.isDownloaded() && !item.isPlayed()) {
                result.add(item);
            }
        }
        return result;
    }
}
