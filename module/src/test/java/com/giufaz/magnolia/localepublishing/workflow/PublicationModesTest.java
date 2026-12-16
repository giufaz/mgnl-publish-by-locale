package com.giufaz.magnolia.localepublishing.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;


import info.magnolia.config.registry.DefinitionProvider;
import info.magnolia.config.registry.Registry;
import info.magnolia.ui.api.action.ActionDefinition;
import info.magnolia.ui.api.action.CommandActionDefinition;
import info.magnolia.ui.api.action.ConfiguredActionDefinition;
import info.magnolia.ui.api.app.AppDescriptor;
import info.magnolia.ui.api.app.SubAppDescriptor;
import info.magnolia.ui.api.app.registry.AppDescriptorRegistry;
import info.magnolia.ui.dialog.DialogDefinition;
import info.magnolia.ui.dialog.DialogDefinitionRegistry;
import info.magnolia.ui.dialog.actions.OpenDialogActionDefinition;

/** Direct publication or approval workflow, per app: the detection from Magnolia's own Publish action. */
class PublicationModesTest {

    private AppDescriptorRegistry apps;
    private DialogDefinitionRegistry dialogs;
    private ApprovalWorkflows workflows;
    private PublicationModes modes;

    @BeforeEach
    void setUp() {
        apps = mock(AppDescriptorRegistry.class);
        dialogs = mock(DialogDefinitionRegistry.class);
        workflows = mock(ApprovalWorkflows.class);
        when(workflows.installed()).thenReturn(true);
        modes = new PublicationModes(apps, dialogs, workflows);
    }

    @Test
    void test_of_autoWithoutWorkflowModule_isDirectWithoutLookingAtTheApp() {
        when(workflows.installed()).thenReturn(false);
        assertEquals(PublicationMode.DIRECT, modes.of("pages-app"));
        verify(apps, never()).getProvider("pages-app");
    }

    @Test
    void test_of_autoWithWorkflowCommand_isWorkflow() {
        app("a", Map.of("publish", command("workflow")));
        app("b", Map.of("publish", command("default")));
        app("c", Map.of("activate", command("workflow")));
        assertEquals(PublicationMode.WORKFLOW, modes.of("a"));
        assertEquals(PublicationMode.DIRECT, modes.of("b"));
        // an app that is not in the config (actions added by hand) is detected too
        assertEquals(PublicationMode.WORKFLOW, modes.of("c"));
    }

    @Test
    void test_of_autoWithWorkflowDialog_isWorkflow() {
        OpenDialogActionDefinition open = new OpenDialogActionDefinition();
        open.setDialogId("workflow-pages:publish");
        app("pages-app", Map.of("publish", open));
        dialog("workflow-pages:publish", Map.of("commit", command("workflow"), "cancel", new ConfiguredActionDefinition()));
        assertEquals(PublicationMode.WORKFLOW, modes.of("pages-app"));

        OpenDialogActionDefinition other = new OpenDialogActionDefinition();
        other.setDialogId("my:confirm");
        app("mine", Map.of("publish", other));
        dialog("my:confirm", Map.of("commit", command("default")));
        assertEquals(PublicationMode.DIRECT, modes.of("mine"));
    }

    @Test
    void test_of_autoWithNothingDetected_isDirect() {
        app("noPublish", Map.of("edit", new ConfiguredActionDefinition()));
        assertEquals(PublicationMode.DIRECT, modes.of("noPublish"));
        // dialog not registered
        OpenDialogActionDefinition open = new OpenDialogActionDefinition();
        open.setDialogId("gone:dialog");
        app("gone", Map.of("publish", open));
        when(dialogs.getProvider("gone:dialog")).thenThrow(new Registry.NoSuchDefinitionException("gone:dialog"));
        assertEquals(PublicationMode.DIRECT, modes.of("gone"));
        // app not registered
        when(apps.getProvider("missing")).thenThrow(new Registry.NoSuchDefinitionException("missing"));
        assertEquals(PublicationMode.DIRECT, modes.of("missing"));
        // not in an app
        assertEquals(PublicationMode.DIRECT, modes.of(null));
    }

    @Test
    void test_launchesWorkflow_commandOrDialog_counts() {
        assertTrue(PublicationModes.launchesWorkflow(command("workflow"), id -> null));
        assertFalse(PublicationModes.launchesWorkflow(command(null), id -> null));
        assertFalse(PublicationModes.launchesWorkflow((AppDescriptor) null, id -> null));
    }

    private static CommandActionDefinition command(String catalog) {
        CommandActionDefinition definition = new CommandActionDefinition();
        definition.setCatalog(catalog);
        definition.setCommand("activate");
        return definition;
    }

    @SuppressWarnings("unchecked")
    private void app(String name, Map<String, ActionDefinition> actions) {
        SubAppDescriptor detail = mock(SubAppDescriptor.class);
        when(detail.getActions()).thenReturn(null);
        SubAppDescriptor browser = mock(SubAppDescriptor.class);
        when(browser.getActions()).thenReturn(actions);
        Map<String, SubAppDescriptor> subApps = new LinkedHashMap<>();
        subApps.put("detail", detail);
        subApps.put("browser", browser);
        AppDescriptor app = mock(AppDescriptor.class);
        when(app.getSubApps()).thenReturn(subApps);
        DefinitionProvider<AppDescriptor> provider = mock(DefinitionProvider.class);
        when(provider.get()).thenReturn(app);
        when(apps.getProvider(name)).thenReturn(provider);
    }

    @SuppressWarnings("unchecked")
    private void dialog(String id, Map<String, ActionDefinition> actions) {
        DialogDefinition dialog = mock(DialogDefinition.class);
        when(dialog.getActions()).thenReturn(actions);
        DefinitionProvider<DialogDefinition> provider = mock(DefinitionProvider.class);
        when(provider.get()).thenReturn(dialog);
        when(dialogs.getProvider(id)).thenReturn(provider);
    }
}
