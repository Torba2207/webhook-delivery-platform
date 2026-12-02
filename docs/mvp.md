# MVP Scope

## Goal

A client sends an event through the API, and the platform delivers it to every subscribed endpoint, retries on failure and does not lose the event if the application crashes.

Delivery guarantee: **at-least-once**. Duplicates are possible, so receivers should deduplicate requests by the `webhook-id` header.

## In scope

1. **Endpoints:** create, view and disable; URL, event types and secret.
2. **Event ingestion:** `202 Accepted` response, duplicate protection via `Idempotency-Key`, request body limit of 256 KB (`413`).
3. **Fan-out:** an event and its deliveries are created in a single transaction.
4. **Delivery:** background worker on virtual threads, 10 s timeout, no redirects. Only `2xx` counts as success.
5. **Retries:** up to 6 attempts with delays of about 10 s, 50 s, 4 min, 21 min and 1 h 44 min plus jitter. After that the status is `DEAD`.
6. **Signatures:** HMAC-SHA256 following the [Standard Webhooks](https://www.standardwebhooks.com/) specification.
7. **Attempt history** and **manual retry** of deliveries.
8. **Basic security:** a single API key from configuration and SSRF protection (internal addresses are blocked; can be turned off for local development).

## Out of scope

| Postponed | Reason |
|---|---|
| Kafka, outbox | A PostgreSQL queue is enough for now, see [ADR 0001](adr/0001-postgres-as-queue.md) |
| Multi-tenancy, Keycloak | A lot of code unrelated to delivery |
| Circuit breaker, rate limiting | Next stage |
| Grafana, tracing | Actuator and logs are enough for the MVP |
| UI | Swagger UI is enough |
| Delivery ordering | Not guaranteed |

## Domain

`Event` 1→N `Delivery` 1→N `DeliveryAttempt`; each `Delivery` belongs to one `Endpoint`.

```text
PENDING → IN_PROGRESS → SUCCEEDED
   ↑           ├→ PENDING (retry at next_attempt_at)
   │           └→ DEAD
   └── manual retry from DEAD
```

`IN_PROGRESS` is granted for a limited time (a lease). If a worker crashes, another one picks up the delivery once the lease expires.

## API

```text
POST   /api/v1/endpoints
GET    /api/v1/endpoints
GET    /api/v1/endpoints/{id}
PATCH  /api/v1/endpoints/{id}
POST   /api/v1/events
GET    /api/v1/events/{id}
GET    /api/v1/deliveries?status=DEAD
GET    /api/v1/deliveries/{id}/attempts
POST   /api/v1/deliveries/{id}/retry
```

## Definition of done

Tests prove that:

- [x] repeating a request with the same `Idempotency-Key` does not create a second event;
- [x] two workers never take the same delivery while its lease is valid;
- [x] after `500, 500, 200` the delivery is `SUCCEEDED` with 3 attempts in its history;
- [x] when attempts are exhausted the status is `DEAD`, and manual retry works;
- [x] a delivery with an expired lease is picked up again;
- [x] the signature can be verified, and requests to internal addresses are blocked.

In addition:

- [x] the system starts with a single `docker compose up` command;
- [ ] CI is green.
