package com.reliablepayments.webhook;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface WebhookEventRepository extends JpaRepository<WebhookEvent, UUID> {

    /**
     * Claim due PENDING events for delivery. {@code FOR UPDATE SKIP LOCKED} lets
     * multiple application instances poll concurrently without ever handing the
     * same event to two of them.
     */
    @Query(value = """
            SELECT * FROM webhook_event
            WHERE status = 'PENDING' AND next_attempt_at <= :now
            ORDER BY next_attempt_at ASC
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<WebhookEvent> claimDue(@Param("now") Instant now, @Param("limit") int limit);

    List<WebhookEvent> findByPaymentIdOrderByCreatedAtAsc(UUID paymentId);
}
