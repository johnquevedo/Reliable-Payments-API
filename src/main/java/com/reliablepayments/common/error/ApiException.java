package com.reliablepayments.common.error;

/**
 * Base type for all expected, client-facing failures. Carries a stable
 * {@link ErrorCode} (which fixes the HTTP status) and a human-readable detail.
 * Mapped to JSON by {@code GlobalExceptionHandler}.
 */
public class ApiException extends RuntimeException {

    private final ErrorCode code;

    public ApiException(ErrorCode code, String detail) {
        super(detail);
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }
}
