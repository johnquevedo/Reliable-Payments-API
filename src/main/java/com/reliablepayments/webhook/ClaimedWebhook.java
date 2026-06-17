package com.reliablepayments.webhook;

import java.util.UUID;

/**
 * Immutable snapshot of a leased webhook event, passed from the transactional
 * claim step to the (non-transactional) HTTP delivery step so no managed entity
 * is held across the network call.
 */
public record ClaimedWebhook(UUID id, String eventType, String targetUrl, String payload, int attemptCount) {
}
