package io.github.torba2207.webhooks.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import io.github.torba2207.webhooks.endpoint.EndpointTarget;
import io.github.torba2207.webhooks.event.Event;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

class WebhookSenderTests {

    private static final String SECRET = "whsec_MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw";
    private static final Duration TIMEOUT = Duration.ofSeconds(1);
    private static final Event EVENT = new Event(
            UUID.randomUUID(), "order.created", "{\"name\":\"żółw\",\"total\":1.10}", Instant.parse("2026-12-02T10:00:00Z"));

    private final AtomicInteger requests = new AtomicInteger();
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void sendsSignedRequest() {
        AtomicReference<Headers> headers = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        handle(exchange -> {
            headers.set(exchange.getRequestHeaders());
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });

        AttemptResult result = send(url(), true);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.responseStatus()).isEqualTo(204);
        assertThat(body.get()).isEqualTo("""
                {"type":"order.created","timestamp":"2026-12-02T10:00:00Z","data":{"name":"żółw","total":1.10}}""");
        String id = headers.get().getFirst("webhook-id");
        long timestamp = Long.parseLong(headers.get().getFirst("webhook-timestamp"));
        assertThat(id).isEqualTo(EVENT.id().toString());
        assertThat(Instant.ofEpochSecond(timestamp)).isBetween(Instant.now().minusSeconds(10), Instant.now());
        assertThat(headers.get().getFirst("webhook-signature"))
                .isEqualTo(WebhookSigner.sign(SECRET, id, timestamp, body.get()));
        assertThat(headers.get().getFirst("Content-Type")).startsWith("application/json");
    }

    @Test
    void doesNotFollowRedirects() {
        handle(exchange -> {
            exchange.getResponseHeaders().set("Location", url());
            exchange.sendResponseHeaders(307, -1);
            exchange.close();
        });

        AttemptResult result = send(url(), true);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.responseStatus()).isEqualTo(307);
        assertThat(requests).hasValue(1);
    }

    @Test
    void reportsServerErrorWithoutRetrying() {
        handle(exchange -> {
            exchange.getResponseHeaders().set("Retry-After", "0");
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });

        AttemptResult result = send(url(), true);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.responseStatus()).isEqualTo(503);
        assertThat(requests).hasValue(1);
    }

    @Test
    void doesNotWaitForEndlessResponseBody() {
        handle(exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                while (true) {
                    body.write(new byte[8192]);
                }
            }
        });

        AttemptResult result = send(url(), true);

        assertThat(result.responseStatus()).isEqualTo(200);
        assertThat(result.duration()).isLessThan(TIMEOUT);
    }

    @Test
    void stopsReceiverThatSendsHeadersSlowly() throws Exception {
        try (ServerSocket slowServer = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Thread.startVirtualThread(() -> dripHeaders(slowServer));

            AttemptResult result = send("http://127.0.0.1:" + slowServer.getLocalPort(), true);

            assertThat(result.error()).isEqualTo(AttemptError.TIMEOUT);
            assertThat(result.duration()).isBetween(TIMEOUT.minusMillis(100), TIMEOUT.multipliedBy(3));
        }
    }

    @Test
    void reportsRefusedConnection() {
        String url = url();
        server.stop(0);

        assertThat(send(url, true).error()).isEqualTo(AttemptError.REQUEST_FAILED);
    }

    @Test
    void reportsUnknownHost() {
        assertThat(send("http://unknown.invalid", true).error()).isEqualTo(AttemptError.UNKNOWN_HOST);
    }

    @Test
    void reportsTlsError() throws Exception {
        try (ServerSocket plainServer = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Thread.startVirtualThread(() -> answerWithoutTls(plainServer));

            AttemptResult result = send("https://127.0.0.1:" + plainServer.getLocalPort(), true);

            assertThat(result.error()).isEqualTo(AttemptError.TLS_ERROR);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "localhost", "[::1]", "[::ffff:127.0.0.1]", "2130706433", "0.0.0.0"})
    void blocksInternalAddresses(String host) {
        handle(exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });

        AttemptResult result = send("http://%s:%d/".formatted(host, server.getAddress().getPort()), false);

        assertThat(result.error()).isEqualTo(AttemptError.BLOCKED_ADDRESS);
        assertThat(requests).hasValue(0);
    }

    private AttemptResult send(String url, boolean allowPrivateAddresses) {
        DeliveryProperties properties =
                new DeliveryProperties(5, TIMEOUT, TIMEOUT.multipliedBy(2), allowPrivateAddresses);
        WebhookSender sender = new WebhookSender(JsonMapper.builder().build(), properties);
        try {
            return sender.send(new EndpointTarget(url, SECRET, true), EVENT);
        } finally {
            try {
                sender.close();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private void handle(HttpHandler handler) {
        server.createContext("/", exchange -> {
            requests.incrementAndGet();
            handler.handle(exchange);
        });
    }

    private String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/hooks";
    }

    private static void answerWithoutTls(ServerSocket server) {
        try (Socket socket = server.accept()) {
            socket.getInputStream().read(new byte[4096]);
            socket.getOutputStream().write("HTTP/1.1 400 Bad Request\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
        } catch (IOException e) {
            // The client closed the connection first.
        }
    }

    /** Sends a byte every 200 ms, so a socket read never times out. */
    private static void dripHeaders(ServerSocket server) {
        try (Socket socket = server.accept()) {
            OutputStream output = socket.getOutputStream();
            output.write("HTTP/1.1 200 OK\r\nX-Slow: ".getBytes(StandardCharsets.US_ASCII));
            while (true) {
                output.write('a');
                output.flush();
                Thread.sleep(200);
            }
        } catch (IOException | InterruptedException e) {
            // The client gave up, as expected.
        }
    }
}
