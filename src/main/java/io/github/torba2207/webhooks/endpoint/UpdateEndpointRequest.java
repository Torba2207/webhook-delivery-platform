package io.github.torba2207.webhooks.endpoint;

import io.github.torba2207.webhooks.event.EventType;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Partial update: omitted fields keep their current values. */
record UpdateEndpointRequest(
        @Size(max = 2048) @WebhookUrl String url,
        @Size(min = 1, max = 50) List<@EventType String> eventTypes,
        Boolean enabled) {
}
