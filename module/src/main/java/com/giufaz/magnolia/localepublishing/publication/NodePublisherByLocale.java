package com.giufaz.magnolia.localepublishing.publication;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.Session;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.giufaz.magnolia.localepublishing.ModuleProperties;
import com.giufaz.magnolia.localepublishing.PublishByLocaleException;
import com.giufaz.magnolia.localepublishing.config.ExcludedNodeTypes;
import com.giufaz.magnolia.localepublishing.jcr.JcrNodes;
import com.giufaz.magnolia.localepublishing.jcr.PublicationStampReader;
import com.giufaz.magnolia.localepublishing.jcr.version.MergedVersionWriter;
import com.giufaz.magnolia.localepublishing.locale.SiteLocales;
import com.giufaz.magnolia.localepublishing.merge.NodeMergerByLocale;
import com.giufaz.magnolia.localepublishing.model.ActivationStatus;
import com.giufaz.magnolia.localepublishing.model.MergedNode;
import com.giufaz.magnolia.localepublishing.model.PublicationStamp;
import com.giufaz.magnolia.localepublishing.publication.NodeInspector.BaseKind;
import com.giufaz.magnolia.localepublishing.publication.NodeInspector.Inspection;
import com.giufaz.magnolia.localepublishing.publication.NodeInspector.PublishedBase;
import com.giufaz.magnolia.localepublishing.publication.PublicationResult.Outcome;
import com.giufaz.magnolia.localepublishing.state.NodePublicationStampCalculator;
import com.giufaz.magnolia.localepublishing.workflow.ApprovalWorkflow;
import com.giufaz.magnolia.localepublishing.workflow.ApprovalWorkflows;

import info.magnolia.commands.CommandsManager;
import info.magnolia.context.Context;
import info.magnolia.context.MgnlContext;
import info.magnolia.context.SystemContext;
import info.magnolia.jcr.util.NodeTypes;
import info.magnolia.jcr.util.NodeUtil;
import jakarta.inject.Inject;
import jakarta.inject.Provider;
import jakarta.inject.Singleton;

/**
 * Publishes and unpublishes the picked locales of a node: the merged content is written as a version with its stamp and
 * that version is published with Magnolia's own command, at once or when the approval workflow approves the request;
 * then the same stamp is written on the author node.
 */
@Singleton
public class NodePublisherByLocale {

    // DX Core publishes with this command (it also takes care of page variants); without it, "publish"
    private static final String DX_PUBLICATION_COMMAND = "personalizationActivation";

    private static final Logger log = LoggerFactory.getLogger(NodePublisherByLocale.class);

    private final NodeInspector inspector;
    private final PublicationRefusals refusals;
    private final NodeMergerByLocale merger;
    private final NodePublicationStampCalculator calculator;
    private final PublicationStampReader stampReader;
    private final MergedVersionWriter writer;
    private final SiteLocales siteLocales;
    private final NodeLocks locks;
    private final CommandsManager commandsManager;
    private final Provider<SystemContext> systemContext;
    private final ExcludedNodeTypes excluded;
    private final ApprovalWorkflows workflows;

    @Inject
    public NodePublisherByLocale(NodeInspector inspector, PublicationRefusals refusals, NodeMergerByLocale merger,
            NodePublicationStampCalculator calculator, PublicationStampReader stampReader, MergedVersionWriter writer,
            SiteLocales siteLocales, NodeLocks locks, CommandsManager commandsManager, Provider<SystemContext> systemContext,
            ExcludedNodeTypes excluded, ApprovalWorkflows workflows) {
        this.inspector = inspector;
        this.refusals = refusals;
        this.merger = merger;
        this.calculator = calculator;
        this.stampReader = stampReader;
        this.writer = writer;
        this.siteLocales = siteLocales;
        this.locks = locks;
        this.commandsManager = commandsManager;
        this.systemContext = systemContext;
        this.excluded = excluded;
        this.workflows = workflows;
    }

