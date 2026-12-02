package io.github.torba2207.webhooks.endpoint;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface EndpointRepository extends JpaRepository<Endpoint, UUID> {
}
