package com.reliablepayments.webhook;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Transactional boundary for webhook delivery. Kept separate from the
 * orchestrating service so its {@code @Transactional} methods are invoked
 * through the Spring proxy (self-invocation would bypass it). The HTTP call
 * deliberately happens between {@link #claimDue()} and {@link #finalizeAttempt}
 * — never while holding a database lock.
 */
@Component
public class WebhookTransactionalStore {

    private final WebhookEventRepository events;
    private final WebhookAttemptRepository attempts;
    private final BackoffCalculator backoff;
    private final WebhookProperties properties;

    public WebhookTransactionalStore(WebhookEventRepository events, WebhookAttemptRepository attempts,
                                     BackoffCalculator backoff, WebhookProperties properties) {
        this.events = events;
        this.attempts = attempts;
        this.backoff = backoff;
        this.properties = properties;
    }

    /**
     * Claim a batch of due events (FOR UPDATE SKIP LOCKED) and lease them by
     * pushing {@code next_attempt_at} into the future so no other poller picks
     * them up while this one delivers.
     */
    @Transactional
    public List<ClaimedWebhook> claimDue() {
        Instant now = Instant.now();
        List<WebhookEvent> due = events.claimDue(now, properties.batchSize());
        Instant leaseUntil = now.plusSeconds(properties.leaseSeconds());
        return due.stream().map(event -> {
            event.lease(leaseUntil);
            return new ClaimedWebhook(event.getId(), event.getEventType(),
                    event.getTargetUrl(), event.getPayload(), event.getAttemptCount());
        }).toList();
    }

    /**
     * Record the outcome of a delivery attempt and either mark the event
     * DELIVERED, schedule the next retry with backoff, or mark it EXHAUSTED.
     */
    @Transactional
    public void finalizeAttempt(UUID eventId, DeliveryOutcome outcome) {
        WebhookEvent event = events.findById(eventId)
                .orElseThrow(() -> new IllegalStateException("Webhook event vanished: " + eventId));

        int attemptNo = event.getAttemptCount() + 1;
        Instant now = Instant.now();

        if (outcome.success()) {
            event.recordDelivered(now);
            attempts.save(WebhookAttempt.of(eventId, attemptNo, WebhookAttempt.Outcome.DELIVERED,
                    outcome.responseStatus(), null, outcome.durationMs()));
        } else {
            Instant nextAttemptAt = now.plusSeconds(backoff.delaySeconds(attemptNo));
            event.recordFailure(nextAttemptAt, properties.maxAttempts());
            attempts.save(WebhookAttempt.of(eventId, attemptNo, WebhookAttempt.Outcome.FAILED,
                    outcome.responseStatus(), outcome.error(), outcome.durationMs()));
        }
    }
}
