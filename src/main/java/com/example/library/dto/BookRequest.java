package com.example.library.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request body for creating (POST) or fully updating (PUT) a book.
 */
public record BookRequest(
        @NotBlank(message = "title is required")
        @Size(max = 200, message = "title must be at most 200 characters")
        String title,

        @NotBlank(message = "author is required")
        @Size(max = 100, message = "author must be at most 100 characters")
        String author,

        @NotNull(message = "isbn is required")
        @Pattern(regexp = "\\d{13}", message = "isbn must be exactly 13 digits")
        String isbn,

        @PublicationYear
        Integer publicationYear,

        Boolean available
) {
}
