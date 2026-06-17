package com.reliablepayments.idempotency;

import com.reliablepayments.payment.web.dto.PaymentResponse;

/**
 * Result of an idempotent operation: the HTTP status and body to return, and
 * whether this was a replay of a previously-stored response.
 */
public record IdempotentOutcome(int status, PaymentResponse body, boolean replayed) {
}
