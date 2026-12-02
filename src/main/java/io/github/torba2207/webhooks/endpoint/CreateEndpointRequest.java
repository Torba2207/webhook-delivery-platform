package io.github.torba2207.webhooks.endpoint;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

record CreateEndpointRequest(
        @NotNull @Size(max = 2048) @WebhookUrl String url,
        @NotEmpty @Size(max = 50) List<@EventType String> eventTypes) {
}
