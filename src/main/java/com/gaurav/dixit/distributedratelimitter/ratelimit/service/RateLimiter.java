package com.gaurav.dixit.distributedratelimitter.ratelimit.service;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitDecision;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;

public interface RateLimiter {

    RateLimitDecision isAllowed(RateLimitRequest request);
}
