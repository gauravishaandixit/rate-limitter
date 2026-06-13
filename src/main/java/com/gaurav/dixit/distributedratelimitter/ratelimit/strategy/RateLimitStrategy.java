package com.gaurav.dixit.distributedratelimitter.ratelimit.strategy;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;

public interface RateLimitStrategy {

    RateLimitAlgorithm algorithm();
}
