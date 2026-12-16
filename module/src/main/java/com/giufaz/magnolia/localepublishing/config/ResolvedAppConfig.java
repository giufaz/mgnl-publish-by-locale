package com.giufaz.magnolia.localepublishing.config;

import java.util.List;

/**
 * An enabled app of the module config as it is applied; compared by value, so an app is decorated again only when it changes.
 */
public record ResolvedAppConfig(String name, List<String> nodeTypes) {

    public ResolvedAppConfig {
        nodeTypes = List.copyOf(nodeTypes);
    }
}
