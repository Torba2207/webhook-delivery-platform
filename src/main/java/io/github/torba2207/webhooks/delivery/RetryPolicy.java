package io.github.torba2207.webhooks.delivery;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Exponential backoff: the delay grows {@code multiplier} times after each failed attempt. Jitter adds a random part
 * of the delay, so that deliveries which failed together are not retried all at the same moment.
 */
@ConfigurationProperties("webhooks.delivery.retry")
record RetryPolicy(int maxAttempts, Duration initialDelay, double multiplier, double jitter) {

    RetryPolicy {
        if (maxAttempts < 1 || !initialDelay.isPositive() || multiplier < 1 || jitter < 0 || jitter > 1) {
            throw new IllegalArgumentException("maxAttempts and initialDelay must be positive, "
                    + "multiplier at least 1 and jitter between 0 and 1");
        }
    }

    boolean allowsAttemptAfter(int failedAttempts) {
        return failedAttempts < maxAttempts;
    }

    Duration delayAfter(int failedAttempts) {
        double delay = initialDelay.toMillis() * Math.pow(multiplier, failedAttempts - 1);
        return Duration.ofMillis(Math.round(delay * (1 + jitter * ThreadLocalRandom.current().nextDouble())));
    }
}
