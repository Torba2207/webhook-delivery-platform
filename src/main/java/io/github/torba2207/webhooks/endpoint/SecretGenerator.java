package io.github.torba2207.webhooks.endpoint;

import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.stereotype.Component;

/** Generates signing secrets in the Standard Webhooks format: {@code whsec_} followed by base64-encoded random bytes. */
@Component
class SecretGenerator {

    static final String PREFIX = "whsec_";
    static final int SECRET_BYTES = 32;

    private final SecureRandom random = new SecureRandom();

    String generate() {
        byte[] bytes = new byte[SECRET_BYTES];
        random.nextBytes(bytes);
        return PREFIX + Base64.getEncoder().encodeToString(bytes);
    }
}
