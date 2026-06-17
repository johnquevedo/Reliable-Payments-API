package com.reliablepayments.idempotency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reliablepayments.common.Hashing;
import com.reliablepayments.payment.web.dto.PaymentResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Coordinates idempotent execution of a mutation.
 *
 * <p>Algorithm:
 * <ol>
 *   <li>Compute a request hash over (method, path, canonical body).</li>
 *   <li>Try to INSERT an IN_PROGRESS record. The unique constraint on
 *       (merchant, key) means exactly one concurrent caller wins.</li>
 *   <li>Winner: run the operation, then store its response and mark COMPLETED.
 *       If the operation throws, discard the marker so a genuine retry can proceed.</li>
 *   <li>Loser / retry: read the existing record. Different hash → 422 (key reused
 *       with a different body); COMPLETED → replay the stored response; still
 *       IN_PROGRESS → 409 (request in progress).</li>
 * </ol>
 * This is what guarantees a retried request never creates a duplicate payment:
 * only the insert winner ever invokes the operation.
 */
@Service
public class IdempotencyService {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyService.class);

    private final IdempotencyStore store;
    private final ObjectMapper objectMapper;

    public IdempotencyService(IdempotencyStore store, ObjectMapper objectMapper) {
        this.store = store;
        this.objectMapper = objectMapper;
    }

    /**
     * Execute {@code operation} under the given idempotency key.
     *
     * @param required when true, a missing/blank key is rejected (used for create,
     *        where duplicates are most damaging). When false and no key is supplied,
     *        the operation runs directly without an idempotency record.
     */
    public IdempotentOutcome execute(UUID merchantId, String key, String method, String path,
                                     Object requestBody, int successStatus, boolean required,
                                     Supplier<PaymentResponse> operation) {
        if (key == null || key.isBlank()) {
            if (required) {
                throw new IdempotencyExceptions.KeyRequired();
            }
            return new IdempotentOutcome(successStatus, operation.get(), false);
        }
        String requestHash = computeHash(method, path, requestBody);

        Optional<UUID> claimed = store.tryBegin(merchantId, key, method, path, requestHash);
        if (claimed.isEmpty()) {
            return handleExisting(merchantId, key, requestHash);
        }

        UUID recordId = claimed.get();
        try {
            PaymentResponse body = operation.get();
            store.markCompleted(recordId, successStatus, serialize(body), body.id());
            return new IdempotentOutcome(successStatus, body, false);
        } catch (RuntimeException e) {
            // The operation failed; release the slot so a corrected retry can run.
            store.discard(recordId);
            throw e;
        }
    }

    private IdempotentOutcome handleExisting(UUID merchantId, String key, String requestHash) {
        IdempotencyRecord existing = store.find(merchantId, key)
                .orElseThrow(IdempotencyExceptions.RequestInProgress::new);

        if (!existing.getRequestHash().equals(requestHash)) {
            throw new IdempotencyExceptions.KeyReused();
        }
        if (existing.isCompleted()) {
            log.info("Replaying idempotent response for key {}", key);
            return new IdempotentOutcome(existing.getResponseStatus(), deserialize(existing.getResponseBody()), true);
        }
        throw new IdempotencyExceptions.RequestInProgress();
    }

    private String computeHash(String method, String path, Object requestBody) {
        String canonicalBody = requestBody == null ? "" : serialize(requestBody);
        return Hashing.sha256Hex(method + "\n" + path + "\n" + canonicalBody);
    }

    private String serialize(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize for idempotency", e);
        }
    }

    private PaymentResponse deserialize(String json) {
        try {
            return objectMapper.readValue(json, PaymentResponse.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to deserialize stored idempotent response", e);
        }
    }
}
