package io.github.torba2207.webhooks.event;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.node.ObjectNode;

record CreateEventRequest(
        @EventType @Schema(example = "order.created") String type,
        @NotNull @Schema(type = "object", implementation = Object.class, example = "{\"orderId\": 42}")
                ObjectNode data) {
}
