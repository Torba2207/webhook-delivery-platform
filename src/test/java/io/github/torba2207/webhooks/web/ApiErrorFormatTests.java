package io.github.torba2207.webhooks.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.github.torba2207.webhooks.TestcontainersConfiguration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@WithMockUser
class ApiErrorFormatTests {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void listsAllInvalidBodyFields() throws Exception {
        MvcTestResult result = post("""
                {"url": "ftp://example.com", "eventTypes": ["order.created", "order..paid"]}
                """);

        assertThat(invalidFields(result)).containsExactly("eventTypes[1]", "url");
        assertThat(JsonPath.<List<String>>read(result.getResponse().getContentAsString(), "$.errors[*].message"))
                .containsExactly(
                        "must be a dot-separated name of at most 128 letters, digits and underscores",
                        "must be an absolute http or https URL without credentials or fragment");
    }

    @Test
    void namesBodyFieldWithWrongType() throws Exception {
        assertThat(invalidFields(post("""
                {"url": "https://example.com", "eventTypes": [{"name": "order.created"}]}
                """))).containsExactly("eventTypes[0]");
    }

    @ParameterizedTest
    @CsvSource({
        "/api/v1/endpoints?size=101, size",
        "/api/v1/endpoints?page=abc, page",
        "/api/v1/endpoints/not-a-uuid, id"
    })
    void namesInvalidParameter(String uri, String field) throws Exception {
        assertThat(invalidFields(mvc.get().uri(uri).exchange())).containsExactly(field);
    }

    @Test
    void omitsErrorsForMalformedJson() {
        MvcTestResult result = post("not json");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().doesNotHavePath("$.errors");
    }

    private MvcTestResult post(String body) {
        return mvc.post().uri("/api/v1/endpoints").contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private static List<String> invalidFields(MvcTestResult result) throws Exception {
        assertThat(result)
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        return JsonPath.read(result.getResponse().getContentAsString(), "$.errors[*].field");
    }
}
