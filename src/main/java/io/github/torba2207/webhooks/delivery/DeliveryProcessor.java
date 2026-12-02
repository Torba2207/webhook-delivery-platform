package io.github.torba2207.webhooks.delivery;

import io.github.torba2207.webhooks.endpoint.EndpointTarget;
import io.github.torba2207.webhooks.endpoint.EndpointTargets;
import io.github.torba2207.webhooks.event.EventLookup;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Performs one attempt of a claimed delivery. */
@Component
class DeliveryProcessor {

    private static final Logger log = LoggerFactory.getLogger(DeliveryProcessor.class);

    private final EndpointTargets targets;
    private final EventLookup events;
    private final WebhookSender sender;
    private final DeliveryQueue queue;

    DeliveryProcessor(EndpointTargets targets, EventLookup events, WebhookSender sender, DeliveryQueue queue) {
        this.targets = targets;
        this.events = events;
        this.sender = sender;
        this.queue = queue;
    }

    void process(ClaimedDelivery delivery) {
        EndpointTarget target = targets.get(delivery.endpointId());
        AttemptResult result = target.enabled()
                ? sender.send(target, events.get(delivery.eventId()))
                : AttemptResult.failure(Instant.now(), Duration.ZERO, AttemptError.ENDPOINT_DISABLED);
        boolean owned = queue.complete(delivery, result);
        log.info(
                "Delivery {} attempt {}: {}",
                delivery.id(),
                delivery.attemptNumber(),
                result.error() != null ? result.error() : result.responseStatus());
        if (!owned) {
            log.warn("Delivery {} attempt {} finished after its lease was taken over",
                    delivery.id(), delivery.attemptNumber());
        }
    }
}
