package com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.redis;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import org.springframework.data.redis.core.script.RedisScript;

abstract class AbstractRedisRateLimitStrategy implements RedisRateLimitStrategy {

    private final RedisScript<List> script;

    protected AbstractRedisRateLimitStrategy(String script) {
        this.script = RedisScript.of(script, List.class);
    }

    @Override
    public RedisScript<List> script() {
        return script;
    }

    protected String baseKey(RateLimitRequest request) {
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
