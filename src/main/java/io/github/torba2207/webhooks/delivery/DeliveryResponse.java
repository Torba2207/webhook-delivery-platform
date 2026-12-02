package io.github.torba2207.webhooks.delivery;

import java.time.Instant;
import java.util.UUID;

/** {@code nextAttemptAt} is set only while the delivery is pending. */
record DeliveryResponse(
        UUID id,
        UUID eventId,
        UUID endpointId,
        DeliveryStatus status,
        int attemptCount,
        Instant nextAttemptAt,
        Instant createdAt) {

    static DeliveryResponse from(Delivery delivery) {
        return new DeliveryResponse(
                delivery.getId(),
                delivery.getEventId(),
                delivery.getEndpointId(),
                delivery.getStatus(),
                delivery.getAttemptCount(),
                delivery.getStatus() == DeliveryStatus.PENDING ? delivery.getNextAttemptAt() : null,
                delivery.getCreatedAt());
    }
}
