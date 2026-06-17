-- Demo merchant + API token for local development and the README curl examples.
-- The plaintext token is documented in the README; only its SHA-256 hash lives here.
--
--   Plaintext bearer token: rpk_test_demo_secret_5f3a9c1e8b7d4a2f
--   SHA-256(token)        : 3f1f393d3bbc4df7b2221de154fd6ce691e3ca5af80e0e6f4b42852ed79a8a1a
--
-- The merchant's webhook_url points at host.docker.internal so a locally-run
-- receiver (e.g. `nc`/webhook.site tunnel) can observe deliveries; override per env.

INSERT INTO merchant (id, name, status, webhook_url)
VALUES ('00000000-0000-0000-0000-000000000001',
        'Demo Merchant',
        'ACTIVE',
        'http://host.docker.internal:9099/webhooks');

INSERT INTO api_token (id, merchant_id, token_hash, token_prefix, status)
VALUES ('00000000-0000-0000-0000-0000000000a1',
        '00000000-0000-0000-0000-000000000001',
        '3f1f393d3bbc4df7b2221de154fd6ce691e3ca5af80e0e6f4b42852ed79a8a1a',
        'rpk_test_demo',
        'ACTIVE');
