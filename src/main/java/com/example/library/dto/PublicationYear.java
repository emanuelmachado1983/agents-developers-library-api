package com.example.library.dto;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The annotated Integer must be a valid publication year: between {@link #MIN_YEAR} and the
 * current year (inclusive). Null is valid, because the year is optional.
 */
@Documented
@Constraint(validatedBy = PublicationYearValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface PublicationYear {

    /** Earliest accepted publication year (spec: "between 1450 and current year"). */
    int MIN_YEAR = 1450;

    String message() default "publicationYear must be between " + MIN_YEAR + " and the current year";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
