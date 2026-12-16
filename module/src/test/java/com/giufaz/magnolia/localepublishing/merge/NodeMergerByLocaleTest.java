package com.giufaz.magnolia.localepublishing.merge;

import static com.giufaz.magnolia.localepublishing.merge.BranchBuilder.SUFFIXES;
import static com.giufaz.magnolia.localepublishing.merge.BranchBuilder.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import com.giufaz.magnolia.localepublishing.merge.pojos.Leaf;
import com.giufaz.magnolia.localepublishing.merge.pojos.BranchNode;

/** The merge on snapshots: each test edits a published page on the author and publishes some locales. */
class NodeMergerByLocaleTest {

    private final NodeMergerByLocale merger = new NodeMergerByLocale();

    /** A page with two text blocks and a French address, as it is online at the start of a test. */
    private static BranchBuilder page() {
        return node("page").value("title", "T").value("title_fr", "T fr").value("title_de", "T de")
                .branch(node("main")
                        .branch(node("0").system("teaser").value("headline", "H0").value("headline_fr", "H0 fr").value("headline_de", "H0 de").value("image", "a.jpg"))
                        .branch(node("1").system("teaser").value("headline", "H1").value("headline_fr", "H1 fr")))
                .leafNode("address_fr", "street=rue;city=Paris");
    }

    /** What is online after publishing the picked locales. */
    private BranchNode publish(BranchNode author, BranchNode online, String... picked) {
        return merger.merge(author, online, Set.of(picked)).toBranchNode();
    }

    private void assertModified(BranchNode author, BranchNode online, String... expected) {
        List<String> modified = new ArrayList<>(SUFFIXES.siteLocales());
        modified.removeAll(merger.upToDateLocales(author, online, SUFFIXES.siteLocales()));
        assertEquals(List.of(expected), modified);
    }

    private static final String[] ALL = SUFFIXES.siteLocales().toArray(String[]::new);

