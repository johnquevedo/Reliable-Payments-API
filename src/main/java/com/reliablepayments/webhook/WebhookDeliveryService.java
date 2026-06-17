package com.reliablepayments.webhook;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Asynchronous webhook delivery. A scheduled poller claims due events, delivers
 * each over HTTP (outside any DB transaction), and records the outcome. Failed
 * deliveries are retried later with exponential backoff until they succeed or
 * the attempt limit is reached.
 */
@Service
public class WebhookDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(WebhookDeliveryService.class);

    private final WebhookTransactionalStore store;
    private final WebhookSender sender;
    private final WebhookProperties properties;

    public WebhookDeliveryService(WebhookTransactionalStore store, WebhookSender sender,
                                  WebhookProperties properties) {
        this.store = store;
        this.sender = sender;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${app.webhook.poll-interval-ms}",
            initialDelayString = "${app.webhook.poll-interval-ms}")
    public void poll() {
        if (!properties.enabled()) {
            return;
        }
        try {
            deliverDueBatch();
        } catch (Exception e) {
            log.error("Webhook delivery poll failed", e);
        }
    }

    /**
     * Deliver one batch of due events. Returns the number successfully delivered.
     * Exposed for tests so delivery can be driven deterministically.
     */
    public int deliverDueBatch() {
        List<ClaimedWebhook> claimed = store.claimDue();
        int delivered = 0;
        for (ClaimedWebhook webhook : claimed) {
            DeliveryOutcome outcome = sender.deliver(webhook);
            store.finalizeAttempt(webhook.id(), outcome);
            if (outcome.success()) {
                delivered++;
            }
        }
        if (!claimed.isEmpty()) {
            log.info("Webhook batch: claimed {}, delivered {}", claimed.size(), delivered);
        }
        return delivered;
    }
}
