package com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.redis;

import java.util.List;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import org.springframework.stereotype.Component;

@Component("redisSlidingWindowCounterRateLimitStrategy")
public class SlidingWindowCounterRateLimitStrategy extends AbstractRedisRateLimitStrategy {

    private static final String SCRIPT = """
            -- Sliding window counter.
            -- KEYS[1] = hash storing current and previous bucket counts.
            -- ARGV[1] = request limit, ARGV[2] = window size in milliseconds.

            local limit = tonumber(ARGV[1])
            local window = tonumber(ARGV[2])

            -- Use Redis server time so all app instances share the same clock.
            local time = redis.call('TIME')
            local now = (tonumber(time[1]) * 1000) + math.floor(tonumber(time[2]) / 1000)
            local bucket = math.floor(now / window)
            local elapsed = now - (bucket * window)
            local previous_bucket = bucket - 1

            -- Read the compact counter state from Redis hash fields.
            local stored_bucket = tonumber(redis.call('HGET', KEYS[1], 'bucket') or '-1')
            local stored_count = tonumber(redis.call('HGET', KEYS[1], 'count') or '0')
            local stored_previous_bucket = tonumber(redis.call('HGET', KEYS[1], 'previousBucket') or '-1')
            local stored_previous_count = tonumber(redis.call('HGET', KEYS[1], 'previousCount') or '0')

            local current_count = 0
            local previous_count = 0

            -- Carry over only buckets that still overlap the active sliding window.
            if stored_bucket == bucket then
              current_count = stored_count
              if stored_previous_bucket == previous_bucket then
                previous_count = stored_previous_count
              end
            elseif stored_bucket == previous_bucket then
              previous_count = stored_count
            end

            -- Weight the previous bucket by how much of it overlaps the current window.
            local previous_weight = previous_count * ((window - elapsed) / window)
            local estimated = current_count + previous_weight
            local allowed = 0

            -- This algorithm is approximate: compare the weighted estimate to the limit.
            if estimated < limit then
              allowed = 1
              current_count = current_count + 1
            end

            local new_estimated = current_count + previous_weight

            -- Persist the compact bucket state in a single Redis hash.
            redis.call('HSET', KEYS[1],
              'bucket', bucket,
              'count', current_count,
              'previousBucket', previous_bucket,
              'previousCount', previous_count)

            -- Keep two windows so the previous bucket can be weighted.
            redis.call('PEXPIRE', KEYS[1], window * 2)

            local remaining = math.floor(limit - new_estimated)
            if remaining < 0 then
              remaining = 0
            end

            local retry = window - elapsed
            if retry < 1 then
              retry = 1
            end

            if allowed == 0 then
              if previous_count > 0 and current_count < limit then
                -- Estimate when the weighted previous bucket decays below the limit.
                local target_elapsed = window - (((limit - current_count) * window) / previous_count)
                retry = math.ceil(target_elapsed - elapsed + 1)
                if retry < 1 then
                  retry = 1
                end
                local max_retry = window - elapsed
                if retry > max_retry then
                  retry = max_retry
                end
              else
                retry = window - elapsed + 1
              end
            end

            -- Standard script response: allowed, limit, remaining, retry/reset millis.
            return { allowed, limit, remaining, math.ceil(retry) }
            """;

    public SlidingWindowCounterRateLimitStrategy() {
        super(SCRIPT);
    }

    @Override
    public RateLimitAlgorithm algorithm() {
        return RateLimitAlgorithm.SLIDING_WINDOW_COUNTER;
    }

    @Override
    public List<String> keys(RateLimitRequest request) {
        return List.of(baseKey(request) + ":counter");
    }
}
