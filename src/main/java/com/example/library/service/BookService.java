package com.example.library.service;

import com.example.library.dto.BookRequest;
import com.example.library.dto.BookResponse;
import com.example.library.exception.BookNotFoundException;
import com.example.library.exception.DuplicateIsbnException;
import com.example.library.model.Book;
import com.example.library.repository.BookRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Field-level rules (including the publication-year range) are enforced by bean validation
 * on {@link BookRequest}; this service enforces the business rules (existence, ISBN uniqueness).
 */
@Service
@Transactional(readOnly = true)
public class BookService {

    private final BookRepository bookRepository;

    public BookService(BookRepository bookRepository) {
        this.bookRepository = bookRepository;
    }

    public List<BookResponse> findAll(String author) {
        List<Book> books = (author == null || author.isBlank())
                ? bookRepository.findAll()
                : bookRepository.findByAuthorContainingIgnoreCase(author.trim());
        return books.stream().map(BookResponse::from).toList();
    }

    public BookResponse findById(Long id) {
        return BookResponse.from(getBook(id));

       }

    @Transactional
    public BookResponse create(BookRequest request) {
        if (bookRepository.existsByIsbn(request.isbn())) {
            throw new DuplicateIsbnException(request.isbn());
        }
        Book book = new Book();
        apply(book, request);
        book.setAvailable(request.available() == null || request.available());
        return BookResponse.from(saveAndFlush(book, request.isbn()));
    }

    @Transactional
    public BookResponse update(Long id, BookRequest request) {
        Book book = getBook(id);
        if (bookRepository.existsByIsbnAndIdNot(request.isbn(), id)) {
            throw new DuplicateIsbnException(request.isbn());
        }
        apply(book, request);
        if (request.available() != null) {
            book.setAvailable(request.available());
        }
        return BookResponse.from(saveAndFlush(book, request.isbn()));
    }

    @Transactional
    public void delete(Long id) {
        Book book = getBook(id);
        bookRepository.delete(book);
    }

    private Book getBook(Long id) {
        return bookRepository.findById(id).orElseThrow(() -> new BookNotFoundException(id));
    }

    /**
     * Flushes immediately so constraint violations surface here. If another request inserted the
     * same ISBN between the pre-check and the flush, report it exactly like the pre-check does.
     */
    private Book saveAndFlush(Book book, String isbn) {
        try {
            return bookRepository.saveAndFlush(book);
        } catch (DataIntegrityViolationException ex) {
            if (DuplicateIsbnException.isIsbnUniqueViolation(ex)) {
                throw new DuplicateIsbnException(isbn, ex);
            }
            throw ex;
        }
    }

    private void apply(Book book, BookRequest request) {
        book.setTitle(request.title());
        book.setAuthor(request.author());
        book.setIsbn(request.isbn());
        book.setPublicationYear(request.publicationYear());
    }
}
