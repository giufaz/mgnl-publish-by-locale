package com.giufaz.magnolia.localepublishing.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.jcr.Item;
import javax.jcr.Node;
import javax.jcr.RepositoryException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.giufaz.magnolia.localepublishing.column.ColumnReader.Reading;
import com.giufaz.magnolia.localepublishing.column.LocaleColumnService;
import com.giufaz.magnolia.localepublishing.model.ActivationStatus;
import com.vaadin.ui.DescriptionGenerator;

import info.magnolia.context.MgnlContext;
import info.magnolia.i18nsystem.SimpleTranslator;
import info.magnolia.objectfactory.ComponentProvider;
import info.magnolia.ui.api.app.SubAppContext;
import info.magnolia.ui.api.app.SubAppDescriptor;
import info.magnolia.ui.contentapp.configuration.BrowserDescriptor;
import info.magnolia.ui.contentapp.configuration.ContentViewDefinition;
import info.magnolia.ui.contentapp.configuration.GridViewDefinition;
import info.magnolia.ui.contentapp.configuration.column.AbstractSafeHtmlColumnDefinition;
import info.magnolia.ui.contentapp.configuration.column.ColumnType;
import jakarta.inject.Inject;

/**
 * Browser column "Language status": one mark per locale of the site with its exact status, and a tooltip; empty where
 * publication by locale does not apply. Also {@code $type: localeStatusColumn}.
 */
@ColumnType(LocaleStatusColumnDefinition.TYPE)
public class LocaleStatusColumnDefinition extends AbstractSafeHtmlColumnDefinition<Item> {

    public static final String TYPE = "localeStatusColumn";
    public static final String NAME = "publishByLocaleStatus";

    private static final Logger log = LoggerFactory.getLogger(LocaleStatusColumnDefinition.class);

    private List<String> nodeTypes = new ArrayList<>();

    @SuppressWarnings({ "unchecked", "rawtypes" })
    public LocaleStatusColumnDefinition() {
        setName(NAME);
        setLabel("publish-by-locale.column.label");
        setValueProvider((Class) Marks.class);
        setDescriptionGenerator(Tooltip.class);
        // four two-letter codes on one line, eight on two; the editor can drag it wider or narrower
        setWidth(160);
        // not a property of the node: nothing to sort by
        setSortable(false);
    }

    /** The node types that are publication nodes in the app: the other nodes get an empty cell. Empty = any type. */
    public List<String> getNodeTypes() {
        return nodeTypes;
    }

    public void setNodeTypes(List<String> nodeTypes) {
        this.nodeTypes = nodeTypes == null ? new ArrayList<>() : nodeTypes;
    }

    // A failing row is an empty cell: the browser must not break on it
    private static Optional<Reading> read(LocaleColumnService service, Item item, List<String> nodeTypes) {
        if (item == null || !item.isNode()) {
            return Optional.empty();
        }
        try {
            return service.read((Node) item, nodeTypes);
        } catch (RepositoryException | RuntimeException e) {
            log.debug("Cannot read the states of the languages of {}: empty cell", item, e);
            return Optional.empty();
        }
    }

    /** The cell: the marks as HTML. Every text in it is a locale code of the site, escaped. */
    public static class Marks extends AbstractValueProvider<Item> {

        private final LocaleStatusColumnDefinition definition;
        private final LocaleColumnService service;

        @Inject
        public Marks(LocaleStatusColumnDefinition definition, LocaleColumnService service) {
            this.definition = definition;
            this.service = service;
        }

        @Override
        public String apply(Item item) {
            return read(service, item, definition.getNodeTypes()).map(reading -> LocaleMarks.html(reading.states())).orElse(null);
        }
    }

    /** The tooltip of the cell: every language with its name and state, also those the width of the column cuts. */
    public static class Tooltip implements DescriptionGenerator<Item> {

        private final LocaleColumnService service;
        private final SimpleTranslator i18n;
        private final List<String> nodeTypes;

        @Inject
        public Tooltip(LocaleColumnService service, SimpleTranslator i18n, ComponentProvider componentProvider) {
            this.service = service;
            this.i18n = i18n;
            this.nodeTypes = nodeTypesOfTheColumn(componentProvider);
        }

        @Override
        public String apply(Item item) {
            return read(service, item, nodeTypes).map(reading -> {
                DialogTexts texts = new DialogTexts(i18n, MgnlContext.getLocale());
                Map<String, ActivationStatus> states = reading.states();
                return LocaleMarks.tooltip(states, texts::language, texts::state);
            }).orElse(null);
        }

        // Magnolia gives a tooltip no column definition: the node types are read from the column of this sub-app
        private static List<String> nodeTypesOfTheColumn(ComponentProvider componentProvider) {
            try {
                SubAppDescriptor subApp = componentProvider.getComponent(SubAppContext.class).getSubAppDescriptor();
                if (subApp instanceof BrowserDescriptor<?, ?> browser && browser.getWorkbench() != null) {
                    for (ContentViewDefinition<?> view : browser.getWorkbench().getContentViews()) {
                        if (view instanceof GridViewDefinition<?> grid) {
                            for (Object column : grid.getColumns()) {
                                if (column instanceof LocaleStatusColumnDefinition ours) {
                                    return ours.getNodeTypes();
                                }
                            }
                        }
                    }
                }
            } catch (RuntimeException e) {
                log.debug("No browser sub-app around the column: tooltip for any node type", e);
            }
            return List.of();
        }
    }
}
