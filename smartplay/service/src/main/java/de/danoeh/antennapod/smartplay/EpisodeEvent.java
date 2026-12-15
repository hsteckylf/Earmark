package de.danoeh.antennapod.smartplay;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public class EpisodeEvent {
    public static final String DOWNLOADED = "DOWNLOADED";
    public static final String STARTED = "STARTED";
    public static final String COMPLETED = "COMPLETED";
    public static final String MARKED_PLAYED = "MARKED_PLAYED";
    public static final String MARKED_UNPLAYED = "MARKED_UNPLAYED";
    public static final String DELETED = "DELETED";
    public static final String PAUSED_SILENT = "PAUSED_SILENT";

    public static final String REASON_MANUAL = "MANUAL";
    public static final String REASON_KEEP_LATEST = "KEEP_LATEST";
    public static final String REASON_EPISODE_CLEANUP = "EPISODE_CLEANUP";
    public static final String REASON_AUTO_DELETE = "AUTO_DELETE";
    public static final String REASON_PLAYBACK = "PLAYBACK";
    public static final String REASON_APP = "APP";

    public final long at;
    @NonNull
    public final String event;
    @NonNull
    public final String feedUrl;
    @NonNull
    public final String episodeKey;
    @Nullable
    public final String feedTitle;
    @Nullable
    public final String episodeTitle;
    @Nullable
    public final String reason;
    @Nullable
    public final String audioRoute;
    public final int volumePercent;
    public final long listenedMs;
    @Nullable
    public final String deviceName;
    public final float speed;

    public EpisodeEvent(long at, @NonNull String event, @NonNull String feedUrl, @NonNull String episodeKey,
                        @Nullable String feedTitle, @Nullable String episodeTitle, @Nullable String reason,
                        @Nullable String audioRoute, int volumePercent, long listenedMs) {
        this(at, event, feedUrl, episodeKey, feedTitle, episodeTitle, reason, audioRoute, volumePercent, listenedMs,
                null, 0);
    }

    public EpisodeEvent(long at, @NonNull String event, @NonNull String feedUrl, @NonNull String episodeKey,
                        @Nullable String feedTitle, @Nullable String episodeTitle, @Nullable String reason,
                        @Nullable String audioRoute, int volumePercent, long listenedMs, @Nullable String deviceName,
                        float speed) {
        this.at = at;
        this.event = event;
        this.feedUrl = feedUrl;
        this.episodeKey = episodeKey;
        this.feedTitle = feedTitle;
        this.episodeTitle = episodeTitle;
        this.reason = reason;
        this.audioRoute = audioRoute;
        this.volumePercent = volumePercent;
        this.listenedMs = listenedMs;
        this.deviceName = deviceName;
        this.speed = speed;
    }

    public boolean isPlayback() {
        return STARTED.equals(event) || COMPLETED.equals(event);
    }

    public boolean isPossiblyMissed() {
        return isPlayback() && (AudioRoute.SPEAKER.equals(audioRoute)
                || (volumePercent >= 0 && volumePercent <= AudioRoute.QUIET_PERCENT));
    }
}
