package com.giufaz.magnolia.localepublishing.column;

import java.time.Instant;
import java.util.List;

/**
 * What the statuses of a node depend on as far as the node tells (dates, published version, status, path, site locales):
 * a cache entry is good only while these are the node's.
 */
public record NodeFacts(String path, Instant lastModified, Instant lastActivated, String lastActivatedVersion, int activationStatus,
        List<String> languages) {

    public NodeFacts {
        languages = List.copyOf(languages);
    }
}
