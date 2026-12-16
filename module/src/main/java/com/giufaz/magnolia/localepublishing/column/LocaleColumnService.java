package com.giufaz.magnolia.localepublishing.column;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import javax.jcr.Node;
import javax.jcr.RepositoryException;

import com.giufaz.magnolia.localepublishing.publication.NodeStatusService;
import com.giufaz.magnolia.localepublishing.ModuleProperties;
import com.giufaz.magnolia.localepublishing.PublishByLocaleModule;
import com.giufaz.magnolia.localepublishing.column.ColumnReader.Reading;
import com.giufaz.magnolia.localepublishing.config.ExcludedNodeTypes;
import com.giufaz.magnolia.localepublishing.jcr.JcrNodes;
import com.giufaz.magnolia.localepublishing.locale.SiteLocales;
import com.giufaz.magnolia.localepublishing.locale.LocaleSuffixes;
import com.giufaz.magnolia.localepublishing.model.ActivationStatus;
import com.giufaz.magnolia.localepublishing.model.PublicationStamp;

import info.magnolia.jcr.util.NodeTypes;
import info.magnolia.jcr.util.NodeUtil;
import jakarta.inject.Inject;
import jakarta.inject.Provider;
import jakarta.inject.Singleton;

/**
 * The statuses of a node's locales for the column: exact, and cheap for a list of rows ({@link ColumnReader}), with one
 * in-memory cache for the module. The node is never written.
 */
@Singleton
public class LocaleColumnService {

    private final NodeStatusService statusService;
    private final SiteLocales siteLocales;
    private final ExcludedNodeTypes excluded;
    private final Provider<PublishByLocaleModule> module;
    private final StateCache cache = new StateCache();
    private final ColumnReader reader = new ColumnReader(cache);

    @Inject
    public LocaleColumnService(NodeStatusService statusService, SiteLocales siteLocales, ExcludedNodeTypes excluded,
            Provider<PublishByLocaleModule> module) {
        this.statusService = statusService;
        this.siteLocales = siteLocales;
        this.excluded = excluded;
        this.module = module;
    }

    /**
     * @param nodeTypes the node types that are publication nodes in the app; empty = any
     * @return the states of the node's languages; empty when publication by locale does not apply to the node: its type
     *         is not one of {@code nodeTypes}, it has an excluded type, it is marked as deleted, or its site has one
     *         language
     */
    public Optional<Reading> read(Node node, Collection<String> nodeTypes) throws RepositoryException {
        // the plain node: a wrapper may escape or translate the values read
        Node plain = NodeUtil.unwrap(node);
        if (!isUnit(plain, nodeTypes) || plain.isNodeType(NodeTypes.Deleted.NAME) || excluded.of(plain) != null) {
            return Optional.empty();
        }
        LocaleSuffixes suffixes = siteLocales.of(plain);
        if (suffixes.siteLocales().size() < 2) {
            return Optional.empty();
        }
        String workspace = plain.getSession().getWorkspace().getName();
        String version = NodeTypes.Activatable.getLastActivatedVersion(plain);
        int status = NodeTypes.Activatable.getActivationStatus(plain);
        NodeFacts facts = new NodeFacts(plain.getPath(), JcrNodes.instant(plain, NodeTypes.LastModified.LAST_MODIFIED),
                JcrNodes.instant(plain, NodeTypes.Activatable.LAST_ACTIVATED), version, status, suffixes.siteLocales());
        // as NodeInspector: Magnolia's status alone (a copied node can carry another node's published version)
        boolean neverPublished = status == NodeTypes.Activatable.ACTIVATION_STATUS_NOT_ACTIVATED;
        ColumnReader.Row row = new ColumnReader.Row() {

            @Override
            public Map<String, ActivationStatus> recorded() throws RepositoryException {
                return LocaleColumnService.this.recorded(plain, facts.languages());
            }

            @Override
            public Map<String, ActivationStatus> exact() throws RepositoryException {
                return statusService.status(plain).statuses();
            }
        };
        return Optional.of(reader.read(new StateCache.Key(workspace, plain.getIdentifier()), facts, neverPublished, row,
                System.currentTimeMillis(), maxIdleMs()));
    }

    /** How many nodes have an entry in the cache. */
    public int cacheSize() {
        return cache.size();
    }

    public void clearCache() {
        cache.clear();
    }

    private static boolean isUnit(Node node, Collection<String> nodeTypes) throws RepositoryException {
        if (nodeTypes == null || nodeTypes.isEmpty()) {
            return true;
        }
        for (String type : nodeTypes) {
            // as Magnolia's availability of an action: the type or one of its supertypes
            if (NodeUtil.isNodeType(node, type)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The statuses of the stamp on the node, in the order of the locales; null without a stamp, when it is not exact any
     * more ({@link NodeStatusService#staleStamp}), or when it was written for other locales than the site has now.
     */
    Map<String, ActivationStatus> recorded(Node node, List<String> locales) throws RepositoryException {
        PublicationStamp stamp = PublicationStamp.parse(JcrNodes.string(node, ModuleProperties.STATE));
        if (stamp == null || !statusService.staleStamp(node).isEmpty() || !stamp.locales().keySet().equals(Set.copyOf(locales))) {
            return null;
        }
        Map<String, ActivationStatus> statuses = new LinkedHashMap<>();
        for (String locale : locales) {
            ActivationStatus status = stamp.locales().get(locale);
            if (status == null) {
                return null;
            }
            statuses.put(locale, status);
        }
        return statuses;
    }

    // Module config stateCache.maxIdleDays, read at every use: a change needs no restart
    private long maxIdleMs() {
        return TimeUnit.DAYS.toMillis(module.get().getStateCache().getMaxIdleDays());
    }
}
