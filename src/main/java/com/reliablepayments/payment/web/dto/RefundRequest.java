package com.reliablepayments.payment.web.dto;

import jakarta.validation.constraints.Positive;

/**
 * Request body for a refund. {@code amountMinor} is optional: when omitted, the
 * full remaining refundable amount is refunded.
 */
public record RefundRequest(

        @Positive
        Long amountMinor) {
}
