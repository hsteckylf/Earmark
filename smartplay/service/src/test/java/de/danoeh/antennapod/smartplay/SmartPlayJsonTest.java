package de.danoeh.antennapod.smartplay;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.database.PodDBAdapter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class SmartPlayJsonTest {
    private static final String NEWS = "https://feeds.example.com/news.xml";
    private static final String UNKNOWN = "https://feeds.example.com/unknown.xml";
    private static final String JSON = "{\"version\": 1, \"lists\": [{"
            + "\"name\": \"Daily\", \"isDefault\": true, \"includeInProgress\": true,"
            + "\"keepManualItems\": false, \"autoRegenerate\": true, \"rules\": ["
            + "{\"sourceType\": \"FEED\", \"sourceValue\": \"" + NEWS + "\", \"count\": 1, \"pickOrder\": \"LATEST\"},"
            + "{\"sourceType\": \"TAG\", \"sourceValue\": \"Tech\", \"count\": 2, \"pickOrder\": \"OLDEST\"},"
            + "{\"sourceType\": \"ALL\", \"sourceValue\": null, \"count\": 0, \"pickOrder\": \"RANDOM\"}]}],"
            + "\"feedSpeeds\": [{\"feedUrl\": \"" + NEWS + "\", \"speed\": 1.2}],"
            + "\"feedKeepLatest\": [{\"feedUrl\": \"" + NEWS + "\", \"keepLatest\": 3}],"
            + "\"audioDevices\": [{\"deviceKey\": \"bt:JBL Flip 6|AB:CD\", \"name\": \"JBL Flip 6\","
            + "\"category\": \"BLUETOOTH_SPEAKER\", \"speedPercent\": 70},"
            + "{\"deviceKey\": \"speaker\", \"name\": \"Phone speaker\", \"category\": \"SPEAKER\","
            + "\"speedPercent\": null}]}";

    private SmartPlayDatabase database;
    private SmartPlayRepository repository;

    @Before
    public void setUp() {
        PodDBAdapter.init(RuntimeEnvironment.getApplication());
        PodDBAdapter.deleteDatabase();
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(new Feed(0, null, "News", "link", "description", null, null,
                null, null, "id", null, null, NEWS, System.currentTimeMillis()));
        adapter.close();
        database = new SmartPlayDatabase(RuntimeEnvironment.getApplication());
        repository = new SmartPlayRepository(database);
    }

    @After
    public void tearDown() {
        DBWriter.tearDownTests();
        database.close();
        PodDBAdapter.tearDownTests();
    }

    @Test
    public void testRoundTrip() throws JSONException {
        assertTrue(SmartPlayJson.importAll(repository, JSON).isEmpty());
        DBWriter.tearDownTests();

        SmartPlayList list = repository.getDefaultList();
        assertEquals("Daily", list.getName());
        assertTrue(list.isDefault());
        assertFalse(list.isKeepManualItems());
        assertEquals(3, list.getRules().size());
        assertNull(list.getRules().get(2).getSourceValue());
        assertEquals(1.2f, DBReader.getFeedList().get(0).getPreferences().getFeedPlaybackSpeed(), 0);
        assertEquals(Integer.valueOf(3), repository.getKeepLatest().get(NEWS));

        assertEquals(new JSONObject(JSON).toString(2), SmartPlayJson.exportAll(repository));
    }

    @Test
    public void testDisabledRuleStaysDisabled() throws JSONException {
        SmartPlayList list = new SmartPlayList("List");
        SmartPlayRule rule = new SmartPlayRule(SourceType.ALL, null, 1, PickOrder.LATEST);
        rule.setEnabled(false);
        list.getRules().add(rule);
        repository.insertList(list);

        SmartPlayJson.importAll(repository, SmartPlayJson.exportAll(repository));
        assertFalse(repository.getLists().get(0).getRules().get(0).isEnabled());
    }

    @Test
    public void testGlobalSpeedIsNotExported() throws JSONException {
        assertEquals(FeedPreferences.SPEED_USE_GLOBAL,
                DBReader.getFeedList().get(0).getPreferences().getFeedPlaybackSpeed(), 0);
        JSONObject json = new JSONObject(SmartPlayJson.exportAll(repository));
        assertEquals(0, json.getJSONArray("feedSpeeds").length());
    }

    @Test
    public void testImportReplacesListsWithTheSameName() throws JSONException {
        repository.insertList(new SmartPlayList("Weekend"));
        SmartPlayJson.importAll(repository, JSON);
        SmartPlayJson.importAll(repository, JSON);
        List<SmartPlayList> lists = repository.getLists();
        assertEquals(2, lists.size());
        assertEquals("Weekend", lists.get(0).getName());
        assertEquals("Daily", lists.get(1).getName());
        assertEquals(3, lists.get(1).getRules().size());
    }

    @Test
    public void testImportReportsUnmatchedFeeds() throws JSONException {
        assertEquals(new LinkedHashSet<>(Collections.singletonList(UNKNOWN)),
                SmartPlayJson.importAll(repository, JSON.replace(NEWS, UNKNOWN)));
        assertEquals(Integer.valueOf(3), repository.getKeepLatest().get(UNKNOWN));
    }

    @Test
    public void testInvalidFileChangesNothing() throws JSONException {
        SmartPlayJson.importAll(repository, JSON);
        DBWriter.tearDownTests();
        String before = SmartPlayJson.exportAll(repository);
        for (String invalid : Arrays.asList("", "{}", JSON.replace("\"version\": 1", "\"version\": 2"),
                JSON.replace("LATEST", "NEWEST"), JSON.replace("\"Tech\"", "null"),
                JSON.replace("\"count\": 2", "\"count\": -1"), JSON.replace("1.2", "0"),
                JSON.replace("\"keepLatest\": 3", "\"keepLatest\": 0"))) {
            assertThrows(invalid, JSONException.class, () -> SmartPlayJson.importAll(repository, invalid));
        }
        DBWriter.tearDownTests();
        assertEquals(before, SmartPlayJson.exportAll(repository));
    }
}
