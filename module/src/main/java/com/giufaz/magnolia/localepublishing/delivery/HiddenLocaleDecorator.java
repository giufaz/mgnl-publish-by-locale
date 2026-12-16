package com.giufaz.magnolia.localepublishing.delivery;

import java.util.ArrayList;
import java.util.List;

import javax.jcr.Node;
import javax.jcr.RepositoryException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.giufaz.magnolia.localepublishing.ModuleProperties;
import com.giufaz.magnolia.localepublishing.jcr.PublicationStampReader;

import info.magnolia.jcr.decoration.AbstractContentDecorator;
import info.magnolia.jcr.decoration.ContentDecoratorNodeWrapper;
import info.magnolia.jcr.util.NodeUtil;

/** For a response in one locale: tells the nodes whose valid stamp hides that locale, and leaves them out of lists and children. */
final class HiddenLocaleDecorator extends AbstractContentDecorator {

    private static final Logger log = LoggerFactory.getLogger(HiddenLocaleDecorator.class);

    private final String locale;
    private final PublicationStampReader stampReader;

    /** @param locale the requested locale as the site writes it, the form of the stamps */
    HiddenLocaleDecorator(String locale, PublicationStampReader stampReader) {
        this.locale = locale;
        this.stampReader = stampReader;
    }

    /** Whether the node is hidden in the requested locale; read on the plain node, under Magnolia's wrappers. */
    boolean isHidden(Node node) throws RepositoryException {
        Node raw = NodeUtil.unwrap(node);
        return raw.hasProperty(ModuleProperties.STATE) && stampReader.notPublishedOn(raw).contains(locale);
    }

    /** The nodes of a list that may be shown, wrapped, in their order. */
    List<Node> keep(List<Node> nodes) throws RepositoryException {
        List<Node> kept = new ArrayList<>();
        for (Node node : nodes) {
            if (!isHidden(node)) {
                kept.add(wrapNode(node));
            }
        }
        return kept;
    }

    @Override
    public boolean isMultipleWrapEnabled() {
        return false;
    }

    @Override
    public Node wrapNode(Node node) {
        return isDecorating(node) ? node : new ContentDecoratorNodeWrapper<>(node, this);
    }

    // called while Magnolia writes the response, after the filter: fails open like the filter (the child is shown)
    @Override
    public boolean evaluateNode(Node node) {
        try {
            return !isHidden(node);
        } catch (RepositoryException | RuntimeException e) {
            log.error("Cannot tell which locales are not published for {}: serving it as Magnolia does", NodeUtil.getPathIfPossible(node), e);
            return true;
        }
    }
}
