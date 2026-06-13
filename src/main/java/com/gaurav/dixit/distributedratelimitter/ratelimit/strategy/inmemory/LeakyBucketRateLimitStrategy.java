package com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.inmemory;

import java.time.Instant;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitDecision;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitPolicy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import org.springframework.stereotype.Component;

@Component("inMemoryLeakyBucketRateLimitStrategy")
public class LeakyBucketRateLimitStrategy extends AbstractInMemoryRateLimitStrategy<LeakyBucketRateLimitStrategy.BucketState> {

    @Override
    public RateLimitAlgorithm algorithm() {
        return RateLimitAlgorithm.LEAKY_BUCKET;
    }

    @Override
    public RateLimitDecision isAllowed(RateLimitRequest request, Instant now) {
        RateLimitPolicy policy = request.policy();
        BucketState state = stateFor(request, BucketState::new);
        long nowMillis = now.toEpochMilli();
        long window = windowMillis(policy);
        int capacity = burstCapacity(policy);

        synchronized (state) {
            if (!state.initialized) {
                state.updatedAtMillis = nowMillis;
                state.initialized = true;
            }

            long elapsed = Math.max(0L, nowMillis - state.updatedAtMillis);
            double leaked = (elapsed * policy.limit()) / (double) window;
            state.water = Math.max(0.0d, state.water - leaked);

            boolean allowed = false;
            if (state.water + 1.0d <= capacity) {
                allowed = true;
                state.water += 1.0d;
            }
            state.updatedAtMillis = nowMillis;

            long remaining = (long) Math.floor(capacity - state.water);
            double retryAfterMillis = allowed
                    ? (state.water * window) / policy.limit()
                    : ((state.water + 1.0d - capacity) * window) / policy.limit();

            return decision(allowed, policy, remaining, (long) Math.ceil(retryAfterMillis), now);
        }
    }

    static final class BucketState {

        private boolean initialized;
        private double water;
        private long updatedAtMillis;
    }
}
