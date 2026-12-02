package io.github.torba2207.webhooks.endpoint;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/endpoints")
@Tag(name = "Endpoints")
class EndpointController {

    private final EndpointService service;

    EndpointController(EndpointService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Create an endpoint", description = "The signing secret is returned only in this response.")
    ResponseEntity<CreatedEndpointResponse> create(@Valid @RequestBody CreateEndpointRequest request) {
        Endpoint endpoint = service.create(request.url(), request.eventTypes());
        return ResponseEntity.created(URI.create("/api/v1/endpoints/" + endpoint.getId()))
                .body(CreatedEndpointResponse.from(endpoint));
    }

    @GetMapping
    @Operation(summary = "List endpoints, newest first")
    PagedModel<EndpointResponse> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return new PagedModel<>(service.list(page, size).map(EndpointResponse::from));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an endpoint")
    EndpointResponse get(@PathVariable UUID id) {
        return EndpointResponse.from(service.get(id));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Update, enable or disable an endpoint", description = "Omitted fields are left unchanged.")
    EndpointResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateEndpointRequest request) {
        return EndpointResponse.from(service.update(id, request.url(), request.eventTypes(), request.enabled()));
    }

    @ExceptionHandler
    ProblemDetail handleNotFound(EndpointNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handleConcurrentUpdate(OptimisticLockingFailureException e) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, "The endpoint was modified concurrently, retry the request");
    }
}
