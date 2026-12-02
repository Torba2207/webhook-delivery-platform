package io.github.torba2207.webhooks.event;

import java.time.Instant;
import java.util.UUID;

/** An accepted event; {@code data} is a JSON object. Events are immutable. */
public record Event(UUID id, String type, String data, Instant createdAt) {
}
