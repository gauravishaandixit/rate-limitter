package com.gaurav.dixit.distributedratelimitter.ratelimit.model;

public record RateLimitRequest(
        String clientId,
        String route,
        UserPlan userPlan,
        RateLimitPolicy policy) {
}
