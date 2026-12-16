package com.giufaz.magnolia.localepublishing.merge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.giufaz.magnolia.localepublishing.locale.LocaleSuffixes;
import com.giufaz.magnolia.localepublishing.merge.pojos.Leaf;
import com.giufaz.magnolia.localepublishing.merge.pojos.BranchNode;

/** Builds branch snapshots for the tests: {@code node("page").value("title", "Welcome").branch(node("hero")...)}. */
class BranchBuilder {

    static final LocaleSuffixes SUFFIXES = new LocaleSuffixes("en", List.of("fr", "de", "de_CH", "it"));

    private final String id;
    private String name;
    private String system = "";
    private final Map<String, Leaf> leaves = new LinkedHashMap<>();
    private final List<BranchBuilder> branches = new ArrayList<>();

    private BranchBuilder(String id, String name) {
        this.id = id;
        this.name = name;
    }

    /** A node without suffix; its identifier is its first name, so a renamed or moved node stays the same node. */
    static BranchBuilder node(String name) {
        return new BranchBuilder(name, name);
    }

    static BranchBuilder node(String id, String name) {
        return new BranchBuilder(id, name);
    }

    /** A property: a leaf of the locale in its suffix, or of the default locale. */
    BranchBuilder value(String name, String value) {
        leaves.put(name, new Leaf(name, SUFFIXES.localeOf(name), false, value));
        return this;
    }

    /** A node with a locale suffix: one leaf, whatever is inside. */
    BranchBuilder leafNode(String name, String content) {
        leaves.put(name, new Leaf(name, SUFFIXES.localeOf(name), true, content));
        return this;
    }

    BranchBuilder system(String fingerprint) {
        this.system = fingerprint;
        return this;
    }

    BranchBuilder branch(BranchBuilder branch) {
        branches.add(branch);
        return this;
    }

    BranchNode build() {
        return new BranchNode(id, name, system, new LinkedHashMap<>(leaves), branches.stream().map(BranchBuilder::build).toList());
    }
}
