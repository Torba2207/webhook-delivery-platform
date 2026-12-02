package io.github.torba2207.webhooks.delivery;

import java.util.UUID;

/** A delivery leased to this worker. The attempt number also identifies the lease. */
record ClaimedDelivery(UUID id, UUID eventId, UUID endpointId, int attemptNumber) {
}
