package com.example.library.service;

import com.example.library.dto.BookRequest;
import com.example.library.dto.BookResponse;
import com.example.library.exception.BookNotFoundException;
import com.example.library.exception.DuplicateIsbnException;
import com.example.library.exception.InvalidBookException;
import com.example.library.model.Book;
import com.example.library.repository.BookRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Year;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookServiceTest {

    private static final String ISBN = "9789875666474";

    @Mock
    private BookRepository repository;

    @InjectMocks
    private BookService service;

    private static Book book(Long id, String isbn, Boolean available) {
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
        assertThat(r.id()).isEqualTo(1L);
        assertThat(r.isbn()).isEqualTo(ISBN);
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
        when(repository.save(any(Book.class))).thenAnswer(inv -> {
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
        when(repository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));
        service.create(request(ISBN, 1944, false));
        ArgumentCaptor<Book> captor = ArgumentCaptor.forClass(Book.class);
        verify(repository).save(captor.capture());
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
                .isInstanceOf(DuplicateIsbnException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void create_futureYear_throwsInvalid() {
        int next = Year.now().getValue() + 1;
        assertThatThrownBy(() -> service.create(request(ISBN, next, null)))
                .isInstanceOf(InvalidBookException.class)
                .hasMessageContaining("publicationYear");
        verify(repository, never()).save(any());
    }

    @Test
    void create_yearBelow1450_throwsInvalid() {
        assertThatThrownBy(() -> service.create(request(ISBN, 1449, null)))
                .isInstanceOf(InvalidBookException.class);
    }

    @Test
    void create_currentYearAnd1450AndNull_areAccepted() {
        when(repository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));
        assertThat(service.create(request(ISBN, Year.now().getValue(), null)).publicationYear())
                .isEqualTo(Year.now().getValue());
        assertThat(service.create(request(ISBN, 1450, null)).publicationYear()).isEqualTo(1450);
        assertThat(service.create(request(ISBN, null, null)).publicationYear()).isNull();
    }

    // ---------- update ----------

    @Test
    void update_missing_throwsNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update(99L, request(ISBN, 1944, null)))
                .isInstanceOf(BookNotFoundException.class)
                .hasMessage("No book found with id 99");
    }

    @Test
    void update_isbnUsedByAnotherBook_throwsDuplicate() {
        when(repository.findById(1L)).thenReturn(Optional.of(book(1L, "1111111111111", true)));
        when(repository.existsByIsbnAndIdNot(ISBN, 1L)).thenReturn(true);
        assertThatThrownBy(() -> service.update(1L, request(ISBN, 1944, null)))
                .isInstanceOf(DuplicateIsbnException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void update_sameIsbnOnSameBook_isAllowed() {
        Book existing = book(1L, ISBN, true);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.existsByIsbnAndIdNot(ISBN, 1L)).thenReturn(false);
        when(repository.saveAndFlush(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));
        BookRequest req = new BookRequest("Ficciones (2nd)", "Borges", ISBN, 1956, false);
        BookResponse r = service.update(1L, req);
        assertThat(r.title()).isEqualTo("Ficciones (2nd)");
        assertThat(r.author()).isEqualTo("Borges");
        assertThat(r.publicationYear()).isEqualTo(1956);
        assertThat(r.available()).isFalse();
    }

    @Test
    void update_availableOmitted_keepsCurrentValue() {
        Book existing = book(1L, ISBN, false);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.existsByIsbnAndIdNot(ISBN, 1L)).thenReturn(false);
        when(repository.saveAndFlush(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));
        assertThat(service.update(1L, request(ISBN, 1944, null)).available()).isFalse();
    }

    @Test
    void update_futureYear_throwsInvalid() {
        when(repository.findById(1L)).thenReturn(Optional.of(book(1L, ISBN, true)));
        assertThatThrownBy(() -> service.update(1L, request(ISBN, Year.now().getValue() + 1, null)))
                .isInstanceOf(InvalidBookException.class);
        verify(repository, never()).saveAndFlush(any());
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
