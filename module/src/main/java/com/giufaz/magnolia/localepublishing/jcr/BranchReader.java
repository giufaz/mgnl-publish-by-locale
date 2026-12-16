package com.giufaz.magnolia.localepublishing.jcr;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.Property;
import javax.jcr.PropertyIterator;
import javax.jcr.RepositoryException;

import org.apache.jackrabbit.JcrConstants;

import com.giufaz.magnolia.localepublishing.locale.LocaleSuffixes;
import com.giufaz.magnolia.localepublishing.model.BranchNode;
import com.giufaz.magnolia.localepublishing.model.Leaf;

import info.magnolia.cms.core.version.BaseVersionManager;
import info.magnolia.jcr.util.NodeUtil;

/**
 * Reads a node, or the frozen node of one of its versions, into the branch the merge works on: children with a locale
 * suffix are leaves as a whole, the other children published with the node are sub-branches.
 */
public class BranchReader {

    private final LocaleSuffixes suffixes;

    public BranchReader(LocaleSuffixes suffixes) {
        this.suffixes = suffixes;
    }

    public BranchNode read(Node node) throws RepositoryException {
        BranchNode branch = readBranch(node);
        // the root of a version is "jcr:frozenNode": the node's own name is in the version's metadata
        String name = JcrNodes.isFrozen(node) && node.hasNode(BaseVersionManager.SYSTEM_NODE)
                ? JcrNodes.string(node.getNode(BaseVersionManager.SYSTEM_NODE), BaseVersionManager.NAME) : null;
        return name == null ? branch : new BranchNode(branch.id(), name, branch.fingerprint(), branch.leaves(), branch.branches());
    }

    private BranchNode readBranch(Node node) throws RepositoryException {
        Map<String, Leaf> leaves = new LinkedHashMap<>();
        Map<String, String> system = new TreeMap<>();
        for (PropertyIterator it = node.getProperties(); it.hasNext();) {
            Property property = it.nextProperty();
            String name = property.getName();
            if (PropertyKinds.isLeaf(name)) {
                leaves.put(name, new Leaf(name, suffixes.localeOf(name), false, Fingerprints.of(property)));
            } else if (PropertyKinds.isSystem(name) && PropertyKinds.counts(name)) {
                system.put(name, Fingerprints.of(property));
            }
        }
        List<BranchNode> branches = new ArrayList<>();
        for (NodeIterator it = node.getNodes(); it.hasNext();) {
            Node child = it.nextNode();
            if (!PublicationScope.includes(child)) {
                continue;
            }
            if (isLeafNode(child)) {
                leaves.put(child.getName(), new Leaf(child.getName(), suffixes.localeOf(child.getName()), true,
                        Fingerprints.ofWholeNode(child)));
            } else {
                branches.add(readBranch(child));
            }
        }
        StringBuilder fingerprint = new StringBuilder(JcrNodes.primaryType(node));
        system.forEach((name, value) -> fingerprint.append(';').append(name).append('=').append(value));
        return new BranchNode(JcrNodes.identifier(node), node.getName(), fingerprint.toString(), leaves, branches);
    }

    // a binary (nt:resource: jcr:data is mandatory) is one value; a child without a stable identifier cannot be matched as a branch
    private boolean isLeafNode(Node child) throws RepositoryException {
        return suffixes.hasSuffix(child.getName()) || NodeUtil.isNodeType(child, JcrConstants.NT_RESOURCE)
                || !JcrNodes.isReferenceable(child);
    }
}
