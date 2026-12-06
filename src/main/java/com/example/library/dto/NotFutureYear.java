package com.example.library.dto;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The annotated Integer year must not be after the current year (evaluated at validation time).
 * Null values are considered valid.
 */
@Documented
@Constraint(validatedBy = NotFutureYearValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface NotFutureYear {

    String message() default "publicationYear must be between 1450 and the current year";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
