package com.reliablepayments.payment.domain;

/**
 * Thrown when a refund would push the cumulative refunded amount above the
 * captured amount. Surfaces as HTTP 422.
 */
public class RefundExceedsCapturedException extends RuntimeException {

    public RefundExceedsCapturedException(long requestedMinor, long refundableMinor) {
        super("Refund of " + requestedMinor + " exceeds refundable amount " + refundableMinor);
    }
}
