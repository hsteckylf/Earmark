package de.danoeh.antennapod.smartplay;

import android.content.Context;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.Date;
import java.util.List;
import java.util.Map;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.smartplay.serviceinterface.EpisodeMetaCollector;
import de.danoeh.antennapod.smartplay.serviceinterface.EpisodeMetaCollectorStub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

@RunWith(RobolectricTestRunner.class)
public class FeedMovesTest {
    private static final String OLD = "http://feeds.example.com/sn";
    private static final String NEW = "https://feeds.example.com/sn.xml";

    private SmartPlayDatabase database;
    private SmartPlayRepository repository;
    private EpisodeNumbers numbers;
    private FeedMoves moves;

    @Before
    public void setUp() {
        Context context = RuntimeEnvironment.getApplication();
        database = new SmartPlayDatabase(context);
        repository = new SmartPlayRepository(database);
        numbers = new EpisodeNumbers(database);
        EpisodeMetaCollector.setInstance(numbers);
        moves = new FeedMoves(database);
    }

    @After
    public void tearDown() {
        EpisodeMetaCollector.setInstance(new EpisodeMetaCollectorStub());
        database.close();
    }

    @Test
    public void testRulesAndKeepLatestFollowTheFeed() {
        SmartPlayList list = new SmartPlayList("Daily");
        list.getRules().add(new SmartPlayRule(SourceType.FEED, OLD, 1, PickOrder.LATEST));
        list.getRules().add(new SmartPlayRule(SourceType.TAG, OLD, 2, PickOrder.LATEST));
        list.getRules().add(new SmartPlayRule(SourceType.FEED, "https://other.example.com/feed", 3, PickOrder.OLDEST));
        repository.insertList(list);
        repository.setKeepLatest(OLD, 5);
        repository.setKeepLatest("https://other.example.com/feed", 2);

        moves.onFeedUrlChanged(OLD, NEW);

        List<SmartPlayRule> rules = repository.getRules(list.getId());
        assertEquals(NEW, rules.get(0).getSourceValue());
        assertEquals(OLD, rules.get(1).getSourceValue());
        assertEquals("https://other.example.com/feed", rules.get(2).getSourceValue());
        Map<String, Integer> keepLatest = repository.getKeepLatest();
        assertEquals(Integer.valueOf(5), keepLatest.get(NEW));
        assertFalse(keepLatest.containsKey(OLD));
        assertEquals(Integer.valueOf(2), keepLatest.get("https://other.example.com/feed"));
    }

    @Test
    public void testKeepLatestReplacesAnExistingValueForTheNewUrl() {
        repository.setKeepLatest(OLD, 5);
        repository.setKeepLatest(NEW, 3);

        moves.onFeedUrlChanged(OLD, NEW);

        Map<String, Integer> keepLatest = repository.getKeepLatest();
        assertEquals(1, keepLatest.size());
        assertEquals(Integer.valueOf(5), keepLatest.get(NEW));
    }

    @Test
    public void testHistoryFollowsTheFeed() {
        EpisodeHistory history = new EpisodeHistory(database);
        history.add(new EpisodeEvent(1000, EpisodeEvent.STARTED, OLD, "guid", "Security Now", "SN 1012", null,
                "SPEAKER", 50, 0));

        moves.onFeedUrlChanged(OLD, NEW);

        assertEquals(1, history.getForEpisode(NEW, "guid").size());
        assertEquals(0, history.getForEpisode(OLD, "guid").size());
    }

    @Test
    public void testEpisodeNumbersFollowTheFeed() throws Exception {
        Feed feed = new Feed(OLD, null, "Security Now");
        FeedItem stored = new FeedItem(0, "Passkeys", "stored-guid", "link", new Date(),
                FeedItem.UNPLAYED, feed);
        numbers.onItunesElement(EpisodeNumbers.EPISODE, "1011", stored);
        numbers.flush();
        numbers.drain();
        FeedItem pending = new FeedItem(0, "Listener questions", "pending-guid", "link", new Date(),
                FeedItem.UNPLAYED, feed);
        numbers.onItunesElement(EpisodeNumbers.EPISODE, "1012", pending);

        moves.onFeedUrlChanged(OLD, NEW);
        numbers.flush();
        numbers.drain();

        feed.setDownloadUrl(NEW);
        assertEquals("1011", EpisodeNumbers.find(database, stored));
        assertEquals("1012", EpisodeNumbers.find(database, pending));
        feed.setDownloadUrl(OLD);
        assertNull(EpisodeNumbers.find(database, stored));
        assertNull(EpisodeNumbers.find(database, pending));
    }

    @Test
    public void testSameOrMissingUrlChangesNothing() {
        repository.setKeepLatest(OLD, 5);

        moves.onFeedUrlChanged(OLD, OLD);
        moves.onFeedUrlChanged(OLD, null);
        moves.onFeedUrlChanged(null, NEW);

        assertEquals(Integer.valueOf(5), repository.getKeepLatest().get(OLD));
    }
}
