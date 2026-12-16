package com.giufaz.magnolia.localepublishing.jcr;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PropertyKindsTest {

    @Test
    void test_isLeaf_contentAndBinaryData() {
        assertTrue(PropertyKinds.isLeaf("title_fr"));
        assertTrue(PropertyKinds.isLeaf("jcr:data"));
        assertTrue(PropertyKinds.isLeaf("jcr:mimeType"));
    }

    @Test
    void test_isSystem_magnoliaPropertiesComparedUnlessVolatile() {
        assertTrue(PropertyKinds.isSystem("mgnl:template"));
        assertTrue(PropertyKinds.counts("mgnl:template"));
        assertTrue(PropertyKinds.isSystem("mgnl:lastModified"));
        assertFalse(PropertyKinds.counts("mgnl:lastModified"));
        assertFalse(PropertyKinds.counts("mgnl:lastActivatedVersion"));
        assertFalse(PropertyKinds.counts("jcr:lastModified"));
    }

    @Test
    void test_isNeverCopied_repositoryAndModuleProperties() {
        assertTrue(PropertyKinds.isNeverCopied("jcr:uuid"));
        assertTrue(PropertyKinds.isNeverCopied("jcr:frozenUuid"));
        assertTrue(PropertyKinds.isNeverCopied("mgnl:pbl-state"));
        assertFalse(PropertyKinds.isSystem("mgnl:pbl-state"));
        assertFalse(PropertyKinds.isLeaf("mgnl:pbl-state"));
        assertFalse(PropertyKinds.counts("mgnl:pbl-state"));
    }
}
