package com.giufaz.magnolia.localepublishing.ui.activation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import com.giufaz.magnolia.localepublishing.ui.PublishByLocaleActionDefinition;
import com.giufaz.magnolia.localepublishing.ui.SiteLanguagesRuleDefinition;
import com.giufaz.magnolia.localepublishing.ui.UnpublishByLocaleActionDefinition;

class AppActionsTransformerTest {

    private final AppActionsTransformer transformer = new AppActionsTransformer();

    // As a content-types app: actions as a map, rules as lists, sections as a map, groups as a list or a map, node
    // types as a map
    private static final String CONTENT_TYPES_APP = """
            name: items
            subApps:
              browser:
                class: info.magnolia.ui.contentapp.configuration.BrowserDescriptor
                actions:
                  addItem: {$type: openDetailSubappAction}
                  activate:
                    $type: jcrCommandAction
                    catalog: versioned
                    command: publish
                    availability:
                      rules:
                        - name: notDeleted
                          $type: jcrIsDeletedRule
                          negate: true
                  activateRecursive: {$type: jcrCommandAction, command: publish, params: {recursive: true}}
                  deactivate: {$type: jcrCommandAction, command: unpublish}
                  activateDeleted:
                    $type: jcrCommandAction
                    command: publish
                    availability:
                      rules:
                        - name: isDeleted
                          $type: jcrIsDeletedRule
                  export: {$type: exportAction}
                actionbar:
                  defaultAction: editItem
                  sections:
                    deletedItem:
                      groups:
                        - name: activationActions
                          items:
                            - name: deletePermanently
                            - name: deactivate
                      availability:
                        nodeTypes: {pbld-item: 'pbld:item'}
                        rules:
                          - name: isDeleted
                            $type: jcrIsDeletedRule
                    item:
                      groups:
                        - name: addActions
                          items:
                            - name: addItem
                        - name: activationActions
                          items:
                            - name: activate
                            - name: activateRecursive
                            - name: deactivate
                        - name: importExportActions
                          items:
                            - name: export
                      availability:
                        nodeTypes: {pbld-item: 'pbld:item'}
                    folder:
                      groups:
                        addActions:
                          items:
                            - name: addItem
                        activationActions:
                          items:
                            activate: {}
                            activateRecursive: {}
                            deactivate: {}
                        importExportActions:
                          items:
                            - name: export
                      availability:
                        nodeTypes: {mgnl-folder: 'mgnl:folder'}
                    root:
                      availability: {root: true}
                      groups:
                        - name: addActions
                          items:
                            - name: addItem
                workbench:
                  contentViews:
                    - name: tree
                      $type: treeView
              detail:
                class: info.magnolia.ui.contentapp.detail.DetailDescriptor
                form: {properties: {title: {$type: textField}}}
                actions:
                  commit: {$type: commitAction}
            """;

    // As the Pages app: everything named is a list, an anchor shared by two actions, a detail sub-app with an action
    // bar and publish actions of its own
    private static final String PAGES_APP = """
            name: pages-app
            subApps:
              browser:
                actions:
                  add:
                    $type: openDialogAction
                    availability: &notDeleted
                      writePermissionRequired: true
                      rules:
                        notDeleted: {$type: jcrIsDeletedRule, negate: true}
                  edit:
                    $type: openDetailSubappAction
                    availability: *notDeleted
                  publish: &publish
                    $type: jcrCommandAction
                    command: publish
                    catalog: versioned
                  publishRecursive: {$type: jcrCommandAction, command: publish}
                  unpublish: &unpublish {$type: jcrCommandAction, command: unpublish}
                  publishDeletion:
                    $type: jcrCommandAction
                    command: publish
                    availability:
                      rules:
                        isDeleted: {$type: jcrIsDeletedRule}
                  export: {$type: exportAction}
                actionbar:
                  sections:
                    - name: crud
                      availability:
                        root: true
                        rules:
                          notDeleted: {$type: jcrIsDeletedRule, negate: true}
                      groups:
                        - name: edit
                          items:
                            - name: edit
                        - name: publish
                          items:
                            - name: publish
                            - name: publishRecursive
                            - name: unpublish
                        - name: exportimport
                          items:
                            - name: export
                    - name: pageDelete
                      availability:
                        rules:
                          isDeleted: {$type: jcrIsDeletedRule}
                      groups:
                        - name: publish
                          items:
                            - name: publishDeletion
                            - name: publishRecursive
                            - name: unpublish
                workbench:
                  contentViews:
                    - name: tree
              detail:
                class: info.magnolia.pages.app.detail.PageDetailDescriptor
                actions:
                  activate: *publish
                  deactivate: *unpublish
                actionbar:
                  sections:
                    pageActions:
                      groups:
                        pageActivationActions:
                          items:
                            - name: activate
                            - name: deactivate
            """;

