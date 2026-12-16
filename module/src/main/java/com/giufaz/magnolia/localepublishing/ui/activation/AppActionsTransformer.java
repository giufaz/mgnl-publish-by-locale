package com.giufaz.magnolia.localepublishing.ui.activation;

import static com.giufaz.magnolia.localepublishing.ui.activation.RawDefinitions.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.giufaz.magnolia.localepublishing.ui.LocaleStatusColumnDefinition;
import com.giufaz.magnolia.localepublishing.ui.PublishByLocaleActionDefinition;
import com.giufaz.magnolia.localepublishing.ui.SiteLanguagesRuleDefinition;
import com.giufaz.magnolia.localepublishing.ui.UnpublishByLocaleActionDefinition;

/**
 * Adds the two actions, their buttons (after Magnolia's publish buttons) and the column (after Magnolia's status column)
 * to a copy of an app's raw definition; nothing is added twice.
 */
public class AppActionsTransformer {

    public static final String PUBLISH_ACTION = "publishByLocale";
    public static final String UNPUBLISH_ACTION = "unpublishByLocale";
    /** The group the buttons get in an app without Magnolia's publish / unpublish buttons. */
    public static final String OWN_GROUP = "publishByLocaleActions";

    public static final String STATUS_COLUMN = LocaleStatusColumnDefinition.NAME;

    private static final String IS_DELETED_RULE_TYPE = "jcrIsDeletedRule";
    private static final String IS_DELETED_RULE_CLASS = ".JcrIsDeletedRuleDefinition";

    // Magnolia's publish / unpublish actions: by the command they run, or by the names Magnolia's apps give them
    private static final Set<String> PUBLICATION_COMMANDS = Set.of("publish", "unpublish", "activate", "deactivate");
    private static final Set<String> PUBLICATION_NAMES = Set.of("publish", "unpublish", "publishRecursive", "activate",
            "deactivate", "activateRecursive");
    // Magnolia's status column: by its $type, by its class, or by the names Magnolia's apps give it
    private static final Set<String> MAGNOLIA_STATUS_COLUMN_TYPES = Set.of("statusColumn", "jcrStatusColumn");
    private static final Set<String> MAGNOLIA_STATUS_COLUMN_CLASSES = Set.of(
            "info.magnolia.ui.contentapp.configuration.column.StatusColumnDefinition",
            "info.magnolia.ui.contentapp.column.jcr.JcrStatusColumnDefinition");
    private static final Set<String> MAGNOLIA_STATUS_COLUMN_NAMES = Set.of("jcrPublishingStatus", "publicationStatus", "activationStatus");

    public Map<String, Object> transform(Map<String, Object> rawApp, List<String> nodeTypes) {
        Map<String, Object> app = deepCopy(rawApp);
        for (Named subApp : named(app.get("subApps"))) {
            if (isBrowserSubApp(subApp.value())) {
                decorateBrowser(subApp.value(), nodeTypes);
            }
        }
        return app;
    }

    private boolean isBrowserSubApp(Map<String, Object> subApp) {
        return subApp != null && (subApp.get("workbench") instanceof Map<?, ?>
                || String.valueOf(subApp.get("class")).endsWith(".BrowserDescriptor"));
    }

    private void decorateBrowser(Map<String, Object> browser, List<String> nodeTypes) {
        String publish = ensureAction(browser, PUBLISH_ACTION, PublishByLocaleActionDefinition.class,
                PublishByLocaleActionDefinition.TYPE, nodeTypes, "isPublishable", "jcrPublishableRule");
        String unpublish = ensureAction(browser, UNPUBLISH_ACTION, UnpublishByLocaleActionDefinition.class,
                UnpublishByLocaleActionDefinition.TYPE, nodeTypes, "isPublished", "jcrPublishedRule");
        Map<String, Object> actionbar = mapAt(browser, "actionbar");
        if (actionbar != null) {
            placeButtons(browser, actionbar, publish, unpublish, nodeTypes);
        }
        Map<String, Object> workbench = mapAt(browser, "workbench");
        if (workbench != null) {
            for (Named view : named(workbench.get("contentViews"))) {
                if (view.value() != null) {
                    ensureColumn(view.value(), nodeTypes);
                }
            }
        }
    }

    // --- The status column per language ---

