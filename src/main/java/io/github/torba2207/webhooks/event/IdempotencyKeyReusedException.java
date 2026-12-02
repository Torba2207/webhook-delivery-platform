package io.github.torba2207.webhooks.event;

class IdempotencyKeyReusedException extends RuntimeException {

    IdempotencyKeyReusedException() {
        super("The Idempotency-Key was already used for an event with different content");
    }
}
