package com.gaurav.dixit.distributedratelimitter;

import static org.assertj.core.api.Assertions.assertThat;

import com.gaurav.dixit.distributedratelimitter.ratelimit.service.RateLimiter;
import com.gaurav.dixit.distributedratelimitter.ratelimit.service.impl.InMemoryRateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "rate-limiter.backend=in-memory")
class InMemoryRateLimiterApplicationTests {

    @Autowired
    private RateLimiter rateLimiter;

    @Test
    void contextLoadsWithInMemoryBackend() {
        assertThat(rateLimiter).isInstanceOf(InMemoryRateLimiter.class);
    }
}
