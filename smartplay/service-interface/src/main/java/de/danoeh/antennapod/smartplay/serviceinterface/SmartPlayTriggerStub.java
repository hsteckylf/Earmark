package de.danoeh.antennapod.smartplay.serviceinterface;

import android.content.Context;

import de.danoeh.antennapod.model.feed.FeedItem;

public class SmartPlayTriggerStub extends SmartPlayTrigger {
    @Override
    public void onFeedsRefreshed(Context context) {
    }

    @Override
    public void onEpisodeDownloaded(Context context, FeedItem item) {
    }
}
