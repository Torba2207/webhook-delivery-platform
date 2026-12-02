package io.github.torba2207.webhooks.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import io.github.torba2207.webhooks.TestcontainersConfiguration;
import io.github.torba2207.webhooks.endpoint.EndpointSubscriptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class EventAtomicityTests {

    @Autowired
    private EventService service;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JdbcClient jdbc;

    @MockitoBean
    private EndpointSubscriptions subscriptions;

    @Test
    void doesNotStoreEventWhenFanOutFails() {
        when(subscriptions.findSubscribedEndpointIds(any())).thenThrow(new IllegalStateException("fan-out failed"));

        assertThatThrownBy(() -> service.accept("order.created", jsonMapper.createObjectNode(), "key-1"))
                .hasMessage("fan-out failed");

        assertThat(jdbc.sql("SELECT count(*) FROM events").query(Long.class).single()).isZero();
    }
}
