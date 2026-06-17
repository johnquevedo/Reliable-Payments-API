package com.reliablepayments.webhook;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WebhookAttemptRepository extends JpaRepository<WebhookAttempt, UUID> {

    List<WebhookAttempt> findByEventIdOrderByAttemptNoAsc(UUID eventId);

    long countByEventId(UUID eventId);
}
