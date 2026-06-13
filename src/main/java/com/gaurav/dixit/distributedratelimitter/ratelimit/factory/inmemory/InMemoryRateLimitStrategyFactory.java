package com.gaurav.dixit.distributedratelimitter.ratelimit.factory.inmemory;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.inmemory.InMemoryRateLimitStrategy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "rate-limiter", name = "backend", havingValue = "in-memory")
public class InMemoryRateLimitStrategyFactory {

    private final Map<RateLimitAlgorithm, InMemoryRateLimitStrategy> strategies;

    public InMemoryRateLimitStrategyFactory(List<InMemoryRateLimitStrategy> strategies) {
        EnumMap<RateLimitAlgorithm, InMemoryRateLimitStrategy> mappedStrategies =
                new EnumMap<>(RateLimitAlgorithm.class);
        for (InMemoryRateLimitStrategy strategy : strategies) {
            InMemoryRateLimitStrategy existing = mappedStrategies.put(strategy.algorithm(), strategy);
            if (existing != null) {
                throw new IllegalStateException("Duplicate rate limit strategy for " + strategy.algorithm());
            }
        }

        EnumSet<RateLimitAlgorithm> missingAlgorithms = EnumSet.allOf(RateLimitAlgorithm.class);
        missingAlgorithms.removeAll(mappedStrategies.keySet());
        if (!missingAlgorithms.isEmpty()) {
            throw new IllegalStateException("Missing rate limit strategies for " + missingAlgorithms);
        }

        this.strategies = Map.copyOf(mappedStrategies);
    }

    public InMemoryRateLimitStrategy get(RateLimitAlgorithm algorithm) {
        InMemoryRateLimitStrategy strategy = strategies.get(algorithm);
        if (strategy == null) {
            throw new IllegalArgumentException("Unsupported rate limit algorithm: " + algorithm);
        }
        return strategy;
    }
}
