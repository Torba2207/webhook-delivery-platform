package io.github.torba2207.webhooks.event;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** A dot-separated event type name, for example {@code order.created}. */
@NotNull
@Size(max = 128)
@Pattern(regexp = "[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)*")
@ReportAsSingleViolation
@Target({ElementType.FIELD, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
public @interface EventType {

    String message() default "must be a dot-separated name of at most 128 letters, digits and underscores";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
