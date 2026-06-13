package com.gaurav.dixit.distributedratelimitter.ratelimit.model;

import java.time.Duration;
import java.time.Instant;

public record RateLimitDecision(
        boolean allowed,
        int limit,
        long remaining,
        Duration retryAfter,
        Instant resetAt) {
}
