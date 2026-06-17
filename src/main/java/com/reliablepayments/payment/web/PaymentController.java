package com.reliablepayments.payment.web;

import com.reliablepayments.idempotency.IdempotencyService;
import com.reliablepayments.idempotency.IdempotentOutcome;
import com.reliablepayments.payment.service.PaymentService;
import com.reliablepayments.payment.web.dto.CreatePaymentRequest;
import com.reliablepayments.payment.web.dto.PaymentResponse;
import com.reliablepayments.payment.web.dto.RefundRequest;
import com.reliablepayments.security.AuthenticatedMerchant;
import com.reliablepayments.security.MerchantPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

/**
 * Thin web adapter for payment operations. It binds and validates input, wraps
 * each mutation in the idempotency layer, calls the service, and maps the result
 * to a {@link PaymentResponse}. It contains no business logic and no transaction
 * or state handling. Every mutating endpoint requires an {@code Idempotency-Key}.
 */
@RestController
@RequestMapping("/v1/payments")
public class PaymentController {

    private static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

    private final PaymentService paymentService;
    private final IdempotencyService idempotency;

    public PaymentController(PaymentService paymentService, IdempotencyService idempotency) {
        this.paymentService = paymentService;
        this.idempotency = idempotency;
    }

    @PostMapping
    public ResponseEntity<PaymentResponse> create(
            @AuthenticatedMerchant MerchantPrincipal merchant,
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody CreatePaymentRequest request) {

        IdempotentOutcome outcome = idempotency.execute(
                merchant.merchantId(), idempotencyKey, "POST", "/v1/payments", request,
                HttpStatus.CREATED.value(), true,
                () -> PaymentResponse.from(paymentService.create(merchant.merchantId(), request)));

        return ResponseEntity.status(outcome.status())
                .location(URI.create("/v1/payments/" + outcome.body().id()))
                .body(outcome.body());
    }

    @GetMapping("/{id}")
    public PaymentResponse get(
            @AuthenticatedMerchant MerchantPrincipal merchant,
            @PathVariable UUID id) {
        return PaymentResponse.from(paymentService.get(merchant.merchantId(), id));
    }

    @PostMapping("/{id}/capture")
    public ResponseEntity<PaymentResponse> capture(
            @AuthenticatedMerchant MerchantPrincipal merchant,
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            @PathVariable UUID id) {

        IdempotentOutcome outcome = idempotency.execute(
                merchant.merchantId(), idempotencyKey, "POST", "/v1/payments/" + id + "/capture", null,
                HttpStatus.OK.value(), false,
                () -> PaymentResponse.from(paymentService.capture(merchant.merchantId(), id)));
        return ResponseEntity.status(outcome.status()).body(outcome.body());
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<PaymentResponse> cancel(
            @AuthenticatedMerchant MerchantPrincipal merchant,
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            @PathVariable UUID id) {

        IdempotentOutcome outcome = idempotency.execute(
                merchant.merchantId(), idempotencyKey, "POST", "/v1/payments/" + id + "/cancel", null,
                HttpStatus.OK.value(), false,
                () -> PaymentResponse.from(paymentService.cancel(merchant.merchantId(), id)));
        return ResponseEntity.status(outcome.status()).body(outcome.body());
    }

    @PostMapping("/{id}/refund")
    public ResponseEntity<PaymentResponse> refund(
            @AuthenticatedMerchant MerchantPrincipal merchant,
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) RefundRequest request) {

        Long amount = request != null ? request.amountMinor() : null;
        IdempotentOutcome outcome = idempotency.execute(
                merchant.merchantId(), idempotencyKey, "POST", "/v1/payments/" + id + "/refund", request,
                HttpStatus.OK.value(), false,
                () -> PaymentResponse.from(paymentService.refund(merchant.merchantId(), id, amount)));
        return ResponseEntity.status(outcome.status()).body(outcome.body());
    }
}
