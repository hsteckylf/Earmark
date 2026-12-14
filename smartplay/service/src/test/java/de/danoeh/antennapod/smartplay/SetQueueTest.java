package de.danoeh.antennapod.smartplay;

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

import de.danoeh.antennapod.event.FeedItemEvent;
import de.danoeh.antennapod.event.QueueEvent;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.database.PodDBAdapter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class SetQueueTest {
    private final List<QueueEvent> queueEvents = Collections.synchronizedList(new ArrayList<>());
    private final List<FeedItemEvent> itemEvents = Collections.synchronizedList(new ArrayList<>());
    private List<FeedItem> items;

    @Before
    public void setUp() {
        PodDBAdapter.init(RuntimeEnvironment.getApplication());
        PodDBAdapter.deleteDatabase();
        Feed feed = new Feed(0, null, "Feed", "link", "description", null, null,
                null, null, "id", null, null, "url", System.currentTimeMillis());
        feed.setItems(new ArrayList<>());
        for (int i = 0; i < 4; i++) {
            FeedItem item = new FeedItem(0, "item " + i, "id" + i, "link" + i, new Date(i), FeedItem.NEW, feed);
            item.setMedia(new FeedMedia(item, "url" + i, 1, "audio/mp3"));
            feed.getItems().add(item);
        }
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feed);
        adapter.close();
        items = feed.getItems();
        EventBus.getDefault().register(this);
    }

    @After
    public void tearDown() {
        EventBus.getDefault().unregister(this);
        DBWriter.tearDownTests();
        PodDBAdapter.tearDownTests();
    }

    @Subscribe
    public void onQueueEvent(QueueEvent event) {
        queueEvents.add(event);
    }

    @Subscribe
    public void onFeedItemEvent(FeedItemEvent event) {
        itemEvents.add(event);
    }

    @Test
    public void testReplacesQueueInGivenOrder() throws Exception {
        DBWriter.setQueue(Arrays.asList(items.get(0), items.get(1), items.get(2))).get();
        DBWriter.tearDownTests();
        queueEvents.clear();
        itemEvents.clear();

        DBWriter.setQueue(Arrays.asList(items.get(3), items.get(2), items.get(0))).get();
        DBWriter.tearDownTests();

        assertQueue(3, 2, 0);
        assertEquals(1, queueEvents.size());
        assertEquals(QueueEvent.Action.SET_QUEUE, queueEvents.get(0).action);
        assertEquals(3, queueEvents.get(0).items.size());
        assertEquals(2, itemEvents.get(0).items.size());
    }

    @Test
    public void testUpdatesQueueTagAndNewState() throws Exception {
        DBWriter.setQueue(Collections.singletonList(items.get(0))).get();
        DBWriter.tearDownTests();

        assertTrue(items.get(0).isTagged(FeedItem.TAG_QUEUE));
        assertFalse(DBReader.getFeedItem(items.get(0).getId()).isNew());
        assertTrue(DBReader.getFeedItem(items.get(1).getId()).isNew());
    }

    @Test
    public void testEmptyListClearsQueue() throws Exception {
        DBWriter.setQueue(items).get();
        DBWriter.setQueue(Collections.emptyList()).get();
        assertQueue();
    }

    private void assertQueue(int... expected) {
        List<FeedItem> queue = DBReader.getQueue();
        assertEquals(expected.length, queue.size());
        for (int i = 0; i < expected.length; i++) {
            assertEquals(items.get(expected[i]).getId(), queue.get(i).getId());
        }
    }
}
