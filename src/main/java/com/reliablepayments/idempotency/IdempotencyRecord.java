package com.reliablepayments.idempotency;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Persisted idempotency record. The unique constraint on
 * (merchant_id, idempotency_key) — declared in migration V2 — is what makes the
 * algorithm safe under concurrency: only one inserter can win, and that winner
 * is the only caller that executes the underlying operation.
 */
@Entity
@Table(name = "idempotency_key")
public class IdempotencyRecord {

    public enum Status {IN_PROGRESS, COMPLETED}

    @Id
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "idempotency_key", nullable = false, updatable = false)
    private String idempotencyKey;

    @Column(name = "request_method", nullable = false, updatable = false)
    private String requestMethod;

    @Column(name = "request_path", nullable = false, updatable = false)
    private String requestPath;

    @Column(name = "request_hash", nullable = false, updatable = false)
    private String requestHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    @Column(name = "response_status")
    private Integer responseStatus;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_body")
    private String responseBody;

    @Column(name = "payment_id")
    private UUID paymentId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "locked_at", nullable = false)
    private Instant lockedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected IdempotencyRecord() {
    }

    public void complete(int responseStatus, String responseBody, UUID paymentId) {
        this.status = Status.COMPLETED;
        this.responseStatus = responseStatus;
        this.responseBody = responseBody;
        this.paymentId = paymentId;
        this.completedAt = Instant.now();
    }

    public boolean isCompleted() {
        return status == Status.COMPLETED;
    }

    public UUID getId() {
        return id;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public Status getStatus() {
        return status;
    }

    public Integer getResponseStatus() {
        return responseStatus;
    }

    public String getResponseBody() {
        return responseBody;
    }

    public UUID getPaymentId() {
        return paymentId;
    }
}
