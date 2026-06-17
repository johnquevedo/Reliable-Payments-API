package com.reliablepayments.payment.service;

import com.reliablepayments.payment.persistence.Payment;
import com.reliablepayments.payment.persistence.PaymentRepository;
import com.reliablepayments.payment.web.dto.CreatePaymentRequest;
import com.reliablepayments.webhook.WebhookEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Use-case orchestration for payments. Each method runs in an explicit
 * transaction, loads the aggregate scoped to the calling merchant, delegates the
 * actual state change to the {@link Payment} domain object (which validates the
 * transition and money invariants), and persists. Controllers contain no
 * business logic; it all lives here and in the domain.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository payments;
    private final PaymentProcessor processor;
    private final WebhookEventPublisher webhookPublisher;

    public PaymentService(PaymentRepository payments, PaymentProcessor processor,
                          WebhookEventPublisher webhookPublisher) {
        this.payments = payments;
        this.processor = processor;
        this.webhookPublisher = webhookPublisher;
    }

    @Transactional
    public Payment create(UUID merchantId, CreatePaymentRequest request) {
        Payment payment = Payment.create(
                UUID.randomUUID(),
                merchantId,
                request.currency(),
                request.amountMinor(),
                request.description());

        AuthorizationResult result = processor.authorize(payment);
        if (result.approved()) {
            payment.authorize();
        } else {
            payment.fail(result.declineReason());
        }
        Payment saved = payments.save(payment);
        webhookPublisher.publish(saved, WebhookEventPublisher.eventTypeFor(saved.getState()));
        log.info("Created payment {} in state {}", saved.getId(), saved.getState());
        return saved;
    }

    @Transactional(readOnly = true)
    public Payment get(UUID merchantId, UUID paymentId) {
        return payments.findByIdAndMerchantId(paymentId, merchantId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }

    @Transactional
    public Payment capture(UUID merchantId, UUID paymentId) {
        Payment payment = load(merchantId, paymentId);
        payment.capture();
        webhookPublisher.publish(payment, WebhookEventPublisher.eventTypeFor(payment.getState()));
        log.info("Captured payment {}", payment.getId());
        return payment;
    }

    @Transactional
    public Payment cancel(UUID merchantId, UUID paymentId) {
        Payment payment = load(merchantId, paymentId);
        payment.cancel();
        webhookPublisher.publish(payment, WebhookEventPublisher.eventTypeFor(payment.getState()));
        log.info("Canceled payment {}", payment.getId());
        return payment;
    }

    /**
     * Refund a payment. When {@code amountMinor} is null, the full remaining
     * refundable amount is refunded.
     */
    @Transactional
    public Payment refund(UUID merchantId, UUID paymentId, Long amountMinor) {
        Payment payment = load(merchantId, paymentId);
        long toRefund = amountMinor != null ? amountMinor : payment.refundableAmountMinor();
        payment.refund(toRefund);
        webhookPublisher.publish(payment, WebhookEventPublisher.eventTypeFor(payment.getState()));
        log.info("Refunded {} of payment {}, new state {}", toRefund, payment.getId(), payment.getState());
        return payment;
    }

    private Payment load(UUID merchantId, UUID paymentId) {
        return payments.findByIdAndMerchantId(paymentId, merchantId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }
}
