package com.giufaz.magnolia.localepublishing.workflow.enterprise;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import javax.jcr.RepositoryException;
import javax.jcr.Session;

import com.giufaz.magnolia.localepublishing.workflow.ApprovalWorkflow;
import com.giufaz.magnolia.localepublishing.workflow.ApprovedPublicationCommand;

import info.magnolia.cms.security.Permission;
import info.magnolia.cms.security.PermissionUtil;
import info.magnolia.commands.CommandsManager;
import info.magnolia.context.Context;
import info.magnolia.context.MgnlContext;
import info.magnolia.objectfactory.ComponentProvider;
import info.magnolia.task.Task;
import info.magnolia.task.TasksManager;
import jakarta.inject.Inject;

/**
 * The approval workflow of Magnolia DX Core, the only class that uses its workflow module: its one entry point
 * {@code WorkflowManager.launch} is called by name, so the module compiles without it.
 */
public class MagnoliaApprovalWorkflow implements ApprovalWorkflow {

    static final String REVIEW_FOR_PUBLICATION = "reviewForPublication";
    static final String REVIEW_FOR_UNPUBLICATION = "reviewForUnpublication";
    static final String DATA = "mgnlData";
    static final String COMMAND_NAME = "commandName";
    static final String COMMAND_CATALOG = "commandCatalog";
    static final String WORKFLOW_WORKSPACE = "workflow";
    static final String STOCK_UNPUBLICATION_COMMAND = "deactivate";

    /** A task in one of these states is a request that still waits (a failed one can be retried). */
    static final List<Task.Status> WAITING = List.of(Task.Status.Created, Task.Status.InProgress, Task.Status.Scheduled, Task.Status.Failed);

    static final String WORKFLOW_MANAGER = "info.magnolia.module.workflow.api.WorkflowManager";

    private final ComponentProvider componentProvider;
    private final TasksManager tasksManager;
    private final CommandsManager commandsManager;

    @Inject
    public MagnoliaApprovalWorkflow(ComponentProvider componentProvider, TasksManager tasksManager, CommandsManager commandsManager) {
        this.componentProvider = componentProvider;
        this.tasksManager = tasksManager;
        this.commandsManager = commandsManager;
    }

    /** Magnolia's {@code WorkflowManager}: the real one, or its "null" stand-in when the workflow is switched off. */
    private Object workflowManager() throws RepositoryException {
        try {
            Class<?> type = Class.forName(WORKFLOW_MANAGER, true, MagnoliaApprovalWorkflow.class.getClassLoader());
            Object manager = componentProvider.getComponent(type);
            if (manager == null) {
                throw new RepositoryException("Magnolia's workflow manager is not available.");
            }
            return manager;
        } catch (ClassNotFoundException | RuntimeException e) {
            throw new RepositoryException("Magnolia's workflow manager is not available: " + e, e);
        }
    }

    // The checks of Magnolia's PublicationWorkflowCommand, which only logs when they fail
    @Override
    public Optional<String> refusal(String workspace, String path) throws RepositoryException {
        if (workflowManager().getClass().getSimpleName().startsWith("Null")) {
            return Optional.of("The approval workflow is switched off on this instance.");
        }
        Session workflow = MgnlContext.getJCRSession(WORKFLOW_WORKSPACE);
        if (!PermissionUtil.isGranted(workflow, "/", Permission.WRITE)
                || !PermissionUtil.isGranted(MgnlContext.getJCRSession(workspace), path, Permission.READ)) {
            return Optional.of("You are not allowed to send publication requests for this item.");
        }
        return Optional.empty();
    }

    @Override
    public Optional<Waiting> waiting(String workspace, String uuid) {
        for (Task task : tasksManager.findTasksByStatus(WAITING)) {
            Map<String, Object> content = task.getContent();
            if (content != null && Objects.equals(uuid, content.get(Context.ATTRIBUTE_UUID))
                    && Objects.equals(workspace, content.get(Context.ATTRIBUTE_REPOSITORY))) {
                Date since = task.getCreationDate() != null ? task.getCreationDate() : task.getModificationDate();
                return Optional.of(new Waiting(task.getUserName(), since, task.getComment()));
            }
        }
        return Optional.empty();
    }

    @Override
    public void launch(Request request) throws RepositoryException {
        // HashMap, ArrayList, String, Boolean only: the process and its data are stored serialized
        HashMap<String, Object> data = new HashMap<>();
        data.put(Context.ATTRIBUTE_REPOSITORY, request.workspace());
        data.put(Context.ATTRIBUTE_PATH, request.path());
        data.put(Context.ATTRIBUTE_UUID, request.uuid());
        data.put(Context.ATTRIBUTE_USERNAME, request.requestor());
        data.put(Context.ATTRIBUTE_RECURSIVE, Boolean.FALSE);
        data.put("isDeletion", Boolean.FALSE);
        if (request.comment() != null) {
            data.put(Context.ATTRIBUTE_COMMENT, request.comment());
        }
        HashMap<String, Object> parameters = new HashMap<>();
        parameters.put(DATA, data);
        String workflow;
        if (request.kind() == Kind.UNPUBLISH_ALL) {
            workflow = REVIEW_FOR_UNPUBLICATION;
            parameters.put(COMMAND_NAME, STOCK_UNPUBLICATION_COMMAND);
        } else {
            workflow = request.kind() == Kind.PUBLISH ? REVIEW_FOR_PUBLICATION : REVIEW_FOR_UNPUBLICATION;
            data.put(Context.ATTRIBUTE_VERSION, request.version());
            data.put(ApprovedPublicationCommand.OPERATION, request.kind() == Kind.PUBLISH ? "publish" : "unpublish");
            data.put(ApprovedPublicationCommand.LOCALES, new ArrayList<>(request.locales()));
            parameters.put(COMMAND_NAME, ApprovedPublicationCommand.NAME);
            parameters.put(COMMAND_CATALOG, ApprovedPublicationCommand.CATALOG);
            if (commandsManager.getCommand(ApprovedPublicationCommand.CATALOG, ApprovedPublicationCommand.NAME) == null) {
                // at approval a missing command counts as done and publishes nothing: refuse now
                throw new RepositoryException("The command " + ApprovedPublicationCommand.CATALOG + "/" + ApprovedPublicationCommand.NAME
                        + " is not registered (/modules/publish-by-locale/commands): the request was not sent.");
            }
        }
        Object manager = workflowManager();
        try {
            Class.forName(WORKFLOW_MANAGER, true, MagnoliaApprovalWorkflow.class.getClassLoader())
                    .getMethod("launch", String.class, Map.class).invoke(manager, workflow, parameters);
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            throw new RepositoryException("The approval request for " + request.path() + " could not be sent: " + cause.getMessage(), cause);
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new RepositoryException("The approval request for " + request.path() + " could not be sent: " + e, e);
        }
    }
}
