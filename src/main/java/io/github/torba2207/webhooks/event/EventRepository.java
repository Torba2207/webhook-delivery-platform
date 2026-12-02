package io.github.torba2207.webhooks.event;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Plain JDBC: events are immutable, and the idempotent insert relies on {@code ON CONFLICT}. */
@Repository
class EventRepository {

    private final JdbcClient jdbc;

    EventRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Returns an empty result if the idempotency key is already taken. A concurrent insert with the same key
     * waits until the other transaction ends, so the existing event is visible to the caller afterwards.
     */
    Optional<Event> insertIfAbsent(String type, String data, String idempotencyKey) {
        return jdbc.sql("""
                        INSERT INTO events (type, data, idempotency_key)
                        VALUES (:type, :data, :idempotencyKey)
                        ON CONFLICT (idempotency_key) DO NOTHING
                        RETURNING id, type, data, created_at
                        """)
                .param("type", type)
                .param("data", data)
                .param("idempotencyKey", idempotencyKey)
                .query(EventRepository::mapRow)
                .optional();
    }

    Optional<Event> findById(UUID id) {
        return jdbc.sql("SELECT id, type, data, created_at FROM events WHERE id = :id")
                .param("id", id)
                .query(EventRepository::mapRow)
                .optional();
    }

    Optional<Event> findByIdempotencyKey(String idempotencyKey) {
        return jdbc.sql("SELECT id, type, data, created_at FROM events WHERE idempotency_key = :idempotencyKey")
                .param("idempotencyKey", idempotencyKey)
                .query(EventRepository::mapRow)
                .optional();
    }

    private static Event mapRow(ResultSet row, int rowNumber) throws SQLException {
        return new Event(
                row.getObject("id", UUID.class),
                row.getString("type"),
                row.getString("data"),
                row.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
