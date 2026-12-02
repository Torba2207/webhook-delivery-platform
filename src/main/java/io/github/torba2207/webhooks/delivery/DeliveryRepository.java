package io.github.torba2207.webhooks.delivery;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface DeliveryRepository extends JpaRepository<Delivery, UUID> {

    Page<Delivery> findByStatus(DeliveryStatus status, Pageable pageable);
}