    private static BranchNode find(BranchNode node, String id) {
        if (node.id().equals(id)) {
            return node;
        }
        for (BranchNode branch : node.branches()) {
            BranchNode found = find(branch, id);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static String value(BranchNode root, String nodeId, String leaf) {
        BranchNode node = find(root, nodeId);
        return node == null || !node.leaves().containsKey(leaf) ? null : node.leaves().get(leaf).fingerprint();
    }

    // Leaves of a locale

    @Test
    void test_merge_changedLocaleValue_goesOnlineOnlyWithItsLocale() {
        BranchNode online = page().build();
        BranchNode author = page().value("title_fr", "T fr 2").build();
        assertModified(author, online, "fr");

        BranchNode afterGerman = publish(author, online, "de");
        assertEquals("T fr", value(afterGerman, "page", "title_fr"));
        assertModified(author, afterGerman, "fr");

        BranchNode afterFrench = publish(author, online, "fr");
        assertEquals("T fr 2", value(afterFrench, "page", "title_fr"));
        assertModified(author, afterFrench);
    }

    @Test
    void test_merge_newLocaleValue() {
        BranchNode online = page().build();
        BranchNode author = page().value("title_it", "T it").build();
        assertNull(value(publish(author, online, "fr"), "page", "title_it"));
        assertEquals("T it", value(publish(author, online, "it"), "page", "title_it"));
    }

    @Test
    void test_merge_removedLocaleValue() {
        BranchNode online = page().build();
        BranchNode author = withoutLeaf(page().build(), "page", "title_fr");
        assertModified(author, online, "fr");
        assertEquals("T fr", value(publish(author, online, "de"), "page", "title_fr"));
        BranchNode afterFrench = publish(author, online, "fr");
        assertNull(value(afterFrench, "page", "title_fr"));
        assertModified(author, afterFrench);
    }

    @Test
    void test_merge_removedLocaleNode() {
        BranchNode online = page().build();
        BranchNode author = withoutLeaf(page().build(), "page", "address_fr");
        BranchNode afterOthers = publish(author, publish(author, online, "de"), "en");
        assertEquals("street=rue;city=Paris", value(afterOthers, "page", "address_fr"));
        assertModified(author, afterOthers, "fr");
        assertNull(value(publish(author, online, "fr"), "page", "address_fr"));
    }

    @Test
    void test_merge_localeNode_isTakenAsAWhole() {
        BranchNode online = page().build();
        // a German note inside the French address still belongs to French
        BranchNode author = page().leafNode("address_fr", "street=rue;city=Lyon;note_de=Hinweis").build();
        assertModified(author, online, "fr");
        assertEquals("street=rue;city=Paris", value(publish(author, online, "de", "en"), "page", "address_fr"));
        assertEquals("street=rue;city=Lyon;note_de=Hinweis", value(publish(author, online, "fr"), "page", "address_fr"));
    }

    @Test
    void test_merge_localeWithCountry_isIndependentOfItsLanguage() {
        BranchNode online = page().value("title_de_CH", "T ch").build();
        BranchNode author = page().value("title_de_CH", "T ch 2").value("title_de", "T de 2").build();
        BranchNode afterSwiss = publish(author, online, "de_CH");
        assertEquals("T ch 2", value(afterSwiss, "page", "title_de_CH"));
        assertEquals("T de", value(afterSwiss, "page", "title_de"));
        assertModified(author, afterSwiss, "de");
    }

    // Leaves of the default locale

    @Test
    void test_merge_valueWithoutSuffix_goesOnlineOnlyWithTheDefaultLocale() {
        BranchNode online = page().build();
        BranchNode author = replaceLeaf(replaceLeaf(page().build(), "0", "image", "b.jpg"), "0", "headline_fr", "H0 fr 2");
        BranchNode afterFrench = publish(author, online, "fr");
        assertEquals("a.jpg", value(afterFrench, "0", "image"));
        assertEquals("H0 fr 2", value(afterFrench, "0", "headline_fr"));
        assertModified(author, afterFrench, "en");
        assertEquals("b.jpg", value(publish(author, afterFrench, "en"), "0", "image"));
    }

    // Structure: the nodes without suffix

    @Test
    void test_merge_newBlock_arrivesWithThePickedLocalesOnly() {
        BranchNode online = page().build();
        BranchNode author = addBranch(page().build(), "main", node("2").system("teaser").value("headline", "H2").value("headline_fr", "H2 fr").build());
        assertModified(author, online, ALL);

        BranchNode afterFrench = publish(author, online, "fr");
        assertEquals("teaser", find(afterFrench, "2").fingerprint());
        assertEquals("H2 fr", value(afterFrench, "2", "headline_fr"));
        assertNull(value(afterFrench, "2", "headline"));
        assertModified(author, afterFrench, "en");

        // the block is online: German has nothing more to bring
        BranchNode afterGerman = publish(author, afterFrench, "de");
        assertEquals(afterFrench, afterGerman);
        assertEquals("H2", value(publish(author, afterGerman, "en"), "2", "headline"));
    }

    @Test
    void test_upToDateLocales_newEmptyBlock_noneUntilAnyPublication() {
        BranchNode online = page().build();
        BranchNode author = addBranch(page().build(), "main", node("2").build());
        assertModified(author, online, ALL);
        assertModified(author, publish(author, online, "it"));
    }

    @Test
    void test_merge_newNestedBlocks() {
        BranchNode online = page().build();
        BranchNode author = addBranch(page().build(), "main", node("3").leafNode("address_fr", "city=Nice").branch(node("3a").value("x_fr", "x")).build());
        BranchNode afterGerman = publish(author, online, "de");
        assertNotNull(find(afterGerman, "3"));
        assertNotNull(find(afterGerman, "3a"));
        assertNull(value(afterGerman, "3", "address_fr"));
        assertModified(author, afterGerman, "fr");
        BranchNode afterFrench = publish(author, online, "fr");
        assertEquals("city=Nice", value(afterFrench, "3", "address_fr"));
        assertEquals("x", value(afterFrench, "3a", "x_fr"));
    }

    @Test
    void test_merge_removedBlock_leavesForEveryLocale() {
        BranchNode online = page().build();
        BranchNode author = removeBranch(page().build(), "main", "0");
        assertModified(author, online, ALL);
        BranchNode afterFrench = publish(author, online, "fr");
        assertNull(find(afterFrench, "0"));
        assertModified(author, afterFrench);

        // a removed block takes the blocks inside it with it
        BranchNode withoutMain = removeBranch(page().build(), "page", "main");
        assertNull(find(publish(withoutMain, online, "de"), "1"));
    }

    @Test
    void test_merge_blockRemovedAndCreatedAgain_isANewBlock() {
        BranchNode online = page().build();
        BranchNode author = addBranch(removeBranch(page().build(), "main", "0"), "main",
                node("0-new", "0").system("teaser").value("headline", "New").value("headline_fr", "New fr").build());
        BranchNode afterFrench = publish(author, online, "fr");
        assertNull(find(afterFrench, "0"));
        assertEquals("New fr", value(afterFrench, "0-new", "headline_fr"));
        assertNull(value(afterFrench, "0-new", "headline"));
        assertNull(value(afterFrench, "0-new", "headline_de"));
    }

    @Test
    void test_merge_reorderedBlocks_goOnlineWithAnyLocale() {
        BranchNode online = page().build();
        BranchNode swapped = reorder(page().build(), "main", "1", "0");
        assertModified(swapped, online, ALL);
        BranchNode afterFrench = publish(swapped, online, "fr");
        assertEquals(List.of("1", "0"), find(afterFrench, "main").branches().stream().map(BranchNode::id).toList());
        assertModified(swapped, afterFrench);

        BranchNode withGerman = replaceLeaf(swapped, "0", "headline_de", "H0 de 2");
        BranchNode after = publish(withGerman, online, "fr");
        assertEquals("H0 de", value(after, "0", "headline_de"));
        assertModified(withGerman, after, "de");
    }

    @Test
    void test_merge_movedAndRenamedBlock_keepsTheOnlineLeavesOfTheOtherLocales() {
        BranchNode online = page().build();
        BranchNode block = replaceLeaf(replaceLeaf(find(page().build(), "0"), "0", "headline_de", "H0 de 2"), "0", "headline_fr", "H0 fr 2");
        BranchNode renamed = new BranchNode(block.id(), "intro", block.fingerprint(), block.leaves(), block.branches());
        BranchNode author = addBranch(removeBranch(page().build(), "main", "0"), "page", renamed);

        BranchNode after = publish(author, online, "fr");
        assertEquals("intro", find(after, "0").name());
        assertEquals(List.of("main", "0"), after.branches().stream().map(BranchNode::id).toList());
        assertEquals("H0 fr 2", value(after, "0", "headline_fr"));
        assertEquals("H0 de", value(after, "0", "headline_de"));
        assertEquals("H0", value(after, "0", "headline"));
        assertModified(author, after, "de");
    }

    @Test
    void test_merge_systemProperty_goesOnlineWithAnyLocale() {
        BranchNode online = page().build();
        BranchNode block = find(page().build(), "1");
        BranchNode author = addBranch(removeBranch(page().build(), "main", "1"), "main", new BranchNode("1", "1", "banner", block.leaves(), block.branches()));
        assertEquals("banner", find(publish(author, online, "it"), "1").fingerprint());
    }

    // Several things at once

    @Test
    void test_merge_twoLocalesAndARemovedBlock() {
        BranchNode online = page().build();
        BranchNode author = replaceLeaf(replaceLeaf(replaceLeaf(removeBranch(page().build(), "main", "1"), "page", "title_fr", "F2"), "page", "title_de", "D2"), "page", "title", "E2");
        BranchNode after = publish(author, online, "fr", "de");
        assertEquals("F2", value(after, "page", "title_fr"));
        assertEquals("D2", value(after, "page", "title_de"));
        assertEquals("T", value(after, "page", "title"));
        assertNull(find(after, "1"));
        assertModified(author, after, "en");
    }

    @Test
    void test_upToDateLocales_changesInDifferentBlocks() {
        BranchNode online = page().build();
        BranchNode author = replaceLeaf(replaceLeaf(page().build(), "0", "headline_fr", "x"), "1", "headline_de", "y");
        assertModified(author, online, "fr", "de");
    }

    @Test
    void test_equals_positionOfALeafDoesNotCount() {
        BranchNode a = node("page").value("title", "T").value("title_fr", "F").build();
        BranchNode b = node("page").value("title_fr", "F").value("title", "T").build();
        assertEquals(a, b);
    }

    // Picking nothing, picking twice, picking one by one

    @Test
    void test_merge_noLocalePicked_changesNoLeafOnline() {
        BranchNode online = page().build();
        BranchNode author = replaceLeaf(replaceLeaf(page().build(), "page", "title", "E2"), "0", "headline_fr", "F2");
        assertEquals(online, publish(author, online));
    }

    @Test
    void test_merge_localeTheSiteDoesNotHave_changesNoLeafOnline() {
        BranchNode online = page().build();
        BranchNode author = replaceLeaf(page().build(), "page", "title_fr", "F2");
        assertEquals(online, publish(author, online, "es"));
    }

    @Test
    void test_merge_sameLocaleTwice_givesTheSameNode() {
        BranchNode online = page().build();
        BranchNode author = addBranch(replaceLeaf(page().build(), "page", "title_fr", "F2"), "main", node("2").value("headline_fr", "H2 fr").build());
        BranchNode once = publish(author, online, "fr");
        assertEquals(once, publish(author, once, "fr"));
    }

    @Test
    void test_merge_leafThatBecomesANode_goesOnlineWithItsLocale() {
        BranchNode online = page().value("links_fr", "a,b").build();
        BranchNode author = page().leafNode("links_fr", "0=a;1=b").build();
        assertModified(author, online, "fr");
        assertFalse(find(publish(author, online, "de"), "page").leaves().get("links_fr").isNode());
        Leaf afterFrench = find(publish(author, online, "fr"), "page").leaves().get("links_fr");
        assertTrue(afterFrench.isNode());
        assertEquals("0=a;1=b", afterFrench.fingerprint());
    }

    @Test
    void test_merge_blockMovedIntoANewBlock_keepsTheOnlineLeavesOfTheOtherLocales() {
        BranchNode online = page().build();
        BranchNode block = replaceLeaf(find(page().build(), "0"), "0", "headline_de", "H0 de 2");
        BranchNode box = new BranchNode("box", "box", "", Map.of(), List.of(block));
        BranchNode author = addBranch(removeBranch(page().build(), "main", "0"), "main", box);

        BranchNode after = publish(author, online, "fr");
        assertEquals(List.of("0"), find(after, "box").branches().stream().map(BranchNode::id).toList());
        assertEquals(List.of("1", "box"), find(after, "main").branches().stream().map(BranchNode::id).toList());
        assertEquals("H0 de", value(after, "0", "headline_de"));
        assertEquals("H0 fr", value(after, "0", "headline_fr"));
        assertModified(author, after, "de");
    }

    @Test
    void test_merge_localesOneByOneInAnyOrder_giveTheAuthorsNode() {
        Random random = new Random(7);
        for (int round = 0; round < 200; round++) {
            BranchNode online = randomBranch(random);
            BranchNode author = mutate(online, random);
            List<String> order = new ArrayList<>(SUFFIXES.siteLocales());
            Collections.shuffle(order, random);
            BranchNode step = online;
            for (String locale : order) {
                step = publish(author, step, locale);
            }
            assertEquals(author, step, "round " + round + ", order " + order);
        }
    }

    // A node that is not online

    @Test
    void test_merge_firstPublication_onlyThePickedLocales() {
        BranchNode author = page().build();
        assertTrue(merger.upToDateLocales(author, null, SUFFIXES.siteLocales()).isEmpty());
        BranchNode after = publish(author, null, "en", "fr");
        assertEquals("T fr", value(after, "page", "title_fr"));
        assertNull(value(after, "page", "title_de"));
        assertNull(value(after, "0", "headline_de"));
    }

    // Random edits: merge and upToDateLocales agree

    @Test
    void test_upToDateLocales_agreesWithMergeOnRandomBranches() {
        Random random = new Random(42);
        for (int round = 0; round < 300; round++) {
            BranchNode online = randomBranch(random);
            BranchNode author = mutate(online, random);
            Set<String> upToDate = merger.upToDateLocales(author, online, SUFFIXES.siteLocales());
            for (String locale : SUFFIXES.siteLocales()) {
                BranchNode after = publish(author, online, locale);
                assertTrue(merger.upToDateLocales(author, after, SUFFIXES.siteLocales()).contains(locale),
                        "round " + round + ": " + locale + " is up to date after its publication");
                boolean changesTheOnlineNode = !after.equals(online);
                assertEquals(changesTheOnlineNode, !upToDate.contains(locale),
                        "round " + round + ": " + locale + " is modified exactly when publishing it changes what is online");
            }
            BranchNode all = publish(author, online, ALL);
            assertEquals(author, all, "round " + round + ": publishing every locale gives the author's node");
            assertEquals(Set.copyOf(SUFFIXES.siteLocales()), merger.upToDateLocales(author, all, SUFFIXES.siteLocales()));
        }
    }

    // helpers: copies of a tree with one change

    private static BranchNode map(BranchNode node, String id, UnaryOperator<BranchNode> change) {
        BranchNode current = node.id().equals(id) ? change.apply(node) : node;
        return new BranchNode(current.id(), current.name(), current.fingerprint(), current.leaves(),
                current.branches().stream().map(branch -> map(branch, id, change)).toList());
    }

    private static BranchNode replaceLeaf(BranchNode root, String nodeId, String name, String value) {
        return map(root, nodeId, node -> {
            Map<String, Leaf> leaves = new LinkedHashMap<>(node.leaves());
            leaves.put(name, new Leaf(name, SUFFIXES.localeOf(name), false, value));
            return new BranchNode(node.id(), node.name(), node.fingerprint(), leaves, node.branches());
        });
    }

    private static BranchNode withoutLeaf(BranchNode root, String nodeId, String name) {
        return map(root, nodeId, node -> {
            Map<String, Leaf> leaves = new LinkedHashMap<>(node.leaves());
            leaves.remove(name);
            return new BranchNode(node.id(), node.name(), node.fingerprint(), leaves, node.branches());
        });
    }

    private static BranchNode addBranch(BranchNode root, String parentId, BranchNode branch) {
        return map(root, parentId, node -> {
            List<BranchNode> branches = new ArrayList<>(node.branches());
            branches.add(branch);
            return new BranchNode(node.id(), node.name(), node.fingerprint(), node.leaves(), branches);
        });
    }

    private static BranchNode removeBranch(BranchNode root, String parentId, String branchId) {
        return map(root, parentId, node -> new BranchNode(node.id(), node.name(), node.fingerprint(), node.leaves(),
                node.branches().stream().filter(branch -> !branch.id().equals(branchId)).toList()));
    }

    private static BranchNode reorder(BranchNode root, String parentId, String... order) {
        return map(root, parentId, node -> new BranchNode(node.id(), node.name(), node.fingerprint(), node.leaves(),
                Arrays.stream(order).map(id -> node.branches().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow()).toList()));
    }

    private static final String[] NAMES = {"title", "title_fr", "title_de", "text", "text_fr", "text_it", "image", "links_fr", "links_de_CH"};

    private static BranchNode randomBranch(Random random) {
        int[] counter = {0};
        return randomNode(random, counter, 0);
    }

    private static BranchNode randomNode(Random random, int[] counter, int depth) {
        String id = "n" + counter[0]++;
        BranchBuilder builder = node(id).system(random.nextBoolean() ? "a" : "b");
        for (String name : NAMES) {
            if (random.nextInt(3) == 0) {
                if (name.startsWith("links")) {
                    builder.leafNode(name, "v" + random.nextInt(3));
                } else {
                    builder.value(name, "v" + random.nextInt(3));
                }
            }
        }
        BranchNode node = builder.build();
        List<BranchNode> branches = new ArrayList<>();
        for (int i = 0; depth < 2 && i < random.nextInt(4); i++) {
            branches.add(randomNode(random, counter, depth + 1));
        }
        return new BranchNode(node.id(), node.name(), node.fingerprint(), node.leaves(), branches);
    }

    /** A copy with random edits: values changed, added, removed; blocks added, removed, reordered, renamed, moved. */
    private static BranchNode mutate(BranchNode root, Random random) {
        List<BranchNode> detached = new ArrayList<>();
        BranchNode changed = mutateNode(root, random, detached, true);
        for (BranchNode moved : detached) {
            List<BranchNode> branches = new ArrayList<>(changed.branches());
            branches.add(random.nextInt(branches.size() + 1), moved);
            changed = new BranchNode(changed.id(), changed.name(), changed.fingerprint(), changed.leaves(), branches);
        }
        return changed;
    }

    private static BranchNode mutateNode(BranchNode node, Random random, List<BranchNode> detached, boolean root) {
        Map<String, Leaf> leaves = new LinkedHashMap<>(node.leaves());
        for (String name : NAMES) {
            int dice = random.nextInt(8);
            if (dice == 0) {
                leaves.remove(name);
            } else if (dice == 1) {
                leaves.put(name, new Leaf(name, SUFFIXES.localeOf(name), name.startsWith("links"), "w" + random.nextInt(3)));
            }
        }
        List<BranchNode> branches = new ArrayList<>();
        for (BranchNode branch : node.branches()) {
            int dice = random.nextInt(10);
            BranchNode mutated = mutateNode(branch, random, detached, false);
            if (dice == 0) {
                continue;
            } else if (dice == 1) {
                detached.add(mutated);
            } else if (dice == 2) {
                branches.add(0, mutated);
            } else {
                branches.add(mutated);
            }
        }
        if (random.nextInt(6) == 0) {
            branches.add(node("x" + random.nextInt(1_000_000)).value("title_fr", "new").value("title", "new").build());
        }
        String name = !root && random.nextInt(8) == 0 ? node.name() + "r" : node.name();
        String system = random.nextInt(10) == 0 ? node.fingerprint() + "!" : node.fingerprint();
        return new BranchNode(node.id(), name, system, leaves, branches);
    }
}
