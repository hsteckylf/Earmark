package de.danoeh.antennapod.smartplay;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class LatestDownloadsTest {
    private final Feed feed = new Feed("https://example.com/feed.xml", null, "Daily Tech Headlines");

    @Test
    public void testNewestUndownloadedEpisodesUpToTheCount() {
        List<FeedItem> episodes = Arrays.asList(
                item("day 1", 1000), item("day 4", 4000), item("day 2", 2000), item("day 3", 3000));

        assertEquals(Arrays.asList("day 4", "day 3"), titles(LatestDownloads.select(episodes, 2)));
    }

    @Test
    public void testDownloadedAndPlayedEpisodesUseUpTheCount() {
        FeedItem downloaded = item("day 3", 3000);
        downloaded.getMedia().setDownloaded(true, 1);
        FeedItem played = item("day 2", 2000);
        played.setPlayed(true);
        List<FeedItem> episodes = Arrays.asList(item("day 4", 4000), downloaded, played, item("day 1", 1000));

        assertEquals(Arrays.asList("day 4"), titles(LatestDownloads.select(episodes, 3)));
    }

    @Test
    public void testEpisodesWithoutMediaAreSkipped() {
        FeedItem text = new FeedItem(0, "post", "post", "link", new Date(5000), FeedItem.UNPLAYED, feed);
        List<FeedItem> episodes = Arrays.asList(text, item("day 4", 4000));

        assertEquals(Arrays.asList("day 4"), titles(LatestDownloads.select(episodes, 2)));
    }

    @Test
    public void testCountLargerThanTheFeedOrZero() {
        List<FeedItem> episodes = Arrays.asList(item("day 1", 1000), item("day 2", 2000));

        assertEquals(Arrays.asList("day 2", "day 1"), titles(LatestDownloads.select(episodes, 5)));
        assertTrue(LatestDownloads.select(episodes, 0).isEmpty());
    }

    private FeedItem item(String title, long date) {
        FeedItem item = new FeedItem(0, title, title, "link", new Date(date), FeedItem.UNPLAYED, feed);
        item.setMedia(new FeedMedia(item, "https://example.com/" + date + ".mp3", 1, "audio/mpeg"));
        return item;
    }

    private static List<String> titles(List<FeedItem> items) {
        List<String> titles = new ArrayList<>();
        for (FeedItem item : items) {
            titles.add(item.getTitle());
        }
        return titles;
    }
}
