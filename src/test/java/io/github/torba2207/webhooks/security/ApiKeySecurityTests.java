package io.github.torba2207.webhooks.security;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.torba2207.webhooks.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ApiKeySecurityTests {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ApiKeyProperties properties;

    @Test
    void acceptsValidKey() {
        assertThat(mvc.get().uri("/api/v1/endpoints").header("X-API-Key", properties.apiKey())).hasStatusOk();
    }

    @Test
    void rejectsRequestWithoutKey() {
        MvcTestResult result = mvc.get().uri("/api/v1/endpoints").exchange();

        assertThat(result)
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .hasHeader("WWW-Authenticate", "ApiKey");
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(401);
    }

    @Test
    void rejectsWrongKey() {
        assertThat(mvc.get().uri("/api/v1/endpoints").header("X-API-Key", properties.apiKey() + "x"))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void rejectsWriteWithoutKey() {
        assertThat(mvc.post().uri("/api/v1/endpoints").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/info", "/unknown"})
    void protectsEverythingElseByDefault(String path) {
        assertThat(mvc.get().uri(path)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/health", "/actuator/health/readiness", "/v3/api-docs", "/swagger-ui/index.html"})
    void keepsHealthAndDocumentationPublic(String path) {
        assertThat(mvc.get().uri(path)).hasStatusOk();
    }
}
