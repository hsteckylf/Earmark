package de.danoeh.antennapod.smartplay;

import androidx.annotation.NonNull;

import de.danoeh.antennapod.model.feed.FeedItem;

public class SmartPlayEpisode {
    public static final int CURRENT = -1;
    public static final int MANUAL = -2;

    @NonNull
    public final FeedItem item;
    public final int rule;

    SmartPlayEpisode(@NonNull FeedItem item, int rule) {
        this.item = item;
        this.rule = rule;
    }
}
