package io.github.torba2207.webhooks.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class ApiKeyPropertiesTests {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "too-short", "                                        "})
    void rejectsMissingOrWeakKey(String key) {
        assertThatIllegalArgumentException().isThrownBy(() -> new ApiKeyProperties(key));
    }

    @Test
    void doesNotPrintKey() {
        String key = "a".repeat(32);

        assertThat(new ApiKeyProperties(key).toString()).doesNotContain(key);
    }
}