    // A hand-written app without publication: sections per node type and one for any type
    private static final String APP_WITHOUT_PUBLICATION = """
            name: notes
            subApps:
              - name: browser
                actions:
                  - name: addNote
                    $type: addNodeAction
                  - name: delete
                    $type: deleteNodesConfirmationAction
                actionbar:
                  sections:
                    - name: deleted
                      availability:
                        nodeTypes: [lib:note]
                        rules:
                          - name: isDeleted
                            class: info.magnolia.ui.availability.rule.JcrIsDeletedRuleDefinition
                      groups:
                        - name: main
                          items:
                            - name: delete
                    - name: note
                      availability:
                        nodeTypes: [lib:note]
                      groups:
                        - name: main
                          items:
                            - name: delete
                    - name: folder
                      availability:
                        nodeTypes: [mgnl:folder]
                      groups:
                        - name: main
                          items:
                            - name: addNote
                    - name: other
                      groups:
                        - name: main
                          items:
                            - name: addNote
                workbench:
                  contentViews:
                    - name: list
            """;

    @SuppressWarnings("unchecked")
    private static Map<String, Object> yaml(String text) {
        return (Map<String, Object>) new Yaml().load(text);
    }

    // a/b/c: map keys, or the "name" of an item of a list
    @SuppressWarnings("unchecked")
    private static Object at(Object node, String path) {
        for (String step : path.split("/")) {
            if (node instanceof Map<?, ?> map) {
                node = map.get(step);
            } else if (node instanceof List<?> list) {
                node = list.stream().filter(item -> item instanceof Map<?, ?> map && step.equals(map.get("name")))
                        .findFirst().orElse(null);
            } else {
                return null;
            }
        }
        return node;
    }

    private static List<String> names(Object collection) {
        return RawDefinitions.named(collection).stream().map(RawDefinitions.Named::name).toList();
    }

    private static List<String> buttons(Map<String, Object> app, String sectionAndGroup) {
        String[] parts = sectionAndGroup.split("/");
        return names(at(app, "subApps/browser/actionbar/sections/" + parts[0] + "/groups/" + parts[1] + "/items"));
    }

    // --- content-types app (maps and lists mixed) ---

    @Test
    void test_transform_contentTypesApp_getsTheTwoActionsWithTheirRules() {
        Map<String, Object> app = transformer.transform(yaml(CONTENT_TYPES_APP), List.of("pbld:item"));

        assertEquals(List.of("addItem", "activate", "activateRecursive", "deactivate", "activateDeleted", "export",
                "publishByLocale", "unpublishByLocale"), names(at(app, "subApps/browser/actions")));
        Object publish = at(app, "subApps/browser/actions/publishByLocale");
        assertEquals(PublishByLocaleActionDefinition.class.getName(), at(publish, "class"));
        assertEquals(true, at(publish, "availability/writePermissionRequired"));
        assertEquals(List.of("pbld:item"), at(publish, "availability/nodeTypes"));
        assertEquals(List.of("notDeleted", "isPublishable", "siteLanguages"), names(at(publish, "availability/rules")));
        assertEquals("jcrIsDeletedRule", at(publish, "availability/rules/notDeleted/$type"));
        assertEquals(true, at(publish, "availability/rules/notDeleted/negate"));
        assertEquals("jcrPublishableRule", at(publish, "availability/rules/isPublishable/$type"));
        assertEquals(SiteLanguagesRuleDefinition.class.getName(), at(publish, "availability/rules/siteLanguages/class"));

        Object unpublish = at(app, "subApps/browser/actions/unpublishByLocale");
        assertEquals(UnpublishByLocaleActionDefinition.class.getName(), at(unpublish, "class"));
        assertEquals(List.of("notDeleted", "isPublished", "siteLanguages"), names(at(unpublish, "availability/rules")));
        assertEquals("jcrPublishedRule", at(unpublish, "availability/rules/isPublished/$type"));
        assertEquals(List.of("pbld:item"), at(unpublish, "availability/nodeTypes"));
    }

