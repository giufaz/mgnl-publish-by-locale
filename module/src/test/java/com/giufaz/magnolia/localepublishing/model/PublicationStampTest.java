package com.giufaz.magnolia.localepublishing.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.giufaz.magnolia.localepublishing.model.PublicationStamp.NodeFacts;

class PublicationStampTest {

    private static final Instant MODIFIED = Instant.parse("2026-12-09T10:15:30.123Z");

    private static PublicationStamp partial() {
        Map<String, ActivationStatus> statuses = new LinkedHashMap<>();
        statuses.put("en", ActivationStatus.PUBLISHED);
        statuses.put("fr", ActivationStatus.MODIFIED);
        statuses.put("de", ActivationStatus.NOT_PUBLISHED);
        return PublicationStamp.of("u1", "p1", "page", MODIFIED, statuses);
    }

    private static PublicationStamp complete() {
        Map<String, ActivationStatus> statuses = new LinkedHashMap<>();
        statuses.put("en", ActivationStatus.PUBLISHED);
        statuses.put("fr", ActivationStatus.PUBLISHED);
        return PublicationStamp.of("u1", "p1", "page", MODIFIED, statuses);
    }

    @Test
    void test_toJson_theAgreedShapeAndNothingElse() {
        assertEquals("{\"node\":{\"id\":\"u1\",\"parent\":\"p1\",\"name\":\"page\",\"modified\":\"2026-12-09T10:15:30.123Z\"},"
                + "\"locales\":{\"en\":\"published\",\"fr\":\"modified\",\"de\":\"notPublished\"}}", partial().toJson());
        // a date on a full second keeps its milliseconds
        assertEquals("2026-12-14T10:00:00.000Z",
                PublicationStamp.of("u", "p", "n", Instant.parse("2026-12-14T10:00:00Z"), Map.of()).node().modified());
    }

    @Test
    void test_parse_readsWhatToJsonWrites_nullForAnythingElse() {
        assertEquals(partial(), PublicationStamp.parse(partial().toJson()));
        assertNull(PublicationStamp.parse(""));
        assertNull(PublicationStamp.parse(null));
        assertNull(PublicationStamp.parse("{not json"));
        assertNull(PublicationStamp.parse("{\"locales\":{\"de\":\"notPublished\"}}"));
    }

    @Test
    void test_parse_unknownStatusIsNull_theStampIsKept() {
        PublicationStamp stamp = PublicationStamp.parse("{\"node\":{\"id\":\"u1\"},\"locales\":{\"en\":\"published\",\"fr\":\"other\"}}");
        assertEquals(ActivationStatus.PUBLISHED, stamp.locales().get("en"));
        assertNull(stamp.locales().get("fr"));
    }

    @Test
    void test_modifiedAt_alsoWithAnOffset() {
        assertEquals(MODIFIED, new NodeFacts("u1", "p1", "page", "2026-12-09T11:15:30.123+01:00").modifiedAt());
        assertNull(new NodeFacts("u1", "p1", "page", "not a date").modifiedAt());
    }

    @Test
    void test_notPublished_onlyTheLocalesWithThatStatus() {
        assertEquals(Set.of("de"), partial().notPublished());
        assertEquals(Set.of(), complete().notPublished());
    }

    @Test
    void test_anyBehind_someLocaleNotPublishedOrModified() {
        assertTrue(partial().anyBehind());
        assertFalse(complete().anyBehind());
    }
}
