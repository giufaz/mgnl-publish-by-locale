package com.giufaz.magnolia.localepublishing.jcr.version;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.jcr.ImportUUIDBehavior;
import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.Property;
import javax.jcr.PropertyIterator;
import javax.jcr.PropertyType;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.jcr.nodetype.ConstraintViolationException;
import javax.jcr.version.Version;

import org.apache.jackrabbit.JcrConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xml.sax.SAXException;

import com.giufaz.magnolia.localepublishing.ModuleProperties;
import com.giufaz.magnolia.localepublishing.jcr.JcrNodes;
import com.giufaz.magnolia.localepublishing.jcr.PropertyKinds;
import com.giufaz.magnolia.localepublishing.jcr.PublicationScope;
import com.giufaz.magnolia.localepublishing.model.MergedNode;
import com.giufaz.magnolia.localepublishing.model.MergedNode.MergedLeaf;
import com.giufaz.magnolia.localepublishing.model.MergedNode.Side;

import info.magnolia.cms.core.version.BaseVersionManager;
import info.magnolia.cms.core.version.VersionManager;
import info.magnolia.context.SystemContext;
import info.magnolia.jcr.util.NodeTypes;
import info.magnolia.jcr.util.NodeUtil;
import info.magnolia.jcr.util.VersionUtil;
import info.magnolia.repository.RepositoryManager;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

/**
 * Writes a merged node as a new version of the node, without touching the node: Magnolia's working copy in the version
 * workspace is brought to the merged content and checked in, as Magnolia's own versioning does after its copy step.
 */
@Singleton
public class MergedVersionWriter {

    private static final Logger log = LoggerFactory.getLogger(MergedVersionWriter.class);

    private final VersionManager versionManager;
    private final RepositoryManager repositoryManager;
    private final SystemContext systemContext;

    @Inject
    public MergedVersionWriter(VersionManager versionManager, RepositoryManager repositoryManager, SystemContext systemContext) {
        this.versionManager = versionManager;
        this.repositoryManager = repositoryManager;
        this.systemContext = systemContext;
    }

    /**
     * @param node the node whose history gets the version, from a system session
     * @param authorSide the root the merge took as author: the branches and the leaves picked come from it
     * @param publishedSide the root of what is published (the frozen node of a version, or a node); null if nothing is
     * @param state the text of {@code mgnl:pbl-state} for the version
     */
    public record Request(Node node, MergedNode merged, Node authorSide, Node publishedSide, String user, String comment,
            String state) {
    }

    /** @return the name of the new version */
    public String write(Request request) throws RepositoryException {
        synchronized (versionManager) {
            // first: Magnolia's own first version (addVersion below) fails on a missing reference target too
            VersionReferencePlaceholderCreator.createMissing(versionSession(request.node()), request.node().getSession(), sources(request));
            Node workingCopy = versionManager.getVersionedNode(request.node());
            Version technical = null;
            if (workingCopy == null) {
                // the working copy exists only after a first version: Magnolia's, of the author content, removed below
                technical = versionManager.addVersion(request.node(), PublicationScope.defaultRule(), request.user(),
                        "Author content before its first publication by locale");
                workingCopy = technical == null ? null : versionManager.getVersionedNode(request.node());
                if (workingCopy == null) {
                    throw new RepositoryException("Magnolia did not create a version of " + request.node().getPath()
                            + " (versioning disabled, or the node is marked for deletion)");
                }
            }
            Node copy = NodeUtil.unwrap(workingCopy);
            Session session = copy.getSession();
            try {
                new Writing(request).root(copy);
                session.save();
                javax.jcr.version.VersionManager jcrVersions = session.getWorkspace().getVersionManager();
                Version version = jcrVersions.checkin(copy.getPath());
                jcrVersions.checkout(copy.getPath());
                if (technical != null) {
                    removeTechnicalVersion(copy, technical.getName(), request);
                }
                try {
                    versionManager.setMaxVersionHistory(workingCopy);
                } catch (RepositoryException e) {
                    log.error("Failed to limit the version history of {} to the configured maximum", request.node().getPath(), e);
                }
                return version.getName();
            } catch (RepositoryException | RuntimeException e) {
                // the working copy is a scratch area: Magnolia overwrites it at the next version
                session.refresh(false);
                throw e;
            }
        }
    }

    private static void removeTechnicalVersion(Node copy, String name, Request request) {
        try {
            copy.getVersionHistory().removeVersion(name);
        } catch (RepositoryException | RuntimeException e) {
            // the merged version exists and is the one to publish: an extra version in the list is no reason to fail
            log.warn("Could not remove version {} of {}, made before its first publication by locale: {}", name,
                    request.node(), e.toString());
        }
    }

    private Session versionSession(Node node) throws RepositoryException {
        return systemContext.getJCRSession(VersionUtil.getVersionWorkspaceForNode(repositoryManager, node));
    }

