package com.example.library.service;

import com.example.library.dto.BookRequest;
import com.example.library.dto.BookResponse;
import com.example.library.exception.BookNotFoundException;
import com.example.library.exception.DuplicateIsbnException;
import com.example.library.exception.InvalidBookException;
import com.example.library.model.Book;
import com.example.library.repository.BookRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Year;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class BookService {

    private static final int MIN_PUBLICATION_YEAR = 1450;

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
        validatePublicationYear(request.publicationYear());
        if (bookRepository.existsByIsbn(request.isbn())) {
            throw new DuplicateIsbnException(request.isbn());
        }
        Book book = new Book();
        apply(book, request);
        book.setAvailable(request.available() != null ? request.available() : Boolean.TRUE);
        return BookResponse.from(bookRepository.save(book));
    }

    @Transactional
    public BookResponse update(Long id, BookRequest request) {
        Book book = getBook(id);
        validatePublicationYear(request.publicationYear());
        if (bookRepository.existsByIsbnAndIdNot(request.isbn(), id)) {
            throw new DuplicateIsbnException(request.isbn());
        }
        apply(book, request);
        if (request.available() != null) {
            book.setAvailable(request.available());
        }
        return BookResponse.from(bookRepository.saveAndFlush(book));
    }

    @Transactional
    public void delete(Long id) {
        Book book = getBook(id);
        bookRepository.delete(book);
    }

    private Book getBook(Long id) {
        return bookRepository.findById(id).orElseThrow(() -> new BookNotFoundException(id));
    }

    private void apply(Book book, BookRequest request) {
        book.setTitle(request.title());
        book.setAuthor(request.author());
        book.setIsbn(request.isbn());
        book.setPublicationYear(request.publicationYear());
    }

    private void validatePublicationYear(Integer year) {
        if (year == null) {
            return;
        }
        int currentYear = Year.now().getValue();
        if (year < MIN_PUBLICATION_YEAR || year > currentYear) {
            throw new InvalidBookException("Validation failed: publicationYear: publicationYear must be between "
                    + MIN_PUBLICATION_YEAR + " and " + currentYear);
        }
    }
}
