package de.danoeh.antennapod.smartplay;

import android.content.Context;

import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.smartplay.serviceinterface.SmartPlayTrigger;

public class SmartPlayTriggerImpl extends SmartPlayTrigger {
    private static final String WORK_ID = "de.danoeh.antennapod.smartplay.SmartPlayWorker";
    private static final long DEBOUNCE_SECONDS = 60;

    @Override
    public void onFeedsRefreshed(Context context) {
        scheduleRegeneration(context);
    }

    @Override
    public void onEpisodeDownloaded(Context context, FeedItem item) {
        scheduleRegeneration(context);
    }

    private static void scheduleRegeneration(Context context) {
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_ID, ExistingWorkPolicy.REPLACE,
                new OneTimeWorkRequest.Builder(SmartPlayWorker.class)
                        .setInitialDelay(DEBOUNCE_SECONDS, TimeUnit.SECONDS)
                        .build());
    }
}
