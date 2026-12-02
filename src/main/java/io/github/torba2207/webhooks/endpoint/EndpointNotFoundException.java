package io.github.torba2207.webhooks.endpoint;

import java.util.UUID;

class EndpointNotFoundException extends RuntimeException {

    EndpointNotFoundException(UUID id) {
        super("Endpoint %s not found".formatted(id));
    }
}
