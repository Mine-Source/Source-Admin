package com.sourceadmin.utilities;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class AsyncKeyedSerialExecutorTest {

    @Test
    void sameKeyOperationsRunInSubmissionOrderWithoutBlockingCaller() throws Exception {
        AsyncKeyedSerialExecutor<String> executor = new AsyncKeyedSerialExecutor<>();
        CompletableFuture<Void> gate = new CompletableFuture<>();
        AtomicInteger order = new AtomicInteger();

        CompletableFuture<Integer> first = executor.submit("player", () ->
                gate.thenApply(ignored -> order.incrementAndGet()));
        CompletableFuture<Integer> second = executor.submit("player", () ->
                CompletableFuture.completedFuture(order.incrementAndGet()));

        assertFalse(first.isDone());
        gate.complete(null);
        assertEquals(1, first.get(2, TimeUnit.SECONDS));
        assertEquals(2, second.get(2, TimeUnit.SECONDS));
    }

    @Test
    void differentKeysCanProgressIndependently() throws Exception {
        AsyncKeyedSerialExecutor<String> executor = new AsyncKeyedSerialExecutor<>();
        CountDownLatch secondStarted = new CountDownLatch(1);
        CompletableFuture<Void> firstGate = new CompletableFuture<>();

        CompletableFuture<Void> first = executor.submit("a", () -> firstGate);
        CompletableFuture<Void> second = executor.submit("b", () -> {
            secondStarted.countDown();
            return CompletableFuture.completedFuture(null);
        });

        assertTrue(secondStarted.await(2, TimeUnit.SECONDS));
        assertFalse(first.isDone());
        firstGate.complete(null);
        CompletableFuture.allOf(first, second).get(2, TimeUnit.SECONDS);
    }

    @Test
    void failureDoesNotPoisonFollowingOperationsAndQueueIsReleased() throws Exception {
        AsyncKeyedSerialExecutor<String> executor = new AsyncKeyedSerialExecutor<>();
        CompletableFuture<String> failed = executor.submit("player",
                () -> CompletableFuture.failedFuture(new IllegalStateException("expected")));
        CompletableFuture<String> next = executor.submit("player",
                () -> CompletableFuture.completedFuture("recovered"));

        assertThrows(java.util.concurrent.ExecutionException.class,
                () -> failed.get(2, TimeUnit.SECONDS));
        assertEquals("recovered", next.get(2, TimeUnit.SECONDS));
        assertEquals(0, executor.queuedKeys());
    }
}
