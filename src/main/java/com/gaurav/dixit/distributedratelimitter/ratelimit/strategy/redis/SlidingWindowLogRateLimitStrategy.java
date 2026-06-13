package com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.redis;

import java.util.List;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import org.springframework.stereotype.Component;

@Component("redisSlidingWindowLogRateLimitStrategy")
public class SlidingWindowLogRateLimitStrategy extends AbstractRedisRateLimitStrategy {

    private static final String SCRIPT = """
            -- Sliding window log.
            -- KEYS[1] = sorted set of request timestamps.
            -- KEYS[2] = sequence counter to keep sorted set members unique.
            -- ARGV[1] = request limit, ARGV[2] = window size in milliseconds.

            local limit = tonumber(ARGV[1])
            local window = tonumber(ARGV[2])

            -- Use Redis server time so all app instances share the same clock.
            local time = redis.call('TIME')
            local now = (tonumber(time[1]) * 1000) + math.floor(tonumber(time[2]) / 1000)
            local cutoff = now - window

            -- Remove requests older than the sliding window and count active ones.
            redis.call('ZREMRANGEBYSCORE', KEYS[1], 0, cutoff)
            local current = redis.call('ZCARD', KEYS[1])
            local allowed = 0

            if current < limit then
              allowed = 1

              -- INCR creates a unique suffix for requests landing in the same millisecond.
              local sequence = redis.call('INCR', KEYS[2])

              -- Store the accepted request with its timestamp as the sorted set score.
              redis.call('ZADD', KEYS[1], now, tostring(now) .. '-' .. tostring(sequence))

              -- Expire the uniqueness counter when the window expires.
              redis.call('PEXPIRE', KEYS[2], window)
              current = current + 1
            end

            -- Keep the log key only while it can still affect rate-limit decisions.
            redis.call('PEXPIRE', KEYS[1], window)

            local remaining = 0
            if current < limit then
              remaining = limit - current
            end

            local retry = window

            -- The oldest retained request determines when capacity frees up.
            local oldest = redis.call('ZRANGE', KEYS[1], 0, 0, 'WITHSCORES')
            if oldest[2] ~= nil then
              retry = tonumber(oldest[2]) + window - now
              if retry < 1 then
                retry = 1
              end
            end

            -- Standard script response: allowed, limit, remaining, retry/reset millis.
            return { allowed, limit, remaining, math.ceil(retry) }
            """;

    public SlidingWindowLogRateLimitStrategy() {
        super(SCRIPT);
    }

    @Override
    public RateLimitAlgorithm algorithm() {
        return RateLimitAlgorithm.SLIDING_WINDOW_LOG;
    }

    @Override
    public List<String> keys(RateLimitRequest request) {
        String baseKey = baseKey(request);
        return List.of(baseKey + ":log", baseKey + ":sequence");
    }
}
