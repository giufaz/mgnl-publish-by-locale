package com.giufaz.magnolia.localepublishing.publication;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

import com.giufaz.magnolia.localepublishing.PublishByLocaleException;

import jakarta.inject.Singleton;

/** One short lock per node in this JVM: two publications by locale of a node run one after the other. */
@Singleton
public class NodeLocks {

    private static final long TIMEOUT_SECONDS = 120;

    private final ConcurrentMap<String, ReentrantLock> locks = new ConcurrentHashMap<>();

    /** A held lock; release it with close(). */
    public interface Held extends AutoCloseable {
        @Override
        void close();
    }

    public Held lock(String workspace, String identifier) {
        ReentrantLock lock = locks.computeIfAbsent(workspace + ":" + identifier, key -> new ReentrantLock());
        try {
            if (!lock.tryLock(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw new PublishByLocaleException("Another publication of this item is still running. Try again in a moment.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PublishByLocaleException("Interrupted while waiting for another publication of this item", e);
        }
        return lock::unlock;
    }
}
