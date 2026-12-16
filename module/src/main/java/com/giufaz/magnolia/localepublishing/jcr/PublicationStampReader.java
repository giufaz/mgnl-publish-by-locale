package com.giufaz.magnolia.localepublishing.jcr;

import java.util.Set;

import javax.jcr.Node;
import javax.jcr.RepositoryException;

import com.giufaz.magnolia.localepublishing.ModuleProperties;
import com.giufaz.magnolia.localepublishing.model.PublicationStamp;
import com.giufaz.magnolia.localepublishing.state.NodePublicationStampCalculator;

import info.magnolia.jcr.util.NodeTypes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

/** Reads the publication stamp of a node: the author node, the frozen node of a version, or the public node. */
@Singleton
public class PublicationStampReader {

    private final NodePublicationStampCalculator calculator;

    @Inject
    public PublicationStampReader(NodePublicationStampCalculator calculator) {
        this.calculator = calculator;
    }

    /** The stamp on the node, valid or not; null if there is none. */
    public PublicationStamp stampOf(Node node) throws RepositoryException {
        return PublicationStamp.parse(JcrNodes.string(node, ModuleProperties.STATE));
    }

    /** The stamp only if it was written for this node content (same identifier, same modification date), else null. */
    public PublicationStamp validStampOf(Node node) throws RepositoryException {
        PublicationStamp stamp = stampOf(node);
        return stamp != null && calculator.describes(stamp, JcrNodes.identifier(node),
                JcrNodes.instant(node, NodeTypes.LastModified.LAST_MODIFIED)) ? stamp : null;
    }

    /** The locales not to show for this node: those of its valid stamp; none without one. */
    public Set<String> notPublishedOn(Node node) throws RepositoryException {
        PublicationStamp stamp = validStampOf(node);
        return stamp == null ? Set.of() : stamp.notPublished();
    }
}
