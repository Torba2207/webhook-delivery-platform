package io.github.torba2207.webhooks.endpoint;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class SecretGeneratorTests {

    private final SecretGenerator generator = new SecretGenerator();

    @Test
    void generatesStandardWebhooksSecret() {
        String secret = generator.generate();

        assertThat(secret).startsWith("whsec_");
        assertThat(Base64.getDecoder().decode(secret.substring("whsec_".length()))).hasSize(32);
    }

    @Test
    void generatesDifferentSecrets() {
        assertThat(generator.generate()).isNotEqualTo(generator.generate());
    }
}
