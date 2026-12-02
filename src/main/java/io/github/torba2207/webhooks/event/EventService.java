package io.github.torba2207.webhooks.event;

import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@Service
class EventService {

    private final EventRepository repository;
    private final ApplicationEventPublisher publisher;
    private final JsonMapper jsonMapper;

    EventService(EventRepository repository, ApplicationEventPublisher publisher, JsonMapper jsonMapper) {
        this.repository = repository;
        this.publisher = publisher;
        this.jsonMapper = jsonMapper;
    }

    /** Stores the event, or returns the existing one if the request repeats an idempotency key. */
    @Transactional
    Event accept(String type, ObjectNode data, String idempotencyKey) {
        String json = jsonMapper.writeValueAsString(data);
        Optional<Event> inserted = repository.insertIfAbsent(type, json, idempotencyKey);
        if (inserted.isPresent()) {
            publisher.publishEvent(new EventAccepted(inserted.get().id(), type));
            return inserted.get();
        }
        Event existing = repository.findByIdempotencyKey(idempotencyKey).orElseThrow();
        // The same JSON with another field order is still the same content.
        boolean sameData = existing.data().equals(json) || jsonMapper.readTree(existing.data()).equals(data);
        if (!existing.type().equals(type) || !sameData) {
            throw new IdempotencyKeyReusedException();
        }
        return existing;
    }

    @Transactional(readOnly = true)
    Event get(UUID id) {
        return repository.findById(id).orElseThrow(() -> new EventNotFoundException(id));
    }
}
