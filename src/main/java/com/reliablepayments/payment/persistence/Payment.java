package com.reliablepayments.payment.persistence;

import com.reliablepayments.payment.domain.PaymentState;
import com.reliablepayments.payment.domain.PaymentStateMachine;
import com.reliablepayments.payment.domain.RefundExceedsCapturedException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

/**
 * Payment aggregate root. State transitions are the entity's responsibility:
 * each mutator validates the move through {@link PaymentStateMachine} and keeps
 * the captured/refunded money invariants consistent before changing state, so
 * an instance can never be left in an illegal state in memory. The database
 * mirrors these invariants with CHECK constraints, and {@link Version} provides
 * optimistic locking against concurrent writers.
 */
@Entity
@Table(name = "payment")
public class Payment {

    private static final PaymentStateMachine STATE_MACHINE = new PaymentStateMachine();

    @Id
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentState state;

    @Column(nullable = false, updatable = false)
    private String currency;

    @Column(name = "amount_minor", nullable = false, updatable = false)
    private long amountMinor;

    @Column(name = "amount_captured_minor", nullable = false)
    private long amountCapturedMinor;

    @Column(name = "amount_refunded_minor", nullable = false)
    private long amountRefundedMinor;

    @Column
    private String description;

    @Column(name = "failure_reason")
    private String failureReason;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Payment() {
        // for JPA
    }

    private Payment(UUID id, UUID merchantId, String currency, long amountMinor, String description) {
        if (amountMinor <= 0) {
            throw new IllegalArgumentException("amountMinor must be positive");
        }
        this.id = id;
        this.merchantId = merchantId;
        this.currency = currency.toUpperCase();
        this.amountMinor = amountMinor;
        this.amountCapturedMinor = 0;
        this.amountRefundedMinor = 0;
        this.description = description;
        this.state = PaymentState.CREATED;
    }

    /** Create a new payment in the CREATED state. */
    public static Payment create(UUID id, UUID merchantId, String currency, long amountMinor, String description) {
        return new Payment(id, merchantId, currency, amountMinor, description);
    }

    // --- transitions ---

    public void authorize() {
        STATE_MACHINE.validateTransition(state, PaymentState.AUTHORIZED);
        this.state = PaymentState.AUTHORIZED;
    }

    public void fail(String reason) {
        STATE_MACHINE.validateTransition(state, PaymentState.FAILED);
        this.state = PaymentState.FAILED;
        this.failureReason = reason;
    }

    /** Full-amount capture: an AUTHORIZED payment becomes CAPTURED. */
    public void capture() {
        STATE_MACHINE.validateTransition(state, PaymentState.CAPTURED);
        this.amountCapturedMinor = this.amountMinor;
        this.state = PaymentState.CAPTURED;
    }

    public void cancel() {
        STATE_MACHINE.validateTransition(state, PaymentState.CANCELED);
        this.state = PaymentState.CANCELED;
    }

    /**
     * Refund {@code refundMinor} of the captured amount. Moves to
     * PARTIALLY_REFUNDED while a balance remains, or REFUNDED once fully refunded.
     *
     * @throws com.reliablepayments.payment.domain.InvalidStateTransitionException if the
     *         payment is not in a refundable state
     * @throws RefundExceedsCapturedException if the refund exceeds the remaining refundable amount
     */
    public void refund(long refundMinor) {
        if (!STATE_MACHINE.canRefund(state)) {
            // Reuse the transition machinery to produce a consistent 409.
            STATE_MACHINE.validateTransition(state, PaymentState.REFUNDED);
        }
        if (refundMinor <= 0) {
            throw new IllegalArgumentException("refundMinor must be positive");
        }
        long refundable = refundableAmountMinor();
        if (refundMinor > refundable) {
            throw new RefundExceedsCapturedException(refundMinor, refundable);
        }
        this.amountRefundedMinor += refundMinor;
        PaymentState target = this.amountRefundedMinor == this.amountCapturedMinor
                ? PaymentState.REFUNDED
                : PaymentState.PARTIALLY_REFUNDED;
        STATE_MACHINE.validateTransition(state, target);
        this.state = target;
    }

    public long refundableAmountMinor() {
        return amountCapturedMinor - amountRefundedMinor;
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

    // --- getters ---

    public UUID getId() {
        return id;
    }

    public UUID getMerchantId() {
        return merchantId;
    }

    public PaymentState getState() {
        return state;
    }

    public String getCurrency() {
        return currency;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public long getAmountCapturedMinor() {
        return amountCapturedMinor;
    }

    public long getAmountRefundedMinor() {
        return amountRefundedMinor;
    }

    public String getDescription() {
        return description;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
