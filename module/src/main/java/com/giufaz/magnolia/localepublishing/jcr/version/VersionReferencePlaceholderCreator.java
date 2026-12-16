package com.giufaz.magnolia.localepublishing.jcr.version;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.jcr.ImportUUIDBehavior;
import javax.jcr.ItemNotFoundException;
import javax.jcr.Node;
import javax.jcr.Property;
import javax.jcr.PropertyIterator;
import javax.jcr.PropertyType;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.jcr.Value;
import javax.jcr.nodetype.ConstraintViolationException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.giufaz.magnolia.localepublishing.jcr.PublicationScope;

import info.magnolia.cms.core.version.BaseVersionManager;
import info.magnolia.jcr.util.NodeTypes;
import info.magnolia.jcr.util.NodeUtil;

/**
 * Copies the missing targets of strong references into the version workspace, as empty nodes with the right identifier,
 * as Magnolia's own version copy does: the repository refuses to save a reference to a node it does not have.
 */
final class VersionReferencePlaceholderCreator {

    private static final Logger log = LoggerFactory.getLogger(VersionReferencePlaceholderCreator.class);

    private VersionReferencePlaceholderCreator() {
    }

    /** @param sources roots whose content the version takes; their subtrees published with them are read */
    static void createMissing(Session versionSession, Session sourceSession, List<Node> sources) throws RepositoryException {
        Set<String> targets = new LinkedHashSet<>();
        for (Node node : sources) {
            collect(node, targets);
        }
        boolean added = false;
        for (String identifier : targets) {
            if (!exists(versionSession, identifier)) {
                added |= copyWithoutContent(versionSession, sourceSession, identifier);
            }
        }
        if (added) {
            versionSession.save();
        }
    }

    private static void collect(Node node, Set<String> targets) throws RepositoryException {
        for (PropertyIterator it = node.getProperties(); it.hasNext();) {
            Property property = it.nextProperty();
            if (property.getType() != PropertyType.REFERENCE) {
                continue;
            }
            if (property.isMultiple()) {
                for (Value value : property.getValues()) {
                    targets.add(value.getString());
                }
            } else {
                targets.add(property.getString());
            }
        }
        for (Node child : PublicationScope.children(node)) {
            collect(child, targets);
        }
    }

    private static boolean exists(Session session, String identifier) throws RepositoryException {
        try {
            session.getNodeByIdentifier(identifier);
            return true;
        } catch (ItemNotFoundException e) {
            return false;
        }
    }

    // a target in neither workspace is left alone: the write then fails as Magnolia's own versioning would
    private static boolean copyWithoutContent(Session versionSession, Session sourceSession, String identifier) throws RepositoryException {
        Node target;
        try {
            target = sourceSession.getNodeByIdentifier(identifier);
        } catch (ItemNotFoundException e) {
            log.debug("Reference target {} is in neither workspace", identifier);
            return false;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            sourceSession.exportSystemView(target.getPath(), out, true, true);
        } catch (IOException e) {
            throw new RepositoryException("Cannot export the reference target " + target.getPath(), e);
        }
        Node tmp = versionSession.nodeExists("/" + BaseVersionManager.TMP_REFERENCED_NODES)
                ? versionSession.getNode("/" + BaseVersionManager.TMP_REFERENCED_NODES)
                : versionSession.getRootNode().addNode(BaseVersionManager.TMP_REFERENCED_NODES, NodeTypes.System.NAME);
        // directly under the temporary node, not in sub-folders as Magnolia's CopyUtil does: at startup Magnolia removes the
        // unreferenced children of that node, and a referenced copy below a folder makes that clean-up, and the start, fail
        try {
            versionSession.importXML(tmp.getPath(), new ByteArrayInputStream(out.toByteArray()),
                    ImportUUIDBehavior.IMPORT_UUID_COLLISION_REMOVE_EXISTING);
        } catch (IOException e) {
            throw new RepositoryException("Cannot copy the reference target " + target.getPath() + " to the version store", e);
        }
        Node copy = versionSession.getNodeByIdentifier(identifier);
        NodeUtil.renameNode(copy, identifier);
        for (PropertyIterator it = copy.getProperties(); it.hasNext();) {
            Property property = it.nextProperty();
            if (property.getDefinition().isProtected() || property.getDefinition().isMandatory()) {
                continue;
            }
            try {
                property.remove();
            } catch (ConstraintViolationException e) {
                log.debug("Property {} cannot be removed", property.getName());
            }
        }
        return true;
    }
}
