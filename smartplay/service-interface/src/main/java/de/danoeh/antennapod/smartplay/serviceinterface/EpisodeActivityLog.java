package de.danoeh.antennapod.smartplay.serviceinterface;

import java.util.List;

import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;

public abstract class EpisodeActivityLog {
    private static EpisodeActivityLog instance = new EpisodeActivityLogStub();

    public static EpisodeActivityLog getInstance() {
        return instance;
    }

    public static void setInstance(EpisodeActivityLog instance) {
        EpisodeActivityLog.instance = instance;
    }

    public abstract void onDownloaded(FeedItem item);

    public abstract void onPlayStateChanged(int playState, List<FeedItem> items);

    public abstract void onMediaDeleted(FeedMedia media);

    public abstract void onPlaybackStarted(String mediaId);

    public abstract void onPlaybackEnded(FeedMedia media, boolean completed);
}
