package com.reliablepayments.webhook;

import org.springframework.stereotype.Component;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Exponential backoff with "equal jitter" (AWS-style), capped at a maximum.
 *
 * <p>For attempt {@code n} (1-based), the uncapped target is {@code base * 2^(n-1)}.
 * After capping at {@code maxBackoff}, the actual delay is half the target plus a
 * random amount up to the other half — spreading retries out to avoid a
 * thundering herd while keeping a sensible lower bound.
 */
@Component
public class BackoffCalculator {

    private final WebhookProperties properties;

    public BackoffCalculator(WebhookProperties properties) {
        this.properties = properties;
    }

    /** Delay in seconds before the given (1-based) attempt number. */
    public long delaySeconds(int attemptNumber) {
        double randomFraction = ThreadLocalRandom.current().nextDouble();
        return computeDelaySeconds(properties.baseBackoffSeconds(),
                properties.maxBackoffSeconds(), attemptNumber, randomFraction);
    }

    /**
     * Pure, deterministic core (jitter supplied as a fraction in [0,1)) so the
     * formula can be unit tested without randomness.
     */
    public static long computeDelaySeconds(int baseSeconds, int maxSeconds, int attemptNumber,
                                           double randomFraction) {
        if (attemptNumber < 1) {
            attemptNumber = 1;
        }
        // base * 2^(attemptNumber-1), guarding against overflow.
        double uncapped = (double) baseSeconds * Math.pow(2, attemptNumber - 1);
        double capped = Math.min(uncapped, maxSeconds);
        double half = capped / 2.0;
        double delay = half + randomFraction * half;
        return Math.round(delay);
    }
}
