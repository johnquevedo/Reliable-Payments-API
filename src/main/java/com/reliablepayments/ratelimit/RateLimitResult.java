package com.reliablepayments.ratelimit;

/**
 * Outcome of a rate-limit check.
 *
 * @param allowed            whether the request is within the limit
 * @param currentCount       the request count in the current window (after this request)
 * @param limit              the configured limit
 * @param retryAfterSeconds  seconds until the window resets (only meaningful when not allowed)
 */
public record RateLimitResult(boolean allowed, long currentCount, int limit, long retryAfterSeconds) {

    public long remaining() {
        return Math.max(0, limit - currentCount);
    }
}
