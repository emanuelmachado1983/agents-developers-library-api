package com.example.library.integration;

import com.example.library.repository.BookRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Year;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Error-contract tests added after fix round 1 (CLAUDE.md: errors are {"status","error","message"}). */
@SpringBootTest
@AutoConfigureMockMvc
class ErrorHandlingIntegrationTest {

    private static final String ISBN = "9789875666474";
    private static final String ISBN2 = "9780307474728";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private BookRepository repository;

    @BeforeEach
    void cleanDb() {
        repository.deleteAll();
    }

    private MvcResult postRaw(String json) throws Exception {
        return mvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content(json)).andReturn();
    }

    private long create(String isbn) throws Exception {
        MvcResult r = postRaw("{\"title\":\"T\",\"author\":\"A\",\"isbn\":\"" + isbn + "\"}");
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        return mapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private String assertErrorShape(MvcResult result, int status, String error) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(status);
        assertThat(result.getResponse().getContentType()).as("content type").contains("application/json");
        JsonNode json = mapper.readTree(result.getResponse().getContentAsString());
        Set<String> keys = new TreeSet<>();
        json.fieldNames().forEachRemaining(keys::add);
        assertThat(keys).containsExactlyInAnyOrder("status", "error", "message");
        assertThat(json.get("status").asInt()).isEqualTo(status);
        assertThat(json.get("error").asText()).isEqualTo(error);
        assertThat(json.get("message").asText()).isNotBlank();
        return json.get("message").asText();
    }

    // ---------- unknown URL -> 404, not 500 ----------

    @Test
    void unknownUrl_returns404ErrorJson() throws Exception {
        assertErrorShape(mvc.perform(get("/api/does-not-exist")).andReturn(), 404, "Not Found");
    }

    @Test
    void unknownSubPath_returns404ErrorJson() throws Exception {
        long id = create(ISBN);
        assertErrorShape(mvc.perform(get("/api/books/" + id + "/extra")).andReturn(), 404, "Not Found");
    }

    @Test
    void rootUrl_isNot500() throws Exception {
        MvcResult r = mvc.perform(get("/")).andReturn();
        assertThat(r.getResponse().getStatus()).isLessThan(500);
    }

    // ---------- 405 / 415 ----------

    @Test
    void deleteOnCollection_returns405ErrorJson() throws Exception {
        String msg = assertErrorShape(mvc.perform(delete("/api/books")).andReturn(), 405, "Method Not Allowed");
        assertThat(msg).contains("DELETE");
    }

    @Test
    void putWithTextPlain_returns415ErrorJson() throws Exception {
        long id = create(ISBN);
        assertErrorShape(mvc.perform(put("/api/books/" + id).contentType(MediaType.TEXT_PLAIN).content("x"))
                .andReturn(), 415, "Unsupported Media Type");
    }

    @Test
    void postWithoutContentType_returns415ErrorJson() throws Exception {
        assertErrorShape(mvc.perform(post("/api/books").content("{}")).andReturn(), 415, "Unsupported Media Type");
    }

    // ---------- wrong types name the field ----------

    @Test
    void availableWrongType_namesField() throws Exception {
        String msg = assertErrorShape(postRaw(
                "{\"title\":\"T\",\"author\":\"A\",\"isbn\":\"" + ISBN + "\",\"available\":\"yes\"}"),
                400, "Bad Request");
        assertThat(msg).contains("available");
        assertThat(repository.count()).isZero();
    }

    @Test
    void availableWrongTypeOnPut_namesField() throws Exception {
        long id = create(ISBN);
        MvcResult r = mvc.perform(put("/api/books/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"T\",\"author\":\"A\",\"isbn\":\"" + ISBN + "\",\"available\":\"maybe\"}"))
                .andReturn();
        assertThat(assertErrorShape(r, 400, "Bad Request")).contains("available");
    }

    @Test
    void titleAsObject_namesField() throws Exception {
        String msg = assertErrorShape(postRaw(
                "{\"title\":{\"x\":1},\"author\":\"A\",\"isbn\":\"" + ISBN + "\"}"), 400, "Bad Request");
        assertThat(msg).contains("title");
    }

    @Test
    void yearNotANumber_namesField() throws Exception {
        String msg = assertErrorShape(postRaw(
                "{\"title\":\"T\",\"author\":\"A\",\"isbn\":\"" + ISBN + "\",\"publicationYear\":\"abc\"}"),
                400, "Bad Request");
        assertThat(msg).contains("publicationYear");
    }

    @Test
    void yearOutOfIntRange_namesField() throws Exception {
        // Spec: "For 400 errors, message states which fields failed."
        String msg = assertErrorShape(postRaw(
                "{\"title\":\"T\",\"author\":\"A\",\"isbn\":\"" + ISBN + "\",\"publicationYear\":99999999999}"),
                400, "Bad Request");
        assertThat(msg).contains("publicationYear");
    }

    @Test
    void yearNegativeOverflow_namesField() throws Exception {
        String msg = assertErrorShape(postRaw(
                "{\"title\":\"T\",\"author\":\"A\",\"isbn\":\"" + ISBN + "\",\"publicationYear\":-99999999999}"),
                400, "Bad Request");
        assertThat(msg).contains("publicationYear");
        assertThat(repository.count()).isZero();
    }

    @Test
    void yearOverflowOnPut_namesFieldAndLeavesBookUnchanged() throws Exception {
        long id = create(ISBN);
        MvcResult r = mvc.perform(put("/api/books/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Changed\",\"author\":\"A\",\"isbn\":\"" + ISBN
                        + "\",\"publicationYear\":99999999999}")).andReturn();
        assertThat(assertErrorShape(r, 400, "Bad Request")).contains("publicationYear");
        assertThat(repository.findById(id)).get().extracting(b -> b.getTitle()).isEqualTo("T");
    }

    @Test
    void syntaxErrorInsideFieldValue_returns400ErrorJson() throws Exception {
        assertErrorShape(postRaw("{\"title\":\"T\",\"author\":\"A\",\"isbn\":\"" + ISBN
                + "\",\"available\":tru}"), 400, "Bad Request");
    }

    // ---------- malformed JSON still 400 ----------

    @Test
    void malformedJson_returns400ErrorJson() throws Exception {
        assertErrorShape(postRaw("{\"title\": \"T\", "), 400, "Bad Request");
    }

    @Test
    void jsonArrayInsteadOfObject_returns400ErrorJson() throws Exception {
        assertErrorShape(postRaw("[]"), 400, "Bad Request");
    }

    @Test
    void malformedJsonOnPut_returns400ErrorJson() throws Exception {
        long id = create(ISBN);
        assertErrorShape(mvc.perform(put("/api/books/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("not json")).andReturn(), 400, "Bad Request");
    }

    // ---------- new @NotFutureYear constraint ----------

    @Test
    void futureYearWithOtherErrors_allFieldsListed() throws Exception {
        int next = Year.now().getValue() + 1;
        String msg = assertErrorShape(postRaw(
                "{\"title\":\"\",\"author\":\"\",\"isbn\":\"1\",\"publicationYear\":" + next + "}"),
                400, "Bad Request");
        assertThat(msg).contains("title", "author", "isbn", "publicationYear");
    }

    @Test
    void currentYear_stillAccepted() throws Exception {
        MvcResult r = postRaw("{\"title\":\"T\",\"author\":\"A\",\"isbn\":\"" + ISBN
                + "\",\"publicationYear\":" + Year.now().getValue() + "}");
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    void futureYearOnPut_listedWithOtherErrors() throws Exception {
        long id = create(ISBN);
        MvcResult r = mvc.perform(put("/api/books/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"\",\"author\":\"A\",\"isbn\":\"" + ISBN + "\",\"publicationYear\":"
                        + (Year.now().getValue() + 1) + "}")).andReturn();
        assertThat(assertErrorShape(r, 400, "Bad Request")).contains("title", "publicationYear");
    }

    // ---------- duplicate ISBN message (create / update) ----------
    // The spec defines only the 409 status, not the wording; we pin the implemented message,
    // which must identify the ISBN conflict.

    @Test
    void duplicateIsbnOnCreate_returns409WithIsbnMessage() throws Exception {
        create(ISBN);
        String msg = assertErrorShape(postRaw("{\"title\":\"X\",\"author\":\"Y\",\"isbn\":\"" + ISBN + "\"}"),
                409, "Conflict");
        assertThat(msg).isEqualTo("A book with ISBN " + ISBN + " already exists");
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void duplicateIsbnOnUpdate_returns409WithIsbnMessage() throws Exception {
        create(ISBN);
        long other = create(ISBN2);
        MvcResult r = mvc.perform(put("/api/books/" + other).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"X\",\"author\":\"Y\",\"isbn\":\"" + ISBN + "\"}")).andReturn();
        String msg = assertErrorShape(r, 409, "Conflict");
        assertThat(msg).isEqualTo("A book with ISBN " + ISBN + " already exists");
    }
}
