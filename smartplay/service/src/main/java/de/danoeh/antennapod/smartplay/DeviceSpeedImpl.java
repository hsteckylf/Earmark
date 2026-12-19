package de.danoeh.antennapod.smartplay;

import android.Manifest;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationChannelCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.danoeh.antennapod.event.PlayerStatusEvent;
import de.danoeh.antennapod.event.playback.PlaybackServiceEvent;
import de.danoeh.antennapod.event.playback.SpeedChangedEvent;
import de.danoeh.antennapod.smartplay.service.R;
import de.danoeh.antennapod.smartplay.serviceinterface.DeviceSpeed;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.ui.appstartintent.MainActivityStarter;

public class DeviceSpeedImpl extends DeviceSpeed {
    public static final String EXTRA_DEVICE_KEY = "smartplay_device_key";
    private static final String TAG = "DeviceSpeedImpl";
    private static final String CHANNEL_ID = "audio_devices";
    private static final long SETTLE_MS = 700;
    private static volatile DeviceSpeedImpl instance;

    public static final class Status {
        public final float speed;
        public final int percent;
        @NonNull
        public final String category;

        Status(float speed, int percent, @NonNull String category) {
            this.speed = speed;
            this.percent = percent;
            this.category = category;
        }
    }

    private final Context context;
    private final AudioDeviceProfiles profiles;
    private final SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Map<String, AudioDeviceProfiles.Profile> cache = new HashMap<>();
    private final Set<String> registered = new HashSet<>();
    private final Runnable reapplyTask = this::reapply;
    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener = (sharedPrefs, key) -> {
        if (key != null && (key.equals(DeviceSpeedSettings.KEY_ENABLED)
                || key.startsWith(DeviceSpeedSettings.KEY_PERCENT_PREFIX))) {
            schedule();
        }
    };
    private boolean cacheLoaded = false;
    private float baseSpeed = -1;
    private volatile float effectiveSpeed = -1;
    @Nullable
    private SpeedSetter setter;
    @Nullable
    private String outputKey;

    public DeviceSpeedImpl(@NonNull Context context) {
        this.context = context.getApplicationContext();
        this.profiles = new AudioDeviceProfiles(this.context);
        this.prefs = PreferenceManager.getDefaultSharedPreferences(this.context);
        instance = this;
        AudioManager audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
        if (audioManager != null) {
            audioManager.registerAudioDeviceCallback(new AudioDeviceCallback() {
                @Override
                public void onAudioDevicesAdded(AudioDeviceInfo[] addedDevices) {
                    schedule();
                }

                @Override
                public void onAudioDevicesRemoved(AudioDeviceInfo[] removedDevices) {
                    schedule();
                }
            }, handler);
        }
        prefs.registerOnSharedPreferenceChangeListener(prefListener);
        EventBus.getDefault().register(this);
    }

    public static float currentSpeed() {
        DeviceSpeedImpl current = instance;
        return current == null || current.effectiveSpeed < 0 ? 0 : current.effectiveSpeed;
    }

    @Nullable
    public static Status status(float baseSpeed) {
        DeviceSpeedImpl current = instance;
        if (current == null || !DeviceSpeedSettings.isEnabled(current.prefs)) {
            return null;
        }
        AudioOutput output = AudioOutput.current(current.context);
        int percent = current.percentFor(output);
        return new Status(DeviceSpeedSettings.effectiveSpeed(baseSpeed, percent), percent,
                current.categoryOf(output));
    }

    public static void reload() {
        DeviceSpeedImpl current = instance;
        if (current != null) {
            current.handler.post(() -> {
                current.cacheLoaded = false;
                current.reapply();
            });
        }
    }