    // Only in a view that has columns: a view of another kind (thumbnails) has no such property
    private void ensureColumn(Map<String, Object> view, List<String> nodeTypes) {
        List<Named> columns = named(view.get("columns"));
        if (columns.isEmpty() || columns.stream().anyMatch(this::isOurColumn)) {
            return;
        }
        String after = columns.stream().filter(this::isMagnoliasStatusColumn).map(Named::name).findFirst().orElse(null);
        Map<String, Object> column = new LinkedHashMap<>();
        // By class, not by $type: as the actions
        column.put("class", LocaleStatusColumnDefinition.class.getName());
        column.put("nodeTypes", new ArrayList<>(nodeTypes));
        addNamed(view, "columns", STATUS_COLUMN, column, after);
    }

    private boolean isOurColumn(Named column) {
        return column.name().equals(STATUS_COLUMN) || column.value() != null
                && (LocaleStatusColumnDefinition.class.getName().equals(column.value().get("class"))
                        || LocaleStatusColumnDefinition.TYPE.equals(column.value().get("$type")));
    }

    private boolean isMagnoliasStatusColumn(Named column) {
        if (column.value() != null && (MAGNOLIA_STATUS_COLUMN_TYPES.contains(String.valueOf(column.value().get("$type")))
                || MAGNOLIA_STATUS_COLUMN_CLASSES.contains(String.valueOf(column.value().get("class"))))) {
            return true;
        }
        return MAGNOLIA_STATUS_COLUMN_NAMES.contains(column.name());
    }

    // --- The action definitions ---

    // The name of the action in the app: the one that is there already (same name, our class or our $type), else added
    // under our name
    private String ensureAction(Map<String, Object> browser, String name, Class<?> definitionClass, String type,
            List<String> nodeTypes, String stateRuleName, String stateRuleType) {
        for (Named action : named(browser.get("actions"))) {
            boolean ours = action.value() != null && (definitionClass.getName().equals(action.value().get("class"))
                    || type.equals(action.value().get("$type")));
            if (ours || action.name().equals(name)) {
                return action.name();
            }
        }
        addNamed(browser, "actions", name, actionDefinition(definitionClass, nodeTypes, stateRuleName, stateRuleType), null);
        return name;
    }

    private Map<String, Object> actionDefinition(Class<?> definitionClass, List<String> nodeTypes, String stateRuleName,
            String stateRuleType) {
        Map<String, Object> notDeleted = new LinkedHashMap<>();
        notDeleted.put("$type", IS_DELETED_RULE_TYPE);
        notDeleted.put("negate", true);
        Map<String, Object> stateRule = new LinkedHashMap<>();
        stateRule.put("$type", stateRuleType);
        Map<String, Object> siteLanguages = new LinkedHashMap<>();
        siteLanguages.put("class", SiteLanguagesRuleDefinition.class.getName());
        Map<String, Object> rules = new LinkedHashMap<>();
        rules.put("notDeleted", notDeleted);
        rules.put(stateRuleName, stateRule);
        rules.put("siteLanguages", siteLanguages);
        Map<String, Object> availability = new LinkedHashMap<>();
        availability.put("writePermissionRequired", true);
        availability.put("nodeTypes", new ArrayList<>(nodeTypes));
        availability.put("rules", rules);
        Map<String, Object> action = new LinkedHashMap<>();
        // By class, not by $type: the aliases need the module's package in magnolia.definitions.classpath when that
        // property is set
        action.put("class", definitionClass.getName());
        action.put("availability", availability);
        return action;
    }

    // --- The buttons ---

    private void placeButtons(Map<String, Object> browser, Map<String, Object> actionbar, String publish, String unpublish,
            List<String> nodeTypes) {
        List<Map<String, Object>> sections = named(actionbar.get("sections")).stream()
                .map(Named::value)
                .filter(section -> section != null && !isDeletedSection(section))
                .toList();
        Set<String> publicationActions = publicationActions(browser);
        // Buttons that are there already (wired by hand, or by an earlier decoration) count as placed
        boolean nextToMagnolias = sections.stream().anyMatch(section -> hasButton(section, publish) || hasButton(section, unpublish));
        for (Map<String, Object> section : sections) {
            // A section made for other node types only (a folder section) gets no buttons
            List<String> sectionTypes = sectionNodeTypes(section);
            if (sectionTypes.isEmpty() || sectionTypes.stream().anyMatch(nodeTypes::contains)) {
                nextToMagnolias |= placeNextToPublicationButtons(section, publicationActions, publish, unpublish);
            }
        }
        if (!nextToMagnolias) {
            sectionsFor(sections, nodeTypes).forEach(section -> placeInOwnGroup(section, publish, unpublish));
        }
    }

