package com.giufaz.magnolia.localepublishing.jcr;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.Value;
import javax.jcr.nodetype.NodeType;
import javax.jcr.nodetype.NodeTypeManager;

import org.apache.jackrabbit.JcrConstants;

/** Reads a node the same way whether it is a node of a workspace or the frozen node of a version. */
public final class JcrNodes {

    private JcrNodes() {
    }

    public static boolean isFrozen(Node node) throws RepositoryException {
        return node.hasProperty(JcrConstants.JCR_FROZENUUID)
                && JcrConstants.NT_FROZENNODE.equals(node.getProperty(JcrConstants.JCR_PRIMARYTYPE).getString());
    }

    /** For a frozen node, the identifier of the node it was made from. */
    public static String identifier(Node node) throws RepositoryException {
        return isFrozen(node) ? node.getProperty(JcrConstants.JCR_FROZENUUID).getString() : node.getIdentifier();
    }

    public static String primaryType(Node node) throws RepositoryException {
        return isFrozen(node) ? node.getProperty(JcrConstants.JCR_FROZENPRIMARYTYPE).getString() : node.getPrimaryNodeType().getName();
    }

    public static List<String> mixins(Node node) throws RepositoryException {
        List<String> mixins = new ArrayList<>();
        if (isFrozen(node)) {
            if (node.hasProperty(JcrConstants.JCR_FROZENMIXINTYPES)) {
                for (Value value : node.getProperty(JcrConstants.JCR_FROZENMIXINTYPES).getValues()) {
                    mixins.add(value.getString());
                }
            }
        } else {
            for (NodeType type : node.getMixinNodeTypes()) {
                mixins.add(type.getName());
            }
        }
        return mixins;
    }

    /** Whether the node has a stable identifier, so that it can be matched across versions and copied with it. */
    public static boolean isReferenceable(Node node) throws RepositoryException {
        if (!isFrozen(node)) {
            return node.isNodeType(JcrConstants.MIX_REFERENCEABLE);
        }
        NodeTypeManager types = node.getSession().getWorkspace().getNodeTypeManager();
        if (types.getNodeType(primaryType(node)).isNodeType(JcrConstants.MIX_REFERENCEABLE)) {
            return true;
        }
        for (String mixin : mixins(node)) {
            if (types.getNodeType(mixin).isNodeType(JcrConstants.MIX_REFERENCEABLE)) {
                return true;
            }
        }
        return false;
    }

    /** A date property, null if the node does not have it. */
    public static Instant instant(Node node, String property) throws RepositoryException {
        return node.hasProperty(property) ? node.getProperty(property).getDate().toInstant() : null;
    }

    public static String string(Node node, String property) throws RepositoryException {
        return node.hasProperty(property) ? node.getProperty(property).getString() : null;
    }
}
