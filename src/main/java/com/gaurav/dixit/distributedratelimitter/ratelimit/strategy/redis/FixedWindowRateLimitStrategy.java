package com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.redis;

import java.util.List;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import org.springframework.stereotype.Component;

@Component("redisFixedWindowRateLimitStrategy")
public class FixedWindowRateLimitStrategy extends AbstractRedisRateLimitStrategy {

    private static final String SCRIPT = """
            -- Fixed window counter.
            -- KEYS[1] = counter key for algorithm + route + client.
            -- ARGV[1] = request limit, ARGV[2] = window size in milliseconds.

            -- INCR is atomic in Redis; it creates the counter at 1 when missing.
            local current = redis.call('INCR', KEYS[1])

            -- Only the first request in a window starts the expiration timer.
            if current == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[2])
            end

            -- PTTL is returned to clients as reset/retry metadata.
            local ttl = redis.call('PTTL', KEYS[1])

            -- Defensive guard: if the counter exists without a TTL, restore the window.
            if ttl < 0 then
              redis.call('PEXPIRE', KEYS[1], ARGV[2])
              ttl = tonumber(ARGV[2])
            end

            local limit = tonumber(ARGV[1])
            local allowed = 0

            -- Allow requests while the counter is inside the configured limit.
            if current <= limit then
              allowed = 1
            end

            local remaining = 0

            -- Remaining is clamped at zero after the limit is exceeded.
            if current < limit then
              remaining = limit - current
            end

            -- Standard script response: allowed, limit, remaining, retry/reset millis.
            return { allowed, limit, remaining, ttl }
            """;

    public FixedWindowRateLimitStrategy() {
        super(SCRIPT);
    }

    @Override
    public RateLimitAlgorithm algorithm() {
        return RateLimitAlgorithm.FIXED_WINDOW;
    }

    @Override
    public List<String> keys(RateLimitRequest request) {
        return List.of(baseKey(request));
    }
}
