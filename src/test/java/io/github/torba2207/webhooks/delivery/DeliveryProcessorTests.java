package io.github.torba2207.webhooks.delivery;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.torba2207.webhooks.endpoint.EndpointTarget;
import io.github.torba2207.webhooks.endpoint.EndpointTargets;
import io.github.torba2207.webhooks.event.EventLookup;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DeliveryProcessorTests {

    @Test
    void doesNotSendToEndpointDisabledAfterFanOut() {
        EndpointTargets targets = mock();
        WebhookSender sender = mock();
        DeliveryQueue queue = mock();
        ClaimedDelivery delivery = new ClaimedDelivery(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 1, 1);
        when(targets.get(delivery.endpointId())).thenReturn(new EndpointTarget("https://example.com", "whsec_", false));

        new DeliveryProcessor(targets, mock(EventLookup.class), sender, queue).process(delivery);

        verify(sender, never()).send(any(), any());
        verify(queue).complete(eq(delivery), argThat(result -> result.error() == AttemptError.ENDPOINT_DISABLED));
    }
}