    private static List<Node> sources(Request request) {
        List<Node> sources = new ArrayList<>();
        sources.add(request.authorSide());
        if (request.publishedSide() != null) {
            sources.add(request.publishedSide());
        }
        return sources;
    }

    /** One write: the nodes of both sides by identifier, to copy each leaf from its side. */
    private static final class Writing {

        private final Request request;
        private final Map<String, Node> authorById = new HashMap<>();
        private final Map<String, Node> publishedById = new HashMap<>();

        private Writing(Request request) throws RepositoryException {
            this.request = request;
            index(request.authorSide(), authorById);
            if (request.publishedSide() != null) {
                index(request.publishedSide(), publishedById);
            }
        }

        private static void index(Node node, Map<String, Node> byId) throws RepositoryException {
            byId.put(JcrNodes.identifier(node), node);
            for (Node child : PublicationScope.children(node)) {
                index(child, byId);
            }
        }

        // the root is the working copy itself: its type and properties are set in place, its children imported again
        void root(Node copy) throws RepositoryException {
            MergedNode root = request.merged();
            Node authorNode = authorNode(root);
            setTypes(copy, authorNode);
            setProperties(copy, root, authorNode);
            setChildren(copy, root, authorNode);
            writeMetaData(copy);
        }

        private void setTypes(Node copy, Node authorNode) throws RepositoryException {
            String primaryType = JcrNodes.primaryType(authorNode);
            if (!copy.getPrimaryNodeType().getName().equals(primaryType)) {
                copy.setPrimaryType(primaryType);
            }
            Set<String> mixins = new LinkedHashSet<>(JcrNodes.mixins(authorNode));
            mixins.add(JcrConstants.MIX_VERSIONABLE);
            for (String mixin : JcrNodes.mixins(copy)) {
                if (!mixins.remove(mixin)) {
                    copy.removeMixin(mixin);
                }
            }
            for (String mixin : mixins) {
                copy.addMixin(mixin);
            }
        }

        private void setProperties(Node copy, MergedNode root, Node authorNode) throws RepositoryException {
            List<Property> old = new ArrayList<>();
            for (PropertyIterator it = copy.getProperties(); it.hasNext();) {
                old.add(it.nextProperty());
            }
            for (Property property : old) {
                if (!property.getDefinition().isProtected() && !PropertyKinds.isNeverCopied(property.getName())
                        || ModuleProperties.STATE.equals(property.getName())) {
                    try {
                        property.remove();
                    } catch (ConstraintViolationException e) {
                        log.debug("Property {} cannot be removed", property.getName());
                    }
                }
            }
            for (PropertyIterator it = authorNode.getProperties(); it.hasNext();) {
                Property property = it.nextProperty();
                if (PropertyKinds.isSystem(property.getName())) {
                    setProperty(copy, property);
                }
            }
            for (MergedLeaf leaf : root.leaves().values()) {
                if (!leaf.leaf().isNode()) {
                    setProperty(copy, source(leaf, root).getProperty(leaf.leaf().name()));
                }
            }
            copy.setProperty(NodeTypes.Versionable.COMMENT, request.comment() == null ? "" : request.comment());
            copy.setProperty(ModuleProperties.STATE, request.state());
        }

        private void setChildren(Node copy, MergedNode root, Node authorNode) throws RepositoryException {
            List<Node> old = new ArrayList<>();
            for (NodeIterator it = copy.getNodes(); it.hasNext();) {
                Node child = it.nextNode();
                if (!BaseVersionManager.SYSTEM_NODE.equals(child.getName())) {
                    old.add(child);
                }
            }
            for (Node child : old) {
                child.remove();
            }
            Session session = copy.getSession();
            session.save();
            for (Child child : children(root, authorNode)) {
                IdPreservingXmlNodeCreator sv = new IdPreservingXmlNodeCreator(
                        session.getImportContentHandler(copy.getPath(), ImportUUIDBehavior.IMPORT_UUID_COLLISION_REMOVE_EXISTING), session);
                try {
                    sv.startDocument();
                    emit(sv, child);
                    sv.endDocument();
                } catch (SAXException e) {
                    throw new RepositoryException("Cannot write the merged node into the version store: " + e.getMessage(), e);
                }
            }
        }

        // as in a version made by Magnolia: rule, user, name, workspace, path
        private void writeMetaData(Node copy) throws RepositoryException {
            Node meta = copy.hasNode(BaseVersionManager.SYSTEM_NODE) ? copy.getNode(BaseVersionManager.SYSTEM_NODE)
                    : copy.addNode(BaseVersionManager.SYSTEM_NODE, NodeTypes.System.NAME);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (ObjectOutputStream objects = new ObjectOutputStream(out)) {
                objects.writeObject(PublicationScope.defaultRule());
            } catch (IOException e) {
                throw new RepositoryException("Unable to store the rule in the version", e);
            }
            Node node = request.node();
            meta.setProperty(BaseVersionManager.PROPERTY_RULE, Base64.getEncoder().encodeToString(out.toByteArray()));
            meta.setProperty(BaseVersionManager.VERSION_USER, request.user() == null ? "" : request.user());
            meta.setProperty(BaseVersionManager.NAME, node.getName());
            meta.setProperty(BaseVersionManager.SOURCE_WORKSPACE, node.getSession().getWorkspace().getName());
            meta.setProperty(BaseVersionManager.ORIGINAL_PATH, node.getPath());
        }

