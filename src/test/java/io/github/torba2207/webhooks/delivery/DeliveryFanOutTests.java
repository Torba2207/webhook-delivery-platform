package io.github.torba2207.webhooks.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.github.torba2207.webhooks.TestcontainersConfiguration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@WithMockUser
@Sql(statements = "TRUNCATE endpoints, events CASCADE")
class DeliveryFanOutTests {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private DeliveryRepository repository;

    @Test
    void createsPendingDeliveryForEachEnabledSubscriber() throws Exception {
        UUID first = createEndpoint("\"order.created\"");
        UUID second = createEndpoint("\"order.paid\", \"order.created\"");
        createEndpoint("\"order.paid\"");
        disable(createEndpoint("\"order.created\""));

        UUID eventId = sendEvent("key-1");

        assertThat(repository.findAll())
                .allSatisfy(delivery -> {
                    assertThat(delivery.getEventId()).isEqualTo(eventId);
                    assertThat(delivery.getStatus()).isEqualTo(DeliveryStatus.PENDING);
                })
                .extracting(Delivery::getEndpointId)
                .containsExactlyInAnyOrder(first, second);
    }

    @Test
    void acceptsEventWithoutSubscribers() throws Exception {
        sendEvent("key-1");

        assertThat(repository.count()).isZero();
    }

    @Test
    void repeatedEventDoesNotDuplicateDeliveries() throws Exception {
        createEndpoint("\"order.created\"");

        sendEvent("key-1");
        sendEvent("key-1");

        assertThat(repository.count()).isEqualTo(1);
    }

    private UUID createEndpoint(String eventTypes) throws Exception {
        MvcTestResult result = post("/api/v1/endpoints",
                "{\"url\": \"https://example.com/hooks\", \"eventTypes\": [" + eventTypes + "]}", "unused");
        assertThat(result).hasStatus(HttpStatus.CREATED);
        return id(result);
    }

    private void disable(UUID endpointId) {
        assertThat(mvc.patch().uri("/api/v1/endpoints/{id}", endpointId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\": false}")).hasStatusOk();
    }

    private UUID sendEvent(String idempotencyKey) throws Exception {
        MvcTestResult result =
                post("/api/v1/events", "{\"type\": \"order.created\", \"data\": {\"orderId\": 42}}", idempotencyKey);
        assertThat(result).hasStatus(HttpStatus.ACCEPTED);
        return id(result);
    }

    private MvcTestResult post(String uri, String body, String idempotencyKey) {
        return mvc.post().uri(uri)
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    private static UUID id(MvcTestResult result) throws Exception {
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }
}
