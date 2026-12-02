package io.github.torba2207.webhooks.delivery;

import io.github.torba2207.webhooks.endpoint.EndpointTarget;
import io.github.torba2207.webhooks.event.Event;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLException;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.SystemDefaultDnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.routing.RoutingSupport;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpException;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Sends one signed webhook request and reports the outcome. Never follows redirects and never retries by itself. */
@Component
class WebhookSender {

    private static final Logger log = LoggerFactory.getLogger(WebhookSender.class);

    private final JsonMapper jsonMapper;
    private final Duration timeout;
    private final CloseableHttpClient client;
    private final ScheduledExecutorService deadlines =
            Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("webhook-deadlines").factory());

    WebhookSender(JsonMapper jsonMapper, DeliveryProperties properties) {
        this.jsonMapper = jsonMapper;
        this.timeout = properties.timeout();
        this.client = createClient(properties);
    }

    private static CloseableHttpClient createClient(DeliveryProperties properties) {
        Timeout timeout = Timeout.of(properties.timeout());
        DnsResolver dnsResolver =
                properties.allowPrivateAddresses() ? SystemDefaultDnsResolver.INSTANCE : new PublicAddressResolver();
        return HttpClients.custom()
                .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
                        .setDnsResolver(dnsResolver)
                        .setMaxConnTotal(properties.concurrency())
                        .setMaxConnPerRoute(properties.concurrency())
                        .setDefaultConnectionConfig(ConnectionConfig.custom()
                                .setConnectTimeout(timeout)
                                .setSocketTimeout(timeout)
                                .build())
                        .build())
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setConnectionRequestTimeout(timeout)
                        .setResponseTimeout(timeout)
                        .setProtocolUpgradeEnabled(false)
                        .build())
                .setUserAgent("webhook-delivery-platform")
                .disableRedirectHandling()
                .disableAutomaticRetries()
                .disableCookieManagement()
                .disableAuthCaching()
                .disableContentCompression()
                .build();
    }

    AttemptResult send(EndpointTarget target, Event event) {
        Instant startedAt = Instant.now();
        long startedNanos = System.nanoTime();
        HttpPost request = createRequest(target, event, startedAt);
        // Socket timeouts limit the wait for each read only. A receiver that keeps sending a byte at a time
        // is stopped by this deadline for the whole request.
        Future<?> deadline = deadlines.schedule(request::cancel, timeout.toMillis(), TimeUnit.MILLISECONDS);
        try {
            int status = client.executeOpen(RoutingSupport.determineHost(request), request, null).getCode();
            AttemptResult result = AttemptResult.response(startedAt, elapsed(startedNanos), status);
            // Only the status matters. Cancelling drops the connection at once and returns its slot to the pool,
            // while closing the response would first read the body, which may be endless.
            request.cancel();
            return result;
        } catch (IOException | HttpException | RuntimeException e) {
            AttemptError error = request.isCancelled() ? AttemptError.TIMEOUT : classify(e);
            log.debug("Webhook request to {} failed: {}", target.url(), error, e);
            return AttemptResult.failure(startedAt, elapsed(startedNanos), error);
        } finally {
            deadline.cancel(false);
        }
    }

    private HttpPost createRequest(EndpointTarget target, Event event, Instant now) {
        String id = event.id().toString();
        long timestamp = now.getEpochSecond();
        String body = jsonMapper.writeValueAsString(WebhookMessage.from(event));
        HttpPost request = new HttpPost(URI.create(target.url()));
        request.setHeader("webhook-id", id);
        request.setHeader("webhook-timestamp", Long.toString(timestamp));
        request.setHeader("webhook-signature", WebhookSigner.sign(target.secret(), id, timestamp, body));
        request.setEntity(new StringEntity(body, ContentType.APPLICATION_JSON));
        return request;
    }

    private static AttemptError classify(Exception e) {
        return switch (e) {
            case BlockedAddressException _ -> AttemptError.BLOCKED_ADDRESS;
            case UnknownHostException _ -> AttemptError.UNKNOWN_HOST;
            case SocketTimeoutException _ -> AttemptError.TIMEOUT;
            case SSLException _ -> AttemptError.TLS_ERROR;
            default -> AttemptError.REQUEST_FAILED;
        };
    }

    private static Duration elapsed(long startedNanos) {
        return Duration.ofNanos(System.nanoTime() - startedNanos);
    }

    @PreDestroy
    void close() throws IOException {
        deadlines.shutdownNow();
        client.close();
    }
}
