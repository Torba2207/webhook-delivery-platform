package io.github.torba2207.webhooks.endpoint;

import java.util.UUID;
import org.springframework.stereotype.Component;

/** Gives the delivery module the current URL, secret and state of an endpoint. */
@Component
public class EndpointTargets {

    private final EndpointService service;

    EndpointTargets(EndpointService service) {
        this.service = service;
    }

    public EndpointTarget get(UUID endpointId) {
        Endpoint endpoint = service.get(endpointId);
        return new EndpointTarget(endpoint.getUrl(), endpoint.getSecret(), endpoint.isEnabled());
    }
}
