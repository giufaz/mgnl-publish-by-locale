package com.giufaz.magnolia.localepublishing.jcr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import javax.jcr.PropertyType;
import javax.jcr.RepositoryException;

import org.junit.jupiter.api.Test;

import info.magnolia.test.mock.jcr.MockNode;

class FingerprintsTest {

    private final MockNode node = new MockNode("n", "mgnl:contentNode");

    @Test
    void test_of_sameValueSameFingerprint() throws RepositoryException {
        node.setProperty("a", "Hello");
        node.setProperty("b", "Hello");
        assertEquals(Fingerprints.of(node.getProperty("a")), Fingerprints.of(node.getProperty("b")));
    }

    @Test
    void test_of_typeCounts() throws RepositoryException {
        node.setProperty("text", "1");
        node.setProperty("number", 1L);
        assertNotEquals(Fingerprints.of(node.getProperty("text")), Fingerprints.of(node.getProperty("number")));
    }

    @Test
    void test_of_listsCannotBeConfused() throws RepositoryException {
        node.setProperty("one", new String[] {"a,b"});
        node.setProperty("two", new String[] {"a", "b"});
        assertNotEquals(Fingerprints.of(node.getProperty("one")), Fingerprints.of(node.getProperty("two")));
    }

    @Test
    void test_of_binaryByItsHash() throws RepositoryException {
        node.setProperty("data", new ByteArrayInputStream("photo".getBytes(StandardCharsets.UTF_8)));
        node.setProperty("same", new ByteArrayInputStream("photo".getBytes(StandardCharsets.UTF_8)));
        assertEquals(PropertyType.BINARY, node.getProperty("data").getType());
        assertTrue(Fingerprints.of(node.getProperty("data")).contains("sha256:"));
        assertEquals(Fingerprints.of(node.getProperty("data")), Fingerprints.of(node.getProperty("same")));
    }

    @Test
    void test_ofWholeNode_volatilePropertiesDoNotCount() throws RepositoryException {
        MockNode a = new MockNode("address_fr", "mgnl:contentNode");
        a.setProperty("city", "Lyon");
        MockNode b = new MockNode("address_fr", "mgnl:contentNode");
        b.setProperty("city", "Lyon");
        b.setProperty("mgnl:lastModifiedBy", "editor");
        assertEquals(Fingerprints.ofWholeNode(a), Fingerprints.ofWholeNode(b));
        b.setProperty("city", "Nice");
        assertNotEquals(Fingerprints.ofWholeNode(a), Fingerprints.ofWholeNode(b));
    }
}