    /** @throws PublishByLocaleException when refused; nothing was written then */
    public PublicationResult publish(String workspace, String path, Collection<Locale> locales, String comment) throws RepositoryException {
        return publish(workspace, path, locales, comment, false);
    }

    /**
     * Asks for the publication through Magnolia's approval workflow: the version is written now (the content is fixed at the
     * request) and published when the request is approved.
     *
     * @throws PublishByLocaleException when refused, also when a request already waits or the user may not ask; nothing was written then
     */
    public PublicationResult requestPublication(String workspace, String path, Collection<Locale> locales, String comment)
            throws RepositoryException {
        return publish(workspace, path, locales, comment, true);
    }

    /**
     * Picking the default locale unpublishes the whole node with Magnolia's Unpublish. Otherwise the content online is
     * published again, with the picked locales not published.
     *
     * @throws PublishByLocaleException when refused; nothing was written then
     */
    public PublicationResult unpublish(String workspace, String path, Collection<Locale> locales, String comment) throws RepositoryException {
        return unpublish(workspace, path, locales, comment, false);
    }

    /** As {@link #requestPublication}; with the default locale picked, Magnolia's own unpublication request of the whole node. */
    public PublicationResult requestUnpublication(String workspace, String path, Collection<Locale> locales, String comment)
            throws RepositoryException {
        return unpublish(workspace, path, locales, comment, true);
    }

    /**
     * Called when a request by locale is approved: publishes the version written at the request and writes its stamp on
     * the author, in the name of the user who asked.
     *
     * @param requestData the data of the request, passed on to Magnolia's publication command
     * @throws RepositoryException when the publication did not happen; nothing is written on the author then
     */
    public PublicationResult publishApproved(String workspace, String uuid, String version, String requestor,
            Map<String, Object> requestData) throws RepositoryException {
        Session session = systemContext.get().getJCRSession(workspace);
        session.refresh(false);
        Node node;
        try {
            node = session.getNodeByIdentifier(uuid);
        } catch (javax.jcr.ItemNotFoundException e) {
            throw new RepositoryException("The item of this request (" + workspace + ":" + uuid + ") does not exist any more.", e);
        }
        try (NodeLocks.Held lock = locks.lock(workspace, uuid)) {
            session.refresh(false);
            if (inspector.frozen(node, version) == null) {
                throw new RepositoryException("Version " + version + " of " + node.getPath()
                        + ", written when the request was made, is no longer in the version history. Reject the request and ask again.");
            }
            publishVersion(node, version, requestor, requestData);
            PublicationStamp written = afterPublication(node, version);
            log.info("Published {}:{} as version {} (request by {} approved)", workspace, node.getPath(), version, requestor);
            return new PublicationResult(Outcome.PUBLISHED, node.getPath(), version, Set.of(), written.notPublished(),
                    written.locales(), written.anyBehind(), false);
        }
    }

    /** The request that waits for approval on a node, if one does; empty without Magnolia's workflow module. */
    public Optional<ApprovalWorkflow.Waiting> waitingRequest(String workspace, String path) throws RepositoryException {
        Optional<ApprovalWorkflow> workflow = workflows.get();
        return workflow.isEmpty() ? Optional.empty() : workflow.get().waiting(workspace, systemNode(workspace, path).getIdentifier());
    }

    /** The engine's refusal while a request waits (log, API); the dialogs show their own translated text. */
    public static String waitingMessage(ApprovalWorkflow.Waiting waiting) {
        StringBuilder text = new StringBuilder("A request to publish or unpublish this item is pending approval");
        if (waiting.requestor() != null || waiting.since() != null) {
            List<String> parts = new ArrayList<>();
            if (waiting.requestor() != null) {
                parts.add("sent by " + waiting.requestor());
            }
            if (waiting.since() != null) {
                parts.add((waiting.requestor() != null ? "" : "sent ") + new SimpleDateFormat("yyyy-MM-dd HH:mm").format(waiting.since()));
            }
            text.append(" (").append(String.join(", ", parts)).append(")");
        }
        return text.append(".\nOnly one request at a time is allowed for an item. Wait until it has been approved or rejected before sending another one.").toString();
    }

