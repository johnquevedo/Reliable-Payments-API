package com.reliablepayments.webhook;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Webhook delivery configuration.
 *
 * @param enabled            master switch for emitting and delivering webhooks
 * @param pollIntervalMs     how often the delivery poller runs
 * @param maxAttempts        total delivery attempts before a webhook is EXHAUSTED
 * @param baseBackoffSeconds base for exponential backoff (base * 2^(attempt-1))
 * @param maxBackoffSeconds  cap on the computed backoff
 * @param batchSize          max events claimed per poll
 * @param leaseSeconds       how long a claimed event is hidden from other pollers
 * @param connectTimeoutMs   HTTP connect timeout
 * @param readTimeoutMs      HTTP read timeout
 * @param hmacSecret         secret used to sign payloads (HMAC-SHA256)
 */
@ConfigurationProperties(prefix = "app.webhook")
public record WebhookProperties(
        boolean enabled,
        long pollIntervalMs,
        int maxAttempts,
        int baseBackoffSeconds,
        int maxBackoffSeconds,
        int batchSize,
        int leaseSeconds,
        int connectTimeoutMs,
        int readTimeoutMs,
        String hmacSecret) {
}
