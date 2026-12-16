package com.giufaz.magnolia.localepublishing.jcr;

import java.util.ArrayList;
import java.util.List;

import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.RepositoryException;

import info.magnolia.cms.util.Rule;
import info.magnolia.jcr.util.NodeTypes;

/** Which children are published with their parent: Magnolia's default rule (areas, components, resources), never sub-pages. */
public final class PublicationScope {

    private static final Rule RULE = defaultRule();

    private PublicationScope() {
    }

    /** Works for the frozen nodes of a version too. */
    private static boolean includes(Node child) throws RepositoryException {
        String name = child.getName();
        return !name.startsWith("jcr:") && !name.startsWith("rep:") && RULE.isAllowed(child);
    }

    /** The children published with the node, in their order. */
    public static List<Node> children(Node node) throws RepositoryException {
        List<Node> children = new ArrayList<>();
        for (NodeIterator it = node.getNodes(); it.hasNext();) {
            Node child = it.nextNode();
            if (includes(child)) {
                children.add(child);
            }
        }
        return children;
    }

    /** As {@code RuleBasedCommand.getDefaultRule()}: Magnolia stores it in a version, for a later restore. A new one each time. */
    public static Rule defaultRule() {
        Rule rule = new Rule();
        rule.addAllowType(NodeTypes.ContentNode.NAME);
        rule.addAllowType(NodeTypes.MetaData.NAME);
        rule.addAllowType(NodeTypes.Resource.NAME);
        return rule;
    }
}