    private PublicationResult publish(String workspace, String path, Collection<Locale> locales, String comment, boolean request)
            throws RepositoryException {
        Node node = systemNode(workspace, path);
        try (NodeLocks.Held lock = locks.lock(workspace, node.getIdentifier())) {
            node.getSession().refresh(false);
            ApprovalWorkflow workflow = workflowFor(node, request);
            Inspection inspection = inspector.inspect(node);
            refuseIfExcluded(node);
            refuseIf(refusals.ofNode(inspection, true));
            Set<String> picked = codes(node, locales);
            refuseIf(refusals.ofPublication(inspection, picked));
            PublishedBase base = inspection.base();
            boolean first = base.kind() == BaseKind.NONE;

            MergedNode merged = merger.merge(inspection.author(), first ? null : base.branch(), picked);
            Set<String> notPublished = calculator.notPublishedAfterPublish(first, inspection.suffixes().siteLocales(),
                    base.notPublished(), picked);
            // the version gets the author's structure, so the author's modification date
            PublicationStamp stamp = stamp(node, node, inspection, merged, notPublished);
            String version = writer.write(new MergedVersionWriter.Request(node, merged, node, base.root(), userName(),
                    versionComment("Published by locale", picked, notPublished, comment), stamp.toJson()));
            if (request) {
                launch(workflow, ApprovalWorkflow.Kind.PUBLISH, node, version, picked, comment);
                return new PublicationResult(Outcome.REQUESTED, path, version, picked, notPublished, Map.of(), false, first);
            }
            publishVersion(node, version, userName(), null);

            PublicationStamp written = afterPublication(node, version);
            log.info("Published {}:{} by locale {} as version {}; not published {}", workspace, path, picked, version, notPublished);
            return new PublicationResult(Outcome.PUBLISHED, node.getPath(), version, picked, notPublished, written.locales(),
                    written.anyBehind(), first);
        }
    }

    private PublicationResult unpublish(String workspace, String path, Collection<Locale> locales, String comment, boolean request)
            throws RepositoryException {
        Node node = systemNode(workspace, path);
        try (NodeLocks.Held lock = locks.lock(workspace, node.getIdentifier())) {
            node.getSession().refresh(false);
            ApprovalWorkflow workflow = workflowFor(node, request);
            Inspection inspection = inspector.inspect(node);
            refuseIfExcluded(node);
            refuseIf(refusals.ofNode(inspection, false));
            Set<String> picked = codes(node, locales);
            refuseIf(refusals.ofUnpublication(inspection, picked));
            if (picked.contains(inspection.suffixes().defaultLocale())) {
                if (request) {
                    launch(workflow, ApprovalWorkflow.Kind.UNPUBLISH_ALL, node, null, picked, comment);
                    return new PublicationResult(Outcome.REQUESTED, path, null, picked, Set.of(), Map.of(), false, false);
                }
                runCommand("unpublish", node, null, userName(), null);
                return new PublicationResult(Outcome.UNPUBLISHED, node.getPath(), null, picked, Set.of(), Map.of(), false, false);
            }
            PublishedBase base = inspection.base();
            Set<String> notPublished = calculator.notPublishedAfterUnpublish(base.notPublished(), picked);
            if (notPublished.equals(base.notPublished())) {
                Map<String, ActivationStatus> statuses = calculator.statusesOf(inspection.author(), base.branch(),
                        inspection.suffixes().siteLocales(), notPublished, false);
                return new PublicationResult(Outcome.NOTHING_TO_DO, node.getPath(), null, picked, notPublished, statuses, false, false);
            }

            MergedNode merged = merger.merge(base.branch(), base.branch(), Set.of());
            // the version gets the structure of what is online, so its modification date
            PublicationStamp stamp = stamp(node, base.root(), inspection, merged, notPublished);
            String version = writer.write(new MergedVersionWriter.Request(node, merged, base.root(), base.root(), userName(),
                    versionComment("Unpublished by locale", picked, notPublished, comment), stamp.toJson()));
            if (request) {
                launch(workflow, ApprovalWorkflow.Kind.UNPUBLISH, node, version, picked, comment);
                return new PublicationResult(Outcome.REQUESTED, path, version, picked, notPublished, Map.of(), false, false);
            }
            publishVersion(node, version, userName(), null);

            PublicationStamp written = afterPublication(node, version);
            log.info("Unpublished {}:{} by locale {} as version {}; not published {}", workspace, path, picked, version, notPublished);
            return new PublicationResult(Outcome.HIDDEN, node.getPath(), version, picked, notPublished, written.locales(),
                    written.anyBehind(), false);
        }
    }

