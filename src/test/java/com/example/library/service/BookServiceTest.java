package com.example.library.service;

import com.example.library.dto.BookRequest;
import com.example.library.dto.BookResponse;
import com.example.library.exception.BookNotFoundException;
import com.example.library.exception.DuplicateIsbnException;
import com.example.library.model.Book;
import com.example.library.repository.BookRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Business rules of BookService. Field rules (including the publication-year range) live in bean
 * validation and are covered by PublicationYearValidatorTest and the HTTP-level tests.
 */
@ExtendWith(MockitoExtension.class)
class BookServiceTest {

    private static final String ISBN = "9789875666474";

    @Mock
    private BookRepository repository;

    @InjectMocks
    private BookService service;

    private static Book book(Long id, String isbn, boolean available) {
        Book b = new Book();
        b.setId(id);
        b.setTitle("Ficciones");
        b.setAuthor("Jorge Luis Borges");
        b.setIsbn(isbn);
        b.setPublicationYear(1944);
        b.setAvailable(available);
        return b;
    }

    private static BookRequest request(String isbn, Integer year, Boolean available) {
        return new BookRequest("Ficciones", "Jorge Luis Borges", isbn, year, available);
    }

    private static DataIntegrityViolationException dbViolation(String constraintName) {
        return new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException("violation", new SQLException("x"), constraintName));
    }

    private void saveAndFlushEchoes() {
        when(repository.saveAndFlush(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    // ---------- findAll ----------

    @Test
    void findAll_withoutAuthor_returnsAll() {
        when(repository.findAll()).thenReturn(List.of(book(1L, ISBN, true)));
        assertThat(service.findAll(null)).hasSize(1);
        verify(repository, never()).findByAuthorContainingIgnoreCase(any());
    }

    @Test
    void findAll_blankAuthor_returnsAll() {
        when(repository.findAll()).thenReturn(List.of());
        assertThat(service.findAll("   ")).isEmpty();
        verify(repository).findAll();
    }

    @Test
    void findAll_withAuthor_usesContainingIgnoreCase() {
        when(repository.findByAuthorContainingIgnoreCase("borges")).thenReturn(List.of(book(1L, ISBN, true)));
        List<BookResponse> result = service.findAll("borges");
        assertThat(result).extracting(BookResponse::author).containsExactly("Jorge Luis Borges");
    }

    // ---------- findById ----------

    @Test
    void findById_existing_returnsDto() {
        when(repository.findById(1L)).thenReturn(Optional.of(book(1L, ISBN, true)));
        BookResponse r = service.findById(1L);
        assertThat(r).isEqualTo(new BookResponse(1L, "Ficciones", "Jorge Luis Borges", ISBN, 1944, true));
    }

    @Test
    void findById_missing_throwsNotFoundWithSpecMessage() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.findById(99L))
                .isInstanceOf(BookNotFoundException.class)
                .hasMessage("No book found with id 99");
    }

    // ---------- create ----------

    @Test
    void create_withoutAvailable_defaultsToTrue() {
        when(repository.saveAndFlush(any(Book.class))).thenAnswer(inv -> {
            Book b = inv.getArgument(0);
            b.setId(1L);
            return b;
        });
        BookResponse r = service.create(request(ISBN, 1944, null));
        assertThat(r.id()).isEqualTo(1L);
        assertThat(r.available()).isTrue();
    }

    @Test
    void create_persistsAllFields() {
        saveAndFlushEchoes();
        service.create(request(ISBN, 1944, false));
        ArgumentCaptor<Book> captor = ArgumentCaptor.forClass(Book.class);
        verify(repository).saveAndFlush(captor.capture());
        Book saved = captor.getValue();
        assertThat(saved.getTitle()).isEqualTo("Ficciones");
        assertThat(saved.getAuthor()).isEqualTo("Jorge Luis Borges");
        assertThat(saved.getIsbn()).isEqualTo(ISBN);
        assertThat(saved.getPublicationYear()).isEqualTo(1944);
        assertThat(saved.getAvailable()).isFalse();
    }

    @Test
    void create_duplicateIsbn_throwsAndDoesNotSave() {
        when(repository.existsByIsbn(ISBN)).thenReturn(true);
        assertThatThrownBy(() -> service.create(request(ISBN, 1944, null)))
                .isInstanceOf(DuplicateIsbnException.class)
                .hasMessage("A book with ISBN " + ISBN + " already exists");
        verify(repository, never()).save(any());
        verify(repository, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(ints = {1450, 1944, 2030})
    void create_passesYearThrough(int year) {
        saveAndFlushEchoes();
        assertThat(service.create(request(ISBN, year, null)).publicationYear()).isEqualTo(year);
    }

    @ParameterizedTest
    @NullSource
    void create_nullYear_isStoredAsNull(Integer year) {
        saveAndFlushEchoes();
        assertThat(service.create(request(ISBN, year, null)).publicationYear()).isNull();
    }

    @Test
    void create_raceOnIsbnConstraint_isTranslatedToDuplicateIsbn() {
        when(repository.saveAndFlush(any(Book.class))).thenThrow(dbViolation("PUBLIC.UK_BOOKS_ISBN_INDEX_3"));
        assertThatThrownBy(() -> service.create(request(ISBN, 1944, null)))
                .isInstanceOf(DuplicateIsbnException.class)
                .hasMessage("A book with ISBN " + ISBN + " already exists");
    }

    @Test
    void create_otherConstraintViolation_isRethrownUnchanged() {
        DataIntegrityViolationException other = dbViolation("PUBLIC.SOME_OTHER_CONSTRAINT");
        when(repository.saveAndFlush(any(Book.class))).thenThrow(other);
        assertThatThrownBy(() -> service.create(request(ISBN, 1944, null))).isSameAs(other);
    }

    // ---------- update ----------

    @Test
    void update_missing_throwsNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update(99L, request(ISBN, 1944, null)))
                .isInstanceOf(BookNotFoundException.class)
                .hasMessage("No book found with id 99");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void update_isbnUsedByAnotherBook_throwsDuplicate() {
        when(repository.findById(1L)).thenReturn(Optional.of(book(1L, "1111111111111", true)));
        when(repository.existsByIsbnAndIdNot(ISBN, 1L)).thenReturn(true);
        assertThatThrownBy(() -> service.update(1L, request(ISBN, 1944, null)))
                .isInstanceOf(DuplicateIsbnException.class)
                .hasMessage("A book with ISBN " + ISBN + " already exists");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void update_sameIsbnOnSameBook_isAllowed() {
        Book existing = book(1L, ISBN, true);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.existsByIsbnAndIdNot(ISBN, 1L)).thenReturn(false);
        saveAndFlushEchoes();
        BookRequest req = new BookRequest("Ficciones (2nd)", "Borges", ISBN, 1956, false);
        BookResponse r = service.update(1L, req);
        assertThat(r).isEqualTo(new BookResponse(1L, "Ficciones (2nd)", "Borges", ISBN, 1956, false));
    }

    @Test
    void update_availableOmitted_keepsCurrentValue() {
        Book existing = book(1L, ISBN, false);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.existsByIsbnAndIdNot(ISBN, 1L)).thenReturn(false);
        saveAndFlushEchoes();
        assertThat(service.update(1L, request(ISBN, 1944, null)).available()).isFalse();
    }

    @Test
    void update_raceOnIsbnConstraint_isTranslatedToDuplicateIsbn() {
        when(repository.findById(1L)).thenReturn(Optional.of(book(1L, "1111111111111", true)));
        when(repository.saveAndFlush(any(Book.class))).thenThrow(dbViolation("PUBLIC.UK_BOOKS_ISBN_INDEX_3"));
        assertThatThrownBy(() -> service.update(1L, request(ISBN, 1944, null)))
                .isInstanceOf(DuplicateIsbnException.class)
                .hasMessage("A book with ISBN " + ISBN + " already exists");
    }

    // ---------- delete ----------

    @Test
    void delete_existing_deletes() {
        Book existing = book(1L, ISBN, true);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        service.delete(1L);
        verify(repository).delete(existing);
    }

    @Test
    void delete_missing_throwsNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.delete(99L)).isInstanceOf(BookNotFoundException.class);
        verify(repository, never()).delete(any());
    }
}
