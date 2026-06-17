package com.reliablepayments.payment.service;

import com.reliablepayments.payment.persistence.Payment;

/**
 * Abstraction over the upstream payment processor. Kept behind an interface so
 * the authorization decision (approve vs. decline) is a pluggable seam: the
 * default implementation simulates a processor, and tests can drive it to
 * produce real FAILED payments without an external dependency.
 */
public interface PaymentProcessor {

    AuthorizationResult authorize(Payment payment);
}
