package com.giufaz.magnolia.localepublishing.config;

import java.util.ArrayList;
import java.util.List;

/**
 * Config entry {@code apps.<appName>}: {@code nodeTypes} (required) are the nodes that get the two actions in that app;
 * {@code enabled: false} leaves the app as it is.
 */
public class PublishByLocaleAppConfig {

    private boolean enabled = true;
    private List<String> nodeTypes = new ArrayList<>();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public List<String> getNodeTypes() {
        return nodeTypes;
    }

    public void setNodeTypes(List<String> nodeTypes) {
        this.nodeTypes = nodeTypes == null ? new ArrayList<>() : nodeTypes;
    }

    @Override
    public String toString() {
        return "PublishByLocaleAppConfig" + (enabled ? "" : "(disabled)") + nodeTypes;
    }
}
