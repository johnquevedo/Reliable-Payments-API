package com.reliablepayments.webhook;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reliablepayments.merchant.Merchant;
import com.reliablepayments.merchant.MerchantRepository;
import com.reliablepayments.payment.domain.PaymentState;
import com.reliablepayments.payment.persistence.Payment;
import com.reliablepayments.payment.web.dto.PaymentResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Writes webhook events into the outbox table. Called from within the payment
 * service's transaction, so an event is persisted atomically with the state
 * change that produced it: either both commit or neither does. Delivery is a
 * separate, asynchronous concern ({@link WebhookDeliveryService}).
 */
@Component
public class WebhookEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(WebhookEventPublisher.class);

    private final WebhookEventRepository events;
    private final MerchantRepository merchants;
    private final WebhookProperties properties;
    private final ObjectMapper objectMapper;

    public WebhookEventPublisher(WebhookEventRepository events, MerchantRepository merchants,
                                 WebhookProperties properties, ObjectMapper objectMapper) {
        this.events = events;
        this.merchants = merchants;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /** Envelope serialized as the webhook payload (and signed for delivery). */
    public record WebhookEnvelope(String id, String type, Instant createdAt, PaymentResponse data) {
    }

    public void publish(Payment payment, String eventType) {
        if (!properties.enabled()) {
            return;
        }
        Merchant merchant = merchants.findById(payment.getMerchantId()).orElse(null);
        if (merchant == null || merchant.getWebhookUrl() == null || merchant.getWebhookUrl().isBlank()) {
            return; // nothing to deliver to
        }

        Instant now = Instant.now();
        UUID eventId = UUID.randomUUID();
        WebhookEnvelope envelope = new WebhookEnvelope(
                eventId.toString(), eventType, now, PaymentResponse.from(payment));
        String payload = serialize(envelope);

        WebhookEvent event = WebhookEvent.create(
                eventId, payment.getMerchantId(), payment.getId(), eventType,
                payload, merchant.getWebhookUrl(), now);
        events.save(event);
        log.info("Queued webhook event {} ({}) for payment {}", eventId, eventType, payment.getId());
    }

    /** Map a payment's current state to the corresponding event type. */
    public static String eventTypeFor(PaymentState state) {
        return switch (state) {
            case AUTHORIZED -> "payment.authorized";
            case FAILED -> "payment.failed";
            case CAPTURED -> "payment.captured";
            case CANCELED -> "payment.canceled";
            case PARTIALLY_REFUNDED -> "payment.partially_refunded";
            case REFUNDED -> "payment.refunded";
            case CREATED -> "payment.created";
        };
    }

    private String serialize(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize webhook payload", e);
        }
    }
}
