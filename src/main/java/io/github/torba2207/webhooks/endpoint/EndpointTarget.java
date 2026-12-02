package io.github.torba2207.webhooks.endpoint;

/** What is needed to send a webhook to an endpoint. */
public record EndpointTarget(String url, String secret, boolean enabled) {

    /** Keeps the signing secret out of logs. */
    @Override
    public String toString() {
        return "EndpointTarget[url=%s, secret=***, enabled=%s]".formatted(url, enabled);
    }
}
