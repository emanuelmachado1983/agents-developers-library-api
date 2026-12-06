package com.example.library;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.time.Clock;

@SpringBootApplication
public class LibraryApplication {

    public static void main(String[] args) {
        SpringApplication.run(LibraryApplication.class, args);
    }

    /** Single source of "now" for the application (e.g. the publication-year upper bound). */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
