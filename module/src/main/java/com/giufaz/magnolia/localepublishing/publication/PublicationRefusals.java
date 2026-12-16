package com.giufaz.magnolia.localepublishing.publication;

import java.util.Optional;
import java.util.Set;

import javax.jcr.Node;
import javax.jcr.RepositoryException;

import com.giufaz.magnolia.localepublishing.publication.NodeInspector.BaseKind;
import com.giufaz.magnolia.localepublishing.publication.NodeInspector.Inspection;
import com.giufaz.magnolia.localepublishing.publication.NodeInspector.PublishedBase;

import info.magnolia.jcr.util.NodeTypes;
import info.magnolia.jcr.util.NodeUtil;
import jakarta.inject.Singleton;

/** Why a publication or unpublication by locale is refused, if it is: for the engine (which throws) and the dialogs. */
@Singleton
public class PublicationRefusals {

    public Optional<String> ofNode(Inspection inspection, boolean publishing) throws RepositoryException {
        Node node = inspection.node();
        if (!NodeUtil.isNodeType(node, NodeTypes.Activatable.NAME) || !NodeUtil.isNodeType(node, NodeTypes.Versionable.NAME)) {
            return Optional.of(node.getPath() + " is not a page or a content item that is published on its own.");
        }
        if (NodeUtil.hasMixin(node, NodeTypes.Deleted.NAME)) {
            return Optional.of("This item is marked for deletion: use Publish deletion.");
        }
        if (inspection.suffixes().siteLocales().size() < 2) {
            return Optional.of("The site of this item has only one language.");
        }
        if (publishing && node.getDepth() > 1 && !NodeTypes.Activatable.isActivated(node.getParent())) {
            return Optional.of("The parent " + node.getParent().getPath() + " is not published yet: publish it first.");
        }
        return Optional.empty();
    }

    /** @param picked locale codes of the site */
    public Optional<String> ofPublication(Inspection inspection, Set<String> picked) {
        PublishedBase base = inspection.base();
        String defaultLocale = inspection.suffixes().defaultLocale();
        if (picked.isEmpty()) {
            return Optional.of("Pick at least one language.");
        }
        if (base.kind() == BaseKind.UNKNOWN) {
            return Optional.of(base.problem());
        }
        if (base.kind() == BaseKind.NONE && !picked.contains(defaultLocale)) {
            return Optional.of("First publication: the default language (" + defaultLocale + ") must be published too.");
        }
        if (base.moved() && !picked.contains(defaultLocale)) {
            return Optional.of("This item was moved or renamed since it was published: the default language (" + defaultLocale
                    + ") must be published too.");
        }
        return Optional.empty();
    }

    /** Picking the default locale unpublishes the whole node (Magnolia's Unpublish): nothing to refuse here then. */
    public Optional<String> ofUnpublication(Inspection inspection, Set<String> picked) {
        PublishedBase base = inspection.base();
        if (picked.isEmpty()) {
            return Optional.of("Pick at least one language.");
        }
        if (picked.contains(inspection.suffixes().defaultLocale())) {
            return Optional.empty();
        }
        if (base.kind() == BaseKind.NONE) {
            return Optional.of("This item is not published: there is nothing to unpublish.");
        }
        if (base.kind() == BaseKind.UNKNOWN) {
            return Optional.of(base.problem());
        }
        if (base.moved()) {
            return Optional.of("This item was moved or renamed since it was published. Publish it first (with the default language),"
                    + " then unpublish languages.");
        }
        return Optional.empty();
    }
}
