package com.giufaz.magnolia.localepublishing.ui;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import javax.jcr.Node;
import javax.jcr.RepositoryException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.giufaz.magnolia.localepublishing.publication.NodePublisherByLocale;
import com.giufaz.magnolia.localepublishing.publication.NodeStatusService;
import com.giufaz.magnolia.localepublishing.workflow.ApprovalWorkflow;
import com.giufaz.magnolia.localepublishing.publication.NodeStatusService.NodeStatus;
import com.giufaz.magnolia.localepublishing.model.ActivationStatus;
import com.vaadin.ui.Component;

import info.magnolia.context.MgnlContext;
import info.magnolia.i18nsystem.SimpleTranslator;
import info.magnolia.objectfactory.ComponentProvider;
import info.magnolia.ui.ValueContext;
import info.magnolia.ui.field.factory.AbstractFieldFactory;
import jakarta.inject.Inject;

/**
 * Builds the locale list of the two dialogs from the node's exact status: the default locked when required, the locales
 * already not published locked when unpublishing, and the messages that go with them.
 */
public class LocaleSelectionFieldFactory extends AbstractFieldFactory<Set<String>, LocaleSelectionFieldDefinition> {

    private static final Logger log = LoggerFactory.getLogger(LocaleSelectionFieldFactory.class);

    private final ValueContext<Node> valueContext;
    private final NodeStatusService statusService;
    private final SimpleTranslator i18n;
    private final NodePublisherByLocale publisher;

    @Inject
    public LocaleSelectionFieldFactory(LocaleSelectionFieldDefinition definition, ComponentProvider componentProvider,
            ValueContext<Node> valueContext, NodeStatusService statusService, SimpleTranslator i18n, NodePublisherByLocale publisher) {
        super(definition, componentProvider);
        this.publisher = publisher;
        this.valueContext = valueContext;
        this.statusService = statusService;
        this.i18n = i18n;
    }

    @Override
    protected Component createFieldComponent() {
        DialogTexts texts = new DialogTexts(i18n, MgnlContext.getLocale());
        Node node = valueContext.getSingle().orElse(null);
        Operation operation = getDefinition().getOperation();
        if (node == null) {
            return new LocaleSelectionField(List.of(), Map.of(), Set.of(), null, false);
        }
        try {
            String workspace = node.getSession().getWorkspace().getName();
            // while a request waits on the node nothing can be asked; said here, and again by the engine at confirm
            Optional<ApprovalWorkflow.Waiting> waiting = publisher.waitingRequest(workspace, node.getPath());
            if (waiting.isPresent()) {
                return new LocaleSelectionField(List.of(), Map.of(), Set.of(), texts.waiting(waiting.get()), true);
            }
            NodeStatus status = statusService.status(node);
            if (operation == Operation.unpublish && status.moved()) {
                // the engine refuses it: said here, and the commit button is disabled (NotMovedRule)
                return new LocaleSelectionField(List.of(), Map.of(), Set.of(), texts.unpublishMoved(), false);
            }
            Set<String> locked = new LinkedHashSet<>();
            if (operation == Operation.publish) {
                if (status.defaultRequired()) {
                    locked.add(status.defaultLocale());
                }
            } else {
                status.statuses().forEach((code, activationStatus) -> {
                    if (activationStatus == ActivationStatus.NOT_PUBLISHED && !code.equals(status.defaultLocale())
                            && status.notPublished().contains(code)) {
                        locked.add(code);
                    }
                });
            }
            List<String> codes = new ArrayList<>(status.statuses().keySet());
            boolean warn = operation == Operation.unpublish;
            return new LocaleSelectionField(codes, texts.captions(status, operation, locked), locked,
                    warn ? texts.unpublishWarning() : null, warn);
        } catch (RepositoryException | RuntimeException e) {
            log.warn("Cannot read the languages of {}", node, e);
            return new LocaleSelectionField(List.of(), Map.of(), Set.of(), texts.unavailable(), false);
        }
    }
}
