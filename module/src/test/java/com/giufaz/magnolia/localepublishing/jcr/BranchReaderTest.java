package com.giufaz.magnolia.localepublishing.jcr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Set;

import javax.jcr.RepositoryException;

import org.apache.jackrabbit.JcrConstants;
import org.junit.jupiter.api.Test;

import com.giufaz.magnolia.localepublishing.locale.LocaleSuffixes;
import com.giufaz.magnolia.localepublishing.model.BranchNode;
import com.giufaz.magnolia.localepublishing.model.Leaf;

import info.magnolia.test.mock.jcr.MockNode;

class BranchReaderTest {

    private final BranchReader reader = new BranchReader(new LocaleSuffixes("en", List.of("fr", "de", "de_CH")));

    // a page: title in two locales, a template, an area with a block, an address in French, a sub-page
    private MockNode page() throws RepositoryException {
        MockNode page = node("page", "p1", "mgnl:page");
        page.setProperty("title", "Hello");
        page.setProperty("title_fr", "Bonjour");
        page.setProperty("mgnl:template", "demo:pages/basic");
        page.setProperty("mgnl:lastModified", "2026-12-16");
        page.setProperty("mgnl:pbl-state", "{}");
        MockNode main = node("main", "a1", "mgnl:contentNode");
        MockNode block = node("0", "c1", "mgnl:contentNode");
        block.setProperty("headline_de", "Hallo");
        main.addNode(block);
        page.addNode(main);
        MockNode address = node("address_fr", "x1", "mgnl:contentNode");
        address.setProperty("city", "Lyon");
        page.addNode(address);
        page.addNode(node("child-page", "p2", "mgnl:page"));
        return page;
    }

    private static MockNode node(String name, String id, String type) {
        MockNode node = new MockNode(name, type);
        node.setIdentifier(id);
        node.addMixin(JcrConstants.MIX_REFERENCEABLE);
        return node;
    }

    @Test
    void test_read_propertiesAreLeavesOfTheirLocale() throws RepositoryException {
        BranchNode branch = reader.read(page());
        assertEquals("p1", branch.id());
        assertEquals("page", branch.name());
        assertEquals("en", branch.leaves().get("title").locale());
        assertEquals("fr", branch.leaves().get("title_fr").locale());
        assertFalse(branch.leaves().get("title").isNode());
    }

    @Test
    void test_read_systemAndModulePropertiesAreNoLeaves() throws RepositoryException {
        BranchNode branch = reader.read(page());
        assertEquals(Set.of("title", "title_fr", "address_fr"), branch.leaves().keySet());
        assertTrue(branch.fingerprint().contains("mgnl:template"));
        assertFalse(branch.fingerprint().contains("mgnl:lastModified"));
    }

    @Test
    void test_read_suffixedNodeIsOneLeaf() throws RepositoryException {
        Leaf address = reader.read(page()).leaves().get("address_fr");
        assertTrue(address.isNode());
        assertEquals("fr", address.locale());
    }

    @Test
    void test_read_unsuffixedChildrenAreBranches_subPagesLeftOut() throws RepositoryException {
        BranchNode branch = reader.read(page());
        assertEquals(List.of("a1"), branch.branches().stream().map(BranchNode::id).toList());
        BranchNode block = branch.branches().get(0).branches().get(0);
        assertEquals("c1", block.id());
        assertEquals("de", block.leaves().get("headline_de").locale());
    }

    @Test
    void test_read_binaryResourceIsALeafOfTheDefaultLocale() throws RepositoryException {
        MockNode page = page();
        MockNode image = node("image", "r1", "mgnl:resource");
        image.addMixin(JcrConstants.NT_RESOURCE); // the mock has no type hierarchy: mgnl:resource is an nt:resource
        image.setProperty("jcr:data", new ByteArrayInputStream(new byte[] {1, 2, 3}));
        page.addNode(image);
        Leaf leaf = reader.read(page).leaves().get("image");
        assertTrue(leaf.isNode());
        assertEquals("en", leaf.locale());
    }

    @Test
    void test_read_volatileChangesGiveAnEqualBranch() throws RepositoryException {
        MockNode changed = page();
        changed.setProperty("mgnl:lastModified", "2026-12-17");
        changed.setProperty("mgnl:pbl-state", "{\"x\":1}");
        assertEquals(reader.read(page()), reader.read(changed));
    }

    @Test
    void test_read_templateChangeChangesTheFingerprint() throws RepositoryException {
        MockNode changed = page();
        changed.setProperty("mgnl:template", "demo:pages/other");
        assertNotEquals(reader.read(page()).fingerprint(), reader.read(changed).fingerprint());
    }
}
