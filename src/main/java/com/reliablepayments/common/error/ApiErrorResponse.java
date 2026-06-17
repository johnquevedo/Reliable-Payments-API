package com.reliablepayments.common.error;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * Consistent JSON error envelope returned for every failure.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(
        String code,
        int status,
        String message,
        List<FieldViolation> fieldErrors,
        String requestId,
        Instant timestamp) {

    public record FieldViolation(String field, String message) {
    }

    public static ApiErrorResponse of(ErrorCode code, String message, String requestId, Instant timestamp) {
        return new ApiErrorResponse(code.name(), code.status().value(), message, null, requestId, timestamp);
    }
}
