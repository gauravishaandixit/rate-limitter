package com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.redis;

import java.util.List;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import org.springframework.stereotype.Component;

@Component("redisTokenBucketRateLimitStrategy")
public class TokenBucketRateLimitStrategy extends AbstractRedisRateLimitStrategy {

    private static final String SCRIPT = """
            -- Token bucket.
            -- KEYS[1] = hash storing tokens and last refill timestamp.
            -- ARGV[1] = refill limit, ARGV[2] = window size in milliseconds,
            -- ARGV[3] = burst capacity.

            local limit = tonumber(ARGV[1])
            local window = tonumber(ARGV[2])
            local capacity = tonumber(ARGV[3])

            -- Store fractional tokens as scaled integers to avoid Redis Lua float writes.
            local scale = 1000000
            local capacity_units = capacity * scale

            -- Use Redis server time so all app instances share the same clock.
            local time = redis.call('TIME')
            local now = (tonumber(time[1]) * 1000) + math.floor(tonumber(time[2]) / 1000)

            -- Read bucket state from the Redis hash.
            local tokens = tonumber(redis.call('HGET', KEYS[1], 'tokens'))
            local updated_at = tonumber(redis.call('HGET', KEYS[1], 'updatedAt'))
            if tokens == nil then
              tokens = capacity_units
            end
            if updated_at == nil then
              updated_at = now
            end

            local elapsed = now - updated_at
            if elapsed < 0 then
              elapsed = 0
            end

            -- Refill based on elapsed time: limit tokens per window.
            local refill = math.floor((elapsed * limit * scale) / window)
            tokens = math.min(capacity_units, tokens + refill)

            local allowed = 0

            -- One request consumes one full token.
            if tokens >= scale then
              allowed = 1
              tokens = tokens - scale
            end

            -- Persist the updated token count and timestamp.
            redis.call('HSET', KEYS[1], 'tokens', math.floor(tokens), 'updatedAt', now)

            -- Expire idle buckets after enough time for a full refill cycle.
            local ttl = math.ceil(((capacity * window) / limit) * 2)
            if ttl < window then
              ttl = window
            end
            redis.call('PEXPIRE', KEYS[1], ttl)

            local remaining = math.floor(tokens / scale)
            if remaining < 0 then
              remaining = 0
            end

            local retry = 1
            if allowed == 1 then
              -- For allowed requests, reset metadata is time until the bucket is full.
              retry = math.ceil(((capacity_units - tokens) * window) / (limit * scale))
            else
              -- For denied requests, retry is time until one token is available.
              retry = math.ceil(((scale - tokens) * window) / (limit * scale))
            end
            if retry < 1 then
              retry = 1
            end

            -- Standard script response: allowed, limit, remaining, retry/reset millis.
            return { allowed, limit, remaining, retry }
            """;

    public TokenBucketRateLimitStrategy() {
        super(SCRIPT);
    }

    @Override
    public RateLimitAlgorithm algorithm() {
        return RateLimitAlgorithm.TOKEN_BUCKET;
    }

    @Override
    public List<String> keys(RateLimitRequest request) {
        return List.of(baseKey(request) + ":token-bucket");
    }
}
