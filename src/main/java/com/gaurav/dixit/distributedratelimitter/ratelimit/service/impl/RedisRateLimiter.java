package com.gaurav.dixit.distributedratelimitter.ratelimit.service.impl;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.gaurav.dixit.distributedratelimitter.ratelimit.factory.redis.RedisRateLimitStrategyFactory;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitDecision;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitPolicy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import com.gaurav.dixit.distributedratelimitter.ratelimit.service.RateLimiter;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.redis.RedisRateLimitStrategy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "rate-limiter", name = "backend", havingValue = "redis", matchIfMissing = true)
public class RedisRateLimiter implements RateLimiter {

    private final StringRedisTemplate redisTemplate;
    private final RedisRateLimitStrategyFactory strategyFactory;

    public RedisRateLimiter(StringRedisTemplate redisTemplate, RedisRateLimitStrategyFactory strategyFactory) {
        this.redisTemplate = redisTemplate;
        this.strategyFactory = strategyFactory;
    }

    @Override
    public RateLimitDecision isAllowed(RateLimitRequest request) {
        RateLimitPolicy policy = request.policy();
        RedisRateLimitStrategy strategy = strategyFactory.get(policy.algorithm());
        List<?> result = redisTemplate.execute(
                strategy.script(),
                strategy.keys(request),
                Integer.toString(policy.limit()),
                Long.toString(policy.window().toMillis()),
                Integer.toString(policy.burstCapacity()));

        if (result == null || result.size() < 4) {
            throw new IllegalStateException("Redis rate limit script returned no result");
        }

        boolean allowed = asLong(result.get(0)) == 1L;
        int limit = Math.toIntExact(asLong(result.get(1)));
        long remaining = asLong(result.get(2));
        Duration retryAfter = Duration.ofMillis(Math.max(1L, asLong(result.get(3))));
        Instant resetAt = Instant.now().plus(retryAfter);

        return new RateLimitDecision(allowed, limit, remaining, retryAfter, resetAt);
    }

    private static long asLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        String text = value.toString();
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException exception) {
            return Math.round(Double.parseDouble(text));
        }
    }
}
