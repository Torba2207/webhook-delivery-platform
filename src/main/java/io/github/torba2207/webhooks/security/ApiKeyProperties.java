package io.github.torba2207.webhooks.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("webhooks.security")
record ApiKeyProperties(String apiKey) {

    private static final int MIN_LENGTH = 32;

    /** Checked here and not with Bean Validation, because its startup failure report would print the rejected key. */
    ApiKeyProperties {
        if (apiKey == null || apiKey.isBlank() || apiKey.length() < MIN_LENGTH) {
            throw new IllegalArgumentException(
                    "API key (API_KEY) must be set and contain at least %d characters".formatted(MIN_LENGTH));
        }
    }

    @Override
    public String toString() {
        return "ApiKeyProperties[apiKey=***]";
    }
}
