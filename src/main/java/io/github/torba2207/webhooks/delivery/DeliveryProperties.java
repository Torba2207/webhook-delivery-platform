package io.github.torba2207.webhooks.delivery;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("webhooks.delivery")
record DeliveryProperties(int concurrency, Duration timeout, Duration lease, boolean allowPrivateAddresses) {

    DeliveryProperties {
        if (concurrency < 1) {
            throw new IllegalArgumentException("concurrency must be positive");
        }
        if (!timeout.isPositive() || lease.compareTo(timeout.multipliedBy(2)) < 0) {
            throw new IllegalArgumentException("timeout must be positive and lease at least twice as long");
        }
    }
}
