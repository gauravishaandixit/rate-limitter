package com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.inmemory;

import java.time.Instant;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitDecision;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.RateLimitStrategy;

public interface InMemoryRateLimitStrategy extends RateLimitStrategy {

    RateLimitDecision isAllowed(RateLimitRequest request, Instant now);
}
