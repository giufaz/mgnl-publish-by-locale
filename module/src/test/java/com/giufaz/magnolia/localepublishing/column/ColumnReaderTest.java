package com.giufaz.magnolia.localepublishing.column;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import javax.jcr.RepositoryException;

import org.junit.jupiter.api.Test;

import com.giufaz.magnolia.localepublishing.column.ColumnReader.Reading;
import com.giufaz.magnolia.localepublishing.column.ColumnReader.Source;
import com.giufaz.magnolia.localepublishing.model.ActivationStatus;

/** The status column: validity and expiry of the cache, and the reading order (cache, stamp, exact check). */
class ColumnReaderTest {

    private static final long DAY = TimeUnit.DAYS.toMillis(1);
    private static final long IDLE = 14 * DAY;
    private static final Instant MODIFIED = Instant.parse("2026-12-15T10:00:00.000Z");
    private static final Instant ACTIVATED = Instant.parse("2026-12-15T10:05:00.000Z");
    private static final StateCache.Key KEY = new StateCache.Key("website", "id-1");

    private static NodeFacts facts() {
        return new NodeFacts("/a/page", MODIFIED, ACTIVATED, "1.2", 1, List.of("en", "fr", "de"));
    }

    private static Map<String, ActivationStatus> states(ActivationStatus en, ActivationStatus fr, ActivationStatus de) {
        Map<String, ActivationStatus> states = new LinkedHashMap<>();
        states.put("en", en);
        states.put("fr", fr);
        states.put("de", de);
        return states;
    }

    /** A row that counts what is asked of it. */
    private static final class TestRow implements ColumnReader.Row {
        private final Map<String, ActivationStatus> recorded;
        private final Map<String, ActivationStatus> exact;
        private final List<String> asked = new ArrayList<>();

        private TestRow(Map<String, ActivationStatus> recorded, Map<String, ActivationStatus> exact) {
            this.recorded = recorded;
            this.exact = exact;
        }

        @Override
        public Map<String, ActivationStatus> recorded() {
            asked.add("recorded");
            return recorded;
        }

        @Override
        public Map<String, ActivationStatus> exact() {
            asked.add("exact");
            return exact;
        }
    }

    // --- The cache ---

    @Test
    void test_get_entry_usedOnlyWhileEveryStoredValueEqualsTheNodes() {
        StateCache cache = new StateCache();
        Map<String, ActivationStatus> stored = states(ActivationStatus.PUBLISHED, ActivationStatus.MODIFIED, ActivationStatus.NOT_PUBLISHED);
        cache.put(KEY, facts(), stored, 0, IDLE);
        assertEquals(stored, cache.get(KEY, facts(), 1, IDLE));
        // the site's order is kept
        assertEquals(List.of("en", "fr", "de"), List.copyOf(cache.get(KEY, facts(), 1, IDLE).keySet()));
        // edited
        assertNull(cache.get(KEY, new NodeFacts("/a/page", MODIFIED.plusMillis(1), ACTIVATED, "1.2", 1, List.of("en", "fr", "de")), 1, IDLE));
        // published again
        assertNull(cache.get(KEY, new NodeFacts("/a/page", MODIFIED, ACTIVATED.plusMillis(1), "1.2", 1, List.of("en", "fr", "de")), 1, IDLE));
        assertNull(cache.get(KEY, new NodeFacts("/a/page", MODIFIED, ACTIVATED, "1.3", 1, List.of("en", "fr", "de")), 1, IDLE));
        // published without a version, or unpublished: the pointer is gone
        assertNull(cache.get(KEY, new NodeFacts("/a/page", MODIFIED, ACTIVATED, null, 1, List.of("en", "fr", "de")), 1, IDLE));
        // Magnolia's status changed
        assertNull(cache.get(KEY, new NodeFacts("/a/page", MODIFIED, ACTIVATED, "1.2", 2, List.of("en", "fr", "de")), 1, IDLE));
        // an ancestor was moved or renamed
        assertNull(cache.get(KEY, new NodeFacts("/b/page", MODIFIED, ACTIVATED, "1.2", 1, List.of("en", "fr", "de")), 1, IDLE));
        // a language added, removed, or the order changed
        assertNull(cache.get(KEY, new NodeFacts("/a/page", MODIFIED, ACTIVATED, "1.2", 1, List.of("en", "fr", "de", "it")), 1, IDLE));
        assertNull(cache.get(KEY, new NodeFacts("/a/page", MODIFIED, ACTIVATED, "1.2", 1, List.of("en", "fr")), 1, IDLE));
        assertNull(cache.get(KEY, new NodeFacts("/a/page", MODIFIED, ACTIVATED, "1.2", 1, List.of("en", "de", "fr")), 1, IDLE));
        // the node itself is as before: its entry is still there and still good
        assertEquals(stored, cache.get(KEY, facts(), 2, IDLE));
        assertEquals(1, cache.size());
    }

