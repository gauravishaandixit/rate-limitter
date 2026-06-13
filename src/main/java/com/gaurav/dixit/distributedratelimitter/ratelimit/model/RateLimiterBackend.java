package com.gaurav.dixit.distributedratelimitter.ratelimit.model;

import java.util.Locale;

public enum RateLimiterBackend {
    REDIS,
    IN_MEMORY;

    public String configName() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
