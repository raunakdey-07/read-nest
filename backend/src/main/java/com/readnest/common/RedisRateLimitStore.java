package com.readnest.common;

import io.lettuce.core.RedisClient;
import io.lettuce.core.ScriptOutputType;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.UUID;

/**
 * Rate limits shared by every backend server (REDIS_URL=redis://host:6379 or rediss://... with TLS).
 * A sliding window per key, done in one Lua script so it is atomic inside Redis:
 * drop entries older than the window, refuse if `max` are left, otherwise add this one.
 * If Redis cannot be reached the request is allowed (and logged), so logins keep working.
 */
public class RedisRateLimitStore implements RateLimitStore, AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimitStore.class);

    static final String SCRIPT = """
            local key = KEYS[1]
            local now = tonumber(ARGV[1])
            local window = tonumber(ARGV[2])
            local max = tonumber(ARGV[3])
            redis.call('ZREMRANGEBYSCORE', key, 0, now - window)
            if redis.call('ZCARD', key) >= max then
              return 0
            end
            redis.call('ZADD', key, now, ARGV[4])
            redis.call('PEXPIRE', key, window)
            return 1
            """;

    private final RedisClient client;
    private final StatefulRedisConnection<String, String> connection;
    private final String prefix;
    private volatile String sha;
    private volatile long lastErrorLog;

    public RedisRateLimitStore(String redisUrl, String prefix) {
        this.client = RedisClient.create(redisUrl);
        this.client.setDefaultTimeout(Duration.ofSeconds(2));
        this.connection = client.connect();
        this.prefix = prefix == null ? "readnest:rl:" : prefix;
    }

    @Override
    public boolean tryAcquire(String key, int max, long windowMillis) {
        try {
            RedisCommands<String, String> cmd = connection.sync();
            if (sha == null) sha = cmd.scriptLoad(SCRIPT);
            String[] keys = {prefix + key};
            String now = String.valueOf(System.currentTimeMillis());
            String member = now + "-" + UUID.randomUUID();
            Long ok;
            try {
                ok = cmd.evalsha(sha, ScriptOutputType.INTEGER, keys, now, String.valueOf(windowMillis), String.valueOf(max), member);
            } catch (io.lettuce.core.RedisNoScriptException e) {
                sha = cmd.scriptLoad(SCRIPT);   // Redis restarted and forgot the script
                ok = cmd.evalsha(sha, ScriptOutputType.INTEGER, keys, now, String.valueOf(windowMillis), String.valueOf(max), member);
            }
            return ok != null && ok == 1L;
        } catch (RuntimeException e) {
            long t = System.currentTimeMillis();
            if (t - lastErrorLog > 60_000) {
                lastErrorLog = t;
                log.error("Redis rate limit unavailable, allowing the request: {}", e.getMessage());
            }
            return true;
        }
    }

    @Override
    public void close() {
        connection.close();
        client.shutdown();
    }
}
