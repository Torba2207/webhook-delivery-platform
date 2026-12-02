# ADR 0001: PostgreSQL as the delivery queue

- **Status:** accepted
- **Date:** 2026-12-02

## Context

Deliveries must be stored durably, executed in the background and retried with delays ranging from seconds to hours. An event and its deliveries must be created atomically.

## Decision

In the MVP, the deliveries table in PostgreSQL serves as the queue. A worker selects due rows with `SELECT ... FOR UPDATE SKIP LOCKED`, moves them to `IN_PROGRESS` with a limited lease in a short transaction, and sends the HTTP request only after the commit.

## Consequences

Pros:

- the event and its deliveries are written in one transaction, so no outbox is needed;
- delayed retries are expressed by the `next_attempt_at` column;
- no extra infrastructure, and the queue state can be inspected with plain SQL.

Cons:

- polling adds latency and a constant load on the database;
- frequent row updates put pressure on autovacuum;
- throughput is limited by a single database.

## Alternatives

- **Kafka with a transactional outbox:** higher throughput, but more infrastructure, and delayed retries have to be implemented separately.
- **RabbitMQ:** has mechanisms for delayed messages, but atomicity with the database still requires an outbox.

## When to revisit

When a load test shows that the PostgreSQL queue has become a bottleneck, or when events need other consumers.
