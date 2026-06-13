package com.gaurav.dixit.distributedratelimitter.ratelimit.config;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitPolicy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimiterBackend;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.UserPlan;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "rate-limiter")
public record RateLimiterProperties(
        boolean enabled,
        RateLimiterBackend backend,
        RateLimitAlgorithm algorithm,
        int limit,
        Duration window,
        int burstCapacity,
        String clientIdHeader,
        String userPlanHeader,
        UserPlan defaultUserPlan,
        Map<UserPlan, PlanLimitProperties> plans,
        boolean allowOnRedisFailure,
        List<String> includedPaths) {

    public RateLimiterProperties {
        if (backend == null) {
            backend = RateLimiterBackend.REDIS;
        }
        if (algorithm == null) {
            algorithm = RateLimitAlgorithm.FIXED_WINDOW;
        }
        if (limit <= 0) {
            limit = 100;
        }
        if (window == null || window.isZero() || window.isNegative()) {
            window = Duration.ofMinutes(1);
        }
        if (burstCapacity <= 0) {
            burstCapacity = limit;
        }
        if (clientIdHeader == null) {
            clientIdHeader = "";
        }
        if (userPlanHeader == null || userPlanHeader.isBlank()) {
            userPlanHeader = "X-User-Plan";
        }
        if (defaultUserPlan == null) {
            defaultUserPlan = UserPlan.FREE;
        }
        if (plans == null || plans.isEmpty()) {
            plans = Map.of(
                    UserPlan.FREE, new PlanLimitProperties(null, limit, window, burstCapacity),
                    UserPlan.PREMIUM, new PlanLimitProperties(null, limit * 10, window, burstCapacity * 10));
        } else {
            plans = Map.copyOf(plans);
        }
        if (includedPaths == null || includedPaths.isEmpty()) {
            includedPaths = List.of("/api/**");
        }
    }

    public RateLimitPolicy policyFor(UserPlan userPlan) {
        PlanLimitProperties plan = plans.getOrDefault(userPlan, plans.get(defaultUserPlan));
        if (plan == null) {
            return defaultPolicy();
        }

        RateLimitAlgorithm effectiveAlgorithm = plan.algorithm() == null ? algorithm : plan.algorithm();
        int effectiveLimit = positiveOrDefault(plan.limit(), limit);
        Duration effectiveWindow = validWindowOrDefault(plan.window(), window);
        int effectiveBurstCapacity = positiveOrDefault(plan.burstCapacity(), effectiveLimit);
        return new RateLimitPolicy(effectiveAlgorithm, effectiveLimit, effectiveWindow, effectiveBurstCapacity);
    }

    private RateLimitPolicy defaultPolicy() {
        return new RateLimitPolicy(algorithm, limit, window, burstCapacity);
    }

    private int positiveOrDefault(Integer value, int fallback) {
        return value == null || value <= 0 ? fallback : value;
    }

    private Duration validWindowOrDefault(Duration value, Duration fallback) {
        return value == null || value.isZero() || value.isNegative() ? fallback : value;
    }

    public record PlanLimitProperties(
            RateLimitAlgorithm algorithm,
            Integer limit,
            Duration window,
            Integer burstCapacity) {
    }
}
