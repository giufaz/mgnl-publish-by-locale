package com.giufaz.magnolia.localepublishing.ui.activation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import com.giufaz.magnolia.localepublishing.ui.LocaleStatusColumnDefinition;

/** The status column per language in the content views of a browser sub-app ({@link AppActionsTransformer}). */
class AppColumnTransformerTest {

    private static final String COLUMN = "publishByLocaleStatus";

    private final AppActionsTransformer transformer = new AppActionsTransformer();

    // As a content-types app: views and columns as maps, Magnolia's status column by $type
    private static final String CONTENT_TYPES_APP = """
            name: items
            subApps:
              browser:
                workbench:
                  contentViews:
                    tree:
                      name: tree
                      $type: treeView
                      columns:
                        name: {name: name, $type: componentColumn, expandRatio: 2}
                        jcrPublishingStatus: {name: jcrPublishingStatus, $type: statusColumn}
                        mgnl:lastModified: {name: 'mgnl:lastModified', $type: dateColumn, width: 190}
              detail:
                class: info.magnolia.ui.contentapp.detail.DetailDescriptor
            """;

    // Views and columns as lists; a list view without a status column, a view without columns (thumbnails)
    private static final String HAND_WRITTEN_APP = """
            name: notes
            subApps:
              browser:
                workbench:
                  contentViews:
                    - name: tree
                      $type: treeView
                      columns:
                        - name: jcrName
                          $type: jcrTitleColumn
                        - name: status
                          $type: jcrStatusColumn
                          width: 130
                        - name: date
                          $type: dateColumn
                    - name: list
                      $type: listView
                      columns:
                        - name: jcrName
                        - name: date
                          $type: dateColumn
                    - name: thumbnails
                      $type: thumbnailView
            """;

    @SuppressWarnings("unchecked")
    private static Map<String, Object> yaml(String text) {
        return (Map<String, Object>) new Yaml().load(text);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> view(Map<String, Object> app, String name) {
        Map<String, Object> workbench = (Map<String, Object>) ((Map<String, Object>) ((Map<String, Object>) app.get("subApps"))
                .get("browser")).get("workbench");
        return RawDefinitions.named(workbench.get("contentViews")).stream().filter(view -> view.name().equals(name))
                .findFirst().orElseThrow().value();
    }

    private static List<String> columns(Map<String, Object> app, String view) {
        return RawDefinitions.named(view(app, view).get("columns")).stream().map(RawDefinitions.Named::name).toList();
    }

    private static Map<String, Object> column(Map<String, Object> app, String view, String name) {
        return RawDefinitions.named(view(app, view).get("columns")).stream().filter(column -> column.name().equals(name))
                .findFirst().orElseThrow().value();
    }

    @Test
    void test_transform_statusColumn_isFollowedByOursAndNotChanged() {
        Map<String, Object> source = yaml(CONTENT_TYPES_APP);
        Map<String, Object> app = transformer.transform(source, List.of("pbld:item"));

        assertEquals(List.of("name", "jcrPublishingStatus", COLUMN, "mgnl:lastModified"), columns(app, "tree"));
        assertEquals(Map.of("class", LocaleStatusColumnDefinition.class.getName(), "nodeTypes", List.of("pbld:item")),
                column(app, "tree", COLUMN));
        assertEquals(column(source, "tree", "jcrPublishingStatus"), column(app, "tree", "jcrPublishingStatus"));
        // the shape as written: a map stays a map
        assertTrue(view(app, "tree").get("columns") instanceof Map<?, ?>);
        // the source is not changed
        assertEquals(List.of("name", "jcrPublishingStatus", "mgnl:lastModified"), columns(source, "tree"));
    }

    @Test
    void test_transform_noStatusColumn_columnGoesAtTheEndOfEveryView() {
        Map<String, Object> app = transformer.transform(yaml(HAND_WRITTEN_APP), List.of("lib:note", "lib:memo"));

        // a status column under another name is recognized by its $type
        assertEquals(List.of("jcrName", "status", COLUMN, "date"), columns(app, "tree"));
        assertEquals(List.of("jcrName", "date", COLUMN), columns(app, "list"));
        assertEquals(List.of("lib:note", "lib:memo"), column(app, "list", COLUMN).get("nodeTypes"));
        // a list stays a list, the item has its name
        assertTrue(view(app, "list").get("columns") instanceof List<?>);
        assertEquals(COLUMN, column(app, "list", COLUMN).get("name"));
        // a view without columns is left alone
        assertNull(view(app, "thumbnails").get("columns"));
        assertEquals(view(yaml(HAND_WRITTEN_APP), "thumbnails"), view(app, "thumbnails"));
    }

    @Test
    void test_transform_statusColumn_isRecognizedByClassOrName() {
        for (String status : List.of("{name: s, class: info.magnolia.ui.contentapp.column.jcr.JcrStatusColumnDefinition}",
                "{name: s, class: info.magnolia.ui.contentapp.configuration.column.StatusColumnDefinition}",
                "{name: activationStatus}", "{name: publicationStatus, class: my.OwnStatusColumnDefinition}")) {
            Map<String, Object> app = transformer.transform(yaml("""
                    subApps:
                      browser:
                        workbench:
                          contentViews:
                            - name: tree
                              columns:
                                - name: a
                                - %s
                                - name: z
                    """.formatted(status)), List.of("x:y"));
            assertEquals(COLUMN, columns(app, "tree").get(2), status);
        }
    }

    @Test
    void test_transform_twice_addsNothingTwice() {
        for (String definition : List.of(CONTENT_TYPES_APP, HAND_WRITTEN_APP)) {
            Map<String, Object> once = transformer.transform(yaml(definition), List.of("pbld:item"));
            Map<String, Object> twice = transformer.transform(once, List.of("other:type"));

            // the column that is there wins
            assertEquals(once, twice);
        }
    }

    @Test
    void test_transform_columnWiredByHand_isKeptWhateverItsName() {
        for (String own : List.of("{name: publishByLocaleStatus, width: 300}",
                "{name: langs, class: com.giufaz.magnolia.localepublishing.ui.LocaleStatusColumnDefinition}",
                "{name: langs, $type: localeStatusColumn}")) {
            Map<String, Object> source = yaml("""
                    subApps:
                      browser:
                        workbench:
                          contentViews:
                            - name: tree
                              columns:
                                - name: jcrPublishingStatus
                                - name: date
                                - %s
                    """.formatted(own));
            Map<String, Object> app = transformer.transform(source, List.of("x:y"));
            assertEquals(columns(source, "tree"), columns(app, "tree"), own);
            assertEquals(view(source, "tree"), view(app, "tree"), own);
        }
    }

    @Test
    void test_transform_nonBrowserSubApp_getsNoColumn() {
        Map<String, Object> app = transformer.transform(yaml(CONTENT_TYPES_APP), List.of("pbld:item"));
        assertFalse(String.valueOf(((Map<?, ?>) app.get("subApps")).get("detail")).contains(COLUMN));
    }
}
