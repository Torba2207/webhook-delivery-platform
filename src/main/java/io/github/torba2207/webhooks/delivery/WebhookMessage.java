package io.github.torba2207.webhooks.delivery;

import com.fasterxml.jackson.annotation.JsonRawValue;
import io.github.torba2207.webhooks.event.Event;
import java.time.Instant;

/** Request body recommended by Standard Webhooks. It depends only on the event, so every attempt sends the same body. */
record WebhookMessage(String type, Instant timestamp, @JsonRawValue String data) {

    static WebhookMessage from(Event event) {
        return new WebhookMessage(event.type(), event.createdAt(), event.data());
    }
}
