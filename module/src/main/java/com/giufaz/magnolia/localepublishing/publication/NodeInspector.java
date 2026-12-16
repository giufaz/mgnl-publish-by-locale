package com.giufaz.magnolia.localepublishing.publication;

import java.util.Set;

import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.version.Version;

import com.giufaz.magnolia.localepublishing.jcr.BranchReader;
import com.giufaz.magnolia.localepublishing.jcr.JcrNodes;
import com.giufaz.magnolia.localepublishing.jcr.PublicationStampReader;
import com.giufaz.magnolia.localepublishing.locale.LocaleSuffixes;
import com.giufaz.magnolia.localepublishing.locale.SiteLocales;
import com.giufaz.magnolia.localepublishing.model.BranchNode;
import com.giufaz.magnolia.localepublishing.model.PublicationStamp;
import com.giufaz.magnolia.localepublishing.state.NodePublicationStampCalculator;

import info.magnolia.cms.core.version.BaseVersionManager;
import info.magnolia.cms.core.version.VersionManager;
import info.magnolia.cms.core.version.VersionedNode;
import info.magnolia.jcr.util.NodeTypes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

/** Reads what a publication by locale needs to know about a node: its locales, its author content and what is online. */
@Singleton
public class NodeInspector {

    /** Where what is online comes from. */
    public enum BaseKind {
        /** Never published, or unpublished: the next publication is a first publication. */
        NONE,
        /** The version named by {@code mgnl:lastActivatedVersion}. */
        VERSION,
        /** Published without a version (e.g. "Publish incl. subpages") and not changed since: the author is what is online. */
        AUTHOR,
        /** Published without a version and changed since, or the published version is gone: what is online is not known. */
        UNKNOWN
    }

    /**
     * What is online, the base of the next merge.
     *
     * @param root the node it is read from (the frozen node of the version, or the author node); null for NONE and UNKNOWN
     * @param branch the same, read; null for NONE and UNKNOWN
     * @param notPublished the locales its valid stamp gives as not published
     * @param moved the node itself was moved or renamed since
     * @param problem why it is not known, for UNKNOWN
     */
    public record PublishedBase(BaseKind kind, String versionName, Node root, BranchNode branch, Set<String> notPublished,
            boolean moved, String problem) {
    }

    /** A node, read. */
    public record Inspection(Node node, LocaleSuffixes suffixes, BranchNode author, PublishedBase base) {
    }

    private final SiteLocales siteLocales;
    private final VersionManager versionManager;
    private final PublicationStampReader stampReader;
    private final NodePublicationStampCalculator calculator;

    @Inject
    public NodeInspector(SiteLocales siteLocales, VersionManager versionManager, PublicationStampReader stampReader,
            NodePublicationStampCalculator calculator) {
        this.siteLocales = siteLocales;
        this.versionManager = versionManager;
        this.stampReader = stampReader;
        this.calculator = calculator;
    }

    public Inspection inspect(Node node) throws RepositoryException {
        LocaleSuffixes suffixes = siteLocales.of(node);
        BranchReader reader = new BranchReader(suffixes);
        return new Inspection(node, suffixes, reader.read(node), base(node, reader));
    }

    /** The frozen node of a version of the node; null if the version is not in its history. */
    public Node frozen(Node node, String versionName) {
        try {
            Version version = versionManager.getVersion(node, versionName);
            if (version == null) {
                return null;
            }
            return version instanceof VersionedNode versioned ? versioned.unwrap().getFrozenNode() : version.getFrozenNode();
        } catch (RepositoryException e) {
            return null;
        }
    }

    private PublishedBase base(Node node, BranchReader reader) throws RepositoryException {
        // Magnolia's status first: a copy (a new live copy) carries the published version of the node it was copied from,
        // a version that is not in its own history
        int status = NodeTypes.Activatable.getActivationStatus(node);
        if (status == NodeTypes.Activatable.ACTIVATION_STATUS_NOT_ACTIVATED) {
            return new PublishedBase(BaseKind.NONE, null, null, null, Set.of(), false, null);
        }
        String versionName = NodeTypes.Activatable.getLastActivatedVersion(node);
        if (versionName != null) {
            Node frozen = frozen(node, versionName);
            if (frozen == null) {
                return unknown(versionName, "The last published version " + versionName + " is no longer in the version history.");
            }
            return new PublishedBase(BaseKind.VERSION, versionName, frozen, reader.read(frozen), stampReader.notPublishedOn(frozen),
                    movedSince(node, frozen), null);
        }
        if (status == NodeTypes.Activatable.ACTIVATION_STATUS_ACTIVATED) {
            // the stamp on the author node never tells what is online: an author base hides nothing
            return new PublishedBase(BaseKind.AUTHOR, null, node, reader.read(node), Set.of(), false, null);
        }
        return unknown(null, "This item was published without a version and has changed since, so what is online is not known."
                + " Publish it once with the normal Publish, then publish by locale.");
    }

    private static PublishedBase unknown(String versionName, String problem) {
        return new PublishedBase(BaseKind.UNKNOWN, versionName, null, null, Set.of(), false, problem);
    }

    // with our stamp in the version: its parent and name, exact; otherwise the path stored in the version (a moved ancestor counts)
    private boolean movedSince(Node node, Node frozen) throws RepositoryException {
        PublicationStamp stamp = stampReader.validStampOf(frozen);
        if (stamp != null) {
            return !calculator.samePlace(stamp, node.getParent().getIdentifier(), node.getName());
        }
        if (frozen.hasNode(BaseVersionManager.SYSTEM_NODE)) {
            String originalPath = JcrNodes.string(frozen.getNode(BaseVersionManager.SYSTEM_NODE), BaseVersionManager.ORIGINAL_PATH);
            return originalPath != null && !originalPath.equals(node.getPath());
        }
        return false;
    }
}