    @Test
    void test_transform_contentTypesApp_buttonsFollowMagnoliasInTheirShape() {
        Map<String, Object> app = transformer.transform(yaml(CONTENT_TYPES_APP), List.of("pbld:item"));

        // a list of items stays a list, a map stays a map
        assertEquals(List.of("activate", "activateRecursive", "deactivate", "publishByLocale", "unpublishByLocale"),
                buttons(app, "item/activationActions"));
        assertTrue(at(app, "subApps/browser/actionbar/sections/item/groups/activationActions/items") instanceof List<?>);
        // the folder section is for another node type: no buttons of ours
        assertEquals(List.of("activate", "activateRecursive", "deactivate"), buttons(app, "folder/activationActions"));
        assertTrue(at(app, "subApps/browser/actionbar/sections/folder/groups/activationActions/items") instanceof Map<?, ?>);
        // the other groups, the root section and the section of deleted items are as they were
        assertEquals(List.of("addItem"), buttons(app, "item/addActions"));
        assertEquals(List.of("export"), buttons(app, "item/importExportActions"));
        assertEquals(List.of("addItem"), buttons(app, "root/addActions"));
        assertEquals(List.of("deletePermanently", "deactivate"), buttons(app, "deletedItem/activationActions"));
        assertEquals(List.of("deletedItem", "item", "folder", "root"),
                names(at(app, "subApps/browser/actionbar/sections")));
        assertEquals(List.of("addActions", "activationActions", "importExportActions"),
                names(at(app, "subApps/browser/actionbar/sections/item/groups")));
    }

    @Test
    void test_transform_detailSubAppAndRest_areUnchanged() {
        Map<String, Object> source = yaml(CONTENT_TYPES_APP);
        Map<String, Object> app = transformer.transform(source, List.of("pbld:item"));

        assertEquals(at(source, "subApps/detail"), at(app, "subApps/detail"));
        assertEquals(at(source, "subApps/browser/workbench"), at(app, "subApps/browser/workbench"));
        assertEquals(at(source, "subApps/browser/actions/activate"), at(app, "subApps/browser/actions/activate"));
        assertEquals("editItem", at(app, "subApps/browser/actionbar/defaultAction"));
        assertEquals("items", app.get("name"));
    }

    @Test
    void test_transform_source_isNotChanged() {
        Map<String, Object> source = yaml(CONTENT_TYPES_APP);
        Map<String, Object> copy = yaml(CONTENT_TYPES_APP);

        Map<String, Object> app = transformer.transform(source, List.of("pbld:item"));

        assertEquals(copy, source);
        assertNotSame(source, app);
        assertNotSame(at(source, "subApps/browser/actions"), at(app, "subApps/browser/actions"));
    }

    // --- Pages app (lists of named items) ---

    @Test
    void test_transform_pagesApp_buttonsFollowPublishInTheCrudSectionOnly() {
        Map<String, Object> app = transformer.transform(yaml(PAGES_APP), List.of("mgnl:page"));

        assertEquals(List.of("publish", "publishRecursive", "unpublish", "publishByLocale", "unpublishByLocale"),
                buttons(app, "crud/publish"));
        assertTrue(at(app, "subApps/browser/actionbar/sections") instanceof List<?>);
        assertTrue(at(app, "subApps/browser/actionbar/sections/crud/groups/publish/items") instanceof List<?>);
        assertEquals(List.of("edit"), buttons(app, "crud/edit"));
        // the section of deleted pages has Magnolia's buttons too, and gets none
        assertEquals(List.of("publishDeletion", "publishRecursive", "unpublish"), buttons(app, "pageDelete/publish"));
        assertEquals(List.of("mgnl:page"), at(app, "subApps/browser/actions/publishByLocale/availability/nodeTypes"));
        // actions written as a map stay a map
        assertTrue(at(app, "subApps/browser/actions") instanceof Map<?, ?>);
    }

