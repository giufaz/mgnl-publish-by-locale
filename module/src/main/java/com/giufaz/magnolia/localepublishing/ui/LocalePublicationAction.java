package com.giufaz.magnolia.localepublishing.ui;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.jcr.Node;
import javax.jcr.RepositoryException;

import com.giufaz.magnolia.localepublishing.publication.NodePublisherByLocale;
import com.giufaz.magnolia.localepublishing.publication.PublicationResult;
import com.giufaz.magnolia.localepublishing.PublishByLocaleException;
import com.giufaz.magnolia.localepublishing.workflow.PublicationMode;
import com.giufaz.magnolia.localepublishing.workflow.PublicationModes;
import com.vaadin.ui.Notification;

import info.magnolia.context.MgnlContext;
import info.magnolia.i18nsystem.SimpleTranslator;
import info.magnolia.objectfactory.ComponentProvider;
import info.magnolia.ui.CloseHandler;
import info.magnolia.ui.ValueContext;
import info.magnolia.ui.api.action.AbstractAction;
import info.magnolia.ui.api.action.ActionExecutionException;
import info.magnolia.ui.editor.EditorView;
import info.magnolia.ui.observation.DatasourceObservation;
import jakarta.inject.Inject;

/**
 * Publishes or unpublishes the checked locales of the selected node, at once or as a request for approval, as the app's own
 * Publish does; a refusal is shown and the dialog stays open.
 */
public class LocalePublicationAction extends AbstractAction<LocalePublicationActionDefinition> {

    static final String FIELD = "locales";
    static final String COMMENT_FIELD = "comment";

    private final ValueContext<Node> valueContext;
    private final EditorView<Node> form;
    private final CloseHandler closeHandler;
    private final NodePublisherByLocale publisher;
    private final SimpleTranslator i18n;
    private final DatasourceObservation.Manual<Node> datasourceObservation;
    private final AppPublicationMode mode;

    @Inject
    public LocalePublicationAction(LocalePublicationActionDefinition definition, ValueContext<Node> valueContext, EditorView<Node> form,
            CloseHandler closeHandler, NodePublisherByLocale publisher, SimpleTranslator i18n, DatasourceObservation.Manual<Node> datasourceObservation,
            PublicationModes modes, ComponentProvider componentProvider) {
        super(definition);
        this.valueContext = valueContext;
        this.form = form;
        this.closeHandler = closeHandler;
        this.publisher = publisher;
        this.i18n = i18n;
        this.datasourceObservation = datasourceObservation;
        this.mode = new AppPublicationMode(modes, componentProvider);
    }

    @Override
    public void execute() throws ActionExecutionException {
        Node node = valueContext.getSingle().orElseThrow(() -> new ActionExecutionException("No item selected"));
        Set<String> codes = form.<Set<String>>getPropertyValue(FIELD).orElse(Set.of());
        // the field holds the site's codes (de_CH, or de-CH): both read back as the same locale
        List<Locale> locales = codes.stream().map(code -> Locale.forLanguageTag(code.replace('_', '-'))).toList();
        DialogTexts texts = new DialogTexts(i18n, MgnlContext.getLocale());
        boolean publish = getDefinition().getOperation() == Operation.publish;
        if (locales.isEmpty()) {
            Notification.show(texts.t(publish ? "pickToPublish" : "pickToUnpublish"), Notification.Type.WARNING_MESSAGE);
            return;
        }
        PublicationResult result;
        try {
            String workspace = node.getSession().getWorkspace().getName();
            if (mode.current() == PublicationMode.WORKFLOW) {
                String comment = form.<String>getPropertyValue(COMMENT_FIELD).orElse(null);
                result = publish ? publisher.requestPublication(workspace, node.getPath(), locales, comment)
                        : publisher.requestUnpublication(workspace, node.getPath(), locales, comment);
            } else {
                result = publish ? publisher.publish(workspace, node.getPath(), locales, null)
                        : publisher.unpublish(workspace, node.getPath(), locales, null);
            }
        } catch (PublishByLocaleException e) {
            Notification.show(texts.t(publish ? "refusedPublish" : "refusedUnpublish"), e.getMessage(), Notification.Type.ERROR_MESSAGE);
            return;
        } catch (RepositoryException | RuntimeException e) {
            throw new ActionExecutionException("Publication by locale of " + node + " failed: " + e.getMessage(), e);
        }
        closeHandler.close();
        datasourceObservation.trigger(node);
        Notification.show(done(texts, result, publish), Notification.Type.TRAY_NOTIFICATION);
    }

    private static String done(DialogTexts texts, PublicationResult result, boolean publish) {
        return switch (result.outcome()) {
            case REQUESTED -> texts.t(publish ? "done.requestedPublish" : "done.requestedUnpublish", texts.languages(result.picked()));
            case PUBLISHED -> result.notPublished().isEmpty() ? texts.t("done.published", texts.languages(result.picked()))
                    : texts.t("done.publishedSomeNot", texts.languages(result.picked()), texts.languages(result.notPublished()));
            case HIDDEN -> texts.t("done.unpublished", texts.languages(result.notPublished()));
            case UNPUBLISHED -> texts.t("done.fullUnpublish");
            case NOTHING_TO_DO -> texts.t("done.nothingToDo");
        };
    }
}
