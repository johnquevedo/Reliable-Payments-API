package com.reliablepayments.payment.persistence;

import com.reliablepayments.payment.domain.InvalidStateTransitionException;
import com.reliablepayments.payment.domain.PaymentState;
import com.reliablepayments.payment.domain.RefundExceedsCapturedException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentTest {

    private Payment newPayment(long amount) {
        return Payment.create(UUID.randomUUID(), UUID.randomUUID(), "usd", amount, "test");
    }

    @Test
    void createsInCreatedStateAndUppercasesCurrency() {
        Payment p = newPayment(1000);
        assertThat(p.getState()).isEqualTo(PaymentState.CREATED);
        assertThat(p.getCurrency()).isEqualTo("USD");
        assertThat(p.getAmountCapturedMinor()).isZero();
    }

    @Test
    void rejectsNonPositiveAmount() {
        assertThatThrownBy(() -> newPayment(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> newPayment(-5)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void authorizeThenCaptureSetsCapturedAmount() {
        Payment p = newPayment(1000);
        p.authorize();
        p.capture();
        assertThat(p.getState()).isEqualTo(PaymentState.CAPTURED);
        assertThat(p.getAmountCapturedMinor()).isEqualTo(1000);
    }

    @Test
    void cannotCaptureBeforeAuthorization() {
        Payment p = newPayment(1000);
        assertThatThrownBy(p::capture).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void partialRefundThenFullRefundWalksThroughStates() {
        Payment p = newPayment(1000);
        p.authorize();
        p.capture();

        p.refund(400);
        assertThat(p.getState()).isEqualTo(PaymentState.PARTIALLY_REFUNDED);
        assertThat(p.getAmountRefundedMinor()).isEqualTo(400);
        assertThat(p.refundableAmountMinor()).isEqualTo(600);

        p.refund(600);
        assertThat(p.getState()).isEqualTo(PaymentState.REFUNDED);
        assertThat(p.refundableAmountMinor()).isZero();
    }

    @Test
    void fullRefundInOneGoReachesRefunded() {
        Payment p = newPayment(1000);
        p.authorize();
        p.capture();
        p.refund(1000);
        assertThat(p.getState()).isEqualTo(PaymentState.REFUNDED);
    }

    @Test
    void refundCannotExceedCaptured() {
        Payment p = newPayment(1000);
        p.authorize();
        p.capture();
        assertThatThrownBy(() -> p.refund(1001)).isInstanceOf(RefundExceedsCapturedException.class);
    }

    @Test
    void cannotRefundBeforeCapture() {
        Payment p = newPayment(1000);
        p.authorize();
        assertThatThrownBy(() -> p.refund(100)).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void canceledPaymentIsTerminal() {
        Payment p = newPayment(1000);
        p.cancel();
        assertThat(p.getState()).isEqualTo(PaymentState.CANCELED);
        assertThatThrownBy(p::authorize).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void failedPaymentCarriesReason() {
        Payment p = newPayment(1000);
        p.fail("processor declined");
        assertThat(p.getState()).isEqualTo(PaymentState.FAILED);
        assertThat(p.getFailureReason()).isEqualTo("processor declined");
    }
}
