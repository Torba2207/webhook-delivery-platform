# ADR 0002: Apache HttpClient for webhook delivery

- **Status:** accepted
- **Date:** 2026-12-02

## Context

Endpoint URLs come from API clients, so the platform must not be usable for requests to internal services (SSRF). Checking the host before sending is not enough: DNS may return a different address when the connection is opened (DNS rebinding). Receivers are also untrusted in other ways: they may answer slowly, redirect or send an endless response.

## Decision

Deliveries are sent with Apache HttpClient 5 and a custom `DnsResolver`. It rejects a host if any of its addresses is not public, and the client connects to exactly the addresses that were checked.

In addition:

- redirects, automatic retries and cookies are turned off;
- a deadline cancels the whole request, because socket timeouts only limit each separate read;
- the connection is dropped once the status is received, and the response body is never read.

## Consequences

- SSRF protection works for host names and IP literals and does not depend on DNS staying the same.
- Connections are not reused, so each attempt pays for a new TCP and TLS handshake.
- Response bodies are not available in the attempt history.

## Alternatives

- **JDK `HttpClient`:** no extra dependency, but it has no way to plug in a DNS resolver.
- **Egress proxy or network policy:** a good second layer in production, but it depends on the environment and is not part of the application.
