package com.reliablepayments.payment.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Request body for creating a payment. Amounts are in the currency's minor unit
 * (e.g. cents) to avoid floating-point money.
 */
public record CreatePaymentRequest(

        @NotNull
        @Positive
        Long amountMinor,

        @NotNull
        @Pattern(regexp = "[A-Za-z]{3}", message = "must be a 3-letter ISO currency code")
        String currency,

        @Size(max = 500)
        String description) {
}
