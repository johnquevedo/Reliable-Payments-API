package com.reliablepayments.payment.service;

import com.reliablepayments.payment.persistence.Payment;
import org.springframework.stereotype.Component;

/**
 * In-process simulated processor. Approves every authorization except for a
 * configurable sentinel amount (see {@link ProcessorProperties}), which it
 * declines so the FAILED lifecycle can be exercised honestly without an
 * external dependency.
 */
@Component
public class SimulatedPaymentProcessor implements PaymentProcessor {

    private final ProcessorProperties properties;

    public SimulatedPaymentProcessor(ProcessorProperties properties) {
        this.properties = properties;
    }

    @Override
    public AuthorizationResult authorize(Payment payment) {
        if (properties.declineAmountMinor() > 0
                && payment.getAmountMinor() == properties.declineAmountMinor()) {
            return AuthorizationResult.decline("simulated_decline");
        }
        return AuthorizationResult.approve();
    }
}
