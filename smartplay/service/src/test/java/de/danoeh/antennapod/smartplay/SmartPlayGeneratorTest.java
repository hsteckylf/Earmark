package de.danoeh.antennapod.smartplay;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.model.feed.VolumeAdaptionSetting;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

@RunWith(RobolectricTestRunner.class)
public class SmartPlayGeneratorTest {
    private final List<FeedItem> candidates = new ArrayList<>();
    private SmartPlayList list;
    private long nextId = 1;

    @Before
    public void setUp() {
        list = new SmartPlayList("List");
    }

    @Test
    public void testRuleOrderAndNoRepeats() {
        Feed a = feed("a", "Tech");
        Feed b = feed("b", "Tech");
        episode(a, "a1", 1);
        episode(a, "a2", 4);
        episode(b, "b1", 2);
        episode(b, "b2", 3);
        rule(SourceType.FEED, "b", 1, PickOrder.LATEST);
        rule(SourceType.TAG, "Tech", 0, PickOrder.LATEST);
        assertQueue("b2", "a2", "b1", "a1");
    }

    @Test
    public void testCategoryCountIsTotalAcrossFeeds() {
        Feed a = feed("a", "Tech");
        Feed b = feed("b", "Tech");
        Feed c = feed("c", "Other");
        episode(a, "a1", 1);
        episode(a, "a2", 5);
        episode(b, "b1", 4);
        episode(b, "b2", 3);
        episode(c, "c1", 9);
        rule(SourceType.TAG, "Tech", 2, PickOrder.LATEST);
        assertQueue("a2", "b1");
    }

    @Test
    public void testAllFeedsRule() {
        episode(feed("a"), "a1", 1);
        episode(feed("b"), "b1", 2);
        rule(SourceType.ALL, null, 0, PickOrder.OLDEST);
        assertQueue("a1", "b1");
    }

    @Test
    public void testOldestIsExactReverseOfLatest() {
        Feed cordkillers = feed("Cordkillers");
        episode(cordkillers, "new", 9);
        episode(cordkillers, "part 3", 5);
        episode(cordkillers, "part 2", 5);
        episode(cordkillers, "part 1", 5);
        rule(SourceType.FEED, "Cordkillers", 0, PickOrder.LATEST);
        assertQueue("new", "part 3", "part 2", "part 1");
        list.getRules().get(0).setPickOrder(PickOrder.OLDEST);
        assertQueue("part 1", "part 2", "part 3", "new");
    }

    @Test
    public void testRandomIsPermutation() {
        Feed feed = feed("a");
        for (int i = 0; i < 20; i++) {
            episode(feed, "a" + i, i);
        }
        rule(SourceType.FEED, "a", 0, PickOrder.RANDOM);
        List<String> first = generate(null, Collections.emptyList(), 1);
        List<String> second = generate(null, Collections.emptyList(), 2);
        assertEquals(20, first.size());
        assertEquals(new HashSet<>(titles(candidates)), new HashSet<>(first));
        assertEquals(new HashSet<>(first), new HashSet<>(second));
        assertNotEquals(first, second);
    }

    @Test
    public void testSkipsPlayedAndUndownloaded() {
        Feed feed = feed("a");
        episode(feed, "played", 4).setPlayed(true);
        episode(feed, "not downloaded", 3).getMedia().setDownloaded(false, 0);
        episode(feed, "new", 2).setNew();
        episode(feed, "unplayed", 1);
        rule(SourceType.FEED, "a", 0, PickOrder.LATEST);
        assertQueue("new", "unplayed");
    }

    @Test
    public void testIncludeInProgress() {
        Feed feed = feed("a");
        episode(feed, "started", 2).getMedia().setPosition(1000);
        episode(feed, "not started", 1);
        rule(SourceType.FEED, "a", 0, PickOrder.LATEST);
        assertQueue("started", "not started");
        list.setIncludeInProgress(false);
        assertQueue("not started");
    }

    @Test
    public void testCurrentEpisodeStaysFirst() {
        Feed feed = feed("a");
        episode(feed, "a3", 3);
        final FeedItem current = episode(feed, "a2", 2);
        episode(feed, "a1", 1);
        current.getMedia().setPosition(1000);
        list.setIncludeInProgress(false);
        rule(SourceType.FEED, "a", 1, PickOrder.LATEST);
        rule(SourceType.FEED, "a", 1, PickOrder.LATEST);
        assertEquals(Arrays.asList("a2", "a3", "a1"),
                generate(current, Arrays.asList(candidates.get(2), current), 0));
    }

    @Test
    public void testKeepManualItems() {
        Feed feed = feed("a");
        FeedItem a2 = episode(feed, "a2", 2);
        FeedItem a1 = episode(feed, "a1", 1);
        FeedItem manual = episode(feed("b"), "manual", 9);
        manual.getMedia().setDownloaded(false, 0);
        rule(SourceType.FEED, "a", 1, PickOrder.LATEST);
        List<FeedItem> queue = Arrays.asList(manual, a2, a1);
        assertEquals(Arrays.asList("a2", "manual", "a1"), generate(null, queue, 0));
        assertEquals(Arrays.asList("a2", "manual"), episodeTitles(SmartPlayGenerator.buildQueue(list, candidates,
                null, queue, Collections.singleton(manual.getId()), new Random(0))));
        list.setKeepManualItems(false);
        assertEquals(Collections.singletonList("a2"), generate(null, queue, 0));
    }

