package io.github.torba2207.webhooks.delivery;

import java.time.Duration;
import java.time.Instant;

/** Outcome of one attempt: either a response status or an error. */
record AttemptResult(Instant startedAt, Duration duration, Integer responseStatus, AttemptError error) {

    static AttemptResult response(Instant startedAt, Duration duration, int status) {
        return new AttemptResult(startedAt, duration, status, null);
    }

    static AttemptResult failure(Instant startedAt, Duration duration, AttemptError error) {
        return new AttemptResult(startedAt, duration, null, error);
    }

    Instant finishedAt() {
        return startedAt.plus(duration);
    }

    boolean isSuccess() {
        return responseStatus != null && responseStatus >= 200 && responseStatus < 300;
    }

    /** A disabled endpoint was turned off on purpose, so waiting does not help. Any other failure may be temporary. */
    boolean isRetryable() {
        return !isSuccess() && error != AttemptError.ENDPOINT_DISABLED;
    }
}
