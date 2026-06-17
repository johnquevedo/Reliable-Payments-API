package com.reliablepayments.payment.service;

import com.reliablepayments.common.error.ApiException;
import com.reliablepayments.common.error.ErrorCode;

import java.util.UUID;

public class PaymentNotFoundException extends ApiException {

    public PaymentNotFoundException(UUID id) {
        super(ErrorCode.PAYMENT_NOT_FOUND, "Payment not found: " + id);
    }
}
