package io.github.torba2207.webhooks.endpoint;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

record EndpointResponse(
        UUID id, String url, List<String> eventTypes, boolean enabled, Instant createdAt, Instant updatedAt) {

    static EndpointResponse from(Endpoint endpoint) {
        return new EndpointResponse(
                endpoint.getId(),
                endpoint.getUrl(),
                endpoint.getEventTypes(),
                endpoint.isEnabled(),
                endpoint.getCreatedAt(),
                endpoint.getUpdatedAt());
    }
}
