package com.reliablepayments.payment.service;

/**
 * Outcome of asking the (simulated) processor to authorize a payment.
 */
public record AuthorizationResult(boolean approved, String declineReason) {

    public static AuthorizationResult approve() {
        return new AuthorizationResult(true, null);
    }

    public static AuthorizationResult decline(String reason) {
        return new AuthorizationResult(false, reason);
    }
}