    // After the last of Magnolia's publish / unpublish buttons, in the first group of the section that has one
    private boolean placeNextToPublicationButtons(Map<String, Object> section, Set<String> publicationActions,
            String publish, String unpublish) {
        for (Named group : named(section.get("groups"))) {
            if (group.value() == null) {
                continue;
            }
            String last = null;
            for (Named item : named(group.value().get("items"))) {
                if (publicationActions.contains(item.name())) {
                    last = item.name();
                }
            }
            if (last != null) {
                addButtons(section, group.value(), publish, unpublish, last);
                return true;
            }
        }
        return false;
    }

    private void placeInOwnGroup(Map<String, Object> section, String publish, String unpublish) {
        if (hasButton(section, publish) && hasButton(section, unpublish)) {
            return;
        }
        addNamed(section, "groups", OWN_GROUP, new LinkedHashMap<>(), null);
        named(section.get("groups")).stream()
                .filter(group -> group.name().equals(OWN_GROUP) && group.value() != null)
                .findFirst()
                .ifPresent(group -> addButtons(section, group.value(), publish, unpublish, null));
    }

    // A button the section has already, in any group, is not added again
    private void addButtons(Map<String, Object> section, Map<String, Object> group, String publish, String unpublish,
            String after) {
        if (!hasButton(section, publish)) {
            addNamed(group, "items", publish, new LinkedHashMap<>(), after);
            after = publish;
        } else if (hasNamed(group.get("items"), publish)) {
            after = publish;
        }
        if (!hasButton(section, unpublish)) {
            addNamed(group, "items", unpublish, new LinkedHashMap<>(), after);
        }
    }

    private boolean hasButton(Map<String, Object> section, String action) {
        return named(section.get("groups")).stream()
                .anyMatch(group -> group.value() != null && hasNamed(group.value().get("items"), action));
    }

    // The names of Magnolia's publish / unpublish actions in this browser; not the ones for deleted nodes ("Publish
    // deletion")
    private Set<String> publicationActions(Map<String, Object> browser) {
        Set<String> names = new LinkedHashSet<>(PUBLICATION_NAMES);
        for (Named action : named(browser.get("actions"))) {
            if (action.value() != null && PUBLICATION_COMMANDS.contains(String.valueOf(action.value().get("command")))
                    && !hasIsDeletedRule(action.value())) {
                names.add(action.name());
            }
        }
        return names;
    }

    // The sections of the configured node types, or else the sections for any node type
    private List<Map<String, Object>> sectionsFor(List<Map<String, Object>> sections, List<String> nodeTypes) {
        List<Map<String, Object>> ofNodeTypes = sections.stream()
                .filter(section -> sectionNodeTypes(section).stream().anyMatch(nodeTypes::contains))
                .toList();
        return !ofNodeTypes.isEmpty() ? ofNodeTypes
                : sections.stream().filter(section -> sectionNodeTypes(section).isEmpty()).toList();
    }

    private List<String> sectionNodeTypes(Map<String, Object> section) {
        Map<String, Object> availability = mapAt(section, "availability");
        return availability == null ? List.of() : strings(availability.get("nodeTypes"));
    }

    // A section for deleted items
    private boolean isDeletedSection(Map<String, Object> section) {
        return hasIsDeletedRule(section);
    }

    // jcrIsDeletedRule, not negated, in the availability of a section or an action
    private boolean hasIsDeletedRule(Map<String, Object> sectionOrAction) {
        Map<String, Object> availability = mapAt(sectionOrAction, "availability");
        if (availability == null) {
            return false;
        }
        return named(availability.get("rules")).stream()
                .map(Named::value)
                .anyMatch(rule -> rule != null
                        && (IS_DELETED_RULE_TYPE.equals(rule.get("$type"))
                                || String.valueOf(rule.get("class")).endsWith(IS_DELETED_RULE_CLASS))
                        && !isTrue(rule.get("negate")));
    }
}