        /** A child to write: a merged branch, or a leaf node copied whole from its side. */
        private sealed interface Child permits BranchChild, LeafChild {
        }

        private record BranchChild(MergedNode branch) implements Child {
        }

        private record LeafChild(Node node) implements Child {
        }

        /** The children in the author's order; leaf nodes the author does not have (taken from the published side) come last. */
        private List<Child> children(MergedNode merged, Node authorNode) throws RepositoryException {
            Map<String, MergedNode> branchesById = new HashMap<>();
            merged.branches().forEach(branch -> branchesById.put(branch.node().id(), branch));
            List<Child> children = new ArrayList<>();
            Set<String> placed = new HashSet<>();
            for (Node child : PublicationScope.children(authorNode)) {
                MergedNode branch = branchesById.get(JcrNodes.identifier(child));
                MergedLeaf leaf = merged.leaves().get(child.getName());
                if (branch != null) {
                    children.add(new BranchChild(branch));
                } else if (leaf != null && leaf.leaf().isNode()) {
                    children.add(new LeafChild(source(leaf, merged).getNode(child.getName())));
                    placed.add(child.getName());
                }
            }
            for (MergedLeaf leaf : merged.leaves().values()) {
                if (leaf.leaf().isNode() && !placed.contains(leaf.leaf().name())) {
                    children.add(new LeafChild(source(leaf, merged).getNode(leaf.leaf().name())));
                }
            }
            return children;
        }

        private void emit(IdPreservingXmlNodeCreator sv, Child child) throws RepositoryException, SAXException {
            if (child instanceof BranchChild branch) {
                emitBranch(sv, branch.branch());
            } else if (child instanceof LeafChild leaf) {
                emitWhole(sv, leaf.node());
            }
        }

        private void emitBranch(IdPreservingXmlNodeCreator sv, MergedNode merged) throws RepositoryException, SAXException {
            Node authorNode = authorNode(merged);
            sv.startNode(merged.node().name());
            emitType(sv, authorNode);
            for (PropertyIterator it = authorNode.getProperties(); it.hasNext();) {
                Property property = it.nextProperty();
                if (PropertyKinds.isSystem(property.getName())) {
                    sv.property(property);
                }
            }
            for (MergedLeaf leaf : merged.leaves().values()) {
                if (!leaf.leaf().isNode()) {
                    sv.property(source(leaf, merged).getProperty(leaf.leaf().name()));
                }
            }
            for (Child child : children(merged, authorNode)) {
                emit(sv, child);
            }
            sv.endNode();
        }

        private void emitWhole(IdPreservingXmlNodeCreator sv, Node node) throws RepositoryException, SAXException {
            sv.startNode(node.getName());
            emitType(sv, node);
            for (PropertyIterator it = node.getProperties(); it.hasNext();) {
                Property property = it.nextProperty();
                if (!PropertyKinds.isNeverCopied(property.getName())) {
                    sv.property(property);
                }
            }
            for (Node child : PublicationScope.children(node)) {
                emitWhole(sv, child);
            }
            sv.endNode();
        }

        private static void emitType(IdPreservingXmlNodeCreator sv, Node node) throws RepositoryException, SAXException {
            sv.property(JcrConstants.JCR_PRIMARYTYPE, PropertyType.NAME, false, List.of(JcrNodes.primaryType(node)));
            List<String> mixins = JcrNodes.mixins(node);
            mixins.remove(JcrConstants.MIX_VERSIONABLE);
            if (!mixins.isEmpty()) {
                sv.property(JcrConstants.JCR_MIXINTYPES, PropertyType.NAME, true, mixins);
            }
            if (JcrNodes.isReferenceable(node)) {
                sv.property(JcrConstants.JCR_UUID, PropertyType.STRING, false, List.of(JcrNodes.identifier(node)));
            }
        }

        // type, system properties and order of the children come from the author side
        private Node authorNode(MergedNode merged) {
            return required(authorById, merged.node().id(), "author");
        }

        private Node source(MergedLeaf leaf, MergedNode owner) {
            return leaf.side() == Side.AUTHOR ? required(authorById, owner.node().id(), "author")
                    : required(publishedById, owner.node().id(), "published");
        }

        private static Node required(Map<String, Node> byId, String id, String side) {
            Node node = byId.get(id);
            if (node == null) {
                throw new IllegalStateException("No " + side + " node " + id);
            }
            return node;
        }

        private static void setProperty(Node target, Property property) throws RepositoryException {
            if (property.isMultiple()) {
                target.setProperty(property.getName(), property.getValues(), property.getType());
            } else {
                target.setProperty(property.getName(), property.getValue());
            }
        }
    }
}
