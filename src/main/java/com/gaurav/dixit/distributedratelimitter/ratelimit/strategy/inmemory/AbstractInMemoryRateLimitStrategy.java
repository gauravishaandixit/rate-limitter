package com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.inmemory;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Supplier;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitDecision;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitPolicy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;

abstract class AbstractInMemoryRateLimitStrategy<S> implements InMemoryRateLimitStrategy {

    private final ConcurrentMap<String, S> states = new ConcurrentHashMap<>();

    protected S stateFor(RateLimitRequest request, Supplier<S> stateFactory) {
        return states.computeIfAbsent(baseKey(request), key -> stateFactory.get());
    }

    protected RateLimitDecision decision(
            boolean allowed,
            RateLimitPolicy policy,
            long remaining,
            long retryAfterMillis,
            Instant now) {
        Duration retryAfter = Duration.ofMillis(Math.max(1L, retryAfterMillis));
        return new RateLimitDecision(
                allowed,
                policy.limit(),
                Math.max(0L, remaining),
                retryAfter,
                now.plus(retryAfter));
    }

    protected long windowMillis(RateLimitPolicy policy) {
        return Math.max(1L, policy.window().toMillis());
    }

    protected int burstCapacity(RateLimitPolicy policy) {
        return Math.max(1, policy.burstCapacity());
    }

    private String baseKey(RateLimitRequest request) {
        return "rate-limit:%s:%s:%s:%s".formatted(
                algorithm().configName(),
                request.userPlan().configName(),
                sha256Hex(request.route()),
                sha256Hex(request.clientId()));
    }

    private static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
