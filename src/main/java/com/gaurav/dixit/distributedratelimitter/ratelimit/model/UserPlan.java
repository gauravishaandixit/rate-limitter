package com.gaurav.dixit.distributedratelimitter.ratelimit.model;

import java.util.Arrays;
import java.util.Locale;

public enum UserPlan {
    FREE,
    PREMIUM;

    public String configName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static UserPlan from(String value, UserPlan fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String normalizedValue = value.trim().replace('-', '_').toUpperCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(plan -> plan.name().equals(normalizedValue))
                .findFirst()
                .orElse(fallback);
    }
}
