package com.reliablepayments.payment.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentStateMachineTest {

    private final PaymentStateMachine sm = new PaymentStateMachine();

    @Test
    void allowsHappyPathTransitions() {
        assertThat(sm.canTransition(PaymentState.CREATED, PaymentState.AUTHORIZED)).isTrue();
        assertThat(sm.canTransition(PaymentState.AUTHORIZED, PaymentState.CAPTURED)).isTrue();
        assertThat(sm.canTransition(PaymentState.CAPTURED, PaymentState.PARTIALLY_REFUNDED)).isTrue();
        assertThat(sm.canTransition(PaymentState.CAPTURED, PaymentState.REFUNDED)).isTrue();
        assertThat(sm.canTransition(PaymentState.PARTIALLY_REFUNDED, PaymentState.PARTIALLY_REFUNDED)).isTrue();
        assertThat(sm.canTransition(PaymentState.PARTIALLY_REFUNDED, PaymentState.REFUNDED)).isTrue();
    }

    @Test
    void allowsCancelAndFailFromEarlyStates() {
        assertThat(sm.canTransition(PaymentState.CREATED, PaymentState.CANCELED)).isTrue();
        assertThat(sm.canTransition(PaymentState.CREATED, PaymentState.FAILED)).isTrue();
        assertThat(sm.canTransition(PaymentState.AUTHORIZED, PaymentState.CANCELED)).isTrue();
        assertThat(sm.canTransition(PaymentState.AUTHORIZED, PaymentState.FAILED)).isTrue();
    }

    @Test
    void forbidsCaptureFromNonAuthorized() {
        assertThat(sm.canCapture(PaymentState.CREATED)).isFalse();
        assertThat(sm.canCapture(PaymentState.CAPTURED)).isFalse();
        assertThat(sm.canCapture(PaymentState.CANCELED)).isFalse();
        assertThat(sm.canCapture(PaymentState.REFUNDED)).isFalse();
    }

    @Test
    void forbidsRefundUntilCaptured() {
        assertThat(sm.canRefund(PaymentState.CREATED)).isFalse();
        assertThat(sm.canRefund(PaymentState.AUTHORIZED)).isFalse();
        assertThat(sm.canRefund(PaymentState.CAPTURED)).isTrue();
        assertThat(sm.canRefund(PaymentState.PARTIALLY_REFUNDED)).isTrue();
        assertThat(sm.canRefund(PaymentState.REFUNDED)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = PaymentState.class, names = {"CANCELED", "FAILED", "REFUNDED"})
    void terminalStatesHaveNoExits(PaymentState terminal) {
        assertThat(sm.isTerminal(terminal)).isTrue();
        for (PaymentState to : PaymentState.values()) {
            assertThat(sm.canTransition(terminal, to)).isFalse();
        }
    }

    @Test
    void cannotCancelACapturedPayment() {
        assertThat(sm.canCancel(PaymentState.CAPTURED)).isFalse();
    }

    @Test
    void validateTransitionThrowsOnIllegalEdge() {
        assertThatThrownBy(() -> sm.validateTransition(PaymentState.CAPTURED, PaymentState.AUTHORIZED))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("CAPTURED -> AUTHORIZED");
    }

    @Test
    void onlyNonTerminalStatesHaveTransitions() {
        Set<PaymentState> nonTerminal = Set.of(
                PaymentState.CREATED, PaymentState.AUTHORIZED,
                PaymentState.CAPTURED, PaymentState.PARTIALLY_REFUNDED);
        for (PaymentState s : nonTerminal) {
            assertThat(sm.isTerminal(s)).isFalse();
        }
    }
}
