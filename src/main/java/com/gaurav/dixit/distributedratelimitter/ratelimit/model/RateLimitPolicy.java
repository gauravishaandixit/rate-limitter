package com.gaurav.dixit.distributedratelimitter.ratelimit.model;

import java.time.Duration;

public record RateLimitPolicy(
        RateLimitAlgorithm algorithm,
        int limit,
        Duration window,
        int burstCapacity) {
}
