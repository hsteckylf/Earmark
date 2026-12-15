package de.danoeh.antennapod.smartplay;

import android.content.Context;
import android.media.AudioDeviceInfo;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueue;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueueStub;
import de.danoeh.antennapod.smartplay.serviceinterface.EpisodeActivityLog;
import de.danoeh.antennapod.smartplay.serviceinterface.EpisodeActivityLogStub;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.database.PodDBAdapter;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class EpisodeHistoryTest {
    private static final long NOW = 1_800_000_000_000L;
    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();
    private Context context;
    private SmartPlayDatabase database;
    private EpisodeHistory history;
    private EpisodeActivityLogImpl log;
    private Feed news;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        UserPreferences.init(context);
        PlaybackPreferences.init(context);
        PlaybackPreferences.writeNoMediaPlaying();
        SynchronizationQueue.setInstance(new SynchronizationQueueStub());
        PodDBAdapter.init(context);
        PodDBAdapter.deleteDatabase();
        database = new SmartPlayDatabase(context);
        history = new EpisodeHistory(database);
        log = new EpisodeActivityLogImpl(context, history);
        EpisodeActivityLog.setInstance(log);
        news = new Feed(0, null, "News", "link", "description", null, null,
                null, null, "news", null, null, "news", System.currentTimeMillis());
        news.setItems(new ArrayList<>());
        save(news);
    }

    @After
    public void tearDown() {
        EpisodeActivityLog.setInstance(new EpisodeActivityLogStub());
        DBWriter.tearDownTests();
        database.close();
        PodDBAdapter.tearDownTests();
    }

    @Test
    public void testKeepLatestIsNotLoggedAsManual() throws Exception {
        episode("day1", 1);
        episode("day2", 2);
        new SmartPlayRepository(database).setKeepLatest("news", 1);
        KeepLatestCleanup.run(context, new SmartPlayRepository(database), history);
        flush();
        List<EpisodeEvent> events = history.getSince(0);
        assertEquals(2, events.size());
        for (EpisodeEvent event : events) {
            assertEquals(EpisodeEvent.REASON_KEEP_LATEST, event.reason);
            assertEquals("day1", event.episodeTitle);
            assertEquals("news", event.feedUrl);
            assertEquals("News", event.feedTitle);
        }
        assertTrue(contains(events, EpisodeEvent.MARKED_PLAYED));
        assertTrue(contains(events, EpisodeEvent.DELETED));
    }

    @Test
    public void testReplayedEpisodeIsKeptUntilPlayed() throws Exception {
        FeedItem old = episode("day1", 1);
        episode("day2", 2);
        SmartPlayRepository repository = new SmartPlayRepository(database);
        repository.setKeepLatest("news", 1);
        String key = EpisodeActivityLogImpl.episodeKey(old);
        history.add(new EpisodeEvent(NOW, EpisodeEvent.MARKED_UNPLAYED, "news", key, "News", "day1",
                EpisodeEvent.REASON_APP, null, -1, 0));
        assertFalse(KeepLatestCleanup.isReplayed(history, old));
        history.add(new EpisodeEvent(NOW, EpisodeEvent.MARKED_UNPLAYED, "news", key, "News", "day1",
                EpisodeEvent.REASON_MANUAL, null, -1, 0));
        KeepLatestCleanup.run(context, repository, history);
        flush();
        assertTrue(DBReader.getFeedItem(old.getId()).isDownloaded());
        old.setPlayed(true);
        DBWriter.markItemsPlayed(FeedItem.PLAYED, false, Collections.singletonList(old)).get();
        flush();
        KeepLatestCleanup.run(context, repository, history);
        assertFalse(DBReader.getFeedItem(old.getId()).isDownloaded());
    }

    @Test
    public void testPlayStateChangesAreLogged() throws Exception {
        FeedItem item = episode("day1", 1);
        item.setPlayed(true);
        DBWriter.markItemsPlayed(FeedItem.PLAYED, false, Collections.singletonList(item)).get();
        item.setPlayed(false);
        DBWriter.markItemsPlayed(FeedItem.UNPLAYED, false, Collections.singletonList(item)).get();
        flush();
        List<EpisodeEvent> events = history.getSince(0);
        assertEquals(2, events.size());
        assertEquals(EpisodeEvent.MARKED_UNPLAYED, events.get(0).event);
        assertEquals(EpisodeEvent.MARKED_PLAYED, events.get(1).event);
        assertEquals(EpisodeEvent.REASON_APP, events.get(1).reason);
    }

    @Test
    public void testNewEpisodeBecomingUnplayedIsNotLogged() throws Exception {
        FeedItem item = episode("day1", 1);
        item.setNew();
        DBWriter.markItemsPlayed(FeedItem.UNPLAYED, false, Collections.singletonList(item)).get();
        DBWriter.markItemsPlayed(FeedItem.NEW, false, Collections.singletonList(item)).get();
        flush();
        assertEquals(0, history.getSince(0).size());
    }

    @Test
    public void testDeletingAnUndownloadedEpisodeIsNotLogged() throws Exception {
        FeedItem item = episode("day1", 1);
        DBWriter.deleteFeedMediaOfItem(context, item.getMedia()).get();
        DBWriter.deleteFeedMediaOfItem(context, DBReader.getFeedItem(item.getId()).getMedia()).get();
        flush();
        List<EpisodeEvent> events = history.getSince(0);
        assertEquals(1, events.size());
        assertEquals(EpisodeEvent.DELETED, events.get(0).event);
    }

    @Test
    public void testReasonFromCallers() {
        assertEquals(EpisodeEvent.REASON_KEEP_LATEST, EpisodeActivityLogImpl.reasonFor(Arrays.asList(
                "de.danoeh.antennapod.storage.database.DBWriter", "de.danoeh.antennapod.smartplay.KeepLatestCleanup",
                "de.danoeh.antennapod.ui.screen.Something")));
        assertEquals(EpisodeEvent.REASON_EPISODE_CLEANUP, EpisodeActivityLogImpl.reasonFor(Collections.singletonList(
                "de.danoeh.antennapod.net.download.service.episode.autodownload.APCleanupAlgorithm")));
        assertEquals(EpisodeEvent.REASON_PLAYBACK, EpisodeActivityLogImpl.reasonFor(Collections.singletonList(
                "de.danoeh.antennapod.playback.service.Media3PlaybackService")));
        assertEquals(EpisodeEvent.REASON_MANUAL, EpisodeActivityLogImpl.reasonFor(Collections.singletonList(
                "de.danoeh.antennapod.ui.episodeslist.EpisodeMultiSelectActionHandler")));
        assertEquals(EpisodeEvent.REASON_MANUAL, EpisodeActivityLogImpl.reasonFor(Collections.singletonList(
                "de.danoeh.antennapod.actionbutton.MarkAsPlayedActionButton")));
        assertEquals(EpisodeEvent.REASON_APP, EpisodeActivityLogImpl.reasonFor(Arrays.asList(
                "java.lang.Thread", "de.danoeh.antennapod.storage.database.DBWriter")));
    }

    @Test
    public void testPruneKeeps90Days() {
        history.add(event(NOW - TimeUnit.DAYS.toMillis(91), EpisodeEvent.DOWNLOADED, null, -1));
        history.add(event(NOW - TimeUnit.DAYS.toMillis(89), EpisodeEvent.DOWNLOADED, null, -1));
        history.add(event(NOW, EpisodeEvent.DOWNLOADED, null, -1));
        assertEquals(1, history.prune(NOW));
        assertEquals(2, history.getSince(0).size());
        assertEquals(0, history.prune(NOW));
    }

    @Test
    public void testPossiblyMissed() {
        List<EpisodeEvent> events = Arrays.asList(
                event(NOW, EpisodeEvent.STARTED, AudioRoute.SPEAKER, 80),
                event(NOW, EpisodeEvent.COMPLETED, AudioRoute.BLUETOOTH, 0),
                event(NOW, EpisodeEvent.COMPLETED, AudioRoute.BLUETOOTH, 10),
                event(NOW, EpisodeEvent.STARTED, AudioRoute.BLUETOOTH, 11),
                event(NOW, EpisodeEvent.STARTED, AudioRoute.WIRED, AudioRoute.UNKNOWN_VOLUME),
                event(NOW, EpisodeEvent.DELETED, null, AudioRoute.UNKNOWN_VOLUME));
        List<String> all = Arrays.asList(EpisodeEvent.STARTED, EpisodeEvent.COMPLETED, EpisodeEvent.DELETED);
        assertEquals(3, EpisodeHistory.filter(events, all, true).size());
        assertEquals(6, EpisodeHistory.filter(events, all, false).size());
        assertEquals(1, EpisodeHistory.filter(events, Collections.singletonList(EpisodeEvent.STARTED), true).size());
        assertFalse(events.get(5).isPossiblyMissed());
    }

    @Test
    public void testAudioRoute() {
        assertEquals(AudioRoute.BLUETOOTH, AudioRoute.routeOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP));
        assertEquals(AudioRoute.BLUETOOTH, AudioRoute.routeOf(AudioDeviceInfo.TYPE_BLE_HEADSET));
        assertEquals(AudioRoute.SPEAKER, AudioRoute.routeOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER));
        assertEquals(AudioRoute.WIRED, AudioRoute.routeOf(AudioDeviceInfo.TYPE_USB_HEADSET));
        assertEquals(AudioRoute.OTHER, AudioRoute.routeOf(AudioDeviceInfo.TYPE_HDMI));
        assertEquals(0, AudioRoute.volumePercent(0, 15));
        assertEquals(47, AudioRoute.volumePercent(7, 15));
        assertEquals(100, AudioRoute.volumePercent(15, 15));
        assertEquals(AudioRoute.UNKNOWN_VOLUME, AudioRoute.volumePercent(3, 0));
    }

    private void flush() throws Exception {
        log.submit(() -> { }).get();
    }

    private static boolean contains(List<EpisodeEvent> events, String type) {
        for (EpisodeEvent event : events) {
            if (type.equals(event.event)) {
                return true;
            }
        }
        return false;
    }

    private static EpisodeEvent event(long at, String type, String route, int volume) {
        return new EpisodeEvent(at, type, "news", "key", "News", "Episode", null, route, volume, 0);
    }

    private FeedItem episode(String title, long date) throws Exception {
        FeedItem item = new FeedItem(0, title, title, title, new Date(date), FeedItem.UNPLAYED, news);
        FeedMedia media = new FeedMedia(item, title, 1, "audio/mp3");
        media.setDownloaded(true, 1);
        media.setLocalFileUrl(folder.newFile(title).getAbsolutePath());
        item.setMedia(media);
        news.getItems().add(item);
        save(news);
        return item;
    }

    private static void save(Feed feed) {
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feed);
        adapter.close();
    }
}
