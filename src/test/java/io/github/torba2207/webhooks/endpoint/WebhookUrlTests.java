package io.github.torba2207.webhooks.endpoint;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WebhookUrlTests {

    private final WebhookUrl.Validator validator = new WebhookUrl.Validator();

    @ParameterizedTest
    @ValueSource(strings = {
        "https://example.com",
        "http://example.com:8081/hooks?source=test",
        "HTTPS://example.com/hooks",
        "https://[2001:db8::1]/hooks"
    })
    void acceptsHttpUrls(String url) {
        assertThat(validator.isValid(url, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "",
        "example.com/hooks",
        "/hooks",
        "ftp://example.com",
        "file:///etc/passwd",
        "https:///hooks",
        "https://user:password@example.com",
        "https://example.com/#fragment",
        "https://example.com:0",
        "https://example.com:65536",
        "https://example.com/with space"
    })
    void rejectsOtherValues(String url) {
        assertThat(validator.isValid(url, null)).isFalse();
    }
}
