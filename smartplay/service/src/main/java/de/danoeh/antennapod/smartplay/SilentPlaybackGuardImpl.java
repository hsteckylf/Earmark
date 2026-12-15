package de.danoeh.antennapod.smartplay;

import android.Manifest;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationChannelCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.smartplay.service.R;
import de.danoeh.antennapod.smartplay.serviceinterface.PlaybackGuard;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.ui.appstartintent.MainActivityStarter;
import de.danoeh.antennapod.ui.appstartintent.MediaButtonStarter;

public class SilentPlaybackGuardImpl extends PlaybackGuard {
    private static final String TAG = "SilentPlaybackGuard";
    private static final String CHANNEL_ID = "playback_safety";
    private static final int NOTIFICATION_ID = 0;

    interface RouteSource {
        @NonNull
        AudioRoute current();
    }

    private final Context context;
    private final RouteSource routeSource;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private String checkedMediaId;
    private String pausedMediaId;
    private Runnable pause;

    public SilentPlaybackGuardImpl(@NonNull Context context) {
        this(context.getApplicationContext(), () -> AudioRoute.current(context.getApplicationContext()));
        this.context.getContentResolver().registerContentObserver(Settings.System.CONTENT_URI, true,
                new ContentObserver(new Handler(Looper.getMainLooper())) {
                    @Override
                    public void onChange(boolean selfChange) {
                        onVolumeChanged();
                    }
                });
    }

    SilentPlaybackGuardImpl(@NonNull Context context, @NonNull RouteSource routeSource) {
        this.context = context;
        this.routeSource = routeSource;
    }

    @Override
    public void onPlaybackStarted(String mediaId, Runnable pause) {
        try {
            this.pause = pause;
            if (mediaId.equals(pausedMediaId)) {
                pausedMediaId = null;
                checkedMediaId = mediaId;
                NotificationManagerCompat.from(context).cancel(CHANNEL_ID, NOTIFICATION_ID);
                return;
            }
            boolean newEpisode = !mediaId.equals(checkedMediaId);
            checkedMediaId = mediaId;
            if (newEpisode || prefs().getBoolean(SilentGuard.KEY_ON_RESUME, false)) {
                check(mediaId);
            }
        } catch (RuntimeException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

    @Override
    public boolean isPausing(String mediaId) {
        return mediaId != null && mediaId.equals(pausedMediaId);
    }

    void onVolumeChanged() {
        try {
            if (checkedMediaId == null || pause == null || checkedMediaId.equals(pausedMediaId)
                    || !prefs().getBoolean(SilentGuard.KEY_MID_EPISODE, false)
                    || PlaybackPreferences.getCurrentPlayerStatus() != PlaybackPreferences.PLAYER_STATUS_PLAYING) {
                return;
            }
            check(checkedMediaId);
        } catch (RuntimeException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

    private void check(String mediaId) {
        SharedPreferences prefs = prefs();
        AudioRoute route = routeSource.current();
        if (!SilentGuard.shouldPause(SilentGuard.mode(prefs), route.route, route.volumePercent,
                SilentGuard.threshold(prefs))) {
            return;
        }
        Log.d(TAG, "Pausing " + mediaId + " on " + route.route + " at " + route.volumePercent + "%");
        pausedMediaId = mediaId;
        pause.run();
        executor.execute(() -> report(mediaId, route));
    }

    private void report(String mediaId, AudioRoute route) {
        try {
            FeedMedia media = DBReader.getFeedMedia(Long.parseLong(mediaId));
            FeedItem item = media == null ? null : media.getItem();
            String key = EpisodeActivityLogImpl.episodeKey(item);
            if (key == null) {
                return;
            }
            Feed feed = item.getFeed();
            new EpisodeHistory(context).add(new EpisodeEvent(System.currentTimeMillis(), EpisodeEvent.PAUSED_SILENT,
                    feed.getDownloadUrl(), key, feed.getTitle(), item.getTitle(), null, route.route,
                    route.volumePercent, 0));
            notify(item.getTitle(), route);
        } catch (RuntimeException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

    private void notify(String title, AudioRoute route) {
        NotificationManagerCompat manager = NotificationManagerCompat.from(context);
        manager.createNotificationChannel(new NotificationChannelCompat.Builder(CHANNEL_ID,
                NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.silent_guard_channel))
                .setDescription(context.getString(R.string.silent_guard_channel_description))
                .build());
        PendingIntent open = new MainActivityStarter(context).withOpenPlayer().getPendingIntent();
        PendingIntent play = PendingIntent.getBroadcast(context, R.string.silent_guard_play_anyway,
                MediaButtonStarter.createIntent(context, KeyEvent.KEYCODE_MEDIA_PLAY),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String text = context.getString(R.string.silent_guard_notification_text, title,
                routeLabel(route.route), route.volumePercent);
        Notification notification = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_pause)
                .setContentTitle(context.getString(R.string.silent_guard_notification_title))
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .addAction(0, context.getString(R.string.silent_guard_play_anyway), play)
                .addAction(0, context.getString(R.string.silent_guard_open), open)
                .setAutoCancel(true)
                .build();
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            manager.notify(CHANNEL_ID, NOTIFICATION_ID, notification);
        }
    }

    private String routeLabel(String route) {
        switch (route) {
            case AudioRoute.BLUETOOTH:
                return context.getString(R.string.episode_route_bluetooth);
            case AudioRoute.SPEAKER:
                return context.getString(R.string.episode_route_speaker);
            case AudioRoute.WIRED:
                return context.getString(R.string.episode_route_wired);
            default:
                return context.getString(R.string.episode_route_other);
        }
    }

    private SharedPreferences prefs() {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }
}
