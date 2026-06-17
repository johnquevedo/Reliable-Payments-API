-- Core schema: merchants, API tokens, payments.
-- Invariants are enforced in the database wherever possible (FKs, CHECKs, uniqueness)
-- in addition to the domain/service layer.

CREATE TABLE merchant (
    id          UUID PRIMARY KEY,
    name        TEXT        NOT NULL,
    status      TEXT        NOT NULL DEFAULT 'ACTIVE',
    webhook_url TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT merchant_status_chk CHECK (status IN ('ACTIVE', 'DISABLED'))
);

-- Only the SHA-256 hash of a bearer token is ever stored. The plaintext is shown
-- to the operator exactly once (at mint time) and never persisted.
CREATE TABLE api_token (
    id         UUID PRIMARY KEY,
    merchant_id UUID       NOT NULL REFERENCES merchant (id),
    token_hash TEXT        NOT NULL,
    token_prefix TEXT      NOT NULL,
    status     TEXT        NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT api_token_hash_uq UNIQUE (token_hash),
    CONSTRAINT api_token_status_chk CHECK (status IN ('ACTIVE', 'REVOKED'))
);
CREATE INDEX api_token_merchant_idx ON api_token (merchant_id);

CREATE TABLE payment (
    id                    UUID PRIMARY KEY,
    merchant_id           UUID        NOT NULL REFERENCES merchant (id),
    state                 TEXT        NOT NULL,
    currency              TEXT        NOT NULL,
    amount_minor          BIGINT      NOT NULL,
    amount_captured_minor BIGINT      NOT NULL DEFAULT 0,
    amount_refunded_minor BIGINT      NOT NULL DEFAULT 0,
    description           TEXT,
    failure_reason        TEXT,
    version               BIGINT      NOT NULL DEFAULT 0,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT payment_state_chk CHECK (state IN (
        'CREATED', 'AUTHORIZED', 'CAPTURED', 'CANCELED',
        'FAILED', 'PARTIALLY_REFUNDED', 'REFUNDED')),
    CONSTRAINT payment_amount_positive_chk      CHECK (amount_minor > 0),
    CONSTRAINT payment_captured_nonneg_chk      CHECK (amount_captured_minor >= 0),
    CONSTRAINT payment_refunded_nonneg_chk      CHECK (amount_refunded_minor >= 0),
    CONSTRAINT payment_captured_le_amount_chk   CHECK (amount_captured_minor <= amount_minor),
    CONSTRAINT payment_refunded_le_captured_chk CHECK (amount_refunded_minor <= amount_captured_minor),
    CONSTRAINT payment_currency_chk             CHECK (char_length(currency) = 3)
);
CREATE INDEX payment_merchant_idx ON payment (merchant_id);