    @Test
    void test_transform_pagesAppDetailSubApp_isNotTouched() {
        Map<String, Object> source = yaml(PAGES_APP);
        Map<String, Object> app = transformer.transform(source, List.of("mgnl:page"));

        assertEquals(at(source, "subApps/detail"), at(app, "subApps/detail"));
        assertEquals(List.of("activate", "deactivate"), names(at(app, "subApps/detail/actions")));
    }

    @Test
    void test_transform_sharedYamlAnchors_areNotChangedThroughEachOther() {
        Map<String, Object> app = transformer.transform(yaml(PAGES_APP), List.of("mgnl:page"));

        // "add" and "edit" shared one availability instance in the source: still equal, and no longer the same object
        assertEquals(at(app, "subApps/browser/actions/add/availability"), at(app, "subApps/browser/actions/edit/availability"));
        assertNotSame(at(app, "subApps/browser/actions/add/availability"), at(app, "subApps/browser/actions/edit/availability"));
        assertEquals(List.of("notDeleted"), names(at(app, "subApps/browser/actions/add/availability/rules")));
    }

    @Test
    void test_transform_buttonNamedAfterTheCommand_isRecognized() {
        Map<String, Object> source = yaml("""
                subApps:
                  browser:
                    actions:
                      goLive: {class: com.example.GoLiveActionDefinition, command: publish, catalog: versioned}
                      takeDown: {$type: jcrCommandAction, command: unpublish}
                    actionbar:
                      sections:
                        - name: item
                          groups:
                            - name: first
                              items:
                                - name: other
                            - name: live
                              items:
                                - name: goLive
                                - name: takeDown
                                - name: last
                    workbench: {}
                """);

        Map<String, Object> app = transformer.transform(source, List.of("x:item"));

        assertEquals(List.of("goLive", "takeDown", "publishByLocale", "unpublishByLocale", "last"), buttons(app, "item/live"));
        assertEquals(List.of("other"), buttons(app, "item/first"));
    }

    // --- an app without Magnolia's publish buttons ---

    @Test
    void test_transform_noPublishButtons_nodeTypeSectionsGetAGroup() {
        Map<String, Object> app = transformer.transform(yaml(APP_WITHOUT_PUBLICATION), List.of("lib:note"));

        assertEquals(List.of("main", "publishByLocaleActions"), names(at(app, "subApps/browser/actionbar/sections/note/groups")));
        assertEquals(List.of("publishByLocale", "unpublishByLocale"), buttons(app, "note/publishByLocaleActions"));
        assertEquals(List.of("delete"), buttons(app, "note/main"));
        // not the folder's, not the catch-all section, not the deleted notes'
        assertEquals(List.of("main"), names(at(app, "subApps/browser/actionbar/sections/folder/groups")));
        assertEquals(List.of("main"), names(at(app, "subApps/browser/actionbar/sections/other/groups")));
        assertEquals(List.of("main"), names(at(app, "subApps/browser/actionbar/sections/deleted/groups")));
        // sub-apps and actions written as lists stay lists
        assertTrue(app.get("subApps") instanceof List<?>);
        assertTrue(at(app, "subApps/browser/actions") instanceof List<?>);
        assertEquals(List.of("addNote", "delete", "publishByLocale", "unpublishByLocale"),
                names(at(app, "subApps/browser/actions")));
        assertEquals(PublishByLocaleActionDefinition.class.getName(), at(app, "subApps/browser/actions/publishByLocale/class"));
    }

