package com.example.library.dto;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/** Spec: publicationYear optional; if present, between 1450 and the current year. */
class PublicationYearValidatorTest {

    /** Fixed "now": 2030-06-15, so the current year is 2030 regardless of when tests run. */
    private final PublicationYearValidator validator = new PublicationYearValidator(
            Clock.fixed(Instant.parse("2030-06-15T12:00:00Z"), ZoneOffset.UTC));

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "1449, false",
            "1450, true",
            "1944, true",
            "2029, true",
            "2030, true",
            "2031, false",
            "0, false",
            "-1, false",
            "2147483647, false",
            "-2147483648, false"
    })
    void boundaries(int year, boolean valid) {
        assertThat(validator.isValid(year, null)).isEqualTo(valid);
    }

    @Test
    void null_isValid() {
        assertThat(validator.isValid(null, null)).isTrue();
    }

    @Test
    void currentYear_followsTheClock_includingYearBoundary() {
        Clock lastInstantOf2030 = Clock.fixed(Instant.parse("2030-12-31T23:59:59Z"), ZoneOffset.UTC);
        Clock firstInstantOf2031 = Clock.fixed(Instant.parse("2031-01-01T00:00:00Z"), ZoneOffset.UTC);
        assertThat(new PublicationYearValidator(lastInstantOf2030).isValid(2031, null)).isFalse();
        assertThat(new PublicationYearValidator(firstInstantOf2031).isValid(2031, null)).isTrue();
    }

    @Test
    void minYearConstant_matchesSpec() {
        assertThat(PublicationYear.MIN_YEAR).isEqualTo(1450);
    }
}
