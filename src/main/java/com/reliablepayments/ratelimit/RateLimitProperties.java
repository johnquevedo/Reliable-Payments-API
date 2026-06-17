package com.reliablepayments.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Per-merchant rate-limit configuration.
 *
 * @param enabled            whether rate limiting is applied
 * @param requestsPerWindow  max requests allowed per window per merchant
 * @param windowSeconds      length of the fixed window in seconds
 */
@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(boolean enabled, int requestsPerWindow, int windowSeconds) {
}
