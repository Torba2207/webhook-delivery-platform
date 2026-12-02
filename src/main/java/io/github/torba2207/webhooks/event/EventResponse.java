package io.github.torba2207.webhooks.event;

import com.fasterxml.jackson.annotation.JsonRawValue;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

record EventResponse(
        UUID id,
        String type,
        @JsonRawValue @Schema(type = "object", implementation = Object.class) String data,
        Instant createdAt) {

    static EventResponse from(Event event) {
        return new EventResponse(event.id(), event.type(), event.data(), event.createdAt());
    }
}
