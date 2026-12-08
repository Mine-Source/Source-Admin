package com.sourceadmin.utilities;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * Runs asynchronous operations sequentially per key while allowing unrelated keys to proceed
 * independently. Failed operations do not poison the queue. Completed keys are removed.
 */
public final class AsyncKeyedSerialExecutor<K> {

    private final ConcurrentMap<K, CompletableFuture<Void>> tails = new ConcurrentHashMap<>();

    public <T> CompletableFuture<T> submit(K key, Supplier<CompletableFuture<T>> operation) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(operation, "operation");

        AtomicReference<CompletableFuture<T>> resultRef = new AtomicReference<>();
        AtomicReference<CompletableFuture<Void>> tailRef = new AtomicReference<>();

        tails.compute(key, (ignored, previous) -> {
            CompletableFuture<Void> predecessor = previous == null
                    ? CompletableFuture.completedFuture(null)
                    : previous;
            CompletableFuture<T> result = predecessor.handle((value, error) -> null)
                    .thenComposeAsync(value -> {
                        try {
                            return Objects.requireNonNull(operation.get(), "operation future");
                        } catch (Throwable error) {
                            return CompletableFuture.failedFuture(error);
                        }
                    });
            CompletableFuture<Void> tail = result.handle((value, error) -> null);
            resultRef.set(result);
            tailRef.set(tail);
            return tail;
        });

        CompletableFuture<Void> tail = tailRef.get();
        tail.whenComplete((value, error) -> tails.remove(key, tail));
        return resultRef.get();
    }

    int queuedKeys() {
        return tails.size();
    }
}
