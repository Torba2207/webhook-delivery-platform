package io.github.torba2207.webhooks.endpoint;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Tells other modules which endpoints should receive an event. */
@Component
public class EndpointSubscriptions {

    private final EndpointRepository repository;

    EndpointSubscriptions(EndpointRepository repository) {
        this.repository = repository;
    }

    public List<UUID> findSubscribedEndpointIds(String eventType) {
        return repository.findEnabledIdsByEventType(eventType);
    }
}
