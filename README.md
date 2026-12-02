# webhook-delivery-platform

Reliable webhook delivery platform built with Java 25 and Spring Boot: at-least-once delivery, retries with exponential backoff, dead-letter queue and HMAC signatures.

> **Work in progress.** Events are accepted, delivered over HTTP and retried on failure; the remaining MVP items are being finished. See the [MVP scope](docs/mvp.md).

## Stack

Java 25, Spring Boot 4, Spring Modulith, PostgreSQL, Flyway, Testcontainers, Gradle, Docker Compose, GitHub Actions.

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

## Authentication

Every `/api/**` request needs the API key in the `X-API-Key` header. The key is read from the `API_KEY` environment variable and must be at least 32 characters long; without it the application does not start. Docker Compose falls back to a local development key:

```bash
curl -H 'X-API-Key: local-development-key-do-not-use-in-production' http://localhost:8080/api/v1/endpoints
```

Health checks and Swagger UI are public. In Swagger UI, enter the key with the **Authorize** button.

## Sending an event

```bash
curl -X POST http://localhost:8080/api/v1/events \
  -H 'X-API-Key: local-development-key-do-not-use-in-production' \
  -H 'Idempotency-Key: order-42-created' \
  -H 'Content-Type: application/json' \
  -d '{"type": "order.created", "data": {"orderId": 42}}'
```

The event and one pending delivery per subscribed endpoint are saved in a single transaction. Repeating the request with the same `Idempotency-Key` returns the original event; using the key with different content returns `422`.

## Receiving webhooks

Requests follow the [Standard Webhooks](https://www.standardwebhooks.com/) specification: the `webhook-id`, `webhook-timestamp` and `webhook-signature` headers and a JSON body with `type`, `timestamp` and `data`. Any `2xx` response within 10 seconds counts as success.

Deliveries to non-public addresses are blocked. To test with a receiver on your own machine, start the platform with `ALLOW_PRIVATE_ADDRESSES=true`.

## Retries

A failed delivery is attempted up to 6 times, with delays of about 10 s, 50 s, 4 min, 21 min and 1 h 44 min plus jitter. After that it becomes `DEAD` and can be retried manually, which gives it a full set of attempts again:

```bash
curl -H 'X-API-Key: local-development-key-do-not-use-in-production' 'http://localhost:8080/api/v1/deliveries?status=DEAD'
curl -X POST -H 'X-API-Key: local-development-key-do-not-use-in-production' http://localhost:8080/api/v1/deliveries/{id}/retry
```

`GET /api/v1/deliveries/{id}/attempts` shows the attempt history.

## Tests

Docker must be running, integration tests use Testcontainers.

```bash
./gradlew build
```

## Documentation

- [MVP scope](docs/mvp.md)
- [ADR 0001: PostgreSQL as the delivery queue](docs/adr/0001-postgres-as-queue.md)
- [ADR 0002: Apache HttpClient for webhook delivery](docs/adr/0002-apache-httpclient-for-delivery.md)
