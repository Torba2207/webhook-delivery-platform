package io.github.torba2207.webhooks.endpoint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import io.github.torba2207.webhooks.TestcontainersConfiguration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@WithMockUser
class EndpointApiTests {

    private static final String VALID_REQUEST = """
            {"url": "https://example.com/hooks", "eventTypes": ["order.paid", "order.created", "order.paid"]}
            """;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private EndpointRepository repository;

    @BeforeEach
    void cleanUp() {
        repository.deleteAll();
    }

    @Test
    void createsEnabledEndpointAndReturnsSecret() throws Exception {
        MvcTestResult result = post(VALID_REQUEST);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        String body = result.getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");
        assertThat(result.getResponse().getHeader("Location")).isEqualTo("/api/v1/endpoints/" + id);
        assertThat(JsonPath.<String>read(body, "$.secret")).startsWith("whsec_");
        assertThat(JsonPath.<Boolean>read(body, "$.enabled")).isTrue();
        assertThat(JsonPath.<List<String>>read(body, "$.eventTypes")).containsExactly("order.created", "order.paid");
    }

    @Test
    void doesNotExposeSecretAfterCreation() throws Exception {
        MvcTestResult created = post(VALID_REQUEST);
        String body = created.getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");

        MvcTestResult single = mvc.get().uri("/api/v1/endpoints/{id}", id).exchange();
        MvcTestResult list = mvc.get().uri("/api/v1/endpoints").exchange();
        MvcTestResult patched = patch(id, "{\"enabled\": false}");

        assertThat(single).hasStatusOk();
        assertThat(list).hasStatusOk();
        assertThat(patched).hasStatusOk();
        for (MvcTestResult result : List.of(single, list, patched)) {
            assertThat(result.getResponse().getContentAsString()).contains(id).doesNotContain("secret", "whsec_");
        }
        assertThat(JsonPath.<String>read(single.getResponse().getContentAsString(), "$.createdAt"))
                .isEqualTo(JsonPath.<String>read(body, "$.createdAt"));
    }

    @Test
    void listsNewestFirstWithPagination() throws Exception {
        String first = createEndpoint();
        String second = createEndpoint();

        String body = mvc.get().uri("/api/v1/endpoints?size=1").exchange().getResponse().getContentAsString();
        String nextBody =
                mvc.get().uri("/api/v1/endpoints?size=1&page=1").exchange().getResponse().getContentAsString();

        assertThat(JsonPath.<List<String>>read(body, "$.content[*].id")).containsExactly(second);
        assertThat(JsonPath.<Integer>read(body, "$.page.totalElements")).isEqualTo(2);
        assertThat(JsonPath.<List<String>>read(nextBody, "$.content[*].id")).containsExactly(first);
    }

    @Test
    void disablesEndpointWithoutChangingOtherFields() throws Exception {
        String id = createEndpoint();

        assertThat(patch(id, "{\"enabled\": false}")).hasStatusOk();

        Endpoint endpoint = repository.findById(UUID.fromString(id)).orElseThrow();
        assertThat(endpoint.isEnabled()).isFalse();
        assertThat(endpoint.getUrl()).isEqualTo("https://example.com/hooks");
        assertThat(endpoint.getEventTypes()).containsExactly("order.created", "order.paid");
    }

    @Test
    void updatesUrlAndEventTypes() throws Exception {
        String id = createEndpoint();

        assertThat(patch(id, "{\"url\": \"https://example.org/new\", \"eventTypes\": [\"user.deleted\"]}"))
                .hasStatusOk();

        Endpoint endpoint = repository.findById(UUID.fromString(id)).orElseThrow();
        assertThat(endpoint.getUrl()).isEqualTo("https://example.org/new");
        assertThat(endpoint.getEventTypes()).containsExactly("user.deleted");
        assertThat(endpoint.isEnabled()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{}",
        "{\"url\": \"https://example.com\"}",
        "{\"url\": \"https://example.com\", \"eventTypes\": []}",
        "{\"url\": \"https://example.com\", \"eventTypes\": [null]}",
        "{\"url\": \"https://example.com\", \"eventTypes\": [\"order..created\"]}",
        "{\"url\": \"ftp://example.com\", \"eventTypes\": [\"order.created\"]}",
        "not json"
    })
    void rejectsInvalidCreateRequest(String body) {
        assertThat(post(body))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(repository.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"url\": \"/hooks\"}", "{\"eventTypes\": []}"})
    void rejectsInvalidUpdateRequest(String body) throws Exception {
        assertThat(patch(createEndpoint(), body)).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "size=0", "size=101"})
    void rejectsInvalidPagination(String query) {
        assertThat(mvc.get().uri("/api/v1/endpoints?" + query)).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void returnsNotFoundForUnknownEndpoint() {
        String id = UUID.randomUUID().toString();

        assertThat(mvc.get().uri("/api/v1/endpoints/{id}", id))
                .hasStatus(HttpStatus.NOT_FOUND)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(patch(id, "{\"enabled\": false}")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void detectsConcurrentUpdates() throws Exception {
        UUID id = UUID.fromString(createEndpoint());
        Endpoint stale = repository.findById(id).orElseThrow();
        assertThat(patch(id.toString(), "{\"enabled\": false}")).hasStatusOk();

        stale.update("https://example.org/stale", null, null);

        assertThatThrownBy(() -> repository.saveAndFlush(stale)).isInstanceOf(OptimisticLockingFailureException.class);
    }

    private String createEndpoint() throws Exception {
        return JsonPath.read(post(VALID_REQUEST).getResponse().getContentAsString(), "$.id");
    }

    private MvcTestResult post(String body) {
        return mvc.post().uri("/api/v1/endpoints").contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private MvcTestResult patch(String id, String body) {
        return mvc.patch().uri("/api/v1/endpoints/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }
}
