package com.reliablepayments.idempotency;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, UUID> {

    Optional<IdempotencyRecord> findByMerchantIdAndIdempotencyKey(UUID merchantId, String idempotencyKey);

    /**
     * Atomically claim the (merchant, key) slot. Returns 1 if this caller
     * inserted the IN_PROGRESS row, 0 if a row already existed. Using
     * ON CONFLICT DO NOTHING means the expected concurrent-conflict case is
     * ordinary control flow — no exception is thrown or logged.
     */
    @Modifying
    @Query(value = """
            INSERT INTO idempotency_key
                (id, merchant_id, idempotency_key, request_method, request_path,
                 request_hash, status, created_at, locked_at)
            VALUES
                (:id, :merchantId, :key, :method, :path, :hash, 'IN_PROGRESS', now(), now())
            ON CONFLICT (merchant_id, idempotency_key) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id,
                       @Param("merchantId") UUID merchantId,
                       @Param("key") String key,
                       @Param("method") String method,
                       @Param("path") String path,
                       @Param("hash") String hash);
}
