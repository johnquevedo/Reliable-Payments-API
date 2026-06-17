# Reliable Payments API

A production-minded payments service built with **Java 21, Spring Boot 3, PostgreSQL, Redis, Maven, Docker Compose, JUnit, and Testcontainers**.

It implements the parts of a payments system that are easy to claim and hard to get right: **idempotent creation**, an **explicit state machine** over a **normalized schema with optimistic locking**, **bearer authentication**, **Redis-backed rate limiting**, and **signed webhooks with retries**. Every one of these is exercised by integration tests against real PostgreSQL and Redis containers — including concurrency and duplicate-request tests.

---

## What it actually guarantees

| Claim | How it is implemented | Where to verify |
|---|---|---|
| Retried requests never create duplicate payments | `Idempotency-Key` → request hash → `INSERT … ON CONFLICT DO NOTHING`. Only the insert winner runs the operation; losers replay the stored response or get `409`. | `IdempotencyService`, `IdempotencyIntegrationTest` (incl. 16-thread same-key test) |
| Explicit state machine with optimistic locking | Table-driven `PaymentStateMachine`; transitions enforced in the `Payment` aggregate; `@Version` column on `payment`. | `PaymentStateMachine`, `Payment`, `PaymentStateMachineTest`, `PaymentTest` |
| Database-enforced invariants | `CHECK` constraints (amount > 0, captured ≤ amount, refunded ≤ captured), `UNIQUE` constraints, foreign keys. | `V1__core_schema.sql`, `V2__idempotency.sql` |
| Merchant-scoped bearer tokens stored as hashes | Only `SHA-256(token)` is persisted; the plaintext is never stored or logged. | `BearerTokenAuthFilter`, `api_token` table, `AuthIntegrationTest` |
| Atomic per-merchant rate limiting | Single Redis Lua script does `INCR` + conditional `EXPIRE`. | `RedisRateLimiter`, `rate_limit.lua`, `RateLimitIntegrationTest` |
| Transactional webhooks, delivered asynchronously | Outbox: `webhook_event` is written in the **same transaction** as the state change; a poller delivers later. | `WebhookEventPublisher`, `WebhookDeliveryService` |
| HMAC webhook signatures | `X-Webhook-Signature: sha256=<HMAC-SHA256(timestamp.body)>`. | `WebhookSigner`, `WebhookSignerTest`, `WebhookDeliveryIntegrationTest` |
| Persistent attempts, exponential backoff, jitter, max retries | `webhook_attempt` rows; equal-jitter exponential backoff capped at a max; `EXHAUSTED` after the limit. | `BackoffCalculator`, `WebhookTransactionalStore`, `WebhookDeliveryIntegrationTest` |

