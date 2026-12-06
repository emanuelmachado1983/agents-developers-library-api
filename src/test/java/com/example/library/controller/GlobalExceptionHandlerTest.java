package com.example.library.controller;

import com.example.library.dto.ErrorResponse;
import com.example.library.exception.DuplicateIsbnException;
import com.example.library.exception.GlobalExceptionHandler;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ResponseEntity;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/** Unit tests for handler branches that the API cannot reach without a race. */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private static DataIntegrityViolationException violation(String constraintName) {
        return new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException("Unique index or primary key violation",
                        new SQLException("Unique index or primary key violation"), constraintName));
    }

    private static void assertShape(ResponseEntity<ErrorResponse> r, int status, String error) {
        assertThat(r.getStatusCode().value()).isEqualTo(status);
        assertThat(r.getBody()).isNotNull();
        assertThat(r.getBody().status()).isEqualTo(status);
        assertThat(r.getBody().error()).isEqualTo(error);
        assertThat(r.getBody().message()).isNotBlank();
    }

    @Test
    void isbnUniqueConstraint_givesIsbnConflictMessage() {
        ResponseEntity<ErrorResponse> r = handler.handleDataIntegrity(violation("PUBLIC.UK_BOOKS_ISBN_INDEX_3"));
        assertShape(r, 409, "Conflict");
        assertThat(r.getBody().message()).isEqualTo("A book with that ISBN already exists");
    }

    @ParameterizedTest
    @ValueSource(strings = {"uk_books_isbn", "UK_BOOKS_ISBN", "PUBLIC.UK_BOOKS_ISBN", "UK_BOOKS_ISBN_INDEX_12"})
    void isbnConstraintNameVariants_areRecognised(String name) {
        assertThat(DuplicateIsbnException.isIsbnUniqueViolation(violation(name))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PUBLIC.UK_BOOKS_TITLE_INDEX_1", "PK_BOOKS", "UK_BOOKS_ISBN_EXTRA"})
    void otherConstraintNames_areNotTreatedAsIsbn(String name) {
        assertThat(DuplicateIsbnException.isIsbnUniqueViolation(violation(name))).isFalse();
    }

    @Test
    void nullConstraintName_isNotIsbn() {
        assertThat(DuplicateIsbnException.isIsbnUniqueViolation(violation(null))).isFalse();
    }

    @Test
    void otherConstraint_givesGenericConflictMessage() {
        ResponseEntity<ErrorResponse> r = handler.handleDataIntegrity(violation("PUBLIC.UK_BOOKS_TITLE_INDEX_1"));
        assertShape(r, 409, "Conflict");
        assertThat(r.getBody().message()).isEqualTo("The request conflicts with existing data");
    }

    @Test
    void integrityViolationWithoutHibernateCause_givesGenericConflictMessage() {
        var ex = new DataIntegrityViolationException("x", new SQLException("NULL not allowed for column \"TITLE\""));
        ResponseEntity<ErrorResponse> r = handler.handleDataIntegrity(ex);
        assertShape(r, 409, "Conflict");
        assertThat(r.getBody().message()).isEqualTo("The request conflicts with existing data");
    }

    @Test
    void optimisticLock_gives409ErrorJson() {
        ResponseEntity<ErrorResponse> r = handler.handleOptimisticLock(
                new OptimisticLockingFailureException("Row was updated or deleted by another transaction"));
        assertShape(r, 409, "Conflict");
        assertThat(r.getBody().message()).isEqualTo("The book was modified or deleted by another request");
    }

    @Test
    void unexpectedException_gives500ErrorJson() {
        ResponseEntity<ErrorResponse> r = handler.handleOther(new IllegalStateException("boom"));
        assertShape(r, 500, "Internal Server Error");
        assertThat(r.getBody().message()).doesNotContain("boom");
    }
}
