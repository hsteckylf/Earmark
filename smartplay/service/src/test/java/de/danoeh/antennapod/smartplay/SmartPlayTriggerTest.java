package de.danoeh.antennapod.smartplay;

import android.content.Context;

import androidx.work.Configuration;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.List;

import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.smartplay.serviceinterface.EpisodeActivityLog;
import de.danoeh.antennapod.smartplay.serviceinterface.EpisodeActivityLogStub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class SmartPlayTriggerTest {
    private Context context;

    @Before
    public void setUp() throws Exception {
        context = RuntimeEnvironment.getApplication();
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(context, new Configuration.Builder().setExecutor(Runnable::run).build());
        }
        WorkManager.getInstance(context).cancelAllWork().getResult().get();
        WorkManager.getInstance(context).pruneWork().getResult().get();
        EpisodeActivityLog.setInstance(new EpisodeActivityLogStub());
    }

    @Test
    public void testFeedRefreshDoesNotRegenerate() throws Exception {
        new SmartPlayTriggerImpl().onFeedsRefreshed(context);

        assertTrue(scheduled().isEmpty());
    }

    @Test
    public void testDownloadRegenerates() throws Exception {
        new SmartPlayTriggerImpl().onEpisodeDownloaded(context, new FeedItem());

        List<WorkInfo> work = scheduled();
        assertEquals(1, work.size());
        assertEquals(WorkInfo.State.ENQUEUED, work.get(0).getState());
    }

    private List<WorkInfo> scheduled() throws Exception {
        return WorkManager.getInstance(context).getWorkInfosByTag(SmartPlayWorker.class.getName()).get();
    }
}
