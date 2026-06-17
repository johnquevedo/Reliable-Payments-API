package com.reliablepayments.common.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.reliablepayments.common.error.ApiErrorResponse;
import com.reliablepayments.common.error.ErrorCode;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;

/**
 * Writes the canonical {@link ApiErrorResponse} JSON envelope directly to the
 * servlet response. Used by servlet filters (auth, rate limiting) that run
 * before Spring MVC's exception handling can apply.
 */
@Component
public class ErrorResponseWriter {

    private final ObjectMapper objectMapper;

    public ErrorResponseWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void write(HttpServletResponse response, ErrorCode code, String message) throws IOException {
        ApiErrorResponse body = ApiErrorResponse.of(code, message, MDC.get("requestId"), Instant.now());
        response.setStatus(code.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
