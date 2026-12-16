package com.giufaz.magnolia.localepublishing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.giufaz.magnolia.localepublishing.config.PublishByLocaleAppConfig;
import com.giufaz.magnolia.localepublishing.config.StateCacheConfig;
import com.giufaz.magnolia.localepublishing.ui.activation.AppActivation;

import info.magnolia.module.ModuleLifecycle;
import info.magnolia.module.ModuleLifecycleContext;
import jakarta.inject.Inject;

/**
 * The module config ({@code config.yaml}): the apps that get the two actions and the column, and the excluded node types.
 * Nothing is active by default; change it with a decoration of {@code publish-by-locale/config.yaml}.
 */
public class PublishByLocaleModule implements ModuleLifecycle {

    private final AppActivation appActivation;

    private Map<String, PublishByLocaleAppConfig> apps = new LinkedHashMap<>();
    private List<String> excludedNodeTypes = new ArrayList<>();
    private StateCacheConfig stateCache = new StateCacheConfig();
    private String approvalWorkflowClass = "com.giufaz.magnolia.localepublishing.workflow.enterprise.MagnoliaApprovalWorkflow";

    @Inject
    public PublishByLocaleModule(AppActivation appActivation) {
        this.appActivation = appActivation;
    }

    // Also called after every config change: Magnolia restarts the module, more than once per change
    @Override
    public void start(ModuleLifecycleContext moduleLifecycleContext) {
        appActivation.apply(apps);
    }

    @Override
    public void stop(ModuleLifecycleContext moduleLifecycleContext) {
        if (moduleLifecycleContext.getPhase() == ModuleLifecycleContext.PHASE_SYSTEM_SHUTDOWN) {
            appActivation.shutdown();
        }
    }

    /**
     * Bean property "approvalWorkflowClass": the class that talks to Magnolia's approval workflow, by name. Loaded only
     * on an instance that has the workflow module; a String on purpose, so that the config never loads the class.
     */
    public String getApprovalWorkflowClass() {
        return approvalWorkflowClass;
    }

    public void setApprovalWorkflowClass(String approvalWorkflowClass) {
        this.approvalWorkflowClass = approvalWorkflowClass;
    }

    /**
     * Bean property "excludedNodeTypes": node types (primary types or mixins) whose nodes never get publication by
     * locale, in any app ({@link com.giufaz.magnolia.localepublishing.config.ExcludedNodeTypes}). Empty by default.
     */
    public List<String> getExcludedNodeTypes() {
        return excludedNodeTypes;
    }

    public void setExcludedNodeTypes(List<String> excludedNodeTypes) {
        this.excludedNodeTypes = excludedNodeTypes == null ? new ArrayList<>() : excludedNodeTypes;
    }

    /** Bean property "stateCache": the in-memory cache of the status column per language ({@link StateCacheConfig}). */
    public StateCacheConfig getStateCache() {
        return stateCache;
    }

    public void setStateCache(StateCacheConfig stateCache) {
        this.stateCache = stateCache == null ? new StateCacheConfig() : stateCache;
    }

    // Bean property "apps": the key of the module config
    public Map<String, PublishByLocaleAppConfig> getApps() {
        return apps;
    }

    public void setApps(Map<String, PublishByLocaleAppConfig> apps) {
        this.apps = apps == null ? new LinkedHashMap<>() : apps;
    }
}
