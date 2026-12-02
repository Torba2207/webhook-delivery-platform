package io.github.torba2207.webhooks.endpoint;

import java.util.Collection;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class EndpointService {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final EndpointRepository repository;
    private final SecretGenerator secretGenerator;

    EndpointService(EndpointRepository repository, SecretGenerator secretGenerator) {
        this.repository = repository;
        this.secretGenerator = secretGenerator;
    }

    @Transactional
    Endpoint create(String url, Collection<String> eventTypes) {
        return repository.save(new Endpoint(url, eventTypes, secretGenerator.generate()));
    }

    Endpoint get(UUID id) {
        return repository.findById(id).orElseThrow(() -> new EndpointNotFoundException(id));
    }

    Page<Endpoint> list(int page, int size) {
        return repository.findAll(PageRequest.of(page, size, NEWEST_FIRST));
    }

    @Transactional
    Endpoint update(UUID id, String url, Collection<String> eventTypes, Boolean enabled) {
        Endpoint endpoint = get(id);
        endpoint.update(url, eventTypes, enabled);
        return endpoint;
    }
}
