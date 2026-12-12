package com.sourceadmin.utilities;

import java.util.concurrent.ConcurrentHashMap;

/** Simple per-key cooldown limiter (thread-safe). */
public final class RateLimiter<K> {

    private final ConcurrentHashMap<K, Long> last = new ConcurrentHashMap<>();
    private volatile long cooldownNanos;

    public RateLimiter(long cooldownMillis) {
        setCooldownMillis(cooldownMillis);
    }

    public void setCooldownMillis(long cooldownMillis) {
        long safeMillis = Math.min(Math.max(0L, cooldownMillis), Long.MAX_VALUE / 2_000_000L);
        this.cooldownNanos = safeMillis * 1_000_000L;
    }

    /** Returns true and records the attempt if the key is not on cooldown. */
    public boolean tryAcquire(K key) {
        final long now = System.nanoTime();
        final boolean[] accepted = {false};
        last.compute(key, (k, previous) -> {
            if (previous == null || now - previous >= cooldownNanos) {
                accepted[0] = true;
                return now;
            }
            return previous;
        });
        return accepted[0];
    }

    public void remove(K key) {
        last.remove(key);
    }

    /** Removes expired keys without resetting active cooldowns (safe to call on player quit or periodically). */
    public int cleanup() {
        long now = System.nanoTime();
        int before = last.size();
        last.entrySet().removeIf(entry -> now - entry.getValue() >= cooldownNanos);
        return before - last.size();
    }

    public void clear() {
        last.clear();
    }
}
