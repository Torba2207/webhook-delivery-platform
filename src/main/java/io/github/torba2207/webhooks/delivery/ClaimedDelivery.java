package io.github.torba2207.webhooks.delivery;

import java.util.UUID;

/**
 * A delivery leased to this worker.
 *
 * @param attemptNumber number among all attempts, also identifies the lease
 * @param attemptInCycle number since the delivery was created or last retried manually, limited by the retry policy
 */
record ClaimedDelivery(UUID id, UUID eventId, UUID endpointId, int attemptNumber, int attemptInCycle) {
}
