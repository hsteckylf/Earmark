package de.danoeh.antennapod.smartplay.serviceinterface;

import android.content.Context;

import de.danoeh.antennapod.model.feed.FeedItem;

public abstract class SmartPlayTrigger {
    private static SmartPlayTrigger instance = new SmartPlayTriggerStub();

    public static SmartPlayTrigger getInstance() {
        return instance;
    }

    public static void setInstance(SmartPlayTrigger instance) {
        SmartPlayTrigger.instance = instance;
    }

    public abstract void onFeedsRefreshed(Context context);

    public abstract void onEpisodeDownloaded(Context context, FeedItem item);
}
