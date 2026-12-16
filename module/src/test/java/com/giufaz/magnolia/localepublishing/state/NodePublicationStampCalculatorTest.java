package com.giufaz.magnolia.localepublishing.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.giufaz.magnolia.localepublishing.merge.NodeMergerByLocale;
import com.giufaz.magnolia.localepublishing.model.ActivationStatus;
import com.giufaz.magnolia.localepublishing.model.BranchNode;
import com.giufaz.magnolia.localepublishing.model.Leaf;
import com.giufaz.magnolia.localepublishing.model.PublicationStamp;
import com.giufaz.magnolia.localepublishing.state.NodePublicationStampCalculator.StaleReason;

class NodePublicationStampCalculatorTest {

    private static final Instant MODIFIED = Instant.parse("2026-12-09T10:15:30.123Z");
    private static final Instant PUBLISHED = Instant.parse("2026-12-09T10:20:00.456Z");
    private static final List<String> LOCALES = List.of("en", "fr", "de");
    private static final BranchNode ONLINE = page("T", "T fr", "T de");

    private final NodePublicationStampCalculator calculator = new NodePublicationStampCalculator(new NodeMergerByLocale());

    private static BranchNode page(String title, String fr, String de) {
        return new BranchNode("u1", "page", "mgnl:page", Map.of(
                "title", new Leaf("title", "en", false, title),
                "title_fr", new Leaf("title_fr", "fr", false, fr),
                "title_de", new Leaf("title_de", "de", false, de)), List.of());
    }

    private static PublicationStamp stamp(ActivationStatus fr) {
        Map<String, ActivationStatus> statuses = new LinkedHashMap<>();
        statuses.put("en", ActivationStatus.PUBLISHED);
        statuses.put("fr", fr);
        return PublicationStamp.of("u1", "p1", "page", MODIFIED, statuses);
    }

    // statuses

    @Test
    void test_statusesOf_notOnline_everyLocaleNotPublished() {
        assertEquals(Map.of("en", ActivationStatus.NOT_PUBLISHED, "fr", ActivationStatus.NOT_PUBLISHED, "de", ActivationStatus.NOT_PUBLISHED),
                calculator.statusesOf(ONLINE, null, LOCALES, Set.of(), false));
    }

    @Test
    void test_statusesOf_publishedModifiedAndNotPublished() {
        assertEquals(Map.of("en", ActivationStatus.PUBLISHED, "fr", ActivationStatus.MODIFIED, "de", ActivationStatus.NOT_PUBLISHED),
                calculator.statusesOf(page("T", "T fr 2", "T de"), ONLINE, LOCALES, Set.of("de"), false));
    }

    @Test
    void test_statusesOf_movedOrRenamed_everyLocaleModified_notPublishedStays() {
        assertEquals(Map.of("en", ActivationStatus.MODIFIED, "fr", ActivationStatus.MODIFIED, "de", ActivationStatus.NOT_PUBLISHED),
                calculator.statusesOf(ONLINE, ONLINE, LOCALES, Set.of("de"), true));
    }

    // locales not published

    @Test
    void test_notPublishedAfterPublish_firstPublication_everyLocaleNotPicked() {
        assertEquals(Set.of("de", "it"), calculator.notPublishedAfterPublish(true, List.of("en", "fr", "de", "it"), Set.of(), Set.of("en", "fr")));
    }

    @Test
    void test_notPublishedAfterPublish_laterPublication_thoseBeforeMinusThePicked() {
        Set<String> before = Set.of("de", "de_CH", "it");
        assertEquals(before, calculator.notPublishedAfterPublish(false, LOCALES, before, Set.of("fr")));
        // de_CH is a locale of its own
        assertEquals(Set.of("de_CH", "it"), calculator.notPublishedAfterPublish(false, LOCALES, before, Set.of("de")));
    }

    @Test
    void test_notPublishedAfterUnpublish_thoseBeforePlusThePicked_twiceIsTheSame() {
        Set<String> once = calculator.notPublishedAfterUnpublish(Set.of("it"), Set.of("fr"));
        assertEquals(Set.of("it", "fr"), once);
        assertEquals(once, calculator.notPublishedAfterUnpublish(once, Set.of("fr")));
    }

