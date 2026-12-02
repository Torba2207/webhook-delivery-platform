package io.github.torba2207.webhooks.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import io.github.torba2207.webhooks.TestcontainersConfiguration;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

/** The whole path from the API to a receiver, with the worker running. */
@SpringBootTest(properties = {
    "webhooks.delivery.worker-enabled=true",
    "webhooks.delivery.poll-interval=50ms",
    "webhooks.delivery.concurrency=4",
    "webhooks.delivery.allow-private-addresses=true",
    "webhooks.delivery.retry.initial-delay=10ms",
    "webhooks.delivery.retry.multiplier=1"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@WithMockUser
@Sql(statements = "TRUNCATE endpoints, events CASCADE")
class DeliveryWorkerTests {

    private final Queue<String> receivedIds = new ConcurrentLinkedQueue<>();
    /** Statuses to answer with, then 200. */
    private final Queue<Integer> responses = new ConcurrentLinkedQueue<>();
    private HttpServer receiver;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private DeliveryRepository repository;

    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void startReceiver() throws IOException {
        receiver = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        receiver.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        receiver.createContext("/", exchange -> {
            receivedIds.add(exchange.getRequestHeaders().getFirst("webhook-id"));
            Integer status = responses.poll();
            exchange.sendResponseHeaders(status == null ? 200 : status, -1);
            exchange.close();
        });
        receiver.start();
    }

    @AfterEach
    void stopReceiver() {
        receiver.stop(0);
    }

    @Test
    void deliversMoreEventsThanConcurrencyAllowsAtOnce() throws Exception {
        createEndpoint();

        for (int i = 0; i < 30; i++) {
            sendEvent();
        }

        awaitAll(DeliveryStatus.SUCCEEDED, 30);
        assertThat(receivedIds).hasSize(30).doesNotHaveDuplicates();
    }

    @Test
    void retriesUntilReceiverRecovers() throws Exception {
        responses.addAll(List.of(500, 500));
        createEndpoint();

        sendEvent();

        awaitAll(DeliveryStatus.SUCCEEDED, 1);
        assertThat(attemptStatuses()).containsExactly(500, 500, 200);
        assertThat(receivedIds).hasSize(3).containsOnly(receivedIds.peek());
    }

    @Test
    void deliversDeadDeliveryAfterManualRetry() throws Exception {
        responses.addAll(Collections.nCopies(6, 503));
        createEndpoint();
        sendEvent();
        awaitAll(DeliveryStatus.DEAD, 1);
        assertThat(receivedIds).hasSize(6);

        assertThat(post("/api/v1/deliveries/" + repository.findAll().getFirst().getId() + "/retry", ""))
                .hasStatus(HttpStatus.ACCEPTED);

        awaitAll(DeliveryStatus.SUCCEEDED, 1);
        assertThat(attemptStatuses()).containsExactly(503, 503, 503, 503, 503, 503, 200);
    }

    private List<Integer> attemptStatuses() {
        return jdbc.sql("SELECT response_status FROM delivery_attempts ORDER BY attempt_number")
                .query(Integer.class)
                .list();
    }

    private void awaitAll(DeliveryStatus status, int count) {
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> assertThat(repository.findAll())
                .hasSize(count)
                .extracting(Delivery::getStatus)
                .containsOnly(status));
    }

    private void createEndpoint() {
        String url = "http://127.0.0.1:" + receiver.getAddress().getPort() + "/hooks";
        assertThat(post("/api/v1/endpoints", "{\"url\": \"" + url + "\", \"eventTypes\": [\"order.created\"]}"))
                .hasStatus(HttpStatus.CREATED);
    }

    private String sendEvent() throws Exception {
        MvcTestResult result = post("/api/v1/events", "{\"type\": \"order.created\", \"data\": {\"orderId\": 42}}");
        assertThat(result).hasStatus(HttpStatus.ACCEPTED);
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private MvcTestResult post(String uri, String body) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }
}
