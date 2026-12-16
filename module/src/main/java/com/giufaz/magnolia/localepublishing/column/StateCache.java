package com.giufaz.magnolia.localepublishing.column;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import com.giufaz.magnolia.localepublishing.model.ActivationStatus;

/**
 * The statuses the column has shown, in memory, one entry per node, good while its {@link NodeFacts} are the node's; an
 * entry not read for the idle time is dropped. Nothing is written to the repository.
 */
public class StateCache {

    static final long SWEEP_INTERVAL_MS = TimeUnit.HOURS.toMillis(1);

    /** A JCR identifier is unique in its workspace only. */
    public record Key(String workspace, String identifier) {
    }

    private static final class Entry {
        private final NodeFacts facts;
        private final Map<String, ActivationStatus> states;
        private volatile long lastRead;

        private Entry(NodeFacts facts, Map<String, ActivationStatus> states, long now) {
            this.facts = facts;
            this.states = states;
            this.lastRead = now;
        }
    }

    private final ConcurrentHashMap<Key, Entry> entries = new ConcurrentHashMap<>();
    private final AtomicLong nextSweep = new AtomicLong();

    /**
     * @param facts the node's values now
     * @param maxIdleMs how long an entry lives without being read; 0 or less: nothing is kept
     * @return state per locale code in the site's order, or null when there is no entry for exactly these facts
     */
    public Map<String, ActivationStatus> get(Key key, NodeFacts facts, long now, long maxIdleMs) {
        Entry entry = entries.get(key);
        if (entry == null) {
            return null;
        }
        if (now - entry.lastRead > maxIdleMs || maxIdleMs <= 0) {
            entries.remove(key, entry);
            return null;
        }
        if (!entry.facts.equals(facts)) {
            // left where it is: the result computed next replaces it
            return null;
        }
        entry.lastRead = now;
        return entry.states;
    }

    /** Stores the states of a node, in place of what was stored for it. */
    public void put(Key key, NodeFacts facts, Map<String, ActivationStatus> states, long now, long maxIdleMs) {
        if (maxIdleMs <= 0) {
            entries.clear();
            return;
        }
        entries.put(key, new Entry(facts, Collections.unmodifiableMap(new LinkedHashMap<>(states)), now));
        long due = nextSweep.get();
        if (now >= due && nextSweep.compareAndSet(due, now + SWEEP_INTERVAL_MS)) {
            entries.values().removeIf(entry -> now - entry.lastRead > maxIdleMs);
        }
    }

    public int size() {
        return entries.size();
    }

    public void clear() {
        entries.clear();
    }
}
