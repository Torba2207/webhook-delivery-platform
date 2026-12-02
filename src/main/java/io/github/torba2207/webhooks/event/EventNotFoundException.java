package io.github.torba2207.webhooks.event;

import java.util.UUID;

class EventNotFoundException extends RuntimeException {

    EventNotFoundException(UUID id) {
        super("Event %s not found".formatted(id));
    }
}
