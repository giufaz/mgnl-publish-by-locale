package com.giufaz.magnolia.localepublishing.publication;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.jcr.Node;
import javax.jcr.RepositoryException;

import com.giufaz.magnolia.localepublishing.jcr.JcrNodes;
import com.giufaz.magnolia.localepublishing.jcr.PublicationStampReader;
import com.giufaz.magnolia.localepublishing.model.ActivationStatus;
import com.giufaz.magnolia.localepublishing.model.PublicationStamp;
import com.giufaz.magnolia.localepublishing.publication.NodeInspector.BaseKind;
import com.giufaz.magnolia.localepublishing.publication.NodeInspector.Inspection;
import com.giufaz.magnolia.localepublishing.publication.NodeInspector.PublishedBase;
import com.giufaz.magnolia.localepublishing.state.NodePublicationStampCalculator;
import com.giufaz.magnolia.localepublishing.state.NodePublicationStampCalculator.StaleReason;

import info.magnolia.jcr.util.NodeTypes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

/** The publication status of a node, for the dialogs and the column: exact, through the merge with what is online. */
@Singleton
public class NodeStatusService {

    /**
     * @param statuses the status of each locale, the default first
     * @param defaultRequired the next publication by locale must include the default locale (first publication, or moved)
     * @param problem why a publication by locale would be refused because of what is online, if it would
     * @param staleStamp why the stamp on the author node is not exact any more; empty when it is; null without a stamp
     */
    public record NodeStatus(String defaultLocale, Map<String, ActivationStatus> statuses, BaseKind base, String baseVersion,
            Set<String> notPublished, boolean moved, boolean defaultRequired, String problem, List<StaleReason> staleStamp) {
    }

    private final NodeInspector inspector;
    private final NodePublicationStampCalculator calculator;
    private final PublicationStampReader stampReader;

    @Inject
    public NodeStatusService(NodeInspector inspector, NodePublicationStampCalculator calculator, PublicationStampReader stampReader) {
        this.inspector = inspector;
        this.calculator = calculator;
        this.stampReader = stampReader;
    }

    public NodeStatus status(Node node) throws RepositoryException {
        Inspection inspection = inspector.inspect(node);
        PublishedBase base = inspection.base();
        List<String> locales = inspection.suffixes().siteLocales();
        Map<String, ActivationStatus> statuses;
        if (base.kind() == BaseKind.UNKNOWN) {
            statuses = new LinkedHashMap<>();
            locales.forEach(locale -> statuses.put(locale, ActivationStatus.MODIFIED));
        } else {
            statuses = calculator.statusesOf(inspection.author(), base.branch(), locales, base.notPublished(), base.moved());
        }
        return new NodeStatus(inspection.suffixes().defaultLocale(), statuses, base.kind(), base.versionName(), base.notPublished(),
                base.moved(), base.kind() == BaseKind.NONE || base.moved(), base.problem(), staleStamp(node));
    }

    /** Why the statuses of the stamp on this author node are not exact any more; empty when they are; null without a stamp. */
    public List<StaleReason> staleStamp(Node node) throws RepositoryException {
        PublicationStamp stamp = stampReader.stampOf(node);
        if (stamp == null) {
            return null;
        }
        // Magnolia's status first, as for the base of a merge
        boolean published = NodeTypes.Activatable.getActivationStatus(node) != NodeTypes.Activatable.ACTIVATION_STATUS_NOT_ACTIVATED
                && NodeTypes.Activatable.getLastActivatedVersion(node) != null;
        Instant lastModified = JcrNodes.instant(node, NodeTypes.LastModified.LAST_MODIFIED);
        Instant lastActivated = JcrNodes.instant(node, NodeTypes.Activatable.LAST_ACTIVATED);
        return calculator.staleReasonsOnAuthor(stamp, node.getIdentifier(), published, lastModified, lastActivated);
    }
}
