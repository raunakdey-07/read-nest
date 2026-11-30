package com.readnest.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The app's rate limits in one place.
 *   REDIS_URL empty  -> counted in this server's memory (laptop, tests, one server)
 *   REDIS_URL set    -> counted in Redis, shared by every server behind the load balancer
 */
@Component
public class RateLimits implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(RateLimits.class);

    private final RedisRateLimitStore redis;
    /** 10 password tries per 15 minutes per IP + email */
    public final RateLimiter login;
    /** 20 email-code requests per hour per IP */
    public final RateLimiter otp;

    public RateLimits(@Value("${app.redis.url:}") String redisUrl) {
        this.redis = redisUrl == null || redisUrl.isBlank() ? null : new RedisRateLimitStore(redisUrl, "readnest:rl:");
        this.login = redis == null ? new RateLimiter(10, 15 * 60_000L) : new RateLimiter(10, 15 * 60_000L, scoped("login:"));
        this.otp = redis == null ? new RateLimiter(20, 60 * 60_000L) : new RateLimiter(20, 60 * 60_000L, scoped("otp:"));
        log.info("Rate limits are counted {}", redis == null ? "in this server's memory" : "in Redis (shared by all servers)");
    }

    private RateLimitStore scoped(String name) {
        return (key, max, window) -> redis.tryAcquire(name + key, max, window);
    }

    @Override
    public void close() {
        if (redis != null) redis.close();
    }
}
