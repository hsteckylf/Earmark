package de.danoeh.antennapod.smartplay;

import android.content.Context;

import androidx.preference.PreferenceManager;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.database.PodDBAdapter;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class SmartPlayGenerateTest {
    private final List<MessageEvent> messages = Collections.synchronizedList(new ArrayList<>());
    private Context context;
    private SmartPlayDatabase database;
    private SmartPlayRepository repository;
    private SmartPlayList list;
    private Feed news;
    private Feed other;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        UserPreferences.init(context);
        setEnqueueDownloaded(false);
        PlaybackPreferences.init(context);
        PlaybackPreferences.writeNoMediaPlaying();
        PodDBAdapter.init(context);
        PodDBAdapter.deleteDatabase();
        news = feed("news");
        other = feed("other");
        database = new SmartPlayDatabase(context);
        repository = new SmartPlayRepository(database);
        list = new SmartPlayList("List");
        list.getRules().add(new SmartPlayRule(SourceType.FEED, "news", 1, PickOrder.LATEST));
        repository.insertList(list);
        EventBus.getDefault().register(this);
    }

    @After
    public void tearDown() {
        EventBus.getDefault().unregister(this);
        DBWriter.tearDownTests();
        database.close();
        PodDBAdapter.tearDownTests();
    }

    @Subscribe
    public void onMessageEvent(MessageEvent event) {
        messages.add(event);
    }

    @Test
    public void testSkippedEpisodeIsNotKept() throws Exception {
        episode(news, "monday", 1);
        generate();
        assertQueue("monday");
        episode(news, "tuesday", 2);
        generate();
        assertQueue("tuesday");
    }

    @Test
    public void testManualEpisodesAreKept() throws Exception {
        episode(news, "monday", 1);
        generate();
        FeedItem manual = episode(other, "manual", 1);
        List<FeedItem> queue = DBReader.getQueue();
        queue.add(manual);
        DBWriter.setQueue(queue).get();
        episode(news, "tuesday", 2);
        generate();
        assertQueue("tuesday", "manual");
        generate();
        assertQueue("tuesday", "manual");
    }

    @Test
    public void testManualEpisodePickedByRuleStaysManual() throws Exception {
        DBWriter.setQueue(Collections.singletonList(episode(news, "monday", 1))).get();
        generate();
        assertQueue("monday");
        episode(news, "tuesday", 2);
        generate();
        assertQueue("tuesday", "monday");
    }

    @Test
    public void testCurrentEpisodeStaysFirstAndIsNotKeptAfterwards() throws Exception {
        final FeedItem monday = episode(news, "monday", 1);
        generate();
        PlaybackPreferences.writeMediaPlaying(DBReader.getFeedItem(monday.getId()).getMedia());
        episode(news, "tuesday", 2);
        generate();
        assertQueue("monday", "tuesday");
        PlaybackPreferences.writeNoMediaPlaying();
        generate();
        assertQueue("tuesday");
    }

    @Test
    public void testPreviewMatchesGenerateAndChangesNothing() throws Exception {
        DBWriter.setQueue(Collections.singletonList(episode(other, "manual", 1))).get();
        episode(news, "monday", 1);
        List<String> preview = new ArrayList<>();
        for (SmartPlayEpisode episode : SmartPlayGenerator.preview(repository, list)) {
            preview.add(episode.item.getTitle());
        }
        assertQueue("manual");
        assertEquals(Collections.emptySet(), repository.getQueuedBySmartPlay());
        generate();
        assertQueue(preview.toArray(new String[0]));
        assertQueue("monday", "manual");
    }

    @Test
    public void testTurnsOffKeepSorted() throws Exception {
        UserPreferences.setQueueKeepSorted(true);
        generate();
        assertFalse(UserPreferences.isQueueKeepSorted());
        assertEquals(1, messages.size());
        generate();
        assertEquals(1, messages.size());
    }

    @Test
    public void testTurnsOffEnqueueDownloaded() throws Exception {
        setEnqueueDownloaded(true);
        assertTrue(SmartPlayGenerator.hasConflictingSettings());
        SmartPlayGenerator.preview(repository, list);
        assertTrue(UserPreferences.enqueueDownloadedEpisodes());
        generate();
        assertFalse(UserPreferences.enqueueDownloadedEpisodes());
        assertFalse(SmartPlayGenerator.hasConflictingSettings());
        assertEquals(1, messages.size());
        generate();
        assertEquals(1, messages.size());
    }

    @Test
    public void testTurnsOffBothSettingsWithOneMessage() throws Exception {
        UserPreferences.setQueueKeepSorted(true);
        setEnqueueDownloaded(true);
        generate();
        assertFalse(UserPreferences.isQueueKeepSorted());
        assertFalse(UserPreferences.enqueueDownloadedEpisodes());
        assertEquals(1, messages.size());
    }

    @Test
    public void testWorkerRegeneratesDefaultList() throws Exception {
        SmartPlayList weekend = new SmartPlayList("Weekend");
        weekend.getRules().add(new SmartPlayRule(SourceType.FEED, "other", 1, PickOrder.LATEST));
        weekend.setDefault(true);
        repository.insertList(weekend);
        episode(news, "monday", 1);
        episode(other, "saturday", 1);
        regenerate();
        assertQueue("saturday");
    }

    @Test
    public void testWorkerSkipsListWithAutoRegenerateOff() throws Exception {
        episode(news, "monday", 1);
        list.setAutoRegenerate(false);
        repository.updateList(list);
        regenerate();
        assertQueue();
    }

    @Test
    public void testWorkerSkipsListWithoutRules() throws Exception {
        FeedItem monday = episode(news, "monday", 1);
        DBWriter.setQueue(Collections.singletonList(monday)).get();
        list.getRules().clear();
        list.setKeepManualItems(false);
        repository.saveList(list);
        regenerate();
        assertQueue("monday");
    }

    @Test
    public void testWorkerWithoutLists() throws Exception {
        FeedItem monday = episode(news, "monday", 1);
        DBWriter.setQueue(Collections.singletonList(monday)).get();
        repository.deleteList(list.getId());
        regenerate();
        assertQueue("monday");
    }

    private void regenerate() throws Exception {
        SmartPlayWorker.regenerate(context, repository);
        DBWriter.tearDownTests();
    }

    private void setEnqueueDownloaded(boolean enabled) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean("prefEnqueueDownloaded", enabled).apply();
    }

    private void generate() throws Exception {
        SmartPlayGenerator.generate(context, repository, list).get();
        DBWriter.tearDownTests();
    }

    private static Feed feed(String url) {
        Feed feed = new Feed(0, null, url, "link", "description", null, null,
                null, null, url, null, null, url, System.currentTimeMillis());
        feed.setItems(new ArrayList<>());
        save(feed);
        return feed;
    }

    private static FeedItem episode(Feed feed, String title, long date) {
        FeedItem item = new FeedItem(0, title, title, title, new Date(date), FeedItem.UNPLAYED, feed);
        FeedMedia media = new FeedMedia(item, title, 1, "audio/mp3");
        media.setDownloaded(true, 1);
        item.setMedia(media);
        feed.getItems().add(item);
        save(feed);
        return item;
    }

    private static void save(Feed feed) {
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feed);
        adapter.close();
    }

    private static void assertQueue(String... expected) {
        List<String> titles = new ArrayList<>();
        for (FeedItem item : DBReader.getQueue()) {
            titles.add(item.getTitle());
        }
        assertEquals(Arrays.asList(expected), titles);
    }
}
