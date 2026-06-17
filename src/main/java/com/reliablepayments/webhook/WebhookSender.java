package com.reliablepayments.webhook;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

/**
 * Performs the outbound HTTP POST for a webhook, attaching the HMAC signature
 * and related headers. Never throws on delivery failure: it translates timeouts,
 * connection errors, and non-2xx responses into a {@link DeliveryOutcome} so the
 * caller can record the attempt and schedule a retry.
 */
@Component
public class WebhookSender {

    private static final Logger log = LoggerFactory.getLogger(WebhookSender.class);

    private final WebhookSigner signer;
    private final WebhookProperties properties;
    private final HttpClient httpClient;

    public WebhookSender(WebhookSigner signer, WebhookProperties properties) {
        this.signer = signer;
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.connectTimeoutMs()))
                .build();
    }

    public DeliveryOutcome deliver(ClaimedWebhook webhook) {
        long started = System.nanoTime();
        long timestamp = Instant.now().getEpochSecond();
        String signature = signer.sign(timestamp, webhook.payload());

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(webhook.targetUrl()))
                    .timeout(Duration.ofMillis(properties.readTimeoutMs()))
                    .header("Content-Type", "application/json")
                    .header("X-Webhook-Id", webhook.id().toString())
                    .header("X-Webhook-Event", webhook.eventType())
                    .header("X-Webhook-Timestamp", String.valueOf(timestamp))
                    .header("X-Webhook-Signature", "sha256=" + signature)
                    .POST(HttpRequest.BodyPublishers.ofString(webhook.payload()))
                    .build();

            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            long durationMs = elapsedMs(started);
            int status = response.statusCode();
            boolean success = status >= 200 && status < 300;
            if (!success) {
                log.warn("Webhook {} returned non-2xx status {}", webhook.id(), status);
            }
            return new DeliveryOutcome(success, status, success ? null : "HTTP " + status, durationMs);
        } catch (Exception e) {
            long durationMs = elapsedMs(started);
            log.warn("Webhook {} delivery failed: {}", webhook.id(), e.toString());
            return new DeliveryOutcome(false, null, e.getClass().getSimpleName() + ": " + e.getMessage(), durationMs);
        }
    }

    private static long elapsedMs(long startedNanos) {
        return (System.nanoTime() - startedNanos) / 1_000_000;
    }
}
