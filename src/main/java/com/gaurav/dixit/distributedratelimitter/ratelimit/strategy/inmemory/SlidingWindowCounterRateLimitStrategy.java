package com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.inmemory;

import java.time.Instant;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitDecision;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitPolicy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import org.springframework.stereotype.Component;

@Component("inMemorySlidingWindowCounterRateLimitStrategy")
public class SlidingWindowCounterRateLimitStrategy extends AbstractInMemoryRateLimitStrategy<SlidingWindowCounterRateLimitStrategy.CounterState> {

    @Override
    public RateLimitAlgorithm algorithm() {
        return RateLimitAlgorithm.SLIDING_WINDOW_COUNTER;
    }

    @Override
    public RateLimitDecision isAllowed(RateLimitRequest request, Instant now) {
        RateLimitPolicy policy = request.policy();
        CounterState state = stateFor(request, CounterState::new);
        long nowMillis = now.toEpochMilli();
        long window = windowMillis(policy);
        long bucket = Math.floorDiv(nowMillis, window);
        long elapsed = nowMillis - (bucket * window);
        long previousBucket = bucket - 1;

        synchronized (state) {
            long currentCount = 0;
            long previousCount = 0;

            if (state.bucket == bucket) {
                currentCount = state.count;
                if (state.previousBucket == previousBucket) {
                    previousCount = state.previousCount;
                }
            } else if (state.bucket == previousBucket) {
                previousCount = state.count;
            }

            double previousWeight = previousCount * ((window - elapsed) / (double) window);
            double estimated = currentCount + previousWeight;
            boolean allowed = false;

            if (estimated < policy.limit()) {
                allowed = true;
                currentCount++;
            }

            double newEstimated = currentCount + previousWeight;
            state.bucket = bucket;
            state.count = currentCount;
            state.previousBucket = previousBucket;
            state.previousCount = previousCount;

            long remaining = (long) Math.floor(policy.limit() - newEstimated);
            double retryAfterMillis = window - elapsed;
            if (retryAfterMillis < 1) {
                retryAfterMillis = 1;
            }

            if (!allowed) {
                if (previousCount > 0 && currentCount < policy.limit()) {
                    double targetElapsed = window - (((policy.limit() - currentCount) * (double) window) / previousCount);
                    retryAfterMillis = Math.ceil(targetElapsed - elapsed + 1);
                    if (retryAfterMillis < 1) {
                        retryAfterMillis = 1;
                    }
                    double maxRetry = window - elapsed;
                    if (retryAfterMillis > maxRetry) {
                        retryAfterMillis = maxRetry;
                    }
                } else {
                    retryAfterMillis = window - elapsed + 1;
                }
            }

            return decision(allowed, policy, remaining, (long) Math.ceil(retryAfterMillis), now);
        }
    }

    static final class CounterState {

        private long bucket = -1;
        private long count;
        private long previousBucket = -1;
        private long previousCount;
    }
}
