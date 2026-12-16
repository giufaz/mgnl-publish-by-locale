package com.giufaz.magnolia.localepublishing.publication;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

class NodeLocksTest {

    private final NodeLocks locks = new NodeLocks();

    @Test
    void test_lock_sameNode_theSecondWaitsForTheFirst() throws InterruptedException {
        List<String> order = new CopyOnWriteArrayList<>();
        CountDownLatch firstHolds = new CountDownLatch(1);
        Thread first = new Thread(() -> {
            try (NodeLocks.Held held = locks.lock("ws", "id")) {
                firstHolds.countDown();
                sleep(200);
                order.add("first done");
            }
        });
        first.start();
        firstHolds.await(5, TimeUnit.SECONDS);
        try (NodeLocks.Held held = locks.lock("ws", "id")) {
            order.add("second");
        }
        first.join();
        assertEquals(List.of("first done", "second"), order);
    }

    @Test
    void test_lock_otherNode_doesNotWait() throws InterruptedException {
        List<String> order = new CopyOnWriteArrayList<>();
        CountDownLatch firstHolds = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread first = new Thread(() -> {
            try (NodeLocks.Held held = locks.lock("ws", "a")) {
                firstHolds.countDown();
                await(release);
                order.add("first done");
            }
        });
        first.start();
        firstHolds.await(5, TimeUnit.SECONDS);
        try (NodeLocks.Held held = locks.lock("ws", "b")) {
            order.add("other node");
        }
        release.countDown();
        first.join();
        assertEquals(List.of("other node", "first done"), order);
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
