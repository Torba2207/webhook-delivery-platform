package io.github.torba2207.webhooks.event;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/events")
@Tag(name = "Events")
class EventController {

    private final EventService service;

    EventController(EventService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(
            summary = "Accept an event for delivery",
            description = "Repeating a request with the same Idempotency-Key returns the original event.")
    ResponseEntity<AcceptedEventResponse> accept(
            @RequestHeader(name = "Idempotency-Key", required = false) @Size(min = 1, max = 255) String idempotencyKey,
            @Valid @RequestBody CreateEventRequest request) {
        Event event = service.accept(request.type(), request.data(), idempotencyKey);
        return ResponseEntity.accepted()
                .location(URI.create("/api/v1/events/" + event.id()))
                .body(new AcceptedEventResponse(event.id()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an event")
    EventResponse get(@PathVariable UUID id) {
        return EventResponse.from(service.get(id));
    }

    @ExceptionHandler
    ProblemDetail handleNotFound(EventNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handleReusedKey(IdempotencyKeyReusedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
    }
}
