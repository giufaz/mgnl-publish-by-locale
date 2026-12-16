package com.giufaz.magnolia.localepublishing.publication;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import javax.jcr.RepositoryException;

import org.junit.jupiter.api.Test;

import com.giufaz.magnolia.localepublishing.locale.LocaleSuffixes;
import com.giufaz.magnolia.localepublishing.publication.NodeInspector.BaseKind;
import com.giufaz.magnolia.localepublishing.publication.NodeInspector.Inspection;
import com.giufaz.magnolia.localepublishing.publication.NodeInspector.PublishedBase;

import info.magnolia.test.mock.jcr.MockNode;

class PublicationRefusalsTest {

    private static final LocaleSuffixes SUFFIXES = new LocaleSuffixes("en", List.of("fr", "de"));

    private final PublicationRefusals refusals = new PublicationRefusals();

    private static MockNode page() throws RepositoryException {
        MockNode root = new MockNode("site", "mgnl:page");
        root.addMixin("mgnl:activatable");
        root.setProperty("mgnl:activationStatus", true);
        MockNode page = new MockNode("page", "mgnl:page");
        page.addMixin("mgnl:activatable");
        page.addMixin("mgnl:versionable");
        root.addNode(page);
        return page;
    }

    private static Inspection inspection(MockNode node, BaseKind kind, boolean moved, LocaleSuffixes suffixes) {
        return new Inspection(node, suffixes, null, new PublishedBase(kind, null, null, null, Set.of(), moved,
                kind == BaseKind.UNKNOWN ? "unknown" : null));
    }

    private static Inspection inspection(BaseKind kind, boolean moved) throws RepositoryException {
        return inspection(page(), kind, moved, SUFFIXES);
    }

    @Test
    void test_ofNode_aPublishableNode_noRefusal() throws RepositoryException {
        assertEquals(Optional.empty(), refusals.ofNode(inspection(BaseKind.NONE, false), true));
    }

    @Test
    void test_ofNode_notPublishableOnItsOwn() throws RepositoryException {
        assertTrue(refusals.ofNode(inspection(new MockNode("x", "mgnl:contentNode"), BaseKind.NONE, false, SUFFIXES), true).isPresent());
    }

    @Test
    void test_ofNode_markedForDeletion() throws RepositoryException {
        MockNode node = page();
        node.addMixin("mgnl:deleted");
        assertTrue(refusals.ofNode(inspection(node, BaseKind.VERSION, false, SUFFIXES), true).get().contains("deletion"));
    }

    @Test
    void test_ofNode_siteWithOneLanguage() throws RepositoryException {
        assertTrue(refusals.ofNode(inspection(page(), BaseKind.NONE, false, new LocaleSuffixes("en", List.of())), true).isPresent());
    }

    @Test
    void test_ofNode_parentNotPublished_onlyForAPublication() throws RepositoryException {
        MockNode node = page();
        ((MockNode) node.getParent()).setProperty("mgnl:activationStatus", false);
        assertTrue(refusals.ofNode(inspection(node, BaseKind.NONE, false, SUFFIXES), true).get().contains("parent"));
        assertEquals(Optional.empty(), refusals.ofNode(inspection(node, BaseKind.NONE, false, SUFFIXES), false));
    }

    @Test
    void test_ofPublication_firstPublication_needsTheDefaultLocale() throws RepositoryException {
        assertTrue(refusals.ofPublication(inspection(BaseKind.NONE, false), Set.of("fr")).get().contains("(en)"));
        assertEquals(Optional.empty(), refusals.ofPublication(inspection(BaseKind.NONE, false), Set.of("en", "fr")));
    }

    @Test
    void test_ofPublication_movedOrRenamed_needsTheDefaultLocale() throws RepositoryException {
        assertTrue(refusals.ofPublication(inspection(BaseKind.VERSION, true), Set.of("fr")).isPresent());
        assertEquals(Optional.empty(), refusals.ofPublication(inspection(BaseKind.VERSION, false), Set.of("fr")));
    }

    @Test
    void test_ofPublication_nothingPickedOrUnknownBase() throws RepositoryException {
        assertTrue(refusals.ofPublication(inspection(BaseKind.VERSION, false), Set.of()).isPresent());
        assertEquals(Optional.of("unknown"), refusals.ofPublication(inspection(BaseKind.UNKNOWN, false), Set.of("en")));
    }

    @Test
    void test_ofUnpublication_theDefaultLocaleIsMagnoliasUnpublish_neverRefusedHere() throws RepositoryException {
        assertEquals(Optional.empty(), refusals.ofUnpublication(inspection(BaseKind.NONE, false), Set.of("en")));
    }

    @Test
    void test_ofUnpublication_notPublishedUnknownOrMoved() throws RepositoryException {
        assertTrue(refusals.ofUnpublication(inspection(BaseKind.NONE, false), Set.of("fr")).get().contains("not published"));
        assertEquals(Optional.of("unknown"), refusals.ofUnpublication(inspection(BaseKind.UNKNOWN, false), Set.of("fr")));
        assertTrue(refusals.ofUnpublication(inspection(BaseKind.VERSION, true), Set.of("fr")).get().contains("moved"));
        assertEquals(Optional.empty(), refusals.ofUnpublication(inspection(BaseKind.VERSION, false), Set.of("fr")));
    }
}
