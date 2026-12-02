package io.github.torba2207.webhooks.event;

import java.util.UUID;
import org.springframework.stereotype.Component;

/** Gives other modules read access to accepted events. */
@Component
public class EventLookup {

    private final EventService service;

    EventLookup(EventService service) {
        this.service = service;
    }

    public Event get(UUID eventId) {
        return service.get(eventId);
    }
}
