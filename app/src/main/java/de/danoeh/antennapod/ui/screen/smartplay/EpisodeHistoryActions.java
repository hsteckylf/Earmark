package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.concurrent.ExecutionException;

import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.net.download.serviceinterface.DownloadServiceInterface;
import de.danoeh.antennapod.smartplay.EpisodeEvent;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;

class EpisodeHistoryActions {
    private EpisodeHistoryActions() {
    }

    @Nullable
    static FeedItem findItem(@NonNull EpisodeEvent event) {
        FeedItem item = DBReader.getFeedItemByGuidOrEpisodeUrl(event.episodeKey, event.episodeKey);
        if (item == null) {
            item = DBReader.getFeedItemByGuidOrEpisodeUrl(null, event.episodeKey);
        }
        return item == null ? null : DBReader.getFeedItem(item.getId());
    }

    static void replay(@NonNull Context context, @NonNull FeedItem item)
            throws ExecutionException, InterruptedException {
        DBWriter.markItemsPlayed(FeedItem.UNPLAYED, true, Collections.singletonList(item)).get();
        if (item.isTagged(FeedItem.TAG_QUEUE)) {
            DBWriter.removeQueueItem(context, false, item).get();
        }
        DBWriter.addQueueItemAt(context, item.getId(), 0).get();
        if (!item.isDownloaded() && item.getFeed() != null && !item.getFeed().isLocalFeed()) {
            DownloadServiceInterface.get().downloadNow(context, item, false);
        }
    }
}
