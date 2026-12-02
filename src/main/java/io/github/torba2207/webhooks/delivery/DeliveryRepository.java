package io.github.torba2207.webhooks.delivery;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface DeliveryRepository extends JpaRepository<Delivery, UUID> {
}
