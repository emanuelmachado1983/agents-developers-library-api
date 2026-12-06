package com.example.library.support;

import com.example.library.repository.BookRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** Shared setup and helpers for @SpringBootTest + MockMvc tests against H2 with a fixed Clock. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
public abstract class IntegrationTestBase {

    protected static final String ISBN = "9789875666474";
    protected static final String ISBN2 = "9780307474728";
    protected static final String ISBN3 = "9789875666481";
    protected static final int CURRENT_YEAR = FixedClockConfig.CURRENT_YEAR;

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected ObjectMapper mapper;

    @Autowired
    protected BookRepository repository;

    @BeforeEach
    void cleanDb() {
        repository.deleteAll();
    }

    protected Map<String, Object> body(String title, String author, String isbn, Object year) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("title", title);
        m.put("author", author);
        m.put("isbn", isbn);
        if (year != null) {
            m.put("publicationYear", year);
        }
        return m;
    }

    protected Map<String, Object> valid() {
        return body("Ficciones", "Jorge Luis Borges", ISBN, 1944);
    }

    protected ResultActions postJson(Object payload) throws Exception {
        return mvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(payload)));
    }

    protected ResultActions putJson(long id, Object payload) throws Exception {
        return mvc.perform(put("/api/books/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(payload)));
    }

    protected MvcResult postRaw(String json) throws Exception {
        return mvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content(json)).andReturn();
    }

    protected MvcResult putRaw(long id, String json) throws Exception {
        return mvc.perform(put("/api/books/" + id).contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn();
    }

    /** POSTs the payload, asserts 201 and returns the new id. */
    protected long create(Map<String, Object> payload) throws Exception {
        MvcResult r = postJson(payload).andReturn();
        assertThat(r.getResponse().getStatus()).as("create status").isEqualTo(201);
        return mapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    protected long createBook(String title, String author, String isbn) throws Exception {
        return create(body(title, author, isbn, null));
    }

    protected long create(String isbn) throws Exception {
        return createBook("T", "A", isbn);
    }

    /** Asserts the CLAUDE.md error contract (exactly {status, error, message}) and returns the message. */
    protected String assertErrorShape(MvcResult result, int status, String error) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(status);
        assertThat(result.getResponse().getContentType()).as("error content type").contains("application/json");
        String content = result.getResponse().getContentAsString();
        assertThat(content).as("error body").isNotBlank();
        JsonNode json = mapper.readTree(content);
        Set<String> keys = new TreeSet<>();
        json.fieldNames().forEachRemaining(keys::add);
        assertThat(keys).containsExactlyInAnyOrder("status", "error", "message");
        assertThat(json.get("status").asInt()).isEqualTo(status);
        assertThat(json.get("error").asText()).isEqualTo(error);
        assertThat(json.get("message").asText()).isNotBlank();
        return json.get("message").asText();
    }

    protected String message(MvcResult r) throws Exception {
        return mapper.readTree(r.getResponse().getContentAsString()).get("message").asText();
    }
}
