package com.gaurav.dixit.distributedratelimitter.ratelimit.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;

import com.gaurav.dixit.distributedratelimitter.ratelimit.factory.redis.RedisRateLimitStrategyFactory;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitDecision;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitPolicy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.UserPlan;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.redis.FixedWindowRateLimitStrategy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.redis.LeakyBucketRateLimitStrategy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.redis.RedisRateLimitStrategy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.redis.SlidingWindowCounterRateLimitStrategy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.redis.SlidingWindowLogRateLimitStrategy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.redis.TokenBucketRateLimitStrategy;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class RedisRateLimiterTests {

    private final StringRedisTemplate redisTemplate = org.mockito.Mockito.mock(StringRedisTemplate.class);
    private final RedisRateLimiter rateLimiter = new RedisRateLimiter(
            redisTemplate,
            new RedisRateLimitStrategyFactory(strategies()));

    @ParameterizedTest
    @EnumSource(RateLimitAlgorithm.class)
    @SuppressWarnings({"unchecked", "rawtypes"})
    void usesConfiguredAlgorithm(RateLimitAlgorithm algorithm) {
        RateLimitRequest request = new RateLimitRequest(
                "client-1",
                "GET /api/limited",
                UserPlan.PREMIUM,
                new RateLimitPolicy(
                algorithm,
                5,
                Duration.ofMinutes(1),
                        10));
        when(redisTemplate.execute(
                any(RedisScript.class),
                anyList(),
                eq("5"),
                eq("60000"),
                eq("10")))
                .thenReturn(List.of(1L, 5L, 4L, 1000L));

        RateLimitDecision decision = rateLimiter.isAllowed(request);

        ArgumentCaptor<List<String>> keysCaptor = ArgumentCaptor.forClass(List.class);
        verify(redisTemplate).execute(
                any(RedisScript.class),
                keysCaptor.capture(),
                eq("5"),
                eq("60000"),
                eq("10"));
        assertThat(decision.allowed()).isTrue();
        assertThat(decision.limit()).isEqualTo(5);
        assertThat(decision.remaining()).isEqualTo(4);
        assertThat(decision.retryAfter()).isEqualTo(Duration.ofSeconds(1));
        assertThat(keysCaptor.getValue().getFirst()).contains(algorithm.configName());
        assertThat(keysCaptor.getValue().getFirst()).contains(UserPlan.PREMIUM.configName());
        assertThat(keysCaptor.getValue()).hasSize(expectedKeyCount(algorithm));
    }

    private int expectedKeyCount(RateLimitAlgorithm algorithm) {
        return switch (algorithm) {
            case SLIDING_WINDOW_LOG -> 2;
            case FIXED_WINDOW, SLIDING_WINDOW_COUNTER, TOKEN_BUCKET, LEAKY_BUCKET -> 1;
        };
    }

    private List<RedisRateLimitStrategy> strategies() {
        return List.of(
                new FixedWindowRateLimitStrategy(),
                new SlidingWindowLogRateLimitStrategy(),
                new SlidingWindowCounterRateLimitStrategy(),
                new TokenBucketRateLimitStrategy(),
                new LeakyBucketRateLimitStrategy());
    }
}
