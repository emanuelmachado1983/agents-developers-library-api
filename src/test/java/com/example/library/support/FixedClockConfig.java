package com.example.library.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

/**
 * Pins "now" for integration tests. The fixed year (2030) is deliberately different from the real
 * year, so a test that accepts {@link #CURRENT_YEAR} also proves the validator uses the Clock bean.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FixedClockConfig {

    public static final int CURRENT_YEAR = 2030;
    public static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2030-06-15T12:00:00Z"), ZoneOffset.UTC);

    @Bean
    @Primary
    public Clock fixedTestClock() {
        return FIXED_CLOCK;
    }
}
