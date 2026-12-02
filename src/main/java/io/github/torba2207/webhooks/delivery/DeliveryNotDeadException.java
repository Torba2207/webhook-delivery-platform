package io.github.torba2207.webhooks.delivery;

import java.util.UUID;

class DeliveryNotDeadException extends RuntimeException {

    DeliveryNotDeadException(UUID id) {
        super("Delivery %s is not dead, only dead deliveries can be retried manually".formatted(id));
    }
}
