package com.reliablepayments.payment.domain;

/**
 * Thrown when an operation requests a transition the state machine forbids
 * (e.g. capturing a CANCELED payment). Surfaces as HTTP 409.
 */
public class InvalidStateTransitionException extends RuntimeException {

    private final PaymentState from;
    private final PaymentState to;

    public InvalidStateTransitionException(PaymentState from, PaymentState to) {
        super("Illegal payment state transition: " + from + " -> " + to);
        this.from = from;
        this.to = to;
    }

    public PaymentState getFrom() {
        return from;
    }

    public PaymentState getTo() {
        return to;
    }
}
