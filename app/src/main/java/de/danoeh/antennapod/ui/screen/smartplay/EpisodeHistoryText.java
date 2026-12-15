package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.text.format.DateUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.smartplay.AudioRoute;
import de.danoeh.antennapod.smartplay.EpisodeEvent;
import de.danoeh.antennapod.ui.common.Converter;

class EpisodeHistoryText {
    private static final String SEPARATOR = " · ";

    private EpisodeHistoryText() {
    }

    @NonNull
    static String detail(@NonNull Context context, @NonNull EpisodeEvent event, boolean withDate) {
        List<String> parts = new ArrayList<>();
        parts.add(withDate ? dateTime(context, event.at)
                : DateFormat.getTimeFormat(context).format(new Date(event.at)));
        parts.add(event(context, event.event));
        if (event.isPlayback() && event.audioRoute != null) {
            String route = event.deviceName != null ? event.deviceName : route(context, event.audioRoute);
            parts.add(event.volumePercent >= 0
                    ? context.getString(R.string.episode_route_volume, route, event.volumePercent) : route);
        }
        if (event.isPlayback() && event.speed > 0) {
            parts.add(context.getString(R.string.episode_speed, new DecimalFormat("0.0#").format(event.speed)));
        }
        if (event.listenedMs > 0) {
            parts.add(Converter.getDurationStringLocalized(context, event.listenedMs));
        }
        String reason = reason(context, event.reason);
        if (reason != null) {
            parts.add(reason);
        }
        return TextUtils.join(SEPARATOR, parts);
    }

    @NonNull
    static String dateTime(@NonNull Context context, long at) {
        return DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME
                | DateUtils.FORMAT_ABBREV_MONTH);
    }

    @NonNull
    static String day(long dayStart) {
        return DateUtils.getRelativeTimeSpanString(dayStart, System.currentTimeMillis(),
                DateUtils.DAY_IN_MILLIS).toString();
    }

    @NonNull
    static String event(@NonNull Context context, @NonNull String event) {
        switch (event) {
            case EpisodeEvent.DOWNLOADED:
                return context.getString(R.string.episode_event_downloaded);
            case EpisodeEvent.STARTED:
                return context.getString(R.string.episode_event_started);
            case EpisodeEvent.COMPLETED:
                return context.getString(R.string.episode_event_completed);
            case EpisodeEvent.MARKED_PLAYED:
                return context.getString(R.string.episode_event_marked_played);
            case EpisodeEvent.MARKED_UNPLAYED:
                return context.getString(R.string.episode_event_marked_unplayed);
            case EpisodeEvent.DELETED:
                return context.getString(R.string.episode_event_deleted);
            case EpisodeEvent.PAUSED_SILENT:
                return context.getString(R.string.episode_event_paused_silent);
            default:
                return event;
        }
    }

    @NonNull
    private static String route(@NonNull Context context, @NonNull String route) {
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

    @Nullable
    private static String reason(@NonNull Context context, @Nullable String reason) {
        if (reason == null) {
            return null;
        }
        switch (reason) {
            case EpisodeEvent.REASON_MANUAL:
                return context.getString(R.string.episode_reason_manual);
            case EpisodeEvent.REASON_KEEP_LATEST:
                return context.getString(R.string.episode_reason_keep_latest);
            case EpisodeEvent.REASON_EPISODE_CLEANUP:
                return context.getString(R.string.episode_reason_episode_cleanup);
            case EpisodeEvent.REASON_AUTO_DELETE:
                return context.getString(R.string.episode_reason_auto_delete);
            case EpisodeEvent.REASON_PLAYBACK:
                return context.getString(R.string.episode_reason_playback);
            default:
                return context.getString(R.string.episode_reason_app);
        }
    }
}