    @Test
    void test_get_key_isTheWorkspaceAndTheIdentifier() {
        StateCache cache = new StateCache();
        cache.put(KEY, facts(), states(ActivationStatus.PUBLISHED, ActivationStatus.PUBLISHED, ActivationStatus.PUBLISHED), 0, IDLE);
        assertNull(cache.get(new StateCache.Key("dam", "id-1"), facts(), 1, IDLE));
        assertNull(cache.get(new StateCache.Key("website", "id-2"), facts(), 1, IDLE));
    }

    @Test
    void test_put_newResult_replacesTheEntryOfTheNode() {
        StateCache cache = new StateCache();
        cache.put(KEY, facts(), states(ActivationStatus.PUBLISHED, ActivationStatus.PUBLISHED, ActivationStatus.PUBLISHED), 0, IDLE);
        NodeFacts edited = new NodeFacts("/a/page", MODIFIED.plusSeconds(60), ACTIVATED, "1.2", 1, List.of("en", "fr", "de"));
        Map<String, ActivationStatus> now = states(ActivationStatus.PUBLISHED, ActivationStatus.MODIFIED, ActivationStatus.PUBLISHED);
        cache.put(KEY, edited, now, 1, IDLE);
        assertEquals(1, cache.size());
        assertEquals(now, cache.get(KEY, edited, 2, IDLE));
        assertNull(cache.get(KEY, facts(), 2, IDLE));
    }

    @Test
    void test_get_entryIdleTooLong_isDroppedAndAReadKeepsItAlive() {
        StateCache cache = new StateCache();
        Map<String, ActivationStatus> stored = states(ActivationStatus.PUBLISHED, ActivationStatus.PUBLISHED, ActivationStatus.PUBLISHED);
        cache.put(KEY, facts(), stored, 0, IDLE);
        // read on day 10 and on day 20: never idle for 14 days
        assertEquals(stored, cache.get(KEY, facts(), 10 * DAY, IDLE));
        assertEquals(stored, cache.get(KEY, facts(), 20 * DAY, IDLE));
        // exactly 14 days idle is still good, one millisecond more is not
        assertEquals(stored, cache.get(KEY, facts(), 34 * DAY, IDLE));
        assertNull(cache.get(KEY, facts(), 48 * DAY + 1, IDLE));
        assertEquals(0, cache.size());
    }

    @Test
    void test_put_entriesNobodyReads_areDropped() {
        StateCache cache = new StateCache();
        Map<String, ActivationStatus> stored = states(ActivationStatus.PUBLISHED, ActivationStatus.PUBLISHED, ActivationStatus.PUBLISHED);
        StateCache.Key deleted = new StateCache.Key("website", "deleted-node");
        StateCache.Key other = new StateCache.Key("website", "other");
        cache.put(deleted, facts(), stored, 0, IDLE);
        // within the idle time nothing is dropped
        cache.put(KEY, facts(), stored, 10 * DAY, IDLE);
        assertEquals(2, cache.size());
        // 15 days after its last read the entry of the deleted node goes, at the next store
        cache.put(other, facts(), stored, 15 * DAY, IDLE);
        assertEquals(2, cache.size());
        assertEquals(stored, cache.get(KEY, facts(), 15 * DAY, IDLE));
        assertEquals(stored, cache.get(other, facts(), 15 * DAY, IDLE));
    }

    @Test
    void test_get_idleTime_isTheOneGivenAtEachCallAndZeroKeepsNothing() {
        StateCache cache = new StateCache();
        Map<String, ActivationStatus> stored = states(ActivationStatus.PUBLISHED, ActivationStatus.PUBLISHED, ActivationStatus.PUBLISHED);
        cache.put(KEY, facts(), stored, 0, IDLE);
        // the setting was lowered to 1 day: the entry, read 2 days ago, is not used
        assertNull(cache.get(KEY, facts(), 2 * DAY, DAY));
        cache.put(KEY, facts(), stored, 2 * DAY, 0);
        assertEquals(0, cache.size());
        assertNull(cache.get(KEY, facts(), 2 * DAY, 0));
    }

    // --- The reading order ---

    @Test
    void test_read_goodEntry_answersWithoutReadingAnythingElse() throws RepositoryException {
        StateCache cache = new StateCache();
        Map<String, ActivationStatus> stored = states(ActivationStatus.PUBLISHED, ActivationStatus.MODIFIED, ActivationStatus.NOT_PUBLISHED);
        cache.put(KEY, facts(), stored, 0, IDLE);
        TestRow row = new TestRow(states(ActivationStatus.MODIFIED, ActivationStatus.MODIFIED, ActivationStatus.MODIFIED), null);
        Reading reading = new ColumnReader(cache).read(KEY, facts(), false, row, 1, IDLE);
        assertEquals(Source.CACHE, reading.source());
        assertEquals(stored, reading.states());
        assertEquals(List.of(), row.asked);
    }

