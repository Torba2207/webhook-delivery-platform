package io.github.torba2207.webhooks.endpoint;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The only response that contains the signing secret. */
record CreatedEndpointResponse(
        UUID id,
        String url,
        List<String> eventTypes,
        boolean enabled,
        Instant createdAt,
        Instant updatedAt,
        String secret) {

    static CreatedEndpointResponse from(Endpoint endpoint) {
        return new CreatedEndpointResponse(
                endpoint.getId(),
                endpoint.getUrl(),
                endpoint.getEventTypes(),
                endpoint.isEnabled(),
                endpoint.getCreatedAt(),
                endpoint.getUpdatedAt(),
                endpoint.getSecret());
    }
}
