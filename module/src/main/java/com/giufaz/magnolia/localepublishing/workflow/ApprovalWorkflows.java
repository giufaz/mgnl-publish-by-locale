package com.giufaz.magnolia.localepublishing.workflow;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.giufaz.magnolia.localepublishing.PublishByLocaleModule;

import info.magnolia.module.ModuleRegistry;
import info.magnolia.objectfactory.ComponentProvider;
import jakarta.inject.Inject;
import jakarta.inject.Provider;
import jakarta.inject.Singleton;

/**
 * The {@link ApprovalWorkflow}, where Magnolia's workflow module is installed: its class, named in the module config, is
 * loaded by name, so no workflow class is loaded where the module is not.
 */
@Singleton
public class ApprovalWorkflows {

    public static final String WORKFLOW_MODULE = "workflow";

    private static final Logger log = LoggerFactory.getLogger(ApprovalWorkflows.class);

    private final ModuleRegistry moduleRegistry;
    private final ComponentProvider componentProvider;
    private final Provider<PublishByLocaleModule> module;

    private String loadedClass;
    private ApprovalWorkflow loaded;

    @Inject
    public ApprovalWorkflows(ModuleRegistry moduleRegistry, ComponentProvider componentProvider, Provider<PublishByLocaleModule> module) {
        this.moduleRegistry = moduleRegistry;
        this.componentProvider = componentProvider;
        this.module = module;
    }

    /** @return whether Magnolia's workflow module is installed on this instance */
    public boolean installed() {
        return moduleRegistry.isModuleRegistered(WORKFLOW_MODULE);
    }

    public synchronized Optional<ApprovalWorkflow> get() {
        if (!installed()) {
            return Optional.empty();
        }
        String className = module.get().getApprovalWorkflowClass();
        if (className == null || className.isBlank()) {
            return Optional.empty();
        }
        if (!className.equals(loadedClass)) {
            try {
                Class<?> type = Class.forName(className, true, ApprovalWorkflows.class.getClassLoader());
                loaded = (ApprovalWorkflow) componentProvider.newInstance(type);
                loadedClass = className;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                log.error("Cannot load the approval workflow class {} (module config: approvalWorkflowClass): publication by locale"
                        + " through the approval workflow is not available", className, e);
                return Optional.empty();
            }
        }
        return Optional.of(loaded);
    }
}