    @Test
    void test_read_noGoodEntry_exactStampAnswersAndGoesInTheCache() throws RepositoryException {
        StateCache cache = new StateCache();
        ColumnReader reader = new ColumnReader(cache);
        Map<String, ActivationStatus> recorded = states(ActivationStatus.PUBLISHED, ActivationStatus.PUBLISHED, ActivationStatus.NOT_PUBLISHED);
        TestRow row = new TestRow(recorded, null);
        Reading reading = reader.read(KEY, facts(), false, row, 0, IDLE);
        assertEquals(Source.STAMP, reading.source());
        assertEquals(recorded, reading.states());
        assertEquals(List.of("recorded"), row.asked);
        // next display: from the cache
        Reading again = reader.read(KEY, facts(), false, row, 1, IDLE);
        assertEquals(Source.CACHE, again.source());
        assertEquals(recorded, again.states());
        assertEquals(List.of("recorded"), row.asked);
    }

    @Test
    void test_read_noExactStamp_exactCheckAnswersAndGoesInTheCache() throws RepositoryException {
        StateCache cache = new StateCache();
        ColumnReader reader = new ColumnReader(cache);
        Map<String, ActivationStatus> exact = states(ActivationStatus.PUBLISHED, ActivationStatus.MODIFIED, ActivationStatus.PUBLISHED);
        TestRow row = new TestRow(null, exact);
        Reading reading = reader.read(KEY, facts(), false, row, 0, IDLE);
        assertEquals(Source.EXACT_CHECK, reading.source());
        assertEquals(exact, reading.states());
        assertEquals(List.of("recorded", "exact"), row.asked);
        assertEquals(Source.CACHE, reader.read(KEY, facts(), false, row, 1, IDLE).source());
        assertEquals(List.of("recorded", "exact"), row.asked);
    }

    @Test
    void test_read_entryForOtherValues_isNotUsedAndIsReplaced() throws RepositoryException {
        StateCache cache = new StateCache();
        ColumnReader reader = new ColumnReader(cache);
        reader.read(KEY, facts(), false, new TestRow(null, states(ActivationStatus.PUBLISHED, ActivationStatus.PUBLISHED, ActivationStatus.PUBLISHED)), 0, IDLE);
        // the node was edited: the exact check runs again and its result takes the place of the old one
        NodeFacts edited = new NodeFacts("/a/page", MODIFIED.plusSeconds(5), ACTIVATED, "1.2", 1, List.of("en", "fr", "de"));
        Map<String, ActivationStatus> exact = states(ActivationStatus.PUBLISHED, ActivationStatus.MODIFIED, ActivationStatus.PUBLISHED);
        TestRow row = new TestRow(null, exact);
        Reading reading = reader.read(KEY, edited, false, row, 1, IDLE);
        assertEquals(Source.EXACT_CHECK, reading.source());
        assertEquals(exact, reading.states());
        assertEquals(1, cache.size());
        assertEquals(Source.CACHE, reader.read(KEY, edited, false, row, 2, IDLE).source());
    }

    @Test
    void test_read_neverPublishedNode_isNotPublishedEverywhereWithoutCheckOrEntry() throws RepositoryException {
        StateCache cache = new StateCache();
        NodeFacts draft = new NodeFacts("/a/draft", MODIFIED, null, null, 0, List.of("en", "fr", "de"));
        TestRow row = new TestRow(null, null);
        Reading reading = new ColumnReader(cache).read(KEY, draft, true, row, 0, IDLE);
        assertEquals(Source.NEVER_PUBLISHED, reading.source());
        assertEquals(states(ActivationStatus.NOT_PUBLISHED, ActivationStatus.NOT_PUBLISHED, ActivationStatus.NOT_PUBLISHED), reading.states());
        assertEquals(List.of("en", "fr", "de"), List.copyOf(reading.states().keySet()));
        assertEquals(List.of("recorded"), row.asked);
        assertEquals(0, cache.size());
    }

    @Test
    void test_read_stamp_comesBeforeTheShortCut() throws RepositoryException {
        // never the case on a real node (an exact object needs a published version): the order is what is tested
        Map<String, ActivationStatus> recorded = states(ActivationStatus.PUBLISHED, ActivationStatus.PUBLISHED, ActivationStatus.PUBLISHED);
        Reading reading = new ColumnReader(new StateCache()).read(KEY, facts(), true, new TestRow(recorded, null), 0, IDLE);
        assertEquals(Source.STAMP, reading.source());
    }

    @Test
    void test_read_cacheOff_everyReadGoesToTheNode() throws RepositoryException {
        StateCache cache = new StateCache();
        ColumnReader reader = new ColumnReader(cache);
        Map<String, ActivationStatus> exact = states(ActivationStatus.PUBLISHED, ActivationStatus.MODIFIED, ActivationStatus.PUBLISHED);
        TestRow row = new TestRow(null, exact);
        assertEquals(Source.EXACT_CHECK, reader.read(KEY, facts(), false, row, 0, 0).source());
        assertEquals(Source.EXACT_CHECK, reader.read(KEY, facts(), false, row, 1, 0).source());
        assertEquals(0, cache.size());
        assertSame(exact, reader.read(KEY, facts(), false, row, 2, 0).states());
    }
}
