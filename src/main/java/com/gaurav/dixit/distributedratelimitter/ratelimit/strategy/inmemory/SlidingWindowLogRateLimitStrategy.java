package com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.inmemory;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitDecision;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitPolicy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import org.springframework.stereotype.Component;

@Component("inMemorySlidingWindowLogRateLimitStrategy")
public class SlidingWindowLogRateLimitStrategy extends AbstractInMemoryRateLimitStrategy<SlidingWindowLogRateLimitStrategy.LogState> {

    @Override
    public RateLimitAlgorithm algorithm() {
        return RateLimitAlgorithm.SLIDING_WINDOW_LOG;
    }

    @Override
    public RateLimitDecision isAllowed(RateLimitRequest request, Instant now) {
        RateLimitPolicy policy = request.policy();
        LogState state = stateFor(request, LogState::new);
        long nowMillis = now.toEpochMilli();
        long window = windowMillis(policy);
        long cutoff = nowMillis - window;

        synchronized (state) {
            while (!state.requestTimes.isEmpty() && state.requestTimes.peekFirst() <= cutoff) {
                state.requestTimes.removeFirst();
            }

            boolean allowed = state.requestTimes.size() < policy.limit();
            if (allowed) {
                state.requestTimes.addLast(nowMillis);
            }

            long remaining = policy.limit() - state.requestTimes.size();
            long retryAfterMillis = window;
            Long oldestRequestTime = state.requestTimes.peekFirst();
            if (oldestRequestTime != null) {
                retryAfterMillis = oldestRequestTime + window - nowMillis;
            }

            return decision(allowed, policy, remaining, retryAfterMillis, now);
        }
    }

    static final class LogState {

        private final Deque<Long> requestTimes = new ArrayDeque<>();
    }
}
