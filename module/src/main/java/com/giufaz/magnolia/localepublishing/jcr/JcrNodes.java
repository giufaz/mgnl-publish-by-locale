package com.giufaz.magnolia.localepublishing.jcr;

import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.Value;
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

    /** Whether the node has a stable identifier, so that it can be matched across versions and copied with it. */
    public static boolean isReferenceable(Node node) throws RepositoryException {
        if (!isFrozen(node)) {
            return node.isNodeType(JcrConstants.MIX_REFERENCEABLE);
        }
        NodeTypeManager types = node.getSession().getWorkspace().getNodeTypeManager();
        if (types.getNodeType(primaryType(node)).isNodeType(JcrConstants.MIX_REFERENCEABLE)) {
            return true;
        }
        if (node.hasProperty(JcrConstants.JCR_FROZENMIXINTYPES)) {
            for (Value mixin : node.getProperty(JcrConstants.JCR_FROZENMIXINTYPES).getValues()) {
                if (types.getNodeType(mixin.getString()).isNodeType(JcrConstants.MIX_REFERENCEABLE)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static String string(Node node, String property) throws RepositoryException {
        return node.hasProperty(property) ? node.getProperty(property).getString() : null;
    }
}
