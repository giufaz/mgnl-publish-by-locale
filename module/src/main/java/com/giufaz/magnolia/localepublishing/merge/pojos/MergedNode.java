package com.giufaz.magnolia.localepublishing.merge.pojos;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A resulting node with the merge logic applied, with each leaf taken from the
 * author or from what is published.
 *
 * @param node     Author's node (to get its identifier, name, fingerprint)
 * @param leaves   the leaves to send, by name
 * @param branches the sub-branches, in the author's order
 */
public record MergedNode(BranchNode node, Map<String, MergedLeaf> leaves, List<MergedNode> branches) {

    /** Where a leaf is copied from. */
    public enum Side {
        AUTHOR, PUBLISHED
    }

    public record MergedLeaf(Leaf leaf, Side side) {
    }

    /** The merged node without the sides, to compare it with another node. */
    public BranchNode toBranchNode() {
        var resolvedSubBranches = branches.stream().map(MergedNode::toBranchNode).toList();
        Map<String, Leaf> plain = new LinkedHashMap<>();
        leaves.forEach((name, mergedLeaf) -> plain.put(name, mergedLeaf.leaf()));
        return new BranchNode(node.id(), node.name(), node.fingerprint(), plain, resolvedSubBranches);
    }
}
