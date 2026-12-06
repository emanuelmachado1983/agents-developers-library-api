package com.example.library.integration;

import com.example.library.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** Error-contract tests (CLAUDE.md: errors are {"status","error","message"}). */
class ErrorHandlingIntegrationTest extends IntegrationTestBase {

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
    void rootUrl_returns404ErrorJson() throws Exception {
        assertErrorShape(mvc.perform(get("/")).andReturn(), 404, "Not Found");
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
        assertThat(msg).isEqualTo("Validation failed: available: invalid value, expected true or false");
        assertThat(repository.count()).isZero();
    }

    @Test
    void availableWrongTypeOnPut_namesField() throws Exception {
        long id = create(ISBN);
        MvcResult r = putRaw(id, "{\"title\":\"T\",\"author\":\"A\",\"isbn\":\"" + ISBN + "\",\"available\":\"maybe\"}");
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
        assertThat(msg).isEqualTo("Validation failed: publicationYear: invalid value, expected a whole number");
    }

    @Test
    void yearOutOfIntRange_namesField() throws Exception {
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
        MvcResult r = putRaw(id, "{\"title\":\"Changed\",\"author\":\"A\",\"isbn\":\"" + ISBN
                + "\",\"publicationYear\":99999999999}");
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
        assertThat(assertErrorShape(postRaw("{\"title\": \"T\", "), 400, "Bad Request"))
                .isEqualTo("Malformed request body");
    }

    @Test
    void jsonArrayInsteadOfObject_returns400ErrorJson() throws Exception {
        assertErrorShape(postRaw("[]"), 400, "Bad Request");
    }

    @Test
    void malformedJsonOnPut_returns400ErrorJson() throws Exception {
        long id = create(ISBN);
        assertErrorShape(putRaw(id, "not json"), 400, "Bad Request");
    }

    // ---------- @PublicationYear (fixed clock: CURRENT_YEAR = 2030) ----------

    @Test
    void futureYearWithOtherErrors_allFieldsListed() throws Exception {
        String msg = assertErrorShape(postRaw(
                "{\"title\":\"\",\"author\":\"\",\"isbn\":\"1\",\"publicationYear\":" + (CURRENT_YEAR + 1) + "}"),
                400, "Bad Request");
        assertThat(msg).contains("title", "author", "isbn", "publicationYear");
    }

    @Test
    void currentYearFromClock_isAccepted() throws Exception {
        MvcResult r = postRaw("{\"title\":\"T\",\"author\":\"A\",\"isbn\":\"" + ISBN
                + "\",\"publicationYear\":" + CURRENT_YEAR + "}");
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    void futureYear_exactMessage() throws Exception {
        String msg = assertErrorShape(postRaw("{\"title\":\"T\",\"author\":\"A\",\"isbn\":\"" + ISBN
                + "\",\"publicationYear\":" + (CURRENT_YEAR + 1) + "}"), 400, "Bad Request");
        assertThat(msg).isEqualTo(
                "Validation failed: publicationYear: publicationYear must be between 1450 and the current year");
    }

    @Test
    void year1449_exactMessage() throws Exception {
        String msg = assertErrorShape(postRaw("{\"title\":\"T\",\"author\":\"A\",\"isbn\":\"" + ISBN
                + "\",\"publicationYear\":1449}"), 400, "Bad Request");
        assertThat(msg).isEqualTo(
                "Validation failed: publicationYear: publicationYear must be between 1450 and the current year");
    }

    @Test
    void futureYearOnPut_listedWithOtherErrors() throws Exception {
        long id = create(ISBN);
        MvcResult r = putRaw(id, "{\"title\":\"\",\"author\":\"A\",\"isbn\":\"" + ISBN + "\",\"publicationYear\":"
                + (CURRENT_YEAR + 1) + "}");
        assertThat(assertErrorShape(r, 400, "Bad Request")).contains("title", "publicationYear");
    }

    // ---------- duplicate ISBN message (create / update) ----------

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
        String msg = assertErrorShape(putRaw(other, "{\"title\":\"X\",\"author\":\"Y\",\"isbn\":\"" + ISBN + "\"}"),
                409, "Conflict");
        assertThat(msg).isEqualTo("A book with ISBN " + ISBN + " already exists");
    }
}
