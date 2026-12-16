package com.giufaz.magnolia.localepublishing.column;

import java.util.LinkedHashMap;
import java.util.Map;

import javax.jcr.RepositoryException;

import com.giufaz.magnolia.localepublishing.model.ActivationStatus;

/**
 * The reading order of the column for one node: the cache, the stamp on the node while exact, "never published" without
 * reading the content, then the exact check. The node is only read.
 */
public class ColumnReader {

    /** Where the states of a row came from. */
    public enum Source {
        CACHE, STAMP, NEVER_PUBLISHED, EXACT_CHECK
    }

    /**
     * @param states state per locale code, in the site's order, the default language first
     */
    public record Reading(Map<String, ActivationStatus> states, Source source) {
    }

    /** A node of the browser, read step by step: each step costs more than the one before. */
    public interface Row {

        /** The statuses of the stamp on the node, when they are exact for these locales; else null. */
        Map<String, ActivationStatus> recorded() throws RepositoryException;

        /** The exact states: reads the node's content and its last published version. */
        Map<String, ActivationStatus> exact() throws RepositoryException;
    }

    private final StateCache cache;

    public ColumnReader(StateCache cache) {
        this.cache = cache;
    }

    /**
     * @param facts the node's values, read before anything else: if the node changes while its states are computed,
     *        the entry is stored for the old values and is not used again
     * @param neverPublished the node has no published version and Magnolia's status says "not published"
     */
    public Reading read(StateCache.Key key, NodeFacts facts, boolean neverPublished, Row row, long now, long maxIdleMs)
            throws RepositoryException {
        Map<String, ActivationStatus> states = cache.get(key, facts, now, maxIdleMs);
        if (states != null) {
            return new Reading(states, Source.CACHE);
        }
        states = row.recorded();
        if (states != null) {
            cache.put(key, facts, states, now, maxIdleMs);
            return new Reading(states, Source.STAMP);
        }
        if (neverPublished) {
            states = new LinkedHashMap<>();
            for (String language : facts.languages()) {
                states.put(language, ActivationStatus.NOT_PUBLISHED);
            }
            return new Reading(states, Source.NEVER_PUBLISHED);
        }
        states = row.exact();
        cache.put(key, facts, states, now, maxIdleMs);
        return new Reading(states, Source.EXACT_CHECK);
    }
}
