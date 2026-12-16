package com.giufaz.magnolia.localepublishing.state;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.giufaz.magnolia.localepublishing.merge.NodeMergerByLocale;
import com.giufaz.magnolia.localepublishing.model.ActivationStatus;
import com.giufaz.magnolia.localepublishing.model.BranchNode;
import com.giufaz.magnolia.localepublishing.model.PublicationStamp;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

/** Computes the publication stamp of a node (the status of each locale) and tells whether a stamp is still valid. */
@Singleton
public class NodePublicationStampCalculator {

    /** Why the statuses of a stamp are not the statuses of an author node. */
    public enum StaleReason {
        /** The node is a copy of the one the stamp was written for. */
        OTHER_NODE,
        /** The node has no published version: unpublished, published without a version, or imported. */
        NO_PUBLISHED_VERSION,
        /** The node was edited, restored, moved, renamed or published by something else after the publication by locale. */
        CHANGED
    }

    private final NodeMergerByLocale merger;

    @Inject
    public NodePublicationStampCalculator(NodeMergerByLocale merger) {
        this.merger = merger;
    }

    /**
     * The exact status of each locale, comparing the node with what is published through the merge.
     *
     * @param published null if the node is not online
     * @param moved the node was moved or renamed since it was published: every locale is modified until published
     */
    public Map<String, ActivationStatus> statusesOf(
            BranchNode author,
            BranchNode published,
            List<String> allLocales,
            Set<String> notPublishedLocales,
            boolean moved) {

        Map<String, ActivationStatus> statuses = new LinkedHashMap<>();
        Set<String> upToDate = moved ? Set.of() : merger.upToDateLocales(author, published, allLocales);
        for (String locale : allLocales) {
            if (published == null || notPublishedLocales.contains(locale)) {
                statuses.put(locale, ActivationStatus.NOT_PUBLISHED);
            } else {
                statuses.put(locale, upToDate.contains(locale) ? ActivationStatus.PUBLISHED : ActivationStatus.MODIFIED);
            }
        }
        return statuses;
    }

    /** First publication: every locale not picked. Otherwise those not published before, minus the picked ones. */
    public Set<String> notPublishedAfterPublish(boolean firstPublication, Collection<String> siteLocales,
            Set<String> notPublishedBefore, Set<String> picked) {
        Set<String> notPublished = new LinkedHashSet<>(firstPublication ? siteLocales : notPublishedBefore);
        notPublished.removeAll(picked);
        return notPublished;
    }

    /** Those not published before, plus the picked ones. */
    public Set<String> notPublishedAfterUnpublish(Set<String> notPublishedBefore, Set<String> picked) {
        Set<String> notPublished = new LinkedHashSet<>(notPublishedBefore);
        notPublished.addAll(picked);
        return notPublished;
    }

    /** The question of the public node and of the published version: was the stamp written for this node content? */
    public boolean describes(PublicationStamp stamp, String nodeId, Instant nodeLastModified) {
        return stamp.node().id() != null && stamp.node().id().equals(nodeId)
                && sameInstant(stamp.node().modifiedAt(), nodeLastModified);
    }

    /** Whether the node is still under the same parent with the same name as when it was stamped. */
    public boolean samePlace(PublicationStamp stamp, String nodeParentId, String nodeName) {
        return Objects.equals(stamp.node().parent(), nodeParentId) && Objects.equals(stamp.node().name(), nodeName);
    }

    /**
     * The question of the author node: are the statuses of the stamp still its statuses? Yes when the stamp is the node's,
     * the node has a published version, and it was not changed since: its modification date is the one in the stamp, or,
     * with some locale behind, its publication date (the module set the first to the second after the publication).
     *
     * @return why not; empty when the statuses are exact
     */
    public List<StaleReason> staleReasonsOnAuthor(PublicationStamp stamp, String nodeId, boolean hasPublishedVersion,
            Instant nodeLastModified, Instant nodeLastActivated) {
        List<StaleReason> reasons = new ArrayList<>();
        if (!Objects.equals(stamp.node().id(), nodeId)) {
            reasons.add(StaleReason.OTHER_NODE);
        }
        if (!hasPublishedVersion) {
            reasons.add(StaleReason.NO_PUBLISHED_VERSION);
        }
        boolean untouched = sameInstant(stamp.node().modifiedAt(), nodeLastModified);
        boolean lastThingThatHappened = stamp.anyBehind() && sameInstant(nodeLastModified, nodeLastActivated);
        if (!untouched && !lastThingThatHappened) {
            reasons.add(StaleReason.CHANGED);
        }
        return reasons;
    }

    private static boolean sameInstant(Instant a, Instant b) {
        return a != null && b != null && a.toEpochMilli() == b.toEpochMilli();
    }
}
