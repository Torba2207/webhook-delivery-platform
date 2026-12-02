# webhook-delivery-platform

Reliable webhook delivery platform built with Java 25 and Spring Boot: at-least-once delivery, retries with exponential backoff, dead-letter queue and HMAC signatures.

> **Work in progress.** Endpoint management is available; event ingestion and delivery are being implemented. See the [MVP scope](docs/mvp.md).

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

## Tests

Docker must be running, integration tests use Testcontainers.

```bash
./gradlew build
```

## Documentation

- [MVP scope](docs/mvp.md)
- [ADR 0001: PostgreSQL as the delivery queue](docs/adr/0001-postgres-as-queue.md)
