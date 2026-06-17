-- Idempotency records. The UNIQUE (merchant_id, idempotency_key) constraint is the
-- concurrency backbone: only one concurrent request with a given key can win the insert.
CREATE TABLE idempotency_key (
    id              UUID PRIMARY KEY,
    merchant_id     UUID        NOT NULL REFERENCES merchant (id),
    idempotency_key TEXT        NOT NULL,
    request_method  TEXT        NOT NULL,
    request_path    TEXT        NOT NULL,
    request_hash    TEXT        NOT NULL,
    status          TEXT        NOT NULL,
    response_status INTEGER,
    response_body   JSONB,
    payment_id      UUID        REFERENCES payment (id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    locked_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at    TIMESTAMPTZ,
    CONSTRAINT idempotency_key_uq UNIQUE (merchant_id, idempotency_key),
    CONSTRAINT idempotency_status_chk CHECK (status IN ('IN_PROGRESS', 'COMPLETED'))
);
