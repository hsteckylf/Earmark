package de.danoeh.antennapod.smartplay;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.Date;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

@RunWith(RobolectricTestRunner.class)
public class EpisodeNumbersTest {
    private SmartPlayDatabase database;
    private EpisodeNumbers numbers;
    private Feed feed;

    @Before
    public void setUp() {
        Context context = RuntimeEnvironment.getApplication();
        database = new SmartPlayDatabase(context);
        numbers = new EpisodeNumbers(database);
        feed = new Feed("https://example.com/feed.xml", null, "Security Now");
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void testNumberFromTitle() {
        assertEquals("1012", EpisodeNumbers.fromTitle("SN 1012: Passkeys"));
        assertEquals("1062", EpisodeNumbers.fromTitle("TWiT 1062: The Year in Review"));
        assertEquals("42", EpisodeNumbers.fromTitle("The Show #42 - Guests"));
        assertEquals("7", EpisodeNumbers.fromTitle("Ep. 7: Starting over"));
        assertEquals("12", EpisodeNumbers.fromTitle("Season finale, episode 12"));
        assertEquals("345", EpisodeNumbers.fromTitle("Weekly roundup 345"));
        assertEquals("3", EpisodeNumbers.fromTitle("Best of 2024, Episode 3"));
        assertNull(EpisodeNumbers.fromTitle("Best of 2024"));
        assertNull(EpisodeNumbers.fromTitle("2023 in review"));
        assertNull(EpisodeNumbers.fromTitle("An interview with a guest"));
        assertNull(EpisodeNumbers.fromTitle(null));
    }

    @Test
    public void testItunesEpisodeIsStoredWhenRefreshEnds() throws Exception {
        FeedItem first = item("first-guid", "Interview with a guest");
        numbers.onItunesElement(EpisodeNumbers.SEASON, "3", first);
        numbers.onItunesElement(EpisodeNumbers.EPISODE, " 1012 ", first);
        FeedItem second = item(null, "Another guest");
        numbers.onItunesElement(EpisodeNumbers.EPISODE, "1013", second);
        second.setMedia(new FeedMedia(second, "https://example.com/1013.mp3", 1, "audio/mpeg"));
        numbers.drain();
        assertNull(EpisodeNumbers.find(database, first));
        numbers.flush();
        numbers.drain();
        assertEquals("1012", EpisodeNumbers.find(database, first));
        assertEquals("1013", EpisodeNumbers.find(database, second));
    }

    @Test
    public void testOtherElementsAndBadValuesAreIgnored() throws Exception {
        FeedItem item = item("guid", "SN 999: Fallback");
        numbers.onItunesElement("duration", "1012", item);
        numbers.onItunesElement(EpisodeNumbers.EPISODE, "twelve", item);
        numbers.onItunesElement(EpisodeNumbers.EPISODE, "12", null);
        numbers.flush();
        numbers.drain();
        assertEquals("999", EpisodeNumbers.find(database, item));
    }

    @Test
    public void testUpgradeAddsEpisodeMeta() {
        SQLiteDatabase db = SQLiteDatabase.create(null);
        db.execSQL("CREATE TABLE episode_event (id INTEGER PRIMARY KEY AUTOINCREMENT, at INTEGER NOT NULL)");
        database.onUpgrade(db, 1, 2);
        db.execSQL("INSERT INTO episode_meta (feed_url, episode_key, episode_number) VALUES ('a', 'b', 1)");
        db.close();
    }

    private FeedItem item(String guid, String title) {
        FeedItem item = new FeedItem(0, title, guid, "link", new Date(), FeedItem.UNPLAYED, feed);
        return item;
    }
}
