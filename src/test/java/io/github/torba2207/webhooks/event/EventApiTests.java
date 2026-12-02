package io.github.torba2207.webhooks.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.github.torba2207.webhooks.TestcontainersConfiguration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@WithMockUser
@Sql(statements = "TRUNCATE endpoints, events CASCADE")
class EventApiTests {

    private static final String REQUEST = """
            {"type": "order.created", "data": {"orderId": 42, "total": 10.50}}
            """;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private EventService service;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void acceptsEvent() throws Exception {
        MvcTestResult result = post(REQUEST, null);

        assertThat(result).hasStatus(HttpStatus.ACCEPTED);
        String id = id(result);
        assertThat(result.getResponse().getHeader("Location")).isEqualTo("/api/v1/events/" + id);
        String body = mvc.get().uri("/api/v1/events/{id}", id).exchange().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(body, "$.type")).isEqualTo("order.created");
        assertThat(JsonPath.<Integer>read(body, "$.data.orderId")).isEqualTo(42);
    }

    @Test
    void keepsFieldOrderAndNumbersExactly() throws Exception {
        String data = "{\"b\":1.10,\"a\":12345678901234567890.1234567890123456789,\"text\":\"żółw \\u0000\"}";

        String id = id(post("{\"type\":\"order.created\",\"data\":" + data + "}", null));

        assertThat(mvc.get().uri("/api/v1/events/{id}", id).exchange().getResponse().getContentAsString())
                .contains("\"data\":" + data);
    }

    @Test
    void repeatedKeyReturnsOriginalEvent() throws Exception {
        String first = id(post(REQUEST, "key-1"));
        MvcTestResult repeated = post("""
                {"data": {"total": 10.50, "orderId": 42}, "type": "order.created"}
                """, "key-1");

        assertThat(repeated).hasStatus(HttpStatus.ACCEPTED);
        assertThat(id(repeated)).isEqualTo(first);
        assertThat(countEvents()).isEqualTo(1);
    }

    @Test
    void createsSeparateEventsForDifferentOrMissingKeys() {
        post(REQUEST, "key-1");
        post(REQUEST, "key-2");
        post(REQUEST, null);
        post(REQUEST, null);

        assertThat(countEvents()).isEqualTo(4);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"type\": \"order.paid\", \"data\": {\"orderId\": 42, \"total\": 10.50}}",
        "{\"type\": \"order.created\", \"data\": {\"orderId\": 43, \"total\": 10.50}}"
    })
    void rejectsKeyReusedWithDifferentContent(String body) {
        post(REQUEST, "key-1");

        assertThat(post(body, "key-1"))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(countEvents()).isEqualTo(1);
    }

    @Test
    void concurrentRequestsWithSameKeyCreateOneEvent() throws Exception {
        int requests = 20;
        ObjectNode data = jsonMapper.createObjectNode().put("orderId", 42);
        CountDownLatch start = new CountDownLatch(1);
        Set<UUID> ids = new HashSet<>();

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Event>> results = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                results.add(executor.submit(() -> {
                    start.await();
                    return service.accept("order.created", data, "key-1");
                }));
            }
            start.countDown();
            for (Future<Event> result : results) {
                ids.add(result.get().id());
            }
        }

        assertThat(ids).hasSize(1);
        assertThat(countEvents()).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "{\"data\": {}} | type",
        "{\"type\": \"order..created\", \"data\": {}} | type",
        "{\"type\": \"order.created\"} | data",
        "{\"type\": \"order.created\", \"data\": null} | data",
        "{\"type\": \"order.created\", \"data\": [1]} | data",
        "{\"type\": \"order.created\", \"data\": \"text\"} | data"
    })
    void rejectsInvalidRequest(String body, String field) throws Exception {
        MvcTestResult result = post(body, null);

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(invalidFields(result)).containsExactly(field);
    }

    @Test
    void rejectsTooLongKey() throws Exception {
        MvcTestResult result = post(REQUEST, "k".repeat(256));

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(invalidFields(result)).containsExactly("Idempotency-Key");
    }

    @Test
    void acceptsLargeEventWithinLimit() {
        assertThat(post(requestWithText(250 * 1024), "key-1")).hasStatus(HttpStatus.ACCEPTED);
        assertThat(post(requestWithText(250 * 1024), "key-1")).hasStatus(HttpStatus.ACCEPTED);
        assertThat(countEvents()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(ints = {300 * 1024, 5 * 1024 * 1024})
    void rejectsTooLargeRequest(int size) {
        assertThat(post(requestWithText(size), null))
                .hasStatus(HttpStatus.CONTENT_TOO_LARGE)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(countEvents()).isZero();
    }

    private static String requestWithText(int size) {
        return "{\"type\": \"order.created\", \"data\": {\"text\": \"" + "a".repeat(size) + "\"}}";
    }

    @Test
    void returnsNotFoundForUnknownEvent() {
        assertThat(mvc.get().uri("/api/v1/events/{id}", UUID.randomUUID())).hasStatus(HttpStatus.NOT_FOUND);
    }

    private MvcTestResult post(String body, String idempotencyKey) {
        var request = mvc.post().uri("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content(body);
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey);
        }
        return request.exchange();
    }

    private long countEvents() {
        return jdbc.sql("SELECT count(*) FROM events").query(Long.class).single();
    }

    private static String id(MvcTestResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private static List<String> invalidFields(MvcTestResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.errors[*].field");
    }
}
