package io.github.torba2207.webhooks.delivery;

import java.util.UUID;

class DeliveryNotFoundException extends RuntimeException {

    DeliveryNotFoundException(UUID id) {
        super("Delivery %s not found".formatted(id));
    }
}
