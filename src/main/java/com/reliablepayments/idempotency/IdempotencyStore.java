package com.reliablepayments.idempotency;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Persistence operations for idempotency records, each in its own
 * REQUIRES_NEW transaction so the IN_PROGRESS marker is committed (and visible
 * to concurrent callers) independently of the business operation's transaction.
 */
@Component
public class IdempotencyStore {

    private final IdempotencyRecordRepository repository;

    public IdempotencyStore(IdempotencyRecordRepository repository) {
        this.repository = repository;
    }

    /**
     * Atomically claim the (merchant, key) slot. Returns the new record's id if
     * this caller won the insert, or empty if a record already existed. Committed
     * in its own transaction so the IN_PROGRESS marker is immediately visible to
     * concurrent callers.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<UUID> tryBegin(UUID merchantId, String key, String method,
                                   String path, String requestHash) {
        UUID id = UUID.randomUUID();
        int inserted = repository.insertIfAbsent(id, merchantId, key, method, path, requestHash);
        return inserted == 1 ? Optional.of(id) : Optional.empty();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markCompleted(UUID recordId, int responseStatus, String responseBody, UUID paymentId) {
        IdempotencyRecord record = repository.findById(recordId)
                .orElseThrow(() -> new IllegalStateException("Idempotency record vanished: " + recordId));
        record.complete(responseStatus, responseBody, paymentId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void discard(UUID recordId) {
        repository.findById(recordId).ifPresent(repository::delete);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public Optional<IdempotencyRecord> find(UUID merchantId, String key) {
        return repository.findByMerchantIdAndIdempotencyKey(merchantId, key);
    }
}
