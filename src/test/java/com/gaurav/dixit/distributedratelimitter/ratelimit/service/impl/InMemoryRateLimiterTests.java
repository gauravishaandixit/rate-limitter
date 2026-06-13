package com.gaurav.dixit.distributedratelimitter.ratelimit.service.impl;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import com.gaurav.dixit.distributedratelimitter.ratelimit.factory.inmemory.InMemoryRateLimitStrategyFactory;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitDecision;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitPolicy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.UserPlan;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.inmemory.FixedWindowRateLimitStrategy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.inmemory.InMemoryRateLimitStrategy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.inmemory.LeakyBucketRateLimitStrategy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.inmemory.SlidingWindowCounterRateLimitStrategy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.inmemory.SlidingWindowLogRateLimitStrategy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.inmemory.TokenBucketRateLimitStrategy;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class InMemoryRateLimiterTests {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
    private final InMemoryRateLimiter rateLimiter = new InMemoryRateLimiter(
            new InMemoryRateLimitStrategyFactory(strategies()),
            clock);

    @ParameterizedTest
    @EnumSource(RateLimitAlgorithm.class)
    void enforcesLimitWithoutRedis(RateLimitAlgorithm algorithm) {
        RateLimitRequest request = request("client-1", algorithm);

        RateLimitDecision first = rateLimiter.isAllowed(request);
        RateLimitDecision second = rateLimiter.isAllowed(request);
        RateLimitDecision third = rateLimiter.isAllowed(request);

        assertThat(first.allowed()).isTrue();
        assertThat(first.remaining()).isEqualTo(1);
        assertThat(second.allowed()).isTrue();
        assertThat(second.remaining()).isZero();
        assertThat(third.allowed()).isFalse();
        assertThat(third.remaining()).isZero();
        assertThat(third.retryAfter()).isPositive();
    }

    @ParameterizedTest
    @EnumSource(RateLimitAlgorithm.class)
    void keepsClientStateIsolated(RateLimitAlgorithm algorithm) {
        RateLimitRequest firstClient = request("client-1", algorithm);
        RateLimitRequest secondClient = request("client-2", algorithm);

        assertThat(rateLimiter.isAllowed(firstClient).allowed()).isTrue();
        assertThat(rateLimiter.isAllowed(firstClient).allowed()).isTrue();
        assertThat(rateLimiter.isAllowed(firstClient).allowed()).isFalse();

        assertThat(rateLimiter.isAllowed(secondClient).allowed()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(RateLimitAlgorithm.class)
    void allowsRequestsAfterWindowAdvances(RateLimitAlgorithm algorithm) {
        RateLimitRequest request = request("client-1", algorithm);
        assertThat(rateLimiter.isAllowed(request).allowed()).isTrue();
        assertThat(rateLimiter.isAllowed(request).allowed()).isTrue();
        assertThat(rateLimiter.isAllowed(request).allowed()).isFalse();

        clock.advance(Duration.ofMillis(60_001));

        assertThat(rateLimiter.isAllowed(request).allowed()).isTrue();
    }

    private RateLimitRequest request(String clientId, RateLimitAlgorithm algorithm) {
        return new RateLimitRequest(
                clientId,
                "GET /api/limited",
                UserPlan.FREE,
                new RateLimitPolicy(
                        algorithm,
                        2,
                        Duration.ofMinutes(1),
                        2));
    }

    private List<InMemoryRateLimitStrategy> strategies() {
        return List.of(
                new FixedWindowRateLimitStrategy(),
                new SlidingWindowLogRateLimitStrategy(),
                new SlidingWindowCounterRateLimitStrategy(),
                new TokenBucketRateLimitStrategy(),
                new LeakyBucketRateLimitStrategy());
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }
    }
}
