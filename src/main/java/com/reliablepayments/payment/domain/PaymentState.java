package com.reliablepayments.payment.domain;

/**
 * Lifecycle states of a payment. Persisted as text and constrained by a CHECK
 * in the database; legal transitions between them are enforced by
 * {@link PaymentStateMachine}.
 */
public enum PaymentState {
    CREATED,
    AUTHORIZED,
    CAPTURED,
    CANCELED,
    FAILED,
    PARTIALLY_REFUNDED,
    REFUNDED
}