    // Refuses while a request waits on the node. For a request: the workflow, after checking the user may use it; at once: null
    private ApprovalWorkflow workflowFor(Node node, boolean request) throws RepositoryException {
        String workspace = node.getSession().getWorkspace().getName();
        Optional<ApprovalWorkflow> workflow = workflows.get();
        if (workflow.isEmpty()) {
            if (request) {
                throw new PublishByLocaleException("Magnolia's approval workflow is not available on this instance.");
            }
            return null;
        }
        if (request) {
            refuseIf(workflow.get().refusal(workspace, node.getPath()));
        }
        Optional<ApprovalWorkflow.Waiting> waiting = workflow.get().waiting(workspace, node.getIdentifier());
        if (waiting.isPresent()) {
            throw new PublishByLocaleException(waitingMessage(waiting.get()));
        }
        return request ? workflow.get() : null;
    }

    // starting the workflow releases the JCR sessions of the system context: the node must not be used afterwards
    private void launch(ApprovalWorkflow workflow, ApprovalWorkflow.Kind kind, Node node, String version, Set<String> picked,
            String comment) throws RepositoryException {
        String what = (kind == ApprovalWorkflow.Kind.PUBLISH ? "Publish by locale: " : "Unpublish by locale: ") + String.join(", ", picked)
                + (kind == ApprovalWorkflow.Kind.UNPUBLISH_ALL ? " (default language: the whole item is unpublished)" : "");
        String text = comment == null || comment.isBlank() ? what : what + " | " + comment;
        String path = node.getPath();
        workflow.launch(new ApprovalWorkflow.Request(kind, node.getSession().getWorkspace().getName(), node.getIdentifier(),
                path, version, userName(), text, new ArrayList<>(picked)));
        log.info("{} of {} requested (version {})", kind, path, version);
    }

    private void refuseIfExcluded(Node node) {
        String type = excluded.of(node);
        if (type != null) {
            throw new PublishByLocaleException("Publication by locale is switched off for this kind of item (" + type + ").");
        }
    }

    private Set<String> codes(Node node, Collection<Locale> locales) {
        Set<String> codes = new LinkedHashSet<>();
        for (Locale locale : locales == null ? List.<Locale>of() : locales) {
            codes.add(siteLocales.codeOf(node, locale).orElseThrow(() -> new PublishByLocaleException(
                    "The language " + locale + " is not one of this item's site: " + siteLocales.of(node).siteLocales() + ".")));
        }
        return codes;
    }

    /**
     * The stamp of a merge: the node as the version stores it, and the status each locale has once that version is online.
     *
     * @param structureRoot the node the root of the version is copied from: its modification date is the version's
     */
    private PublicationStamp stamp(Node node, Node structureRoot, Inspection inspection, MergedNode merged, Set<String> notPublished)
            throws RepositoryException {
        Map<String, ActivationStatus> statuses = calculator.statusesOf(inspection.author(), merged.toBranchNode(),
                inspection.suffixes().siteLocales(), notPublished, false);
        return PublicationStamp.of(node.getIdentifier(), node.getParent().getIdentifier(), node.getName(),
                JcrNodes.instant(structureRoot, NodeTypes.LastModified.LAST_MODIFIED), statuses);
    }

