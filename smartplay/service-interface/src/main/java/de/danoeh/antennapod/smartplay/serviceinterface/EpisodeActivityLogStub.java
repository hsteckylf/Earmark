package de.danoeh.antennapod.smartplay.serviceinterface;

import java.util.List;

import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;

public class EpisodeActivityLogStub extends EpisodeActivityLog {
    @Override
    public void onDownloaded(FeedItem item) {
    }

    @Override
    public void onPlayStateChanged(int playState, List<FeedItem> items) {
    }

    @Override
    public void onMediaDeleted(FeedMedia media) {
    }

    @Override
    public void onPlaybackStarted(String mediaId) {
    }

    @Override
    public void onPlaybackEnded(FeedMedia media, boolean completed) {
    }
}
