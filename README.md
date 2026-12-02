# webhook-delivery-platform

Reliable webhook delivery platform built with Java 25 and Spring Boot: at-least-once delivery, retries with exponential backoff, dead-letter queue and HMAC signatures.

A client sends an event once. The platform stores it, delivers it to every subscribed endpoint, retries failures and survives crashes in the middle of a delivery.

## How it works

```mermaid
flowchart LR
    client([Client]) -- "POST /events" --> event
    subgraph app [Modular monolith]
        event[event] -- "EventAccepted, same transaction" --> fanout
        subgraph delivery [delivery]
            fanout[Fan-out]
            worker[Worker, virtual threads]
        end
        endpoint[endpoint]
        fanout -. "subscribed endpoints" .-> endpoint
        worker -. "URL and secret" .-> endpoint
    end
    event --> db[(PostgreSQL)]
    fanout -- "PENDING deliveries" --> db
    worker -- "claim: SKIP LOCKED + lease" --> db
    worker -- "signed POST" --> receiver([Receiver])
```

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> IN_PROGRESS: claimed with a lease
    IN_PROGRESS --> IN_PROGRESS: lease expired, claimed again
    IN_PROGRESS --> SUCCEEDED: 2xx
    IN_PROGRESS --> PENDING: failed, retry later
    IN_PROGRESS --> DEAD: attempts exhausted
    DEAD --> PENDING: manual retry
```

## Highlights

- **No lost events.** An event and its deliveries are committed in one transaction, so no outbox is needed.
- **Idempotent API.** Concurrent requests with the same `Idempotency-Key` create one event.
- **PostgreSQL as the queue.** Workers claim deliveries with `FOR UPDATE SKIP LOCKED` and a lease. The HTTP request runs outside of any transaction. See [ADR 0001](docs/adr/0001-postgres-as-queue.md).
- **Stale workers are harmless.** The attempt number identifies the lease, so a late result cannot overwrite a newer one.
- **SSRF protection that survives DNS rebinding.** The HTTP client connects only to the addresses that were checked. See [ADR 0002](docs/adr/0002-apache-httpclient-for-delivery.md).
- **Untrusted receivers.** A deadline limits the whole HTTP request, redirects are not followed and response bodies are not read.
- **Module boundaries are tested** with Spring Modulith, and integration tests run on real PostgreSQL with Testcontainers.

## Delivery guarantees

- **At-least-once.** A receiver may get the same event more than once and should deduplicate by the `webhook-id` header.
- **Ordering is not guaranteed.** Events may arrive in a different order than they were sent.

## Stack

Java 25, Spring Boot 4, Spring Modulith, Spring Security, PostgreSQL, Flyway, Apache HttpClient 5, Testcontainers, Gradle, Docker Compose, GitHub Actions.

## Demo

Only Docker is required. The demo receiver fails the first attempt of every event, so you can watch a retry. `ALLOW_PRIVATE_ADDRESSES` is needed because the receiver runs in the internal Docker network.

```bash
ALLOW_PRIVATE_ADDRESSES=true docker compose --profile demo up --build -d --wait
```

Create an endpoint. The response contains the signing secret, which is shown only once:

```bash
curl -X POST http://localhost:8080/api/v1/endpoints \
  -H 'X-API-Key: local-development-key-do-not-use-in-production' \
  -H 'Content-Type: application/json' \
  -d '{"url": "http://receiver:8000/hooks", "eventTypes": ["order.created"]}'
```

Send an event:

```bash
curl -X POST http://localhost:8080/api/v1/events \
  -H 'X-API-Key: local-development-key-do-not-use-in-production' \
  -H 'Idempotency-Key: order-42-created' \
  -H 'Content-Type: application/json' \
  -d '{"type": "order.created", "data": {"orderId": 42}}'
```

Watch the receiver: `500` at once, then `200` about 10 seconds later with the same `webhook-id`:

```bash
docker compose logs -f receiver
```

See the result, then stop everything and delete the data:

```bash
curl -H 'X-API-Key: local-development-key-do-not-use-in-production' http://localhost:8080/api/v1/deliveries
docker compose --profile demo down -v
```

## Running

Everything in Docker:

```bash
docker compose up --build
```

Database in Docker, application from sources (requires JDK 25):

```bash
docker compose up -d postgres
API_KEY=$(openssl rand -hex 32) ./gradlew bootRun
```

- Health: http://localhost:8080/actuator/health
- Swagger UI: http://localhost:8080/swagger-ui.html

| Variable | Meaning |
|---|---|
| `API_KEY` | API key, at least 32 characters. Required, only Docker Compose has a local default |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | PostgreSQL connection |
| `ALLOW_PRIVATE_ADDRESSES` | `true` turns SSRF protection off, for local development only |

## API

Every `/api/**` request needs the `X-API-Key` header. Health checks and Swagger UI are public; in Swagger UI, enter the key with the **Authorize** button.

| Request | Purpose |
|---|---|
| `POST /api/v1/endpoints` | Create an endpoint |
| `GET /api/v1/endpoints`, `GET /api/v1/endpoints/{id}` | View endpoints |
| `PATCH /api/v1/endpoints/{id}` | Update, enable or disable an endpoint |
| `POST /api/v1/events` | Accept an event, optionally with an `Idempotency-Key` header |
| `GET /api/v1/events/{id}` | View an event |
| `GET /api/v1/deliveries?status=DEAD` | List deliveries, optionally by status |
| `GET /api/v1/deliveries/{id}/attempts` | Attempt history |
| `POST /api/v1/deliveries/{id}/retry` | Retry a dead delivery with a full set of attempts |

Repeating a request with the same `Idempotency-Key` returns the original event; using the key with different content returns `422`. Request bodies are limited to 256 KB. Errors use the Problem Details format, and `400` responses for invalid fields list them in `errors`.

## Receiving webhooks

Requests follow the [Standard Webhooks](https://www.standardwebhooks.com/) specification: the `webhook-id`, `webhook-timestamp` and `webhook-signature` headers and a JSON body with `type`, `timestamp` and `data`. Any `2xx` response within 10 seconds counts as success.

A failed delivery is attempted up to 6 times, with delays of about 10 s, 50 s, 4 min, 21 min and 1 h 44 min plus jitter. After that it becomes `DEAD`.

## Tests

Docker must be running, integration tests use Testcontainers.

```bash
./gradlew build
```

## Documentation

- [MVP scope](docs/mvp.md), including what was left out on purpose
- [ADR 0001: PostgreSQL as the delivery queue](docs/adr/0001-postgres-as-queue.md)
- [ADR 0002: Apache HttpClient for webhook delivery](docs/adr/0002-apache-httpclient-for-delivery.md)
