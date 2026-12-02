package io.github.torba2207.webhooks.event;

import java.util.UUID;

/**
 * Published inside the transaction that stores a new event. Synchronous listeners join that transaction,
 * so the event and everything they write are committed or rolled back together.
 */
public record EventAccepted(UUID eventId, String type) {
}
