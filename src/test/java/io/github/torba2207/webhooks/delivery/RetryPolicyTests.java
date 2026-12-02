package io.github.torba2207.webhooks.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class RetryPolicyTests {

    @Test
    void delaysGrowExponentially() {
        RetryPolicy policy = new RetryPolicy(6, Duration.ofSeconds(10), 5, 0);

        assertThat(IntStream.rangeClosed(1, 5).mapToObj(policy::delayAfter).map(Duration::toSeconds))
                .containsExactly(10L, 50L, 250L, 1250L, 6250L);
    }

    @Test
    void jitterOnlyAddsToDelay() {
        RetryPolicy policy = new RetryPolicy(6, Duration.ofSeconds(10), 5, 0.2);

        List<Duration> delays = IntStream.range(0, 1000).mapToObj(i -> policy.delayAfter(1)).toList();

        assertThat(delays)
                .allSatisfy(delay -> assertThat(delay).isBetween(Duration.ofSeconds(10), Duration.ofSeconds(12)));
        assertThat(delays.stream().distinct().count()).isGreaterThan(100);
    }

    @Test
    void limitsAttempts() {
        RetryPolicy policy = new RetryPolicy(6, Duration.ofSeconds(10), 5, 0.2);

        assertThat(policy.allowsAttemptAfter(5)).isTrue();
        assertThat(policy.allowsAttemptAfter(6)).isFalse();
    }
}
