package io.github.torba2207.webhooks.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.github.torba2207.webhooks.TestcontainersConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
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
@Sql(statements = {
    "TRUNCATE endpoints, events CASCADE",
    """
    INSERT INTO endpoints (id, url, event_types, secret, enabled, created_at, updated_at, version)
    VALUES (uuidv7(), 'https://example.com', '{order.created}', 'whsec_', true, now(), now(), 0);
    """,
    "INSERT INTO events (type, data) VALUES ('order.created', '{}'), ('order.created', '{}')",
    """
    INSERT INTO deliveries (id, event_id, endpoint_id, status, next_attempt_at, created_at, version)
    SELECT uuidv7(), events.id, endpoints.id, 'PENDING', now() - interval '1 minute', now(), 0 FROM events, endpoints;
    """
})
class DeliveryApiTests {

    private static final Duration LEASE = Duration.ofSeconds(60);

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private DeliveryQueue queue;

    @Autowired
    private DeliveryRepository repository;

    private UUID dead;
    private UUID pending;

    @BeforeEach
    void killOneDelivery() {
        ClaimedDelivery claimed = queue.claim(1, Instant.now(), LEASE).getFirst();
        queue.complete(claimed, AttemptResult.failure(Instant.now(), Duration.ZERO, AttemptError.ENDPOINT_DISABLED));
        dead = claimed.id();
        pending = repository.findByStatus(DeliveryStatus.PENDING, Pageable.unpaged())
                .getContent().getFirst().getId();
    }

    @Test
    void filtersByStatus() throws Exception {
        String all = get("/api/v1/deliveries");
        String deadOnly = get("/api/v1/deliveries?status=DEAD");

        assertThat(JsonPath.<List<String>>read(all, "$.content[*].id"))
                .containsExactlyInAnyOrder(dead.toString(), pending.toString());
        assertThat(JsonPath.<List<String>>read(deadOnly, "$.content[*].id")).containsExactly(dead.toString());
        assertThat(JsonPath.<Integer>read(deadOnly, "$.content[0].attemptCount")).isEqualTo(1);
        assertThat(JsonPath.<Object>read(deadOnly, "$.content[0].nextAttemptAt")).isNull();
    }

    @Test
    void rejectsUnknownStatus() {
        MvcTestResult result = mvc.get().uri("/api/v1/deliveries?status=LOST").exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("status");
    }

    @Test
    void showsAttemptHistory() throws Exception {
        String body = get("/api/v1/deliveries/" + dead + "/attempts");

        assertThat(JsonPath.<List<Integer>>read(body, "$[*].number")).containsExactly(1);
        assertThat(JsonPath.<String>read(body, "$[0].error")).isEqualTo("ENDPOINT_DISABLED");
        assertThat(JsonPath.<Object>read(body, "$[0].responseStatus")).isNull();
        assertThat(get("/api/v1/deliveries/" + pending + "/attempts")).isEqualTo("[]");
    }

    @Test
    void retriesDeadDeliveryOnce() {
        MvcTestResult first = retry(dead);

        assertThat(first).hasStatus(HttpStatus.ACCEPTED);
        assertThat(first).bodyJson().extractingPath("$.status").isEqualTo("PENDING");
        assertThat(first).bodyJson().extractingPath("$.nextAttemptAt").isNotNull();
        assertThat(retry(dead))
                .hasStatus(HttpStatus.CONFLICT)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void doesNotRetryPendingDelivery() {
        assertThat(retry(pending)).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void returnsNotFoundForUnknownDelivery() {
        assertThat(retry(UUID.randomUUID())).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/api/v1/deliveries/{id}/attempts", UUID.randomUUID()))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    private MvcTestResult retry(UUID id) {
        return mvc.post().uri("/api/v1/deliveries/{id}/retry", id).exchange();
    }

    private String get(String uri) throws Exception {
        MvcTestResult result = mvc.get().uri(uri).exchange();
        assertThat(result).hasStatusOk();
        return result.getResponse().getContentAsString();
    }
}
