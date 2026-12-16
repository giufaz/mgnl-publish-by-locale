package com.giufaz.magnolia.localepublishing.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;

import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.nodetype.NoSuchNodeTypeException;

import org.junit.jupiter.api.Test;

import com.giufaz.magnolia.localepublishing.PublishByLocaleModule;

/** Module config {@code excludedNodeTypes}: which nodes never get publication by locale. */
class ExcludedNodeTypesTest {

    private final PublishByLocaleModule module = mock(PublishByLocaleModule.class);
    private final ExcludedNodeTypes excluded = new ExcludedNodeTypes(() -> module);

    @Test
    void test_of_default_excludesNothing() {
        when(module.getExcludedNodeTypes()).thenReturn(List.of());
        Node node = mock(Node.class);
        assertNull(excluded.of(node));
        verifyNoInteractions(node);
    }

    @Test
    void test_of_listedTypeOrMixin_isExcluded() throws RepositoryException {
        when(module.getExcludedNodeTypes()).thenReturn(Arrays.asList("my:other", null, " ", " my:mixin "));
        Node excludedNode = mock(Node.class);
        when(excludedNode.isNodeType("my:mixin")).thenReturn(true);
        assertEquals("my:mixin", excluded.of(excludedNode));
        assertNull(excluded.of(mock(Node.class)));
    }

    @Test
    void test_of_unknownType_excludesNothing() throws RepositoryException {
        when(module.getExcludedNodeTypes()).thenReturn(List.of("unknown:type", "my:mixin"));
        Node node = mock(Node.class);
        when(node.isNodeType("unknown:type")).thenThrow(new NoSuchNodeTypeException("unknown:type"));
        assertNull(excluded.of(node));
        when(node.isNodeType("my:mixin")).thenReturn(true);
        assertEquals("my:mixin", excluded.of(node));
    }
}
