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

    DeliveryQueue(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Leases due deliveries, including those whose previous worker did not finish before its lease expired. */
    @Transactional
    List<ClaimedDelivery> claim(int limit, Instant now, Duration lease) {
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
                            version = version + 1
                        FROM due
                        WHERE d.id = due.id
                        RETURNING d.id, d.event_id, d.endpoint_id, d.attempt_count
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
        // Retries are not implemented yet, so a failed attempt is final.
        DeliveryStatus status = result.isSuccess() ? DeliveryStatus.SUCCEEDED : DeliveryStatus.DEAD;
        return jdbc.sql("""
                        UPDATE deliveries
                        SET status = :status, lease_expires_at = NULL, version = version + 1
                        WHERE id = :id AND status = 'IN_PROGRESS' AND attempt_count = :attemptNumber
                        """)
                .param("status", status.name())
                .param("id", delivery.id())
                .param("attemptNumber", delivery.attemptNumber())
                .update() == 1;
    }

    private static ClaimedDelivery mapRow(ResultSet row, int rowNumber) throws SQLException {
        return new ClaimedDelivery(
                row.getObject("id", UUID.class),
                row.getObject("event_id", UUID.class),
                row.getObject("endpoint_id", UUID.class),
                row.getInt("attempt_count"));
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
