package com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.inmemory;

import java.time.Instant;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitDecision;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitPolicy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import org.springframework.stereotype.Component;

@Component("inMemoryTokenBucketRateLimitStrategy")
public class TokenBucketRateLimitStrategy extends AbstractInMemoryRateLimitStrategy<TokenBucketRateLimitStrategy.BucketState> {

    @Override
    public RateLimitAlgorithm algorithm() {
        return RateLimitAlgorithm.TOKEN_BUCKET;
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
                state.tokens = capacity;
                state.updatedAtMillis = nowMillis;
                state.initialized = true;
            }

            long elapsed = Math.max(0L, nowMillis - state.updatedAtMillis);
            double refill = (elapsed * policy.limit()) / (double) window;
            state.tokens = Math.min(capacity, state.tokens + refill);

            boolean allowed = false;
            if (state.tokens >= 1.0d) {
                allowed = true;
                state.tokens -= 1.0d;
            }
            state.updatedAtMillis = nowMillis;

            long remaining = (long) Math.floor(state.tokens);
            double retryAfterMillis = allowed
                    ? ((capacity - state.tokens) * window) / policy.limit()
                    : ((1.0d - state.tokens) * window) / policy.limit();

            return decision(allowed, policy, remaining, (long) Math.ceil(retryAfterMillis), now);
        }
    }

    static final class BucketState {

        private boolean initialized;
        private double tokens;
        private long updatedAtMillis;
    }
}
