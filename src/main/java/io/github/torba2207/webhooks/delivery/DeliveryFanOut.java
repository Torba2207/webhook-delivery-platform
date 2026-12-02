package io.github.torba2207.webhooks.delivery;

import io.github.torba2207.webhooks.endpoint.EndpointSubscriptions;
import io.github.torba2207.webhooks.event.EventAccepted;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Creates one pending delivery per subscribed endpoint. */
@Component
class DeliveryFanOut {

    private final EndpointSubscriptions subscriptions;
    private final DeliveryRepository repository;

    DeliveryFanOut(EndpointSubscriptions subscriptions, DeliveryRepository repository) {
        this.subscriptions = subscriptions;
        this.repository = repository;
    }

    /** Deliberately synchronous: an event must never be committed without its deliveries. */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    void on(EventAccepted event) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        List<Delivery> deliveries = subscriptions.findSubscribedEndpointIds(event.type()).stream()
                .map(endpointId -> new Delivery(event.eventId(), endpointId, now))
                .toList();
        repository.saveAll(deliveries);
    }
}
