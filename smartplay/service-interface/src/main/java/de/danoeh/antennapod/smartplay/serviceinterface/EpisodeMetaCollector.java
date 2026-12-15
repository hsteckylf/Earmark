package de.danoeh.antennapod.smartplay.serviceinterface;

import de.danoeh.antennapod.model.feed.FeedItem;

public abstract class EpisodeMetaCollector {
    private static EpisodeMetaCollector instance = new EpisodeMetaCollectorStub();

    public static EpisodeMetaCollector getInstance() {
        return instance;
    }

    public static void setInstance(EpisodeMetaCollector instance) {
        EpisodeMetaCollector.instance = instance;
    }

    public abstract void onItunesElement(String localName, String content, FeedItem item);
}
