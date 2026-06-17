package com.reliablepayments.webhook;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * An immutable audit record of a single delivery attempt for a webhook event.
 */
@Entity
@Table(name = "webhook_attempt")
public class WebhookAttempt {

    public enum Outcome {DELIVERED, FAILED}

    @Id
    private UUID id;

    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "attempt_no", nullable = false, updatable = false)
    private int attemptNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Outcome outcome;

    @Column(name = "response_status")
    private Integer responseStatus;

    @Column(name = "error_detail")
    private String errorDetail;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected WebhookAttempt() {
    }

    public static WebhookAttempt of(UUID eventId, int attemptNo, Outcome outcome,
                                    Integer responseStatus, String errorDetail, long durationMs) {
        WebhookAttempt a = new WebhookAttempt();
        a.id = UUID.randomUUID();
        a.eventId = eventId;
        a.attemptNo = attemptNo;
        a.outcome = outcome;
        a.responseStatus = responseStatus;
        a.errorDetail = errorDetail;
        a.durationMs = durationMs;
        return a;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public Outcome getOutcome() {
        return outcome;
    }

    public int getAttemptNo() {
        return attemptNo;
    }
}
