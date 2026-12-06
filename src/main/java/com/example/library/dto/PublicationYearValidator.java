package com.example.library.dto;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.time.Clock;
import java.time.Year;

/**
 * Validator for {@link PublicationYear}. Instantiated by Spring's constraint validator factory,
 * so the application {@link Clock} bean is injected through the constructor.
 */
public class PublicationYearValidator implements ConstraintValidator<PublicationYear, Integer> {

    private final Clock clock;

    public PublicationYearValidator(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean isValid(Integer value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        return value >= PublicationYear.MIN_YEAR && value <= Year.now(clock).getValue();
    }
}
