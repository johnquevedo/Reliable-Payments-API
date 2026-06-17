package com.reliablepayments.payment.web.dto;

import com.reliablepayments.payment.domain.PaymentState;
import com.reliablepayments.payment.persistence.Payment;

import java.time.Instant;
import java.util.UUID;

/**
 * API representation of a payment. Built from the entity in the service layer;
 * entities never leak past the service boundary.
 */
public record PaymentResponse(
        UUID id,
        UUID merchantId,
        PaymentState state,
        String currency,
        long amountMinor,
        long amountCapturedMinor,
        long amountRefundedMinor,
        long refundableAmountMinor,
        String description,
        String failureReason,
        Instant createdAt,
        Instant updatedAt) {

    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(
                p.getId(),
                p.getMerchantId(),
                p.getState(),
                p.getCurrency(),
                p.getAmountMinor(),
                p.getAmountCapturedMinor(),
                p.getAmountRefundedMinor(),
                p.refundableAmountMinor(),
                p.getDescription(),
                p.getFailureReason(),
                p.getCreatedAt(),
                p.getUpdatedAt());
    }
}