    @Test
    void test_transform_noPublishButtonsNorNodeTypeSection_anyTypeSectionsGetTheGroup() {
        Map<String, Object> app = transformer.transform(yaml(APP_WITHOUT_PUBLICATION), List.of("lib:other"));

        assertEquals(List.of("publishByLocale", "unpublishByLocale"), buttons(app, "other/publishByLocaleActions"));
        assertEquals(List.of("main"), names(at(app, "subApps/browser/actionbar/sections/note/groups")));
        assertEquals(List.of("main"), names(at(app, "subApps/browser/actionbar/sections/folder/groups")));
    }

    @Test
    void test_transform_browserWithoutActionBar_getsTheActionsAndNoButton() {
        Map<String, Object> app = transformer.transform(yaml("""
                subApps:
                  browser:
                    workbench: {contentViews: [{name: tree}]}
                  other:
                    label: not a browser
                """), List.of("x:item"));

        assertEquals(List.of("publishByLocale", "unpublishByLocale"), names(at(app, "subApps/browser/actions")));
        assertNull(at(app, "subApps/browser/actionbar"));
        assertEquals(Map.of("label", "not a browser"), at(app, "subApps/other"));
    }

    @Test
    void test_transform_appWithoutSubApps_isCopiedAsItIs() {
        Map<String, Object> source = yaml("{name: plain, appClass: com.example.App}");

        assertEquals(source, transformer.transform(source, List.of("x:item")));
    }

    @Test
    void test_transform_everyBrowserSubApp_isDecorated() {
        Map<String, Object> source = yaml(CONTENT_TYPES_APP);
        @SuppressWarnings("unchecked")
        Map<String, Object> subApps = (Map<String, Object>) source.get("subApps");
        subApps.put("archive", RawDefinitions.deepCopy(subApps.get("browser")));

        Map<String, Object> app = transformer.transform(source, List.of("pbld:item"));

        assertTrue(names(at(app, "subApps/archive/actions")).contains("publishByLocale"));
        assertTrue(names(at(app, "subApps/archive/actionbar/sections/item/groups/activationActions/items")).contains("unpublishByLocale"));
        assertTrue(names(at(app, "subApps/browser/actions")).contains("publishByLocale"));
    }

    // --- several node types ---

    @Test
    void test_transform_severalNodeTypes_goToTheActionsAsAList() {
        Map<String, Object> app = transformer.transform(yaml(CONTENT_TYPES_APP), List.of("pbld:item", "mgnl:folder"));

        assertEquals(List.of("pbld:item", "mgnl:folder"), at(app, "subApps/browser/actions/publishByLocale/availability/nodeTypes"));
        assertEquals(List.of("pbld:item", "mgnl:folder"), at(app, "subApps/browser/actions/unpublishByLocale/availability/nodeTypes"));
    }

    // --- idempotency ---

    @Test
    void test_transform_twice_addsNothingTwice() {
        for (String definition : List.of(CONTENT_TYPES_APP, PAGES_APP, APP_WITHOUT_PUBLICATION)) {
            Map<String, Object> once = transformer.transform(yaml(definition), List.of("pbld:item", "mgnl:page", "lib:note"));
            Map<String, Object> twice = transformer.transform(once, List.of("pbld:item", "mgnl:page", "lib:note"));

            assertEquals(once, twice);
        }
    }

    @Test
    void test_transform_againWithOtherNodeTypes_keepsTheActionsThatAreThere() {
        Map<String, Object> once = transformer.transform(yaml(CONTENT_TYPES_APP), List.of("pbld:item"));
        Map<String, Object> twice = transformer.transform(once, List.of("other:type"));

        // the definition that is there wins (an integrator's own, in a real app)
        assertEquals(once, twice);
    }

