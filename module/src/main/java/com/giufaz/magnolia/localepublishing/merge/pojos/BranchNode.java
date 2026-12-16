package com.giufaz.magnolia.localepublishing.merge.pojos;

import java.util.List;
import java.util.Map;

/**
 * A node without locale suffix (like content items, pages and components) is
 * considered a branch. A branch can contain:
 * - multiple "Leaves" (atomic locale-specific properties or nodes)
 * - other branches
 *
 * @param id          the node's identifier
 * @param name        the node name
 * @param fingerprint fingerprint used to compare similar objects
 * @param leaves      atomic locale-specific properties or nodes
 * @param branches    sub-branches
 */
public record BranchNode(
        String id,
        String name,
        String fingerprint,
        Map<String, Leaf> leaves,
        List<BranchNode> branches) {
}
