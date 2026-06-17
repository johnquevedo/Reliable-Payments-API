package com.reliablepayments.common.web;

import com.reliablepayments.common.error.ApiErrorResponse;
import com.reliablepayments.common.error.ApiException;
import com.reliablepayments.common.error.ErrorCode;
import com.reliablepayments.payment.domain.InvalidStateTransitionException;
import com.reliablepayments.payment.domain.RefundExceedsCapturedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.List;

/**
 * Translates exceptions into the canonical {@link ApiErrorResponse} envelope so
 * clients always receive consistent JSON errors with a stable machine-readable code.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiErrorResponse> handleApi(ApiException ex) {
        return build(ex.code(), ex.getMessage(), null);
    }

    @ExceptionHandler(InvalidStateTransitionException.class)
    public ResponseEntity<ApiErrorResponse> handleTransition(InvalidStateTransitionException ex) {
        return build(ErrorCode.INVALID_STATE_TRANSITION, ex.getMessage(), null);
    }

    @ExceptionHandler(RefundExceedsCapturedException.class)
    public ResponseEntity<ApiErrorResponse> handleRefund(RefundExceedsCapturedException ex) {
        return build(ErrorCode.REFUND_EXCEEDS_CAPTURED, ex.getMessage(), null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        List<ApiErrorResponse.FieldViolation> violations = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new ApiErrorResponse.FieldViolation(fe.getField(), fe.getDefaultMessage()))
                .toList();
        return build(ErrorCode.VALIDATION_ERROR, "Request validation failed", violations);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        return build(ErrorCode.MALFORMED_REQUEST, "Malformed request body", null);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return build(ErrorCode.VALIDATION_ERROR, "Invalid value for parameter '" + ex.getName() + "'", null);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleIllegalArgument(IllegalArgumentException ex) {
        return build(ErrorCode.VALIDATION_ERROR, ex.getMessage(), null);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ApiErrorResponse> handleOptimisticLock(OptimisticLockingFailureException ex) {
        return build(ErrorCode.CONCURRENT_MODIFICATION,
                "The payment was modified concurrently; please retry", null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return build(ErrorCode.INTERNAL_ERROR, "An unexpected error occurred", null);
    }

    private ResponseEntity<ApiErrorResponse> build(ErrorCode code, String message,
                                                   List<ApiErrorResponse.FieldViolation> fieldErrors) {
        HttpStatus status = code.status();
        ApiErrorResponse body = new ApiErrorResponse(
                code.name(), status.value(), message, fieldErrors, MDC.get("requestId"), Instant.now());
        return ResponseEntity.status(status).body(body);
    }
}
