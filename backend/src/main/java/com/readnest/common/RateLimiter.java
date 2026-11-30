package com.readnest.common;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * At most `max` actions per `windowMillis` for each key (e.g. "login:1.2.3.4").
 * Stops password guessing and code spamming.
 * Without a store the counts are kept in this server's memory (one server, tests);
 * with RedisRateLimitStore they are shared by all servers (see RateLimits).
 */
public class RateLimiter {

    private final int max;
    private final long windowMillis;
    private final LongSupplier clock;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();
    private final RateLimitStore shared;

    public RateLimiter(int max, long windowMillis) {
        this(max, windowMillis, System::currentTimeMillis);
    }

    public RateLimiter(int max, long windowMillis, LongSupplier clock) {
        this(max, windowMillis, clock, null);
    }

    public RateLimiter(int max, long windowMillis, RateLimitStore shared) {
        this(max, windowMillis, System::currentTimeMillis, shared);
    }

    private RateLimiter(int max, long windowMillis, LongSupplier clock, RateLimitStore shared) {
        this.max = max;
        this.windowMillis = windowMillis;
        this.clock = clock;
        this.shared = shared;
    }

    /** Records one attempt. Returns false if the key has used up its allowance. */
    public boolean tryAcquire(String key) {
        if (shared != null) return shared.tryAcquire(key, max, windowMillis);
        long now = clock.getAsLong();
        Deque<Long> q = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() >= windowMillis) q.pollFirst();
            if (q.size() >= max) return false;
            q.addLast(now);
            return true;
        }
    }
}
