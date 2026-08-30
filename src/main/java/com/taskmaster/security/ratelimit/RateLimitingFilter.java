package com.taskmaster.security.ratelimit;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Simple in-memory token-bucket rate limiter (bucket4j) applied to the auth endpoints most
 * exposed to credential-stuffing/brute-force abuse. Keyed by client IP + path so one abusive
 * client cannot exhaust another's budget. Single-instance only by design (see CacheConfig notes
 * on the Redis migration trigger for multi-instance deployments).
 */
@Order(2)
@Component
@RequiredArgsConstructor
public class RateLimitingFilter extends OncePerRequestFilter {

    private final RateLimitProperties properties;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    private static final Map<String, Function<RateLimitProperties, RateLimitProperties.Rule>> RULES = Map.of(
            "/api/v1/auth/login", RateLimitProperties::getLogin,
            "/api/v1/auth/register", RateLimitProperties::getRegister
    );

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        var ruleSupplier = RULES.get(path);
        if (ruleSupplier == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String key = path + ":" + clientIp(request);
        Bucket bucket = buckets.computeIfAbsent(key, k -> newBucket(ruleSupplier.apply(properties)));

        if (bucket.tryConsume(1)) {
            filterChain.doFilter(request, response);
        } else {
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            response.setContentType("application/problem+json");
            response.getWriter().write(
                    "{\"title\":\"Too Many Requests\",\"status\":429,"
                            + "\"detail\":\"Rate limit exceeded. Please try again later.\"}");
        }
    }

    private Bucket newBucket(RateLimitProperties.Rule rule) {
        Bandwidth limit = Bandwidth.classic(rule.getCapacity(),
                Refill.greedy(rule.getRefillPerMinute(), Duration.ofMinutes(1)));
        return Bucket.builder().addLimit(limit).build();
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