    /**
     * Writes on the author node the stamp of the published version, the same text, without changing its modification date.
     * With some locale behind, the author's modification date becomes its publication date: Magnolia then shows the node as
     * modified, never as published, and its own Publish puts every locale online.
     */
    private PublicationStamp afterPublication(Node node, String version) throws RepositoryException {
        Node frozen = inspector.frozen(node, version);
        PublicationStamp stamp = frozen == null ? null : stampReader.stampOf(frozen);
        if (stamp == null) {
            throw new RepositoryException("Version " + version + " of " + node.getPath() + " has no publication stamp.");
        }
        // the plain node, under Magnolia's wrappers, which would set the modification date
        Node raw = NodeUtil.unwrap(node);
        raw.setProperty(ModuleProperties.STATE, JcrNodes.string(frozen, ModuleProperties.STATE));
        if (stamp.anyBehind() && NodeTypes.Activatable.getActivationStatus(raw) == NodeTypes.Activatable.ACTIVATION_STATUS_ACTIVATED
                && NodeTypes.Activatable.getLastActivated(raw) != null) {
            raw.setProperty(NodeTypes.LastModified.LAST_MODIFIED, NodeTypes.Activatable.getLastActivated(raw));
        }
        raw.getSession().save();
        return stamp;
    }

    private void publishVersion(Node node, String version, String userName, Map<String, Object> requestData) throws RepositoryException {
        String command = commandsManager.getCommand(CommandsManager.DEFAULT_CATALOG, DX_PUBLICATION_COMMAND) != null
                ? DX_PUBLICATION_COMMAND : "publish";
        runCommand(command, node, version, userName, requestData);
        node.getSession().refresh(false);
        String published = NodeTypes.Activatable.getLastActivatedVersion(node);
        if (!version.equals(published)) {
            throw new RepositoryException("The publication of version " + version + " of " + node.getPath()
                    + " did not complete (last published version: " + published + "). See the publication log.");
        }
    }

    private void runCommand(String command, Node node, String version, String userName, Map<String, Object> requestData)
            throws RepositoryException {
        Map<String, Object> params = new LinkedHashMap<>();
        if (requestData != null) {
            params.putAll(requestData);
        }
        params.put(Context.ATTRIBUTE_REPOSITORY, node.getSession().getWorkspace().getName());
        params.put(Context.ATTRIBUTE_PATH, node.getPath());
        params.put(Context.ATTRIBUTE_UUID, node.getIdentifier());
        params.put(Context.ATTRIBUTE_USERNAME, userName != null ? userName : userName());
        if (version != null) {
            params.put(Context.ATTRIBUTE_VERSION, version);
        }
        try {
            commandsManager.executeCommand(CommandsManager.DEFAULT_CATALOG, command, params);
        } catch (RepositoryException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RepositoryException("Command " + command + " failed on " + node.getPath() + ": " + e.getMessage(), e);
        }
    }

    private static String versionComment(String action, Set<String> picked, Set<String> notPublished, String comment) {
        StringBuilder text = new StringBuilder(action).append(": ").append(String.join(", ", picked));
        if (!notPublished.isEmpty()) {
            text.append("; not published: ").append(String.join(", ", notPublished));
        }
        if (comment != null && !comment.isBlank()) {
            text.append(" | ").append(comment);
        }
        return text.toString();
    }

    private static void refuseIf(Optional<String> refusal) {
        if (refusal.isPresent()) {
            throw new PublishByLocaleException(refusal.get());
        }
    }

    private Node systemNode(String workspace, String path) throws RepositoryException {
        Session session = systemContext.get().getJCRSession(workspace);
        if (!session.nodeExists(path)) {
            throw new PublishByLocaleException("No item at " + workspace + ":" + path);
        }
        return session.getNode(path);
    }

    private static String userName() {
        return MgnlContext.getUser() != null ? MgnlContext.getUser().getName() : "system";
    }
}
