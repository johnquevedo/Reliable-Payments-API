package com.reliablepayments.ratelimit;

import com.reliablepayments.common.error.ErrorCode;
import com.reliablepayments.common.web.ErrorResponseWriter;
import com.reliablepayments.security.MerchantPrincipal;
import com.reliablepayments.security.SecurityOrder;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Enforces a per-merchant rate limit on authenticated {@code /v1/**} requests.
 * Runs after authentication so the limit is keyed by the resolved merchant.
 * On breach it returns 429 with a {@code Retry-After} header; otherwise it adds
 * informational {@code X-RateLimit-*} headers and continues.
 */
@Component
@Order(SecurityOrder.RATE_LIMIT)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final String PROTECTED_PREFIX = "/v1/";

    private final RedisRateLimiter rateLimiter;
    private final RateLimitProperties properties;
    private final ErrorResponseWriter errorWriter;

    public RateLimitFilter(RedisRateLimiter rateLimiter, RateLimitProperties properties,
                           ErrorResponseWriter errorWriter) {
        this.rateLimiter = rateLimiter;
        this.properties = properties;
        this.errorWriter = errorWriter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !properties.enabled() || !request.getRequestURI().startsWith(PROTECTED_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Object attr = request.getAttribute(MerchantPrincipal.ATTRIBUTE);
        if (!(attr instanceof MerchantPrincipal principal)) {
            // Auth filter rejected or did not run; nothing to rate-limit per merchant.
            chain.doFilter(request, response);
            return;
        }

        RateLimitResult result = rateLimiter.check(
                principal.merchantId().toString(),
                properties.requestsPerWindow(),
                properties.windowSeconds());

        response.setHeader("X-RateLimit-Limit", String.valueOf(properties.requestsPerWindow()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(result.remaining()));

        if (!result.allowed()) {
            response.setHeader("Retry-After", String.valueOf(result.retryAfterSeconds()));
            errorWriter.write(response, ErrorCode.RATE_LIMITED, "Rate limit exceeded");
            return;
        }
        chain.doFilter(request, response);
    }
}
