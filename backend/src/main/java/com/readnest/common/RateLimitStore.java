package com.readnest.common;

/** Where rate-limit counts live: this server's memory, or Redis (shared by all servers). */
public interface RateLimitStore {

    /** Records one action for the key. Returns false when the key already used `max` actions in the last `windowMillis`. */
    boolean tryAcquire(String key, int max, long windowMillis);
}
