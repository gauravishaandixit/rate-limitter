package com.gaurav.dixit.distributedratelimitter.ratelimit.model;

import java.util.Locale;

public enum RateLimitAlgorithm {
    FIXED_WINDOW,
    SLIDING_WINDOW_LOG,
    SLIDING_WINDOW_COUNTER,
    TOKEN_BUCKET,
    LEAKY_BUCKET;

    public String configName() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
