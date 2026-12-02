package io.github.torba2207.webhooks.endpoint;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "endpoints")
class Endpoint {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false, length = 2048)
    private String url;

    /** Stored as a PostgreSQL array, sorted and without duplicates. */
    @Column(nullable = false, length = 128)
    private List<String> eventTypes;

    @Column(nullable = false, updatable = false, length = 128)
    private String secret;

    @Column(nullable = false)
    private boolean enabled;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected Endpoint() {
    }

    Endpoint(String url, Collection<String> eventTypes, String secret) {
        this.url = url;
        this.eventTypes = normalize(eventTypes);
        this.secret = secret;
        this.enabled = true;
        this.createdAt = now();
        this.updatedAt = this.createdAt;
    }

    /** Applies a partial update: {@code null} leaves the current value unchanged. */
    void update(String url, Collection<String> eventTypes, Boolean enabled) {
        if (url != null) {
            this.url = url;
        }
        if (eventTypes != null) {
            this.eventTypes = normalize(eventTypes);
        }
        if (enabled != null) {
            this.enabled = enabled;
        }
        this.updatedAt = now();
    }

    private static List<String> normalize(Collection<String> eventTypes) {
        return eventTypes.stream().distinct().sorted().toList();
    }

    /** PostgreSQL keeps microseconds, so truncate to return the same value before and after a reload. */
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    UUID getId() {
        return id;
    }

    String getUrl() {
        return url;
    }

    List<String> getEventTypes() {
        return eventTypes;
    }

    String getSecret() {
        return secret;
    }

    boolean isEnabled() {
        return enabled;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    Instant getUpdatedAt() {
        return updatedAt;
    }
}
