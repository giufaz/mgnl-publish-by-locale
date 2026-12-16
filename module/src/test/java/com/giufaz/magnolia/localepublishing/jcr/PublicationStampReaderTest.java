package com.giufaz.magnolia.localepublishing.jcr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import javax.jcr.RepositoryException;

import org.junit.jupiter.api.Test;

import com.giufaz.magnolia.localepublishing.ModuleProperties;
import com.giufaz.magnolia.localepublishing.merge.NodeMergerByLocale;
import com.giufaz.magnolia.localepublishing.model.ActivationStatus;
import com.giufaz.magnolia.localepublishing.model.PublicationStamp;
import com.giufaz.magnolia.localepublishing.state.NodePublicationStampCalculator;

import info.magnolia.test.mock.jcr.MockNode;

class PublicationStampReaderTest {

    private static final Instant MODIFIED = Instant.parse("2026-12-09T10:15:30.123Z");

    private final PublicationStampReader reader = new PublicationStampReader(new NodePublicationStampCalculator(new NodeMergerByLocale()));

    private static MockNode stamped(String id, Instant lastModified) throws RepositoryException {
        Map<String, ActivationStatus> statuses = new LinkedHashMap<>();
        statuses.put("en", ActivationStatus.PUBLISHED);
        statuses.put("de", ActivationStatus.NOT_PUBLISHED);
        MockNode node = new MockNode("page", "mgnl:page");
        node.setIdentifier(id);
        node.setProperty(ModuleProperties.STATE, PublicationStamp.of("u1", "p1", "page", MODIFIED, statuses).toJson());
        Calendar date = Calendar.getInstance();
        date.setTimeInMillis(lastModified.toEpochMilli());
        node.setProperty("mgnl:lastModified", date);
        return node;
    }

    @Test
    void test_stampOf_anyStampOrNull() throws RepositoryException {
        assertNotNull(reader.stampOf(stamped("u2", Instant.now())));
        assertNull(reader.stampOf(new MockNode("page", "mgnl:page")));
    }

    @Test
    void test_validStampOf_onlyForTheNodeAndDateItWasWrittenFor() throws RepositoryException {
        assertNotNull(reader.validStampOf(stamped("u1", MODIFIED)));
        assertNull(reader.validStampOf(stamped("u1", MODIFIED.plusSeconds(1))));
        assertNull(reader.validStampOf(stamped("u2", MODIFIED)));
    }

    @Test
    void test_notPublishedOn_onlyWithAValidStamp() throws RepositoryException {
        assertEquals(Set.of("de"), reader.notPublishedOn(stamped("u1", MODIFIED)));
        assertEquals(Set.of(), reader.notPublishedOn(stamped("u1", MODIFIED.plusSeconds(1))));
        assertEquals(Set.of(), reader.notPublishedOn(new MockNode("page", "mgnl:page")));
    }
}
