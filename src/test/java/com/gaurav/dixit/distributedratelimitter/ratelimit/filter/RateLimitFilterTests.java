package com.gaurav.dixit.distributedratelimitter.ratelimit.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.gaurav.dixit.distributedratelimitter.ratelimit.config.RateLimiterProperties;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitAlgorithm;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitDecision;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimiterBackend;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.UserPlan;
import com.gaurav.dixit.distributedratelimitter.ratelimit.service.RateLimiter;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterTests {

    private final RateLimiterProperties properties = new RateLimiterProperties(
            true,
            RateLimiterBackend.REDIS,
            RateLimitAlgorithm.FIXED_WINDOW,
            5,
            Duration.ofMinutes(1),
            5,
            "X-Api-Key",
            "X-User-Plan",
            UserPlan.FREE,
            Map.of(
                    UserPlan.FREE, new RateLimiterProperties.PlanLimitProperties(
                            null, 5, Duration.ofMinutes(1), 5),
                    UserPlan.PREMIUM, new RateLimiterProperties.PlanLimitProperties(
                            null, 50, Duration.ofMinutes(1), 50)),
            false,
            List.of("/api/limited"));

    private final RateLimiter rateLimiter = org.mockito.Mockito.mock(RateLimiter.class);
    private final RateLimitFilter filter = new RateLimitFilter(rateLimiter, properties);

    @Test
    void skipsPathsThatAreNotIncluded() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/unlimited");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isSameAs(request);
        verify(rateLimiter, never()).isAllowed(any());
    }

    @Test
    void letsAllowedRequestsContinue() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/limited");
        request.addHeader("X-Api-Key", "customer-123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        RateLimitDecision decision = new RateLimitDecision(
                true,
                5,
                4,
                Duration.ofSeconds(60),
                Instant.now().plusSeconds(60));
        when(rateLimiter.isAllowed(any()))
                .thenReturn(decision);

        filter.doFilter(request, response, chain);

        ArgumentCaptor<RateLimitRequest> requestCaptor = ArgumentCaptor.forClass(RateLimitRequest.class);
        verify(rateLimiter).isAllowed(requestCaptor.capture());
        assertThat(requestCaptor.getValue().clientId()).isEqualTo("customer-123");
        assertThat(requestCaptor.getValue().route()).isEqualTo("GET /api/limited");
        assertThat(requestCaptor.getValue().userPlan()).isEqualTo(UserPlan.FREE);
        assertThat(requestCaptor.getValue().policy().limit()).isEqualTo(5);
        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(response.getHeader("X-RateLimit-Plan")).isEqualTo("free");
        assertThat(response.getHeader("X-RateLimit-Algorithm")).isEqualTo("fixed-window");
        assertThat(response.getHeader("X-RateLimit-Limit")).isEqualTo("5");
        assertThat(response.getHeader("X-RateLimit-Remaining")).isEqualTo("4");
    }

    @Test
    void appliesPremiumPlanFromHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/limited");
        request.addHeader("X-Api-Key", "customer-123");
        request.addHeader("X-User-Plan", "premium");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        RateLimitDecision decision = new RateLimitDecision(
                true,
                50,
                49,
                Duration.ofSeconds(60),
                Instant.now().plusSeconds(60));
        when(rateLimiter.isAllowed(any()))
                .thenReturn(decision);

        filter.doFilter(request, response, chain);

        ArgumentCaptor<RateLimitRequest> requestCaptor = ArgumentCaptor.forClass(RateLimitRequest.class);
        verify(rateLimiter).isAllowed(requestCaptor.capture());
        assertThat(requestCaptor.getValue().userPlan()).isEqualTo(UserPlan.PREMIUM);
        assertThat(requestCaptor.getValue().policy().limit()).isEqualTo(50);
        assertThat(requestCaptor.getValue().policy().burstCapacity()).isEqualTo(50);
        assertThat(response.getHeader("X-RateLimit-Plan")).isEqualTo("premium");
        assertThat(response.getHeader("X-RateLimit-Limit")).isEqualTo("50");
    }

    @Test
    void rejectsRequestsWhenLimitIsExceeded() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/limited");
        request.addHeader("X-Api-Key", "customer-123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        RateLimitDecision decision = new RateLimitDecision(
                false,
                5,
                0,
                Duration.ofSeconds(42),
                Instant.now().plusSeconds(42));
        when(rateLimiter.isAllowed(any()))
                .thenReturn(decision);

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNull();
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("42");
        assertThat(response.getContentAsString()).contains("rate_limit_exceeded");
    }
}
