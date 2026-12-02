package io.github.torba2207.webhooks.endpoint;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface EndpointRepository extends JpaRepository<Endpoint, UUID> {

    /** Uses the array containment operator, because a GIN index does not support {@code = ANY(...)}. */
    @Query(nativeQuery = true, value = """
            SELECT id FROM endpoints
            WHERE enabled AND event_types @> ARRAY[CAST(:eventType AS varchar)]
            """)
    List<UUID> findEnabledIdsByEventType(String eventType);
}
