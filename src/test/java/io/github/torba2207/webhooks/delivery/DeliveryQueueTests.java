package io.github.torba2207.webhooks.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.torba2207.webhooks.TestcontainersConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.jdbc.Sql;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Sql(statements = "TRUNCATE endpoints, events CASCADE")
class DeliveryQueueTests {

    private static final Duration LEASE = Duration.ofSeconds(60);
    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");

    @Autowired
    private DeliveryQueue queue;

    @Autowired
    private DeliveryRepository repository;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void concurrentWorkersNeverClaimSameDelivery() throws Exception {
        createDeliveries(200);
        CountDownLatch start = new CountDownLatch(1);
        List<UUID> claimed = new ArrayList<>();

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<List<UUID>>> workers = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                workers.add(executor.submit(() -> {
                    start.await();
                    List<UUID> ids = new ArrayList<>();
                    List<ClaimedDelivery> batch;
                    while (!(batch = queue.claim(7, NOW, LEASE)).isEmpty()) {
                        batch.forEach(delivery -> ids.add(delivery.id()));
                    }
                    return ids;
                }));
            }
            start.countDown();
            for (Future<List<UUID>> worker : workers) {
                claimed.addAll(worker.get());
            }
        }

        assertThat(claimed).doesNotHaveDuplicates().hasSize(200);
    }

    @Test
    void claimsNoMoreThanLimit() {
        createDeliveries(5);

        assertThat(queue.claim(3, NOW, LEASE)).hasSize(3);
        assertThat(queue.claim(3, NOW, LEASE)).hasSize(2);
    }

    @Test
    void doesNotClaimDeliveryBeforeItIsDue() {
        createDeliveries(1);

        assertThat(queue.claim(1, NOW.minusSeconds(1), LEASE)).isEmpty();
    }

    @Test
    void reclaimsDeliveryOnlyAfterLeaseExpires() {
        createDeliveries(1);
        ClaimedDelivery first = queue.claim(1, NOW, LEASE).getFirst();

        assertThat(queue.claim(1, NOW.plus(LEASE).minusSeconds(1), LEASE)).isEmpty();
        ClaimedDelivery second = queue.claim(1, NOW.plus(LEASE), LEASE).getFirst();

        assertThat(second.id()).isEqualTo(first.id());
        assertThat(first.attemptNumber()).isEqualTo(1);
        assertThat(second.attemptNumber()).isEqualTo(2);
    }

    @Test
    void lateResultOfExpiredLeaseDoesNotChangeStatus() {
        createDeliveries(1);
        ClaimedDelivery first = queue.claim(1, NOW, LEASE).getFirst();
        ClaimedDelivery second = queue.claim(1, NOW.plus(LEASE), LEASE).getFirst();

        assertThat(queue.complete(first, response(500))).isFalse();
        assertThat(status()).isEqualTo(DeliveryStatus.IN_PROGRESS);
        assertThat(queue.complete(second, response(200))).isTrue();
        assertThat(status()).isEqualTo(DeliveryStatus.SUCCEEDED);
        assertThat(jdbc.sql("SELECT response_status FROM delivery_attempts ORDER BY attempt_number")
                .query(Integer.class)
                .list()).containsExactly(500, 200);
    }

    @Test
    void completedDeliveryIsNotClaimedAgain() {
        createDeliveries(2);
        List<ClaimedDelivery> deliveries = queue.claim(2, NOW, LEASE);

        queue.complete(deliveries.getFirst(), response(200));
        queue.complete(deliveries.getLast(), AttemptResult.failure(NOW, Duration.ZERO, AttemptError.TIMEOUT));

        assertThat(queue.claim(2, NOW.plus(LEASE.multipliedBy(10)), LEASE)).isEmpty();
    }

    private void createDeliveries(int count) {
        UUID endpointId = jdbc.sql("""
                        INSERT INTO endpoints (id, url, event_types, secret, enabled, created_at, updated_at, version)
                        VALUES (uuidv7(), 'https://example.com', '{order.created}', 'whsec_', true, now(), now(), 0)
                        RETURNING id
                        """)
                .query(UUID.class)
                .single();
        List<UUID> eventIds = jdbc.sql("""
                        INSERT INTO events (type, data)
                        SELECT 'order.created', '{}' FROM generate_series(1, :count)
                        RETURNING id
                        """)
                .param("count", count)
                .query(UUID.class)
                .list();
        repository.saveAll(eventIds.stream().map(eventId -> new Delivery(eventId, endpointId, NOW)).toList());
    }

    private DeliveryStatus status() {
        return repository.findAll().getFirst().getStatus();
    }

    private static AttemptResult response(int status) {
        return AttemptResult.response(NOW, Duration.ofMillis(15), status);
    }
}
