package io.github.torba2207.webhooks.delivery;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class DeliveryService {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final DeliveryRepository repository;
    private final DeliveryQueue queue;

    DeliveryService(DeliveryRepository repository, DeliveryQueue queue) {
        this.repository = repository;
        this.queue = queue;
    }

    Page<Delivery> list(DeliveryStatus status, int page, int size) {
        PageRequest pageRequest = PageRequest.of(page, size, NEWEST_FIRST);
        return status == null ? repository.findAll(pageRequest) : repository.findByStatus(status, pageRequest);
    }

    List<DeliveryAttempt> attempts(UUID id) {
        if (!repository.existsById(id)) {
            throw new DeliveryNotFoundException(id);
        }
        return queue.findAttempts(id);
    }

    @Transactional
    Delivery retry(UUID id) {
        boolean retried = queue.retryDead(id, Instant.now());
        Delivery delivery = repository.findById(id).orElseThrow(() -> new DeliveryNotFoundException(id));
        if (!retried) {
            throw new DeliveryNotDeadException(id);
        }
        return delivery;
    }
}
