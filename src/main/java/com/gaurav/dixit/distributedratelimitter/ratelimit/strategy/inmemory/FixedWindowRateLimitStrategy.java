package com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.inmemory;

import java.time.Instant;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitDecision;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitPolicy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import org.springframework.stereotype.Component;

@Component("inMemoryFixedWindowRateLimitStrategy")
public class FixedWindowRateLimitStrategy extends AbstractInMemoryRateLimitStrategy<FixedWindowRateLimitStrategy.WindowState> {

    @Override
    public RateLimitAlgorithm algorithm() {
        return RateLimitAlgorithm.FIXED_WINDOW;
    }

    @Override
    public RateLimitDecision isAllowed(RateLimitRequest request, Instant now) {
        RateLimitPolicy policy = request.policy();
        WindowState state = stateFor(request, WindowState::new);
        long nowMillis = now.toEpochMilli();
        long window = windowMillis(policy);

        synchronized (state) {
            if (state.windowStartMillis < 0 || nowMillis >= state.windowStartMillis + window) {
                state.windowStartMillis = nowMillis;
                state.count = 0;
            }

            state.count++;
            boolean allowed = state.count <= policy.limit();
            long remaining = policy.limit() - state.count;
            long retryAfterMillis = state.windowStartMillis + window - nowMillis;

            return decision(allowed, policy, remaining, retryAfterMillis, now);
        }
    }

    static final class WindowState {

        private long windowStartMillis = -1;
        private long count;
    }
}
