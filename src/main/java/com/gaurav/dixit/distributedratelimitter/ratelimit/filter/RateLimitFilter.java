package com.gaurav.dixit.distributedratelimitter.ratelimit.filter;

import java.io.IOException;

import com.gaurav.dixit.distributedratelimitter.ratelimit.config.RateLimiterProperties;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitDecision;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitPolicy;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.RateLimitRequest;
import com.gaurav.dixit.distributedratelimitter.ratelimit.model.UserPlan;
import com.gaurav.dixit.distributedratelimitter.ratelimit.service.RateLimiter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiter rateLimiter;
    private final RateLimiterProperties properties;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public RateLimitFilter(RateLimiter rateLimiter, RateLimiterProperties properties) {
        this.rateLimiter = rateLimiter;
        this.properties = properties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!properties.enabled()) {
            return true;
        }

        String requestPath = applicationPath(request);
        return properties.includedPaths().stream()
                .noneMatch(pattern -> pathMatcher.match(pattern, requestPath));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        RateLimitDecision decision;
        UserPlan userPlan = userPlan(request);
        RateLimitPolicy policy = properties.policyFor(userPlan);
        RateLimitRequest rateLimitRequest = new RateLimitRequest(
                clientId(request),
                route(request),
                userPlan,
                policy);
        try {
            decision = rateLimiter.isAllowed(rateLimitRequest);
        } catch (RedisConnectionFailureException exception) {
            if (properties.allowOnRedisFailure()) {
                response.addHeader("X-RateLimit-Policy", "degraded-allow");
                filterChain.doFilter(request, response);
                return;
            }
            response.sendError(HttpStatus.SERVICE_UNAVAILABLE.value(), "Rate limiter is unavailable");
            return;
        }

        addRateLimitHeaders(response, decision, rateLimitRequest);
        if (decision.allowed()) {
            filterChain.doFilter(request, response);
            return;
        }

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType("application/json");
        response.getWriter().write("""
                {"error":"rate_limit_exceeded","message":"Too many requests","retryAfterSeconds":%d}
                """.formatted(retryAfterSeconds(decision)));
    }

    private String clientId(HttpServletRequest request) {
        if (StringUtils.hasText(properties.clientIdHeader())) {
            String headerValue = request.getHeader(properties.clientIdHeader());
            if (StringUtils.hasText(headerValue)) {
                return headerValue.split(",", 2)[0].trim();
            }
        }
        String remoteAddress = request.getRemoteAddr();
        if (StringUtils.hasText(remoteAddress)) {
            return remoteAddress;
        }
        return "unknown";
    }

    private UserPlan userPlan(HttpServletRequest request) {
        return UserPlan.from(request.getHeader(properties.userPlanHeader()), properties.defaultUserPlan());
    }

    private String route(HttpServletRequest request) {
        return request.getMethod() + " " + applicationPath(request);
    }

    private String applicationPath(HttpServletRequest request) {
        String requestUri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (StringUtils.hasText(contextPath) && requestUri.startsWith(contextPath)) {
            return requestUri.substring(contextPath.length());
        }
        return requestUri;
    }

    private void addRateLimitHeaders(
            HttpServletResponse response,
            RateLimitDecision decision,
            RateLimitRequest request) {
        response.setHeader("X-RateLimit-Plan", request.userPlan().configName());
        response.setHeader("X-RateLimit-Algorithm", request.policy().algorithm().configName());
        response.setHeader("X-RateLimit-Limit", Integer.toString(decision.limit()));
        response.setHeader("X-RateLimit-Remaining", Long.toString(decision.remaining()));
        response.setHeader("X-RateLimit-Reset", Long.toString(decision.resetAt().getEpochSecond()));
        if (!decision.allowed()) {
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(retryAfterSeconds(decision)));
        }
    }

    private long retryAfterSeconds(RateLimitDecision decision) {
        return Math.max(1L, (long) Math.ceil(decision.retryAfter().toMillis() / 1000.0));
    }
}