    @Override
    public float onSpeedSet(float baseSpeed, SpeedSetter setter) {
        try {
            this.baseSpeed = baseSpeed;
            this.setter = setter;
            AudioOutput output = AudioOutput.current(context);
            effectiveSpeed = DeviceSpeedSettings.effectiveSpeed(baseSpeed, percentFor(output));
            outputKey = output.key;
            if (isPlaying()) {
                register(output);
            }
            return effectiveSpeed;
        } catch (RuntimeException e) {
            Log.e(TAG, Log.getStackTraceString(e));
            return baseSpeed;
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onPlayerStatusChanged(PlayerStatusEvent event) {
        schedule();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onPlaybackServiceChanged(PlaybackServiceEvent event) {
        if (event.action == PlaybackServiceEvent.Action.SERVICE_SHUT_DOWN) {
            setter = null;
        }
    }

    private void schedule() {
        handler.removeCallbacks(reapplyTask);
        handler.postDelayed(reapplyTask, SETTLE_MS);
    }

    private void reapply() {
        try {
            if (baseSpeed < 0) {
                return;
            }
            AudioOutput output = AudioOutput.current(context);
            final float previous = effectiveSpeed;
            final String previousKey = outputKey;
            effectiveSpeed = DeviceSpeedSettings.effectiveSpeed(baseSpeed, percentFor(output));
            outputKey = output.key;
            if (isPlaying()) {
                register(output);
            }
            if (setter != null && effectiveSpeed != previous) {
                setter.setSpeed(effectiveSpeed);
            }
            if (effectiveSpeed != previous || !output.key.equals(previousKey)) {
                EventBus.getDefault().post(new SpeedChangedEvent(baseSpeed));
            }
        } catch (RuntimeException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

    private int percentFor(AudioOutput output) {
        if (!DeviceSpeedSettings.isEnabled(prefs)) {
            return DeviceSpeedSettings.DEFAULT_PERCENT;
        }
        AudioDeviceProfiles.Profile profile = profile(output.key);
        return DeviceSpeedSettings.percentFor(profile == null ? null : profile.speedPercent,
                DeviceSpeedSettings.categoryPercent(prefs, categoryOf(output)));
    }

    private String categoryOf(AudioOutput output) {
        AudioDeviceProfiles.Profile profile = profile(output.key);
        return profile == null || isIdentified(profile, output) ? output.category : profile.category;
    }

    private static boolean isIdentified(AudioDeviceProfiles.Profile profile, AudioOutput output) {
        return profile.categoryGuessed && output.categoryKnown;
    }

    @Nullable
    private synchronized AudioDeviceProfiles.Profile profile(String key) {
        if (!cacheLoaded) {
            cache.clear();
            for (AudioDeviceProfiles.Profile profile : profiles.getAll()) {
                cache.put(profile.key, profile);
            }
            cacheLoaded = true;
        }
        return cache.get(key);
    }

    private void register(AudioOutput output) {
        AudioDeviceProfiles.Profile existing = profile(output.key);
        boolean isNew = existing == null;
        boolean isIdentified = !isNew && isIdentified(existing, output);
        if (!registered.add(output.key) && !isNew && !isIdentified) {
            return;
        }
        long now = System.currentTimeMillis();
        if (isNew || isIdentified) {
            synchronized (this) {
                cache.put(output.key, new AudioDeviceProfiles.Profile(output.key, output.name, output.category,
                        isNew ? null : existing.speedPercent, now, !output.categoryKnown));
            }
        }
        int percent = percentFor(output);
        executor.execute(() -> {
            try {
                profiles.touch(output, now);
            } catch (RuntimeException e) {
                Log.e(TAG, Log.getStackTraceString(e));
            }
        });
        if (isNew && DeviceSpeedSettings.isEnabled(prefs) && !AudioOutput.KEY_SPEAKER.equals(output.key)) {
            notifyNewDevice(output, percent);
        }
    }

    private boolean isPlaying() {
        return PlaybackPreferences.getCurrentPlayerStatus() == PlaybackPreferences.PLAYER_STATUS_PLAYING;
    }

    private void notifyNewDevice(AudioOutput output, int percent) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManagerCompat manager = NotificationManagerCompat.from(context);
        manager.createNotificationChannel(new NotificationChannelCompat.Builder(CHANNEL_ID,
                NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.device_speed_channel))
                .setDescription(context.getString(R.string.device_speed_channel_description))
                .build());
        Intent intent = new MainActivityStarter(context).getIntent().putExtra(EXTRA_DEVICE_KEY, output.key);
        PendingIntent open = PendingIntent.getActivity(context, output.key.hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String text = output.categoryKnown
                ? context.getString(R.string.device_speed_notification_text, output.name,
                        DeviceSpeedSettings.categoryLabel(context, output.category), percent)
                : context.getString(R.string.device_speed_notification_text_unknown, output.name, percent);
        Notification notification = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_playback_speed)
                .setContentTitle(context.getString(R.string.device_speed_notification_title))
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        manager.notify(output.key, R.string.device_speed_notification_title, notification);
    }
}
