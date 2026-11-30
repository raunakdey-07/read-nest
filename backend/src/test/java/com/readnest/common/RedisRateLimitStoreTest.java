package com.readnest.common;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rate limits shared by several servers.
 * The first test runs everywhere; the Redis ones run in the cloud check (tag "cloud", TEST_REDIS_URL set),
 * or on your computer with:  mvn test -Dgroups=cloud  (and Redis running, TEST_REDIS_URL=redis://localhost:6379)
 */
@DisplayName("Shared rate limits (SCL)")
class RedisRateLimitStoreTest {

    @Test
    @DisplayName("TC-SCL-019 · With a shared store, the limit is counted there (all servers see the same count)")
    void usesSharedStore() {
        AtomicInteger calls = new AtomicInteger();
        RateLimitStore shared = (key, max, window) -> calls.incrementAndGet() <= max;
        RateLimiter limiter = new RateLimiter(3, 60_000, shared);
        assertTrue(limiter.tryAcquire("login:1.2.3.4"));
        assertTrue(limiter.tryAcquire("login:1.2.3.4"));
        assertTrue(limiter.tryAcquire("login:1.2.3.4"));
        assertFalse(limiter.tryAcquire("login:1.2.3.4"));
        assertEquals(4, calls.get());
    }

    private static RedisRateLimitStore redis() {
        String url = System.getenv("TEST_REDIS_URL");
        Assumptions.assumeTrue(url != null && !url.isBlank(), "needs TEST_REDIS_URL");
        return new RedisRateLimitStore(url, "readnest-test:" + UUID.randomUUID() + ":");
    }

    @Test
    @Tag("cloud")
    @DisplayName("TC-SCL-020 · Redis: the 4th try within the window is refused; other keys are separate")
    void redisLimit() {
        try (RedisRateLimitStore r = redis()) {
            for (int i = 0; i < 3; i++) assertTrue(r.tryAcquire("a", 3, 60_000));
            assertFalse(r.tryAcquire("a", 3, 60_000));
            assertTrue(r.tryAcquire("b", 3, 60_000));
        }
    }

    @Test
    @Tag("cloud")
    @DisplayName("TC-SCL-021 · Redis: after the window passes, tries are allowed again")
    void redisWindow() throws Exception {
        try (RedisRateLimitStore r = redis()) {
            assertTrue(r.tryAcquire("w", 1, 300));
            assertFalse(r.tryAcquire("w", 1, 300));
            Thread.sleep(400);
            assertTrue(r.tryAcquire("w", 1, 300));
        }
    }

    @Test
    @DisplayName("TC-SCL-022 · Wrong REDIS_URL: the server reports it at start instead of silently counting nothing")
    void redisDownFailsOpen() {
        // nothing listens on port 1: connecting fails at start, which is what the server would report
        Exception e = org.junit.jupiter.api.Assertions.assertThrows(Exception.class, () -> new RedisRateLimitStore("redis://127.0.0.1:1", "x:"));
        assertTrue(e.getMessage() != null);
    }
}