> **Honest scope.** The payment processor is *simulated* (`SimulatedPaymentProcessor`) behind a `PaymentProcessor` interface — there is no real card network. It approves by default and can be configured to decline a sentinel amount so the `FAILED` path is genuinely exercisable. Capture is full-amount only (refunds may be partial). See [Limitations](#limitations).

---

## Architecture

Clean, layered design. Dependencies point inward; the domain has no framework dependencies.

```
            HTTP
             │
   ┌─────────▼──────────┐   filters: RequestId → BearerTokenAuth → RateLimit
   │   web (controllers)│   thin adapters, no business logic
   └─────────┬──────────┘
             │ DTO records
   ┌─────────▼──────────┐
   │   service          │   use-case orchestration, explicit @Transactional
   └───┬────────────┬───┘
       │            │
┌──────▼─────┐ ┌────▼─────────┐
│  domain    │ │ persistence  │   entities + Spring Data repositories
│ (state     │ │ (@Version,   │
│  machine,  │ │  JPA)        │
│  invariants)│└────┬─────────┘
└────────────┘      │
                ┌───▼───┐   ┌────────┐
                │Postgres│   │ Redis  │
                │(Flyway)│   │(limits)│
                └───────┘   └────────┘

idempotency · security · ratelimit · webhook  (cross-cutting modules)
```

Principles applied: constructor injection only, DTO `record`s, entities never leave the service layer, invariants enforced in the domain **and** the database, explicit transaction boundaries, no business logic in controllers.

### Package layout

```
com.reliablepayments
├── common            Hashing, error model (ErrorCode, ApiException, ApiErrorResponse),
│                     RequestIdFilter, GlobalExceptionHandler, ErrorResponseWriter
├── config            WebConfig (arg resolver), OpenApiConfig
├── merchant          Merchant, ApiToken entities + repositories
├── security          BearerTokenAuthFilter, MerchantPrincipal, @AuthenticatedMerchant
├── ratelimit         RedisRateLimiter (Lua), RateLimitFilter, RateLimitProperties
├── idempotency       IdempotencyService/Store/Record, request hashing, ON CONFLICT
├── payment
│   ├── domain        PaymentState, PaymentStateMachine, domain exceptions
│   ├── persistence   Payment aggregate (@Version) + repository
│   ├── service       PaymentService, PaymentProcessor, SimulatedPaymentProcessor
│   └── web           PaymentController, DTO records
└── webhook           outbox (WebhookEvent/Attempt), publisher, signer, sender,
                      backoff, transactional store, delivery poller
```

---

## Data model

Normalized, Flyway-managed (`src/main/resources/db/migration`).

- **merchant** — `id`, `name`, `status` (`ACTIVE`/`DISABLED`), `webhook_url`, timestamps.
- **api_token** — `merchant_id` FK, `token_hash` (`UNIQUE`), `token_prefix`, `status`. Only the hash is stored.
- **payment** — `id`, `merchant_id` FK, `state`, `currency`, `amount_minor`, `amount_captured_minor`, `amount_refunded_minor`, `version` (`@Version`), timestamps. CHECKs: `amount > 0`, `captured ≤ amount`, `refunded ≤ captured`, valid `state`, 3-char currency.
- **idempotency_key** — `UNIQUE (merchant_id, idempotency_key)`, `request_hash`, `status` (`IN_PROGRESS`/`COMPLETED`), `response_status`, `response_body` (jsonb), `payment_id`.
- **webhook_event** — outbox row, `payload` (jsonb), `status` (`PENDING`/`DELIVERED`/`EXHAUSTED`), `attempt_count`, `next_attempt_at`, `version`. Partial index on due rows.
- **webhook_attempt** — one immutable row per attempt, `UNIQUE (event_id, attempt_no)`.

---

## Payment state machine

Capture is full-amount only; refunds may be partial.

```
CREATED ──authorize──▶ AUTHORIZED ──capture──▶ CAPTURED ──refund(partial)──▶ PARTIALLY_REFUNDED ──┐
   │                       │                       │                              │  refund        │
   ├──fail──▶ FAILED       ├──cancel──▶ CANCELED   └──refund(full)──────────────────────────────▶ REFUNDED
   └──cancel─▶ CANCELED    └──fail────▶ FAILED                                     └──(further partial)──┘
```

| From | Allowed targets |
|---|---|
| `CREATED` | `AUTHORIZED`, `FAILED`, `CANCELED` |
| `AUTHORIZED` | `CAPTURED`, `CANCELED`, `FAILED` |
| `CAPTURED` | `PARTIALLY_REFUNDED`, `REFUNDED` |
| `PARTIALLY_REFUNDED` | `PARTIALLY_REFUNDED`, `REFUNDED` |
| `CANCELED`, `FAILED`, `REFUNDED` | *(terminal)* |

Illegal transitions return `409 INVALID_STATE_TRANSITION`. A refund beyond the captured amount returns `422 REFUND_EXCEEDS_CAPTURED`.

---

## Idempotency algorithm

1. Client sends `Idempotency-Key` (required on create).
2. Server computes `request_hash = SHA-256(method + "\n" + path + "\n" + canonical_body)`.
3. `INSERT … ON CONFLICT (merchant_id, idempotency_key) DO NOTHING`.
   - **Inserted (won):** run the operation, store the response + status, mark `COMPLETED`. If the operation throws, the record is discarded so a corrected retry can proceed.
   - **Conflict (lost / retry):** read the existing record —
     - different `request_hash` → `422 IDEMPOTENCY_KEY_REUSED`
     - `COMPLETED` → replay stored status + body
     - `IN_PROGRESS` → `409 REQUEST_IN_PROGRESS`

The unique constraint is the concurrency backbone: under N concurrent identical requests, exactly one inserts and runs; the rest replay or get `409`. Proven by `IdempotencyIntegrationTest.concurrentRequestsWithSameKeyCreateExactlyOnePayment` (16 threads).

---

## API

All endpoints are merchant-scoped and require `Authorization: Bearer <token>`.

| Method | Path | Description |
|---|---|---|
| `POST` | `/v1/payments` | Create a payment (**requires** `Idempotency-Key`). Authorizes via the processor. |
| `GET` | `/v1/payments/{id}` | Retrieve a payment. |
| `POST` | `/v1/payments/{id}/capture` | Capture an authorized payment (full amount). |
| `POST` | `/v1/payments/{id}/cancel` | Cancel a created/authorized payment. |
| `POST` | `/v1/payments/{id}/refund` | Refund (body `{"amountMinor": N}`; omit for full remaining). |
| `GET` | `/v3/api-docs`, `/swagger-ui.html` | OpenAPI spec + Swagger UI (public). |
| `GET` | `/actuator/health` | Health check (public). |

Capture, cancel, and refund accept an optional `Idempotency-Key` (honored if present).

### Error format

Every error is the same JSON envelope:

```json
{
  "code": "INVALID_STATE_TRANSITION",
  "status": 409,
  "message": "Illegal payment state transition: CAPTURED -> CANCELED",
  "fieldErrors": null,
  "requestId": "0d6f…",
  "timestamp": "2026-06-17T19:59:12.857Z"
}
```

Validation failures (`400 VALIDATION_ERROR`) include a `fieldErrors` array. Rate-limited responses (`429 RATE_LIMITED`) include `Retry-After`.

---

## Running locally

### Prerequisites
- Docker + Docker Compose
- JDK 21 and Maven (only needed to build/test; the full stack also runs purely in Docker)

### Option A — full stack in Docker

```bash
docker compose up --build
```

This starts PostgreSQL, Redis, and the API (built via the multi-stage `Dockerfile`) on **http://localhost:8080**. Flyway applies all migrations and seeds a demo merchant.

### Option B — infra in Docker, app from Maven (fast iteration)

```bash
docker compose up -d postgres redis
export JAVA_HOME=$(/usr/libexec/java_home -v 21 2>/dev/null || echo /opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home)
mvn spring-boot:run
```

### Demo credentials

Flyway seeds a demo merchant and one API token. Only the token's hash is stored; the plaintext is:

```
rpk_test_demo_secret_5f3a9c1e8b7d4a2f
```

---

## curl walkthrough

```bash
TOKEN=rpk_test_demo_secret_5f3a9c1e8b7d4a2f
BASE=http://localhost:8080
KEY=$(uuidgen)

# 1) Create (idempotent) — returns state AUTHORIZED
curl -s -X POST $BASE/v1/payments \
  -H "Authorization: Bearer $TOKEN" \
  -H "Idempotency-Key: $KEY" \
  -H "Content-Type: application/json" \
  -d '{"amountMinor":5000,"currency":"USD","description":"Order #1234"}'

# 2) Retry with the SAME key — returns the SAME payment id, never a duplicate
curl -s -X POST $BASE/v1/payments \
  -H "Authorization: Bearer $TOKEN" -H "Idempotency-Key: $KEY" \
  -H "Content-Type: application/json" \
  -d '{"amountMinor":5000,"currency":"USD","description":"Order #1234"}'

PID=<id from step 1>

# 3) Retrieve
curl -s $BASE/v1/payments/$PID -H "Authorization: Bearer $TOKEN"

# 4) Capture (full amount)
curl -s -X POST $BASE/v1/payments/$PID/capture -H "Authorization: Bearer $TOKEN"

# 5) Partial refund -> PARTIALLY_REFUNDED
curl -s -X POST $BASE/v1/payments/$PID/refund \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"amountMinor":2000}'

# 6) Cancel / illegal transition demo -> 409
curl -s -X POST $BASE/v1/payments/$PID/cancel -H "Authorization: Bearer $TOKEN"
```

Exercise the `FAILED` path by configuring the simulated processor to decline a sentinel amount:

```bash
PROCESSOR_DECLINE_AMOUNT_MINOR=66613 docker compose up   # then create a payment with amountMinor=66613
```

### Verifying a webhook signature (receiver side)

```
signed = "<X-Webhook-Timestamp>" + "." + <raw request body>
expected = "sha256=" + HMAC_SHA256(APP_WEBHOOK_HMAC_SECRET, signed)   # hex
assert expected == X-Webhook-Signature
```

---

## Configuration

All via environment variables (see `application.yml`):

| Variable | Default | Meaning |
|---|---|---|
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | local Postgres | datasource |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Redis |
| `RATE_LIMIT_ENABLED` | `true` | toggle rate limiting |
| `RATE_LIMIT_REQUESTS` / `RATE_LIMIT_WINDOW_SECONDS` | `100` / `60` | per-merchant limit |
| `WEBHOOK_ENABLED` | `true` | emit + deliver webhooks |
| `WEBHOOK_MAX_ATTEMPTS` | `6` | retries before `EXHAUSTED` |
| `WEBHOOK_BASE_BACKOFF_SECONDS` / `WEBHOOK_MAX_BACKOFF_SECONDS` | `5` / `3600` | backoff bounds |
| `APP_WEBHOOK_HMAC_SECRET` | dev default | webhook signing secret (**set in prod**) |
| `PROCESSOR_DECLINE_AMOUNT_MINOR` | `-1` (never) | sentinel amount the simulator declines |

Set `SPRING_PROFILES_ACTIVE=json` for structured JSON logs (logback includes `requestId`, `merchantId`, `paymentId`, `idempotencyKey` in the MDC).

---

## Testing

```bash
mvn verify
```

54 tests. Unit tests cover the pure domain (state machine, refund accounting, backoff, HMAC). Integration tests use **Testcontainers** (real PostgreSQL + Redis) and cover:

- full payment lifecycle and every error mapping;
- the `FAILED` path through the simulated processor;
- **idempotency**: replay, key-reuse `422`, required-on-create, and a **16-thread concurrency test** asserting exactly one payment is created;
- rate limiting (`429` + `Retry-After` + `X-RateLimit-*`);
- auth hardening (revoked token, disabled merchant, malformed header);
- **webhooks**: signed delivery against a real local HTTP receiver, retry-then-succeed, and exhaustion after max attempts.

> The Testcontainers Docker API version is pinned in the Surefire config (`api.version=1.43`) for compatibility with newer Docker daemons.

---

## Limitations

- **Simulated processor** — no real card network; approval/decline is configurable, so it never silently pretends to charge a card.
- **Full-amount capture only** — incremental/partial capture is not modeled (refunds may be partial).
- **Single-region assumptions** — webhook delivery uses `FOR UPDATE SKIP LOCKED` leasing so multiple app instances can poll safely; very-high-throughput delivery would warrant a dedicated worker and dead-letter handling.
- **Token minting** is done via a Flyway seed for the demo; a real deployment would add an admin-authenticated mint endpoint that returns the plaintext once.
