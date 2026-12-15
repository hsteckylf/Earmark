package de.danoeh.antennapod.smartplay;

import android.content.Context;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.feed.SortOrder;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueue;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueueStub;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.database.PodDBAdapter;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class KeepLatestCleanupTest {
    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();
    private Context context;
    private SmartPlayDatabase database;
    private SmartPlayRepository repository;
    private Feed news;
    private Feed other;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        UserPreferences.init(context);
        PlaybackPreferences.init(context);
        PlaybackPreferences.writeNoMediaPlaying();
        SynchronizationQueue.setInstance(new SynchronizationQueueStub());
        PodDBAdapter.init(context);
        PodDBAdapter.deleteDatabase();
        news = feed("news");
        other = feed("other");
        database = new SmartPlayDatabase(context);
        repository = new SmartPlayRepository(database);
    }

    @After
    public void tearDown() {
        DBWriter.tearDownTests();
        database.close();
        PodDBAdapter.tearDownTests();
    }

    @Test
    public void testKeepsNewestAndMarksOthersPlayed() throws Exception {
        final FeedItem old = episode(news, "day2", 2);
        episode(news, "day5", 5);
        episode(news, "day1", 1);
        FeedItem kept = episode(news, "day3", 3);
        episode(news, "day4", 4);
        episode(other, "other1", 1);
        episode(other, "other2", 2);
        repository.setKeepLatest("news", 3);
        cleanup();
        assertDownloaded("day3", "day4", "day5", "other1", "other2");
        assertFalse(new File(old.getMedia().getLocalFileUrl()).exists());
        assertTrue(DBReader.getFeedItem(old.getId()).isPlayed());
        assertTrue(new File(kept.getMedia().getLocalFileUrl()).exists());
        assertFalse(DBReader.getFeedItem(kept.getId()).isPlayed());
    }

    @Test
    public void testDoesNothingWithoutSetting() throws Exception {
        episode(news, "day1", 1);
        episode(news, "day2", 2);
        cleanup();
        repository.setKeepLatest("news", 1);
        repository.removeKeepLatest("news");
        cleanup();
        assertDownloaded("day1", "day2");
    }

    @Test
    public void testFavoriteIsKept() throws Exception {
        FeedItem favorite = episode(news, "day1", 1);
        episode(news, "day2", 2);
        episode(news, "day3", 3);
        DBWriter.addFavoriteItems(Collections.singletonList(favorite)).get();
        repository.setKeepLatest("news", 1);
        cleanup();
        assertDownloaded("day1", "day3");
        assertFalse(DBReader.getFeedItem(favorite.getId()).isPlayed());
    }

    @Test
    public void testCurrentEpisodeIsKeptUntilItFinishes() throws Exception {
        FeedItem current = episode(news, "day1", 1);
        episode(news, "day2", 2);
        repository.setKeepLatest("news", 1);
        PlaybackPreferences.writeMediaPlaying(DBReader.getFeedItem(current.getId()).getMedia());
        cleanup();
        assertDownloaded("day1", "day2");
        assertFalse(DBReader.getFeedItem(current.getId()).isPlayed());
        PlaybackPreferences.writeNoMediaPlaying();
        cleanup();
        assertDownloaded("day2");
    }

    @Test
    public void testDeletedEpisodeLeavesQueue() throws Exception {
        FeedItem old = episode(news, "day1", 1);
        FeedItem latest = episode(news, "day2", 2);
        DBWriter.setQueue(Arrays.asList(old, latest)).get();
        repository.setKeepLatest("news", 1);
        cleanup();
        List<FeedItem> queue = DBReader.getQueue();
        assertEquals(1, queue.size());
        assertEquals("day2", queue.get(0).getTitle());
    }

    @Test
    public void testLocalFolderAndUnsubscribedFeedAreIgnored() {
        Feed local = feed(Feed.PREFIX_LOCAL_FOLDER + "folder");
        Feed removed = feed("removed");
        removed.setState(Feed.STATE_NOT_SUBSCRIBED);
        for (Feed feed : Arrays.asList(local, removed)) {
            List<FeedItem> episodes = Arrays.asList(item(feed, "day1", 1), item(feed, "day2", 2));
            assertTrue(KeepLatestCleanup.select(episodes, feed.getDownloadUrl(), 1).isEmpty());
        }
    }

    @Test
    public void testInvalidCountDeletesNothing() {
        List<FeedItem> episodes = Arrays.asList(item(news, "day1", 1), item(news, "day2", 2));
        assertTrue(KeepLatestCleanup.select(episodes, "news", 0).isEmpty());
        assertTrue(KeepLatestCleanup.select(episodes, "news", -1).isEmpty());
        assertEquals(1, KeepLatestCleanup.select(episodes, "news", 1).size());
    }

    private void cleanup() throws Exception {
        KeepLatestCleanup.run(context, repository, new EpisodeHistory(database));
        DBWriter.tearDownTests();
    }

    private static Feed feed(String url) {
        Feed feed = new Feed(0, null, url, "link", "description", null, null,
                null, null, url, null, null, url, System.currentTimeMillis());
        feed.setItems(new ArrayList<>());
        save(feed);
        return feed;
    }

    private FeedItem episode(Feed feed, String title, long date) throws Exception {
        FeedItem item = item(feed, title, date);
        item.getMedia().setLocalFileUrl(folder.newFile(title).getAbsolutePath());
        feed.getItems().add(item);
        save(feed);
        return item;
    }

    private static FeedItem item(Feed feed, String title, long date) {
        FeedItem item = new FeedItem(0, title, title, title, new Date(date), FeedItem.UNPLAYED, feed);
        FeedMedia media = new FeedMedia(item, title, 1, "audio/mp3");
        media.setDownloaded(true, 1);
        item.setMedia(media);
        return item;
    }

    private static void save(Feed feed) {
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feed);
        adapter.close();
    }

    private static void assertDownloaded(String... expected) {
        List<String> titles = new ArrayList<>();
        for (FeedItem item : DBReader.getEpisodes(0, Integer.MAX_VALUE,
                new FeedItemFilter(FeedItemFilter.DOWNLOADED), SortOrder.DATE_OLD_NEW)) {
            titles.add(item.getTitle());
        }
        Collections.sort(titles);
        assertEquals(Arrays.asList(expected), titles);
    }
}
