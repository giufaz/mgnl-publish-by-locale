package com.giufaz.magnolia.localepublishing.merge;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.giufaz.magnolia.localepublishing.model.BranchNode;
import com.giufaz.magnolia.localepublishing.model.Leaf;
import com.giufaz.magnolia.localepublishing.model.MergedNode;
import com.giufaz.magnolia.localepublishing.model.MergedNode.Side;
import com.giufaz.magnolia.localepublishing.model.MergedNode.MergedLeaf;

import jakarta.inject.Singleton;

/**
 * Merges the author node with the published one: picked locales' leaves come
 * from the author, the others stay published.
 * Branches always come from the author, matched by id, to replicate structure
 * changes (add, move, rename, reorder).
 */
@Singleton
public class NodeMergerByLocale {

    /**
     * Merges author and published BranchNodes based on the picked locales;
     * {@code published} is null if not online.
     */
    public MergedNode merge(BranchNode author, BranchNode published, Set<String> pickedLocales) {
        return merge(author, published, index(published), pickedLocales);
    }

    /**
     * The locales whose publication alone would change nothing online; none when
     * the node is not online.
     */
    public Set<String> upToDateLocales(BranchNode author, BranchNode published, Collection<String> locales) {
        Set<String> upToDate = new LinkedHashSet<>();
        if (published == null) {
            return upToDate;
        }
        Map<String, BranchNode> publishedById = index(published);
        for (String locale : locales) {
            if (merge(author, published, publishedById, Set.of(locale)).toBranchNode().equals(published)) {
                upToDate.add(locale);
            }
        }
        return upToDate;
    }

    private MergedNode merge(BranchNode author, BranchNode published, Map<String, BranchNode> publishedById,
            Set<String> pickedLocales) {
        Map<String, MergedLeaf> leaves = new LinkedHashMap<>();
        for (Leaf leaf : author.leaves().values()) {
            if (pickedLocales.contains(leaf.locale())) {
                leaves.put(leaf.name(), new MergedLeaf(leaf, Side.AUTHOR));
            }
        }
        if (published != null) {
            for (Leaf leaf : published.leaves().values()) {
                if (!pickedLocales.contains(leaf.locale())) {
                    leaves.put(leaf.name(), new MergedLeaf(leaf, Side.PUBLISHED));
                }
            }
        }
        List<MergedNode> branches = author.branches().stream()
                .map(branch -> merge(branch, publishedById.get(branch.id()), publishedById, pickedLocales))
                .toList();
        return new MergedNode(author, leaves, branches);
    }

    private Map<String, BranchNode> index(BranchNode published) {
        Map<String, BranchNode> byId = new HashMap<>();
        if (published != null) {
            addToIndex(published, byId);
        }
        return byId;
    }

    private void addToIndex(BranchNode node, Map<String, BranchNode> byId) {
        byId.put(node.id(), node);
        node.branches().forEach(branch -> addToIndex(branch, byId));
    }
}
