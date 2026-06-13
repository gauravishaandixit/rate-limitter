package com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.redis;

import java.util.List;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import org.springframework.stereotype.Component;

@Component("redisLeakyBucketRateLimitStrategy")
public class LeakyBucketRateLimitStrategy extends AbstractRedisRateLimitStrategy {

    private static final String SCRIPT = """
            -- Leaky bucket.
            -- KEYS[1] = hash storing water level and last leak timestamp.
            -- ARGV[1] = leak limit, ARGV[2] = window size in milliseconds,
            -- ARGV[3] = bucket capacity.

            local limit = tonumber(ARGV[1])
            local window = tonumber(ARGV[2])
            local capacity = tonumber(ARGV[3])

            -- Store fractional water units as scaled integers to avoid Redis Lua float writes.
            local scale = 1000000
            local capacity_units = capacity * scale

            -- Use Redis server time so all app instances share the same clock.
            local time = redis.call('TIME')
            local now = (tonumber(time[1]) * 1000) + math.floor(tonumber(time[2]) / 1000)

            -- Read bucket state from the Redis hash.
            local water = tonumber(redis.call('HGET', KEYS[1], 'water'))
            local updated_at = tonumber(redis.call('HGET', KEYS[1], 'updatedAt'))
            if water == nil then
              water = 0
            end
            if updated_at == nil then
              updated_at = now
            end

            local elapsed = now - updated_at
            if elapsed < 0 then
              elapsed = 0
            end

            -- Leak water based on elapsed time: limit requests drain per window.
            local leaked = math.floor((elapsed * limit * scale) / window)
            water = math.max(0, water - leaked)

            local allowed = 0

            -- Accept only if one more request fits in the bucket capacity.
            if water + scale <= capacity_units then
              allowed = 1
              water = water + scale
            end

            -- Persist the updated water level and timestamp.
            redis.call('HSET', KEYS[1], 'water', math.floor(water), 'updatedAt', now)

            -- Expire idle buckets after enough time for the bucket to drain.
            local ttl = math.ceil(((capacity * window) / limit) * 2)
            if ttl < window then
              ttl = window
            end
            redis.call('PEXPIRE', KEYS[1], ttl)

            local remaining = math.floor((capacity_units - water) / scale)
            if remaining < 0 then
              remaining = 0
            end

            local retry = 1
            if allowed == 1 then
              -- For allowed requests, reset metadata is time until the bucket drains.
              retry = math.ceil((water * window) / (limit * scale))
            else
              -- For denied requests, retry is time until one request slot leaks out.
              retry = math.ceil(((water + scale - capacity_units) * window) / (limit * scale))
            end
            if retry < 1 then
              retry = 1
            end

            -- Standard script response: allowed, limit, remaining, retry/reset millis.
            return { allowed, limit, remaining, retry }
            """;

    public LeakyBucketRateLimitStrategy() {
        super(SCRIPT);
    }

    @Override
    public RateLimitAlgorithm algorithm() {
        return RateLimitAlgorithm.LEAKY_BUCKET;
    }

    @Override
    public List<String> keys(RateLimitRequest request) {
        return List.of(baseKey(request) + ":leaky-bucket");
    }
}
