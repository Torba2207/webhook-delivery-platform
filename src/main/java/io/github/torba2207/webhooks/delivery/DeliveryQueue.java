package io.github.torba2207.webhooks.delivery;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * The deliveries table as a queue, see ADR 0001. Transactions here are short: the HTTP request is sent
 * between {@link #claim} and {@link #complete}, without holding a connection or row locks.
 */
@Repository
class DeliveryQueue {

    private final JdbcClient jdbc;
    private final RetryPolicy retryPolicy;

    DeliveryQueue(JdbcClient jdbc, RetryPolicy retryPolicy) {
        this.jdbc = jdbc;
        this.retryPolicy = retryPolicy;
    }

    /**
     * Leases due deliveries, including those whose previous worker did not finish before its lease expired.
     * If that was the last allowed attempt, the delivery becomes dead, so one that crashes workers cannot loop forever.
     */
    @Transactional
    List<ClaimedDelivery> claim(int limit, Instant now, Duration lease) {
        jdbc.sql("""
                        UPDATE deliveries
                        SET status = 'DEAD', lease_expires_at = NULL, version = version + 1
                        WHERE status = 'IN_PROGRESS' AND lease_expires_at <= :now AND attempts_in_cycle >= :maxAttempts
                        """)
                .param("now", utc(now))
                .param("maxAttempts", retryPolicy.maxAttempts())
                .update();
        return jdbc.sql("""
                        WITH due AS MATERIALIZED (
                            SELECT id FROM deliveries
                            WHERE (status = 'PENDING' AND next_attempt_at <= :now)
                               OR (status = 'IN_PROGRESS' AND lease_expires_at <= :now)
                            ORDER BY next_attempt_at
                            LIMIT :limit
                            FOR UPDATE SKIP LOCKED
                        )
                        UPDATE deliveries d
                        SET status = 'IN_PROGRESS',
                            lease_expires_at = :leaseExpiresAt,
                            attempt_count = attempt_count + 1,
                            attempts_in_cycle = attempts_in_cycle + 1,
                            version = version + 1
                        FROM due
                        WHERE d.id = due.id
                        RETURNING d.id, d.event_id, d.endpoint_id, d.attempt_count, d.attempts_in_cycle
                        """)
                .param("now", utc(now))
                .param("limit", limit)
                .param("leaseExpiresAt", utc(now.plus(lease)))
                .query(DeliveryQueue::mapRow)
                .list();
    }

    /**
     * Records the attempt and moves the delivery to its next status. If the lease was taken over by another worker,
     * the attempt is still recorded, but the status is left to the new owner.
     *
     * @return whether this worker still owned the delivery
     */
    @Transactional
    boolean complete(ClaimedDelivery delivery, AttemptResult result) {
        jdbc.sql("""
                        INSERT INTO delivery_attempts
                            (delivery_id, attempt_number, started_at, duration_ms, response_status, error)
                        VALUES (:deliveryId, :attemptNumber, :startedAt, :durationMs, :responseStatus, :error)
                        """)
                .param("deliveryId", delivery.id())
                .param("attemptNumber", delivery.attemptNumber())
                .param("startedAt", utc(result.startedAt()))
                .param("durationMs", result.duration().toMillis())
                .param("responseStatus", result.responseStatus())
                .param("error", result.error() == null ? null : result.error().name())
                .update();
        DeliveryStatus status = DeliveryStatus.DEAD;
        Instant nextAttemptAt = null;
        if (result.isSuccess()) {
            status = DeliveryStatus.SUCCEEDED;
        } else if (result.isRetryable() && retryPolicy.allowsAttemptAfter(delivery.attemptInCycle())) {
            status = DeliveryStatus.PENDING;
            nextAttemptAt = result.finishedAt().plus(retryPolicy.delayAfter(delivery.attemptInCycle()));
        }
        return jdbc.sql("""
                        UPDATE deliveries
                        SET status = :status,
                            next_attempt_at = COALESCE(CAST(:nextAttemptAt AS timestamptz), next_attempt_at),
                            lease_expires_at = NULL,
                            version = version + 1
                        WHERE id = :id AND status = 'IN_PROGRESS' AND attempt_count = :attemptNumber
                        """)
                .param("status", status.name())
                .param("nextAttemptAt", nextAttemptAt == null ? null : utc(nextAttemptAt))
                .param("id", delivery.id())
                .param("attemptNumber", delivery.attemptNumber())
                .update() == 1;
    }

    /**
     * Makes a dead delivery due again with a full set of attempts.
     *
     * @return whether the delivery exists and was dead
     */
    @Transactional
    boolean retryDead(UUID deliveryId, Instant now) {
        return jdbc.sql("""
                        UPDATE deliveries
                        SET status = 'PENDING', next_attempt_at = :now, attempts_in_cycle = 0, version = version + 1
                        WHERE id = :id AND status = 'DEAD'
                        """)
                .param("now", utc(now))
                .param("id", deliveryId)
                .update() == 1;
    }

    List<DeliveryAttempt> findAttempts(UUID deliveryId) {
        return jdbc.sql("""
                        SELECT attempt_number, started_at, duration_ms, response_status, error
                        FROM delivery_attempts
                        WHERE delivery_id = :deliveryId
                        ORDER BY attempt_number
                        """)
                .param("deliveryId", deliveryId)
                .query((row, rowNumber) -> new DeliveryAttempt(
                        row.getInt("attempt_number"),
                        row.getObject("started_at", OffsetDateTime.class).toInstant(),
                        row.getLong("duration_ms"),
                        row.getObject("response_status", Integer.class),
                        row.getString("error") == null ? null : AttemptError.valueOf(row.getString("error"))))
                .list();
    }

    private static ClaimedDelivery mapRow(ResultSet row, int rowNumber) throws SQLException {
        return new ClaimedDelivery(
                row.getObject("id", UUID.class),
                row.getObject("event_id", UUID.class),
                row.getObject("endpoint_id", UUID.class),
                row.getInt("attempt_count"),
                row.getInt("attempts_in_cycle"));
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
