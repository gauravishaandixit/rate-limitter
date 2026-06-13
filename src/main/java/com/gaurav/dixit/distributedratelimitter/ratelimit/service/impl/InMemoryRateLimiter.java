package com.gaurav.dixit.distributedratelimitter.ratelimit.service.impl;

import java.time.Clock;
import java.time.Instant;

import com.gaurav.dixit.distributedratelimitter.ratelimit.factory.inmemory.InMemoryRateLimitStrategyFactory;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitDecision;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitPolicy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import com.gaurav.dixit.distributedratelimitter.ratelimit.service.RateLimiter;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.inmemory.InMemoryRateLimitStrategy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "rate-limiter", name = "backend", havingValue = "in-memory")
public class InMemoryRateLimiter implements RateLimiter {

    private final InMemoryRateLimitStrategyFactory strategyFactory;
    private final Clock clock;

    @Autowired
    public InMemoryRateLimiter(InMemoryRateLimitStrategyFactory strategyFactory) {
        this(strategyFactory, Clock.systemUTC());
    }

    InMemoryRateLimiter(InMemoryRateLimitStrategyFactory strategyFactory, Clock clock) {
        this.strategyFactory = strategyFactory;
        this.clock = clock;
    }

    @Override
    public RateLimitDecision isAllowed(RateLimitRequest request) {
        RateLimitPolicy policy = request.policy();
        InMemoryRateLimitStrategy strategy = strategyFactory.get(policy.algorithm());
        Instant now = Instant.now(clock);
        return strategy.isAllowed(request, now);
    }
}