    // validity of a stamp

    @Test
    void test_describes_onlyThisNodeAndThisModificationDate() {
        PublicationStamp stamp = stamp(ActivationStatus.MODIFIED);
        assertTrue(calculator.describes(stamp, "u1", MODIFIED));
        // the author node after a partial publication (its date is the publication date), a restore, an edit
        assertFalse(calculator.describes(stamp, "u1", PUBLISHED));
        assertFalse(calculator.describes(stamp, "u1", MODIFIED.plusMillis(1)));
        // a copy: another identifier
        assertFalse(calculator.describes(stamp, "u2", MODIFIED));
        assertFalse(calculator.describes(stamp, "u1", null));
    }

    @Test
    void test_samePlace_sameParentAndName() {
        PublicationStamp stamp = stamp(ActivationStatus.MODIFIED);
        assertTrue(calculator.samePlace(stamp, "p1", "page"));
        assertFalse(calculator.samePlace(stamp, "p2", "page"));
        assertFalse(calculator.samePlace(stamp, "p1", "renamed"));
    }

    @Test
    void test_staleReasonsOnAuthor_partialPublication_exactWhileTheModificationDateIsThePublicationDate() {
        PublicationStamp stamp = stamp(ActivationStatus.MODIFIED);
        // the module set mgnl:lastModified to mgnl:lastActivated
        assertEquals(List.of(), calculator.staleReasonsOnAuthor(stamp, "u1", true, PUBLISHED, PUBLISHED));
        // an edit moves the modification date; another publication moves the publication date
        assertEquals(List.of(StaleReason.CHANGED), calculator.staleReasonsOnAuthor(stamp, "u1", true, PUBLISHED.plusSeconds(5), PUBLISHED));
        assertEquals(List.of(StaleReason.CHANGED), calculator.staleReasonsOnAuthor(stamp, "u1", true, PUBLISHED, PUBLISHED.plusSeconds(5)));
        // edited between the request and the approval: the date was not set
        assertEquals(List.of(StaleReason.CHANGED), calculator.staleReasonsOnAuthor(stamp, "u1", true, MODIFIED.plusSeconds(1), PUBLISHED));
        // "Publish incl. subpages", Unpublish, an import: no published version
        assertEquals(List.of(StaleReason.NO_PUBLISHED_VERSION), calculator.staleReasonsOnAuthor(stamp, "u1", false, PUBLISHED, PUBLISHED));
        assertEquals(List.of(StaleReason.OTHER_NODE, StaleReason.NO_PUBLISHED_VERSION, StaleReason.CHANGED),
                calculator.staleReasonsOnAuthor(stamp, "u2", false, PUBLISHED.plusSeconds(9), null));
    }

    @Test
    void test_staleReasonsOnAuthor_completePublication_exactWhileTheModificationDateIsTheOneInTheStamp() {
        PublicationStamp stamp = stamp(ActivationStatus.PUBLISHED);
        // Magnolia's Publish of the green node sends the same version again: still exact
        assertEquals(List.of(), calculator.staleReasonsOnAuthor(stamp, "u1", true, MODIFIED, PUBLISHED));
        assertEquals(List.of(), calculator.staleReasonsOnAuthor(stamp, "u1", true, MODIFIED, PUBLISHED.plusSeconds(60)));
        assertEquals(List.of(StaleReason.CHANGED), calculator.staleReasonsOnAuthor(stamp, "u1", true, MODIFIED.plusSeconds(1), PUBLISHED));
        // nothing behind: equal dates alone prove nothing (the module did not write them)
        assertEquals(List.of(StaleReason.CHANGED), calculator.staleReasonsOnAuthor(stamp, "u1", true, PUBLISHED, PUBLISHED));
        assertEquals(List.of(StaleReason.OTHER_NODE), calculator.staleReasonsOnAuthor(stamp, "u2", true, MODIFIED, PUBLISHED));
    }
}
