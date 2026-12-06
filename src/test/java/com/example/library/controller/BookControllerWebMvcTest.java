package com.example.library.controller;

import com.example.library.dto.BookRequest;
import com.example.library.dto.BookResponse;
import com.example.library.exception.BookNotFoundException;
import com.example.library.exception.DuplicateIsbnException;
import com.example.library.service.BookService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BookController.class)
class BookControllerWebMvcTest {

    private static final String VALID = """
            {"title":"Ficciones","author":"Jorge Luis Borges","isbn":"9789875666474","publicationYear":1944}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private BookService service;

    private static BookResponse ficciones(long id) {
        return new BookResponse(id, "Ficciones", "Jorge Luis Borges", "9789875666474", 1944, true);
    }

    @Test
    void list_passesAuthorFilter() throws Exception {
        when(service.findAll("borges")).thenReturn(List.of(ficciones(1)));
        mvc.perform(get("/api/books").param("author", "borges"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].available").value(true));
    }

    @Test
    void get_notFound_returnsErrorJson() throws Exception {
        when(service.findById(99L)).thenThrow(new BookNotFoundException(99L));
        mvc.perform(get("/api/books/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("No book found with id 99"));
    }

    @Test
    void post_created_hasLocationAndBody() throws Exception {
        when(service.create(any(BookRequest.class))).thenReturn(ficciones(1));
        mvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/books/1"))
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void post_invalid_doesNotCallService() throws Exception {
        mvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"author\":\"A\",\"isbn\":\"9789875666474\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message", containsString("title")));
        verify(service, never()).create(any());
    }

    @Test
    void post_duplicate_returns409() throws Exception {
        when(service.create(any(BookRequest.class))).thenThrow(new DuplicateIsbnException("9789875666474"));
        mvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void put_notFound_returns404() throws Exception {
        when(service.update(eq(99L), any(BookRequest.class))).thenThrow(new BookNotFoundException(99L));
        mvc.perform(put("/api/books/99").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("No book found with id 99"));
    }

    @Test
    void delete_notFound_returns404() throws Exception {
        doThrow(new BookNotFoundException(99L)).when(service).delete(99L);
        mvc.perform(delete("/api/books/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void delete_ok_returns204() throws Exception {
        mvc.perform(delete("/api/books/1")).andExpect(status().isNoContent());
        verify(service).delete(1L);
    }

    @Test
    void get_nonNumericId_returns400Json() throws Exception {
        mvc.perform(get("/api/books/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }
}
