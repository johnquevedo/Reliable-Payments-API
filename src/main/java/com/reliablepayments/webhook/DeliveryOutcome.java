package com.reliablepayments.webhook;

/**
 * Result of a single HTTP delivery attempt.
 */
public record DeliveryOutcome(boolean success, Integer responseStatus, String error, long durationMs) {
}
