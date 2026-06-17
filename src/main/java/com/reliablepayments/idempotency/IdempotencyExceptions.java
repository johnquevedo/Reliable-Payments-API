package com.reliablepayments.idempotency;

import com.reliablepayments.common.error.ApiException;
import com.reliablepayments.common.error.ErrorCode;

/**
 * Idempotency-related client errors.
 */
public final class IdempotencyExceptions {

    private IdempotencyExceptions() {
    }

    /** No Idempotency-Key header was provided on a mutation that requires one. */
    public static class KeyRequired extends ApiException {
        public KeyRequired() {
            super(ErrorCode.IDEMPOTENCY_KEY_REQUIRED, "Idempotency-Key header is required");
        }
    }

    /** The key was reused with a different request payload than the original. */
    public static class KeyReused extends ApiException {
        public KeyReused() {
            super(ErrorCode.IDEMPOTENCY_KEY_REUSED,
                    "Idempotency-Key was already used with a different request");
        }
    }

    /** A request with this key is still being processed; the client should retry. */
    public static class RequestInProgress extends ApiException {
        public RequestInProgress() {
            super(ErrorCode.REQUEST_IN_PROGRESS,
                    "A request with this Idempotency-Key is already in progress");
        }
    }
}