    @Test
    public void testSkipsMissingUnsubscribedAndDisabledRules() {
        Feed unsubscribed = feed("unsubscribed", "Tech");
        unsubscribed.setState(Feed.STATE_NOT_SUBSCRIBED);
        episode(unsubscribed, "u1", 9);
        episode(feed("a", "Tech"), "a1", 1);
        rule(SourceType.FEED, "missing", 1, PickOrder.LATEST);
        rule(SourceType.FEED, "unsubscribed", 1, PickOrder.LATEST);
        rule(SourceType.TAG, "No such tag", 1, PickOrder.LATEST);
        rule(SourceType.TAG, "Tech", 0, PickOrder.LATEST);
        assertQueue("a1");
        list.getRules().get(3).setEnabled(false);
        assertQueue();
    }

    @Test
    public void testEpisodesKnowWhichRulePickedThem() {
        final FeedItem current = episode(feed("a"), "current", 1);
        final FeedItem manual = episode(feed("b"), "manual", 1);
        episode(feed("c"), "c1", 1);
        rule(SourceType.FEED, "missing", 1, PickOrder.LATEST);
        rule(SourceType.FEED, "c", 1, PickOrder.LATEST);
        List<Integer> rules = new ArrayList<>();
        for (SmartPlayEpisode episode : SmartPlayGenerator.buildQueue(list, candidates, current,
                Collections.singletonList(manual), Collections.singleton(manual.getId()), new Random(0))) {
            rules.add(episode.rule);
        }
        assertEquals(Arrays.asList(SmartPlayEpisode.CURRENT, 1, SmartPlayEpisode.MANUAL), rules);
    }

    @Test
    public void testWorkedExample() {
        Feed top = feed("Top Show", "Top");
        Feed ppp = feed("Politics Politics Politics", "Politics");
        Feed politics = feed("Other Politics", "Politics");
        Feed security = feed("Security Now", "Science and Technology");
        Feed wrong = feed("We're Not Wrong", "Comedy");
        Feed cordkillers = feed("Cordkillers", "Entertainment");
        Feed homeAssistant = feed("Home Assistant Podcast", "Science and Technology");
        Feed weird = feed("Weird Things", "Comedy");
        Feed twit = feed("This Week in Tech", "Science and Technology");
        for (int day = 1; day <= 3; day++) {
            episode(top, "top" + day, day);
            episode(ppp, "ppp" + day, day);
            episode(security, "security" + day, day);
            episode(wrong, "wrong" + day, day);
            episode(homeAssistant, "ha" + day, day);
            episode(weird, "weird" + day, day);
            episode(twit, "twit" + day, day);
        }
        episode(politics, "politics0", 0);
        for (int day = 1; day <= 6; day++) {
            episode(cordkillers, "cord" + day, day);
        }
        rule(SourceType.TAG, "Top", 2, PickOrder.LATEST);
        rule(SourceType.FEED, "Politics Politics Politics", 2, PickOrder.LATEST);
        rule(SourceType.FEED, "Security Now", 1, PickOrder.LATEST);
        rule(SourceType.FEED, "We're Not Wrong", 2, PickOrder.OLDEST);
        rule(SourceType.TAG, "Politics", 1, PickOrder.LATEST);
        rule(SourceType.FEED, "Cordkillers", 5, PickOrder.OLDEST);
        rule(SourceType.FEED, "Home Assistant Podcast", 2, PickOrder.LATEST);
        rule(SourceType.FEED, "Weird Things", 3, PickOrder.LATEST);
        rule(SourceType.FEED, "This Week in Tech", 2, PickOrder.LATEST);
        rule(SourceType.TAG, "Science and Technology", 4, PickOrder.LATEST);
        assertQueue("top3", "top2",
                "ppp3", "ppp2",
                "security3",
                "wrong1", "wrong2",
                "ppp1",
                "cord1", "cord2", "cord3", "cord4", "cord5",
                "ha3", "ha2",
                "weird3", "weird2", "weird1",
                "twit3", "twit2",
                "security2", "security1", "ha1", "twit1");
    }

    private Feed feed(String url, String... tags) {
        Feed feed = new Feed(url, null, url);
        feed.setPreferences(new FeedPreferences(0, FeedPreferences.AutoDownloadSetting.GLOBAL,
                FeedPreferences.AutoDeleteAction.GLOBAL, VolumeAdaptionSetting.OFF,
                FeedPreferences.NewEpisodesAction.GLOBAL, null, null));
        feed.getPreferences().getTags().addAll(Arrays.asList(tags));
        return feed;
    }

    private FeedItem episode(Feed feed, String title, long date) {
        FeedItem item = new FeedItem(nextId++, title, title, title, new Date(date), FeedItem.UNPLAYED, feed);
        FeedMedia media = new FeedMedia(item, title, 1, "audio/mp3");
        media.setDownloaded(true, 1);
        item.setMedia(media);
        candidates.add(item);
        return item;
    }

    private void rule(SourceType sourceType, String sourceValue, int count, PickOrder pickOrder) {
        list.getRules().add(new SmartPlayRule(sourceType, sourceValue, count, pickOrder));
    }

    private List<String> generate(FeedItem current, List<FeedItem> queue, long seed) {
        Set<Long> manualItems = new HashSet<>();
        for (FeedItem item : queue) {
            manualItems.add(item.getId());
        }
        return episodeTitles(SmartPlayGenerator.buildQueue(list, candidates, current, queue, manualItems,
                new Random(seed)));
    }

    private static List<String> episodeTitles(List<SmartPlayEpisode> episodes) {
        List<FeedItem> items = new ArrayList<>();
        for (SmartPlayEpisode episode : episodes) {
            items.add(episode.item);
        }
        return titles(items);
    }

    private static List<String> titles(List<FeedItem> items) {
        List<String> titles = new ArrayList<>();
        for (FeedItem item : items) {
            titles.add(item.getTitle());
        }
        return titles;
    }

    private void assertQueue(String... expected) {
        assertEquals(Arrays.asList(expected), generate(null, Collections.emptyList(), 0));
    }
}
