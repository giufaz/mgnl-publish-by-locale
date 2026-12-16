package com.giufaz.magnolia.localepublishing.config;

import java.util.List;

import javax.jcr.Node;
import javax.jcr.RepositoryException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.giufaz.magnolia.localepublishing.PublishByLocaleModule;

import jakarta.inject.Inject;
import jakarta.inject.Provider;
import jakarta.inject.Singleton;

/**
 * The node types of {@code excludedNodeTypes}: a node of one of them (primary type, supertype or mixin) never gets
 * publication by locale. Read at every check, so a change applies at once.
 */
@Singleton
public class ExcludedNodeTypes {

    private static final Logger log = LoggerFactory.getLogger(ExcludedNodeTypes.class);

    private final Provider<PublishByLocaleModule> module;

    @Inject
    public ExcludedNodeTypes(Provider<PublishByLocaleModule> module) {
        this.module = module;
    }

    /** @return the excluded type the node has, or null */
    public String of(Node node) {
        List<String> types = module.get().getExcludedNodeTypes();
        if (types.isEmpty()) {
            return null;
        }
        for (String type : types) {
            try {
                if (type != null && !type.isBlank() && node.isNodeType(type.trim())) {
                    return type.trim();
                }
            } catch (RepositoryException | RuntimeException e) {
                // a type or a namespace this instance does not know: no node can have it
                log.debug("Excluded node type {} cannot be checked on {}: ignored", type, node, e);
            }
        }
        return null;
    }
}
