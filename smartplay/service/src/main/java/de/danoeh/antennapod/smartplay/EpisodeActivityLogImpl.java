package de.danoeh.antennapod.smartplay;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.smartplay.serviceinterface.EpisodeActivityLog;
import de.danoeh.antennapod.smartplay.serviceinterface.PlaybackGuard;
import de.danoeh.antennapod.storage.database.DBReader;

public class EpisodeActivityLogImpl extends EpisodeActivityLog {
    private static final String TAG = "EpisodeActivityLog";
    private static final String APP_PACKAGE = "de.danoeh.antennapod.";

    private final Context context;
    private final EpisodeHistory history;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Set<Long> started = Collections.synchronizedSet(new HashSet<>());

    public EpisodeActivityLogImpl(@NonNull Context context) {
        this(context, new EpisodeHistory(context));
    }

    EpisodeActivityLogImpl(@NonNull Context context, @NonNull EpisodeHistory history) {
        this.context = context.getApplicationContext();
        this.history = history;
    }

    @Override
    public void onDownloaded(FeedItem item) {
        if (item != null) {
            log(item.getId(), EpisodeEvent.DOWNLOADED, null, null, AudioRoute.UNKNOWN_VOLUME);
        }
    }

    @Override
    public void onPlayStateChanged(int playState, List<FeedItem> items) {
        try {
            if (items == null) {
                return;
            }
            String reason = reasonFor(callers());
            for (FeedItem item : items) {
                if (item == null) {
                    continue;
                }
                if (playState == FeedItem.PLAYED) {
                    log(item.getId(), EpisodeEvent.MARKED_PLAYED, reason, null, AudioRoute.UNKNOWN_VOLUME);
                } else if (playState == FeedItem.UNPLAYED && !item.isNew()) {
                    log(item.getId(), EpisodeEvent.MARKED_UNPLAYED, reason, null, AudioRoute.UNKNOWN_VOLUME);
                }
            }
        } catch (RuntimeException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

    @Override
    public void onMediaDeleted(FeedMedia media) {
        try {
            if (media == null || !media.isDownloaded()) {
                return;
            }
            String reason = reasonFor(callers());
            if (EpisodeEvent.REASON_PLAYBACK.equals(reason)) {
                reason = EpisodeEvent.REASON_AUTO_DELETE;
            }
            log(media.getItemId(), EpisodeEvent.DELETED, reason, null, AudioRoute.UNKNOWN_VOLUME);
        } catch (RuntimeException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

    @Override
    public void onPlaybackStarted(String mediaId) {
        try {
            if (PlaybackGuard.getInstance().isPausing(mediaId)) {
                return;
            }
            AudioRoute route = AudioRoute.current(context);
            String device = AudioOutput.current(context).name;
            float speed = DeviceSpeedImpl.currentSpeed();
            submit(() -> {
                FeedMedia media = DBReader.getFeedMedia(Long.parseLong(mediaId));
                if (media != null && started.add(media.getId())) {
                    write(System.currentTimeMillis(), media.getItem(), EpisodeEvent.STARTED, null, route.route,
                            route.volumePercent, 0, device, speed);
                }
            });
        } catch (RuntimeException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

    @Override
    public void onPlaybackEnded(FeedMedia media, boolean completed) {
        try {
            if (media == null || !completed) {
                return;
            }
            started.remove(media.getId());
            AudioRoute route = AudioRoute.current(context);
            String device = AudioOutput.current(context).name;
            float speed = DeviceSpeedImpl.currentSpeed();
            long listened = media.getPlayedDuration();
            submit(() -> write(System.currentTimeMillis(), DBReader.getFeedItem(media.getItemId()),
                    EpisodeEvent.COMPLETED, null, route.route, route.volumePercent, listened, device, speed));
        } catch (RuntimeException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

    Future<?> submit(Runnable task) {
        return executor.submit(() -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                Log.e(TAG, Log.getStackTraceString(e));
            }
        });
    }

    private void log(long itemId, String event, @Nullable String reason, @Nullable String route, int volume) {
        long at = System.currentTimeMillis();
        submit(() -> write(at, DBReader.getFeedItem(itemId), event, reason, route, volume, 0, null, 0));
    }

    private void write(long at, @Nullable FeedItem item, String event, @Nullable String reason,
                       @Nullable String route, int volume, long listenedMs, @Nullable String device, float speed) {
        String key = episodeKey(item);
        if (key == null) {
            return;
        }
        Feed feed = item.getFeed();
        history.add(new EpisodeEvent(at, event, feed.getDownloadUrl(), key, feed.getTitle(), item.getTitle(),
                reason, route, volume, listenedMs, device, speed));
    }

    @Nullable
    public static String episodeKey(@Nullable FeedItem item) {
        if (item == null || item.getFeed() == null || item.getFeed().getDownloadUrl() == null) {
            return null;
        } else if (item.getItemIdentifier() != null && !item.getItemIdentifier().isEmpty()) {
            return item.getItemIdentifier();
        } else if (item.getMedia() != null && item.getMedia().getDownloadUrl() != null) {
            return item.getMedia().getDownloadUrl();
        }
        return null;
    }

    private static List<String> callers() {
        List<String> classNames = new ArrayList<>();
        for (StackTraceElement element : Thread.currentThread().getStackTrace()) {
            classNames.add(element.getClassName());
        }
        return classNames;
    }

    @NonNull
    static String reasonFor(@NonNull List<String> classNames) {
        for (String className : classNames) {
            if (className.startsWith(APP_PACKAGE + "smartplay.KeepLatestCleanup")) {
                return EpisodeEvent.REASON_KEEP_LATEST;
            } else if (className.startsWith(APP_PACKAGE) && className.endsWith("CleanupAlgorithm")) {
                return EpisodeEvent.REASON_EPISODE_CLEANUP;
            } else if (className.startsWith(APP_PACKAGE + "playback.service.")) {
                return EpisodeEvent.REASON_PLAYBACK;
            } else if (className.startsWith(APP_PACKAGE + "ui.") || className.startsWith(APP_PACKAGE + "actionbutton.")
                    || className.startsWith(APP_PACKAGE + "activity.")) {
                return EpisodeEvent.REASON_MANUAL;
            }
        }
        return EpisodeEvent.REASON_APP;
    }
}
