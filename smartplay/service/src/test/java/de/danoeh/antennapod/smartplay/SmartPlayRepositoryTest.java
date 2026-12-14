package de.danoeh.antennapod.smartplay;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class SmartPlayRepositoryTest {
    private SmartPlayDatabase database;
    private SmartPlayRepository repository;

    @Before
    public void setUp() {
        database = new SmartPlayDatabase(RuntimeEnvironment.getApplication());
        repository = new SmartPlayRepository(database);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void testMoveRuleDown() {
        long listId = insertList("List", "a", "b", "c", "d");
        repository.moveRule(listId, 0, 2);
        assertRules(listId, "b", "c", "a", "d");
    }

    @Test
    public void testMoveRuleUp() {
        long listId = insertList("List", "a", "b", "c", "d");
        repository.moveRule(listId, 3, 0);
        assertRules(listId, "d", "a", "b", "c");
    }

    @Test
    public void testMoveRuleToSamePosition() {
        long listId = insertList("List", "a", "b", "c");
        repository.moveRule(listId, 1, 1);
        assertRules(listId, "a", "b", "c");
    }

    @Test
    public void testMoveRuleDoesNotAffectOtherLists() {
        long listId = insertList("List", "a", "b");
        long otherListId = insertList("Other", "c", "d");
        repository.moveRule(listId, 0, 1);
        assertRules(listId, "b", "a");
        assertRules(otherListId, "c", "d");
    }

    @Test
    public void testMoveRuleOutOfRangeChangesNothing() {
        long listId = insertList("List", "a", "b");
        assertThrows(IndexOutOfBoundsException.class, () -> repository.moveRule(listId, 0, 2));
        assertRules(listId, "a", "b");
    }

    @Test
    public void testInsertUpdateAndDeleteRule() {
        long listId = insertList("List", "a", "b");
        repository.insertRule(listId, new SmartPlayRule(SourceType.TAG, "c", 2, PickOrder.OLDEST));
        assertRules(listId, "a", "b", "c");

        SmartPlayRule rule = repository.getRules(listId).get(2);
        rule.setSource(SourceType.ALL, null);
        rule.setCount(SmartPlayRule.COUNT_ALL);
        rule.setPickOrder(PickOrder.RANDOM);
        rule.setEnabled(false);
        repository.updateRule(rule);
        rule = repository.getRules(listId).get(2);
        assertEquals(SourceType.ALL, rule.getSourceType());
        assertNull(rule.getSourceValue());
        assertEquals(SmartPlayRule.COUNT_ALL, rule.getCount());
        assertEquals(PickOrder.RANDOM, rule.getPickOrder());
        assertFalse(rule.isEnabled());

        repository.deleteRule(repository.getRules(listId).get(0));
        assertEquals(2, repository.getRules(listId).size());
        assertEquals("b", repository.getRules(listId).get(0).getSourceValue());
        assertEquals(0, repository.getRules(listId).get(0).getPosition());
        assertEquals(1, repository.getRules(listId).get(1).getPosition());
    }

    @Test
    public void testSaveListReplacesRules() {
        SmartPlayList list = new SmartPlayList("List");
        list.getRules().add(new SmartPlayRule(SourceType.FEED, "a", 1, PickOrder.LATEST));
        repository.saveList(list);
        assertRules(list.getId(), "a");

        list = repository.getList(list.getId());
        list.setName("Renamed");
        list.getRules().add(0, new SmartPlayRule(SourceType.FEED, "b", 1, PickOrder.LATEST));
        repository.saveList(list);
        assertEquals(1, repository.getLists().size());
        assertEquals("Renamed", repository.getLists().get(0).getName());
        assertRules(list.getId(), "b", "a");
    }

    @Test
    public void testDeleteListDeletesItsRules() {
        long listId = insertList("List", "a", "b");
        repository.deleteList(listId);
        assertNull(repository.getList(listId));
        assertTrue(repository.getRules(listId).isEmpty());
    }

    @Test
    public void testOnlyOneDefaultList() {
        assertNull(repository.getDefaultList());
        long firstId = insertList("First");
        assertEquals(firstId, repository.getDefaultList().getId());

        SmartPlayList second = new SmartPlayList("Second");
        second.setDefault(true);
        repository.insertList(second);
        assertEquals(second.getId(), repository.getDefaultList().getId());

        SmartPlayList first = repository.getList(firstId);
        first.setDefault(true);
        repository.updateList(first);
        assertEquals(firstId, repository.getDefaultList().getId());
        assertFalse(repository.getList(second.getId()).isDefault());
    }

    @Test
    public void testKeepLatest() {
        repository.setKeepLatest("url", 3);
        repository.setKeepLatest("url", 5);
        assertEquals(Integer.valueOf(5), repository.getKeepLatest().get("url"));
        repository.removeKeepLatest("url");
        assertTrue(repository.getKeepLatest().isEmpty());
    }

    private long insertList(String name, String... feedUrls) {
        SmartPlayList list = new SmartPlayList(name);
        for (String feedUrl : feedUrls) {
            list.getRules().add(new SmartPlayRule(SourceType.FEED, feedUrl, 1, PickOrder.LATEST));
        }
        repository.insertList(list);
        return list.getId();
    }

    private void assertRules(long listId, String... expected) {
        List<String> actual = new ArrayList<>();
        List<SmartPlayRule> rules = repository.getRules(listId);
        for (int i = 0; i < rules.size(); i++) {
            assertEquals(i, rules.get(i).getPosition());
            actual.add(rules.get(i).getSourceValue());
        }
        assertEquals(Arrays.asList(expected), actual);
    }
}
