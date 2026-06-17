package com.reliablepayments.webhook;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Transactional-outbox record for a webhook. Written in the same transaction as
 * the payment state change that produced it, then delivered asynchronously by
 * {@link WebhookDeliveryService}. {@code version} guards against two pollers
 * finalizing the same event.
 */
@Entity
@Table(name = "webhook_event")
public class WebhookEvent {

    public enum Status {PENDING, DELIVERED, EXHAUSTED}

    @Id
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "payment_id", nullable = false, updatable = false)
    private UUID paymentId;

    @Column(name = "event_type", nullable = false, updatable = false)
    private String eventType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, updatable = false)
    private String payload;

    @Column(name = "target_url", nullable = false, updatable = false)
    private String targetUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected WebhookEvent() {
    }

    public static WebhookEvent create(UUID id, UUID merchantId, UUID paymentId, String eventType,
                                      String payload, String targetUrl, Instant now) {
        WebhookEvent e = new WebhookEvent();
        e.id = id;
        e.merchantId = merchantId;
        e.paymentId = paymentId;
        e.eventType = eventType;
        e.payload = payload;
        e.targetUrl = targetUrl;
        e.status = Status.PENDING;
        e.attemptCount = 0;
        e.nextAttemptAt = now;
        return e;
    }

    /** Hide this event from other pollers until {@code until} while it is being delivered. */
    public void lease(Instant until) {
        this.nextAttemptAt = until;
    }

    public void recordDelivered(Instant now) {
        this.status = Status.DELIVERED;
        this.deliveredAt = now;
        this.attemptCount += 1;
    }

    /**
     * Record a failed attempt. Schedules the next attempt at {@code nextAttemptAt},
     * or marks the event EXHAUSTED once {@code maxAttempts} is reached.
     */
    public void recordFailure(Instant nextAttemptAt, int maxAttempts) {
        this.attemptCount += 1;
        if (this.attemptCount >= maxAttempts) {
            this.status = Status.EXHAUSTED;
        } else {
            this.nextAttemptAt = nextAttemptAt;
        }
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getMerchantId() {
        return merchantId;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getPayload() {
        return payload;
    }

    public String getTargetUrl() {
        return targetUrl;
    }

    public Status getStatus() {
        return status;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }
}