    @Test
    void test_transform_actionsWiredByHandUnderOurNames_areKept() {
        Map<String, Object> source = yaml(CONTENT_TYPES_APP);
        @SuppressWarnings("unchecked")
        Map<String, Object> actions = (Map<String, Object>) at(source, "subApps/browser/actions");
        actions.put("publishByLocale", yaml("{$type: publishByLocaleAction, availability: {nodeTypes: [my:type]}}"));
        actions.put("unpublishByLocale", yaml("{$type: unpublishByLocaleAction, label: Mine}"));
        @SuppressWarnings("unchecked")
        List<Object> items = (List<Object>) at(source, "subApps/browser/actionbar/sections/item/groups/addActions/items");
        items.add(yaml("{name: publishByLocale}"));
        items.add(yaml("{name: unpublishByLocale}"));

        Map<String, Object> app = transformer.transform(source, List.of("pbld:item"));

        assertEquals(yaml("{$type: publishByLocaleAction, availability: {nodeTypes: [my:type]}}"),
                at(app, "subApps/browser/actions/publishByLocale"));
        assertEquals("Mine", at(app, "subApps/browser/actions/unpublishByLocale/label"));
        // the section that has the buttons keeps them where the integrator put them
        assertEquals(List.of("addItem", "publishByLocale", "unpublishByLocale"), buttons(app, "item/addActions"));
        assertEquals(List.of("activate", "activateRecursive", "deactivate"), buttons(app, "item/activationActions"));
        // a section for other node types (folders) gets none
        assertEquals(List.of("activate", "activateRecursive", "deactivate"), buttons(app, "folder/activationActions"));
    }

    @Test
    void test_transform_actionsWiredByHandUnderOtherNames_areRecognizedByClassOrType() {
        Map<String, Object> source = yaml(PAGES_APP);
        @SuppressWarnings("unchecked")
        Map<String, Object> actions = (Map<String, Object>) at(source, "subApps/browser/actions");
        actions.put("pblPublish", Map.of("class", PublishByLocaleActionDefinition.class.getName()));
        actions.put("pblUnpublish", Map.of("$type", UnpublishByLocaleActionDefinition.TYPE));
        @SuppressWarnings("unchecked")
        List<Object> items = (List<Object>) at(source, "subApps/browser/actionbar/sections/crud/groups/publish/items");
        items.add(1, yaml("{name: pblPublish}"));

        Map<String, Object> app = transformer.transform(source, List.of("mgnl:page"));

        assertFalse(names(at(app, "subApps/browser/actions")).contains("publishByLocale"));
        assertFalse(names(at(app, "subApps/browser/actions")).contains("unpublishByLocale"));
        // the missing button is added under the integrator's action name, next to the one that is there
        assertEquals(List.of("publish", "pblPublish", "pblUnpublish", "publishRecursive", "unpublish"), buttons(app, "crud/publish"));
    }

    @Test
    void test_transform_halfWiredByHand_addsOnlyTheMissingHalf() {
        Map<String, Object> source = yaml(PAGES_APP);
        @SuppressWarnings("unchecked")
        Map<String, Object> actions = (Map<String, Object>) at(source, "subApps/browser/actions");
        actions.put("publishByLocale", Map.of("$type", PublishByLocaleActionDefinition.TYPE));

        Map<String, Object> app = transformer.transform(source, List.of("mgnl:page"));

        assertEquals(Map.of("$type", PublishByLocaleActionDefinition.TYPE), at(app, "subApps/browser/actions/publishByLocale"));
        assertEquals(UnpublishByLocaleActionDefinition.class.getName(), at(app, "subApps/browser/actions/unpublishByLocale/class"));
        assertEquals(List.of("publish", "publishRecursive", "unpublish", "publishByLocale", "unpublishByLocale"),
                buttons(app, "crud/publish"));
    }

    // --- odd shapes never fail ---

    @Test
    void test_transform_oddShapes_areLeftAlone() {
        Map<String, Object> source = yaml("""
                subApps:
                  browser:
                    actions:
                      empty:
                      activate: {$type: jcrCommandAction, command: publish}
                    actionbar:
                      sections:
                        - name: nogroups
                        - name: emptygroup
                          groups:
                            - name: g
                        - justText
                        - name: item
                          availability: {nodeTypes: 'a:b, c:d'}
                          groups:
                            g:
                              items:
                                activate:
                    workbench: {}
                  text: just a string
                """);

        Map<String, Object> app = transformer.transform(source, List.of("c:d"));

        assertEquals(List.of("activate", "publishByLocale", "unpublishByLocale"), buttons(app, "item/g"));
        assertEquals("just a string", at(app, "subApps/text"));
        assertNull(at(app, "subApps/browser/actionbar/sections/nogroups/groups"));
    }
}
