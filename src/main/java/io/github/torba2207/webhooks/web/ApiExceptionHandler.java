package io.github.torba2207.webhooks.web;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.Errors;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.core.exc.StreamConstraintsException;
import tools.jackson.databind.exc.MismatchedInputException;

/** Renders Spring MVC errors as Problem Details and adds an {@code errors} list that names the invalid fields. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String WRONG_TYPE = "has an invalid type or format";

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(exception, body, headers, status, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem) {
            List<InvalidField> errors = invalidFields(exception)
                    .sorted(Comparator.comparing(InvalidField::field).thenComparing(InvalidField::message))
                    .toList();
            if (!errors.isEmpty()) {
                problem.setProperty("errors", errors);
            }
        }
        return response;
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (exception.getCause() instanceof StreamConstraintsException) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                    HttpStatus.CONTENT_TOO_LARGE, "The request body is too large or too deeply nested");
            return handleExceptionInternal(exception, problem, headers, HttpStatus.CONTENT_TOO_LARGE, request);
        }
        return super.handleHttpMessageNotReadable(exception, headers, status, request);
    }

    private static Stream<InvalidField> invalidFields(Exception exception) {
        return switch (exception) {
            case MethodArgumentNotValidException e -> fromBody(e.getBindingResult());
            case HandlerMethodValidationException e ->
                    e.getParameterValidationResults().stream().flatMap(ApiExceptionHandler::fromParameter);
            case MethodArgumentTypeMismatchException e -> Stream.of(new InvalidField(e.getName(), WRONG_TYPE));
            case HttpMessageNotReadableException e when e.getCause() instanceof MismatchedInputException cause
                    && !cause.getPath().isEmpty() -> Stream.of(new InvalidField(path(cause), WRONG_TYPE));
            default -> Stream.empty();
        };
    }

    private static Stream<InvalidField> fromBody(Errors errors) {
        return errors.getFieldErrors().stream()
                .map(error -> new InvalidField(error.getField(), error.getDefaultMessage()));
    }

    private static Stream<InvalidField> fromParameter(ParameterValidationResult result) {
        if (result instanceof ParameterErrors errors) {
            return fromBody(errors);
        }
        RequestHeader header = result.getMethodParameter().getParameterAnnotation(RequestHeader.class);
        String name = header != null ? header.name() : result.getMethodParameter().getParameterName();
        return result.getResolvableErrors().stream()
                .map(error -> new InvalidField(name, error.getDefaultMessage()));
    }

    /** Builds the same notation as Bean Validation, for example {@code eventTypes[0]}. */
    private static String path(JacksonException exception) {
        StringBuilder path = new StringBuilder();
        for (JacksonException.Reference reference : exception.getPath()) {
            if (reference.getPropertyName() == null) {
                path.append('[').append(reference.getIndex()).append(']');
            } else {
                path.append(path.isEmpty() ? "" : ".").append(reference.getPropertyName());
            }
        }
        return path.toString();
    }
}
