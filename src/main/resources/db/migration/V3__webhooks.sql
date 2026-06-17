-- Transactional outbox: webhook_event rows are written in the SAME database
-- transaction as the payment state change that produced them. A background poller
-- delivers them asynchronously and records every attempt.
CREATE TABLE webhook_event (
    id            UUID PRIMARY KEY,
    merchant_id   UUID        NOT NULL REFERENCES merchant (id),
    payment_id    UUID        NOT NULL REFERENCES payment (id),
    event_type    TEXT        NOT NULL,
    payload       JSONB       NOT NULL,
    target_url    TEXT        NOT NULL,
    status        TEXT        NOT NULL DEFAULT 'PENDING',
    attempt_count INTEGER     NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    delivered_at  TIMESTAMPTZ,
    version       BIGINT      NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT webhook_event_status_chk CHECK (status IN ('PENDING', 'DELIVERED', 'EXHAUSTED')),
    CONSTRAINT webhook_event_attempt_nonneg_chk CHECK (attempt_count >= 0)
);
-- Partial index: the poller only scans deliverable rows.
CREATE INDEX webhook_event_due_idx ON webhook_event (next_attempt_at)
    WHERE status = 'PENDING';

CREATE TABLE webhook_attempt (
    id              UUID PRIMARY KEY,
    event_id        UUID        NOT NULL REFERENCES webhook_event (id),
    attempt_no      INTEGER     NOT NULL,
    outcome         TEXT        NOT NULL,
    response_status INTEGER,
    error_detail    TEXT,
    duration_ms     BIGINT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT webhook_attempt_outcome_chk CHECK (outcome IN ('DELIVERED', 'FAILED')),
    CONSTRAINT webhook_attempt_uq UNIQUE (event_id, attempt_no)
);
CREATE INDEX webhook_attempt_event_idx ON webhook_attempt (event_id);
