package com.reliablepayments.payment.domain;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Explicit, table-driven state machine for payments. This is pure domain logic:
 * it has no Spring, persistence, or framework dependencies, so it can be unit
 * tested in isolation and reasoned about exhaustively.
 *
 * <p>Capture is full-amount only (per product decision): an AUTHORIZED payment
 * moves directly to CAPTURED. Refunds may be partial, accumulating through
 * PARTIALLY_REFUNDED until fully refunded (REFUNDED).
 *
 * <pre>
 *   CREATED ──▶ AUTHORIZED ──▶ CAPTURED ──▶ PARTIALLY_REFUNDED ──▶ REFUNDED
 *      │            │              └──────────────────────────────▶ REFUNDED
 *      ├──▶ FAILED  ├──▶ CANCELED
 *      └──▶ CANCELED└──▶ FAILED
 *                                  PARTIALLY_REFUNDED ──▶ PARTIALLY_REFUNDED (further partial)
 * </pre>
 */
public final class PaymentStateMachine {

    private static final Map<PaymentState, Set<PaymentState>> ALLOWED = new EnumMap<>(PaymentState.class);

    static {
        ALLOWED.put(PaymentState.CREATED,
                EnumSet.of(PaymentState.AUTHORIZED, PaymentState.FAILED, PaymentState.CANCELED));
        ALLOWED.put(PaymentState.AUTHORIZED,
                EnumSet.of(PaymentState.CAPTURED, PaymentState.CANCELED, PaymentState.FAILED));
        ALLOWED.put(PaymentState.CAPTURED,
                EnumSet.of(PaymentState.PARTIALLY_REFUNDED, PaymentState.REFUNDED));
        ALLOWED.put(PaymentState.PARTIALLY_REFUNDED,
                EnumSet.of(PaymentState.PARTIALLY_REFUNDED, PaymentState.REFUNDED));
        // Terminal states have no outgoing transitions.
        ALLOWED.put(PaymentState.CANCELED, EnumSet.noneOf(PaymentState.class));
        ALLOWED.put(PaymentState.FAILED, EnumSet.noneOf(PaymentState.class));
        ALLOWED.put(PaymentState.REFUNDED, EnumSet.noneOf(PaymentState.class));
    }

    public boolean canTransition(PaymentState from, PaymentState to) {
        return ALLOWED.getOrDefault(from, EnumSet.noneOf(PaymentState.class)).contains(to);
    }

    /**
     * @throws InvalidStateTransitionException if {@code from -> to} is not a legal edge.
     */
    public void validateTransition(PaymentState from, PaymentState to) {
        if (!canTransition(from, to)) {
            throw new InvalidStateTransitionException(from, to);
        }
    }

    public boolean isTerminal(PaymentState state) {
        return ALLOWED.getOrDefault(state, EnumSet.noneOf(PaymentState.class)).isEmpty();
    }

    public boolean canCapture(PaymentState state) {
        return canTransition(state, PaymentState.CAPTURED);
    }

    public boolean canCancel(PaymentState state) {
        return canTransition(state, PaymentState.CANCELED);
    }

    /** A payment can be (further) refunded from CAPTURED or PARTIALLY_REFUNDED. */
    public boolean canRefund(PaymentState state) {
        return state == PaymentState.CAPTURED || state == PaymentState.PARTIALLY_REFUNDED;
    }
}
