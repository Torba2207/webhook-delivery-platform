package io.github.torba2207.webhooks;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTests {

    private final ApplicationModules modules = ApplicationModules.of(WebhookDeliveryApplication.class);

    @Test
    void detectsAllModules() {
        assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
                .containsExactlyInAnyOrder("endpoint", "event", "delivery", "security", "web");
    }

    @Test
    void respectsModuleBoundaries() {
        modules.verify();
    }
}
