package com.giufaz.magnolia.localepublishing.ui;

import javax.jcr.Node;
import javax.jcr.RepositoryException;

import com.giufaz.magnolia.localepublishing.publication.NodePublisherByLocale;
import com.giufaz.magnolia.localepublishing.workflow.PublicationMode;
import com.giufaz.magnolia.localepublishing.workflow.PublicationModes;
import com.vaadin.ui.Component;
import com.vaadin.ui.TextArea;

import info.magnolia.objectfactory.ComponentProvider;
import info.magnolia.ui.ValueContext;
import info.magnolia.ui.field.factory.AbstractFieldFactory;
import jakarta.inject.Inject;

/**
 * See {@link RequestCommentFieldDefinition}. Hidden where the app publishes at once, and while a request waits on the node.
 */
public class RequestCommentFieldFactory extends AbstractFieldFactory<String, RequestCommentFieldDefinition> {

    static final String STYLE = "pbl-comment";

    private final ValueContext<Node> valueContext;
    private final NodePublisherByLocale publisher;
    private final AppPublicationMode mode;

    @Inject
    public RequestCommentFieldFactory(RequestCommentFieldDefinition definition, ComponentProvider componentProvider,
            ValueContext<Node> valueContext, NodePublisherByLocale publisher, PublicationModes modes) {
        super(definition, componentProvider);
        this.valueContext = valueContext;
        this.publisher = publisher;
        this.mode = new AppPublicationMode(modes, componentProvider);
    }

    @Override
    protected Component createFieldComponent() {
        TextArea comment = new TextArea();
        comment.setRows(2);
        comment.setWidth(100, com.vaadin.server.Sizeable.Unit.PERCENTAGE);
        comment.addStyleName(STYLE);
        comment.setVisible(shown());
        return comment;
    }

    private boolean shown() {
        if (mode.current() != PublicationMode.WORKFLOW) {
            return false;
        }
        Node node = valueContext.getSingle().orElse(null);
        try {
            return node != null && publisher.waitingRequest(node.getSession().getWorkspace().getName(), node.getPath()).isEmpty();
        } catch (RepositoryException | RuntimeException e) {
            return true;
        }
    }
}
