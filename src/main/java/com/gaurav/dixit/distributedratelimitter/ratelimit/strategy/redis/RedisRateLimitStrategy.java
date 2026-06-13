package com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.redis;

import java.util.List;

import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import com.gaurav.dixit.distributedratelimitter.ratelimit.strategy.RateLimitStrategy;
import org.springframework.data.redis.core.script.RedisScript;

public interface RedisRateLimitStrategy extends RateLimitStrategy {

    RedisScript<List> script();

    List<String> keys(RateLimitRequest request);
}
