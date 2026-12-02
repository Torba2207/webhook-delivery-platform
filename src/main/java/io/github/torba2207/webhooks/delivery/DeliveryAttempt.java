package io.github.torba2207.webhooks.delivery;

import java.time.Instant;

/** A finished attempt. An attempt interrupted by a crash is not recorded, so numbers may have gaps. */
record DeliveryAttempt(int number, Instant startedAt, long durationMs, Integer responseStatus, AttemptError error) {
}
