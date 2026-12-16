package com.giufaz.magnolia.localepublishing.workflow;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


import info.magnolia.config.registry.Registry;
import info.magnolia.ui.api.action.ActionDefinition;
import info.magnolia.ui.api.action.CommandActionDefinition;
import info.magnolia.ui.api.app.AppDescriptor;
import info.magnolia.ui.api.app.SubAppDescriptor;
import info.magnolia.ui.api.app.registry.AppDescriptorRegistry;
import info.magnolia.ui.dialog.DialogDefinition;
import info.magnolia.ui.dialog.DialogDefinitionRegistry;
import info.magnolia.ui.dialog.actions.OpenDialogActionDefinition;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

/**
 * Per app: publish at once, or send a request to the approval workflow when the app's own Publish action runs a command of
 * the catalog {@value #WORKFLOW_CATALOG}, directly or through its dialog.
 */
@Singleton
public class PublicationModes {

    static final String WORKFLOW_CATALOG = "workflow";
    static final List<String> PUBLISH_ACTIONS = List.of("publish", "activate");

    private static final Logger log = LoggerFactory.getLogger(PublicationModes.class);

    private final AppDescriptorRegistry apps;
    private final DialogDefinitionRegistry dialogs;
    private final ApprovalWorkflows workflows;

    @Inject
    public PublicationModes(AppDescriptorRegistry apps, DialogDefinitionRegistry dialogs, ApprovalWorkflows workflows) {
        this.apps = apps;
        this.dialogs = dialogs;
        this.workflows = workflows;
    }

    /**
     * @param appName the app the action runs in; null when not known (then: at once)
     * @return {@link PublicationMode#DIRECT} or {@link PublicationMode#WORKFLOW}
     */
    public PublicationMode of(String appName) {
        if (appName == null || !workflows.installed()) {
            return PublicationMode.DIRECT;
        }
        try {
            AppDescriptor app = apps.getProvider(appName).get();
            return launchesWorkflow(app, this::dialog) ? PublicationMode.WORKFLOW : PublicationMode.DIRECT;
        } catch (Registry.NoSuchDefinitionException e) {
            return PublicationMode.DIRECT;
        } catch (RuntimeException e) {
            log.warn("Cannot read how the app {} publishes: publication by locale runs at once there.", appName, e);
            return PublicationMode.DIRECT;
        }
    }

    private DialogDefinition dialog(String id) {
        try {
            return dialogs.getProvider(id).get();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Whether Magnolia's own Publish action of the app goes through the approval workflow. */
    static boolean launchesWorkflow(AppDescriptor app, Function<String, DialogDefinition> dialogs) {
        if (app == null || app.getSubApps() == null) {
            return false;
        }
        for (SubAppDescriptor subApp : app.getSubApps().values()) {
            Map<String, ActionDefinition> actions = subApp.getActions();
            if (actions == null) {
                continue;
            }
            for (String name : PUBLISH_ACTIONS) {
                ActionDefinition action = actions.get(name);
                if (action != null) {
                    return launchesWorkflow(action, dialogs);
                }
            }
        }
        return false;
    }

    static boolean launchesWorkflow(ActionDefinition action, Function<String, DialogDefinition> dialogs) {
        if (action instanceof CommandActionDefinition command) {
            return WORKFLOW_CATALOG.equals(command.getCatalog());
        }
        if (action instanceof OpenDialogActionDefinition open && open.getDialogId() != null) {
            DialogDefinition dialog = dialogs.apply(open.getDialogId());
            if (dialog != null && dialog.getActions() != null) {
                return dialog.getActions().values().stream()
                        .anyMatch(inner -> inner instanceof CommandActionDefinition command && WORKFLOW_CATALOG.equals(command.getCatalog()));
            }
        }
        return false;
    }
}
