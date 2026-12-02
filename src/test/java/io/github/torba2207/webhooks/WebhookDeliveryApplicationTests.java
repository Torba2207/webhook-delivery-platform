package io.github.torba2207.webhooks;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class WebhookDeliveryApplicationTests {

    @Test
    void contextLoads() {
    }
}
