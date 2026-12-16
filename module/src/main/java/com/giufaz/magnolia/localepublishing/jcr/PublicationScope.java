package com.giufaz.magnolia.localepublishing.jcr;

import javax.jcr.Node;
import javax.jcr.RepositoryException;

import info.magnolia.cms.util.Rule;
import info.magnolia.jcr.util.NodeTypes;

/** Which children are published with their parent: Magnolia's default rule (areas, components, resources), never sub-pages. */
public final class PublicationScope {

    private static final Rule RULE = defaultRule();

    private PublicationScope() {
    }

    /** Works for the frozen nodes of a version too. */
    public static boolean includes(Node child) throws RepositoryException {
        String name = child.getName();
        return !name.startsWith("jcr:") && !name.startsWith("rep:") && RULE.isAllowed(child);
    }

    // RuleBasedCommand.getDefaultRule() with the default itemTypes
    private static Rule defaultRule() {
        Rule rule = new Rule();
        rule.addAllowType(NodeTypes.ContentNode.NAME);
        rule.addAllowType(NodeTypes.MetaData.NAME);
        rule.addAllowType(NodeTypes.Resource.NAME);
        return rule;
    }
}
