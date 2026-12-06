package com.example.library.controller;

import com.example.library.dto.ErrorResponse;
import com.example.library.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/** Unit tests for the DB-constraint branch, which cannot be reached through the API without a race. */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void isbnUniqueConstraint_givesIsbnConflictMessage() {
        var ex = new DataIntegrityViolationException("could not execute statement",
                new SQLException("Unique index or primary key violation: \"PUBLIC.UK_BOOKS_ISBN_INDEX_3 ON PUBLIC.BOOKS(ISBN)\""));
        ResponseEntity<ErrorResponse> r = handler.handleDataIntegrity(ex);
        assertThat(r.getStatusCode().value()).isEqualTo(409);
        assertThat(r.getBody().status()).isEqualTo(409);
        assertThat(r.getBody().error()).isEqualTo("Conflict");
        assertThat(r.getBody().message()).containsIgnoringCase("ISBN");
    }

    @Test
    void otherConstraint_givesGenericConflictMessage() {
        var ex = new DataIntegrityViolationException("x",
                new SQLException("NULL not allowed for column \"TITLE\""));
        ResponseEntity<ErrorResponse> r = handler.handleDataIntegrity(ex);
        assertThat(r.getStatusCode().value()).isEqualTo(409);
        assertThat(r.getBody().message()).doesNotContainIgnoringCase("ISBN");
    }

    @Test
    void unexpectedException_gives500ErrorJson() {
        ResponseEntity<ErrorResponse> r = handler.handleOther(new IllegalStateException("boom"));
        assertThat(r.getStatusCode().value()).isEqualTo(500);
        assertThat(r.getBody().error()).isEqualTo("Internal Server Error");
        assertThat(r.getBody().message()).doesNotContain("boom");
    }
}
