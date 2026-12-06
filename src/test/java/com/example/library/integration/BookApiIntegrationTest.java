package com.example.library.integration;

import com.example.library.support.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec-driven CRUD tests against H2. "Now" is pinned by FixedClockConfig (CURRENT_YEAR = 2030). */
class BookApiIntegrationTest extends IntegrationTestBase {

    // ================= POST =================

    @Nested
    class Create {

        @Test
        void specExample_returns201LocationAndBody() throws Exception {
            MvcResult r = postJson(valid())
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Location", matchesPattern("/api/books/\\d+")))
                    .andExpect(jsonPath("$.id").isNumber())
                    .andExpect(jsonPath("$.title").value("Ficciones"))
                    .andExpect(jsonPath("$.author").value("Jorge Luis Borges"))
                    .andExpect(jsonPath("$.isbn").value(ISBN))
                    .andExpect(jsonPath("$.publicationYear").value(1944))
                    .andExpect(jsonPath("$.available").value(true))
                    .andReturn();
            long id = mapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
            assertThat(r.getResponse().getHeader("Location")).isEqualTo("/api/books/" + id);
            assertThat(repository.findById(id)).isPresent();
        }

        @Test
        void responseExposesOnlyDtoFields() throws Exception {
            MvcResult r = postJson(valid()).andExpect(status().isCreated()).andReturn();
            JsonNode json = mapper.readTree(r.getResponse().getContentAsString());
            Set<String> keys = new TreeSet<>();
            json.fieldNames().forEachRemaining(keys::add);
            assertThat(keys).containsExactlyInAnyOrder("id", "title", "author", "isbn", "publicationYear", "available");
        }

        @Test
        void availableExplicitFalse_isRespected() throws Exception {
            Map<String, Object> b = valid();
            b.put("available", false);
            postJson(b).andExpect(status().isCreated()).andExpect(jsonPath("$.available").value(false));
        }

        @Test
        void availableExplicitNull_defaultsTrue() throws Exception {
            Map<String, Object> b = valid();
            b.put("available", null);
            postJson(b).andExpect(status().isCreated()).andExpect(jsonPath("$.available").value(true));
        }

        @Test
        void publicationYearOmitted_isAccepted() throws Exception {
            postJson(body("Ficciones", "Borges", ISBN, null))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.publicationYear").doesNotExist());
        }

        @Test
        void clientSuppliedId_isIgnored() throws Exception {
            long existing = createBook("Other", "Someone", ISBN2);
            Map<String, Object> b = valid();
            b.put("id", existing);
            MvcResult r = postJson(b).andExpect(status().isCreated()).andReturn();
            long id = mapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
            assertThat(id).isNotEqualTo(existing);
            mvc.perform(get("/api/books/" + existing)).andExpect(jsonPath("$.title").value("Other"));
        }

        @Test
        void duplicateIsbn_returns409() throws Exception {
            create(valid());
            MvcResult r = postJson(body("Another", "Another Author", ISBN, 2000)).andReturn();
            assertErrorShape(r, 409, "Conflict");
            assertThat(message(r)).containsIgnoringCase("ISBN");
            assertThat(repository.count()).isEqualTo(1);
        }

        @Test
        void duplicateIsbn_sameMessageOnPostAndPut() throws Exception {
            create(valid());
            long other = createBook("Rayuela", "Julio Cortazar", ISBN2);
            String postMsg = message(postJson(body("X", "Y", ISBN, null)).andReturn());
            String putMsg = message(putJson(other, body("X", "Y", ISBN, null)).andReturn());
            assertThat(postMsg).isEqualTo(putMsg);
        }

        // ----- title -----
        @Test
        void titleMissing_returns400() throws Exception {
            MvcResult r = postJson(body(null, "Borges", ISBN, 1944)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("title");
        }

        @ParameterizedTest
        @ValueSource(strings = {"", " ", "   \t "})
        void titleBlank_returns400(String title) throws Exception {
            MvcResult r = postJson(body(title, "Borges", ISBN, 1944)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("title");
        }

        @Test
        void title200Chars_isAccepted() throws Exception {
            postJson(body("a".repeat(200), "Borges", ISBN, 1944)).andExpect(status().isCreated());
        }

        @Test
        void title201Chars_returns400() throws Exception {
            MvcResult r = postJson(body("a".repeat(201), "Borges", ISBN, 1944)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("title");
        }

        // ----- author -----
        @Test
        void authorMissing_returns400() throws Exception {
            MvcResult r = postJson(body("Ficciones", null, ISBN, 1944)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("author");
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "  "})
        void authorBlank_returns400(String author) throws Exception {
            MvcResult r = postJson(body("Ficciones", author, ISBN, 1944)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("author");
        }

        @Test
        void author100Chars_isAccepted() throws Exception {
            postJson(body("Ficciones", "b".repeat(100), ISBN, 1944)).andExpect(status().isCreated());
        }

        @Test
        void author101Chars_returns400() throws Exception {
            MvcResult r = postJson(body("Ficciones", "b".repeat(101), ISBN, 1944)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("author");
        }

        // ----- isbn -----
        @Test
        void isbnMissing_returns400() throws Exception {
            MvcResult r = postJson(body("Ficciones", "Borges", null, 1944)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("isbn");
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "             ", "978987566647", "97898756664741", "978987566647X",
                "978-987566647", " 9789875666474", "9789875666474 ", "abcdefghijklm", "١٢٣٤٥٦٧٨٩٠١٢٣"})
        void isbnInvalid_returns400(String isbn) throws Exception {
            MvcResult r = postJson(body("Ficciones", "Borges", isbn, 1944)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("isbn");
            assertThat(repository.count()).isZero();
        }

        @Test
        void isbnAllZeros13Digits_isAccepted() throws Exception {
            postJson(body("Ficciones", "Borges", "0000000000000", 1944)).andExpect(status().isCreated());
        }

        // ----- publicationYear -----
        @Test
        void year1450_isAccepted() throws Exception {
            postJson(body("Ficciones", "Borges", ISBN, 1450)).andExpect(status().isCreated());
        }

        @Test
        void year1449_returns400() throws Exception {
            MvcResult r = postJson(body("Ficciones", "Borges", ISBN, 1449)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("publicationYear");
        }

        @Test
        void yearCurrent_isAccepted() throws Exception {
            postJson(body("Ficciones", "Borges", ISBN, CURRENT_YEAR)).andExpect(status().isCreated());
        }

        @Test
        void yearNextYear_returns400() throws Exception {
            MvcResult r = postJson(body("Ficciones", "Borges", ISBN, CURRENT_YEAR + 1)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("publicationYear");
            assertThat(repository.count()).isZero();
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, Integer.MIN_VALUE, Integer.MAX_VALUE})
        void yearExtremes_return400(int year) throws Exception {
            MvcResult r = postJson(body("Ficciones", "Borges", ISBN, year)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("publicationYear");
        }

        @Test
        void yearNotANumber_returns400NamingField() throws Exception {
            MvcResult r = postJson(body("Ficciones", "Borges", ISBN, "nineteen")).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            // Spec: "For 400 errors, message states which fields failed."
            assertThat(message(r)).contains("publicationYear");
        }

        // ----- multiple failures -----
        @Test
        void multipleInvalidFields_messageListsAll() throws Exception {
            MvcResult r = postJson(body("", "", "123", 1000)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("title", "author", "isbn", "publicationYear");
        }

        @Test
        void futureYearPlusBlankTitle_messageListsBothFields() throws Exception {
            // Spec: "For 400 errors, message states which fields failed."
            MvcResult r = postJson(body("", "Borges", ISBN, CURRENT_YEAR + 1)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("title", "publicationYear");
        }

        @Test
        void emptyObject_returns400() throws Exception {
            MvcResult r = mvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("title", "author", "isbn");
        }

        @Test
        void malformedJson_returns400Json() throws Exception {
            MvcResult r = mvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"title\": ")).andReturn();
            assertErrorShape(r, 400, "Bad Request");
        }

        @Test
        void emptyBody_returns400Json() throws Exception {
            MvcResult r = mvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content(""))
                    .andReturn();
            assertErrorShape(r, 400, "Bad Request");
        }

        @Test
        void unsupportedContentType_returnsErrorJson() throws Exception {
            // CLAUDE.md: all errors return {"status","error","message"}
            MvcResult r = mvc.perform(post("/api/books").contentType(MediaType.TEXT_PLAIN).content("hello"))
                    .andReturn();
            assertErrorShape(r, 415, "Unsupported Media Type");
        }
    }

    // ================= GET =================

    @Nested
    class Read {

        @Test
        void listEmpty_returnsEmptyArray() throws Exception {
            mvc.perform(get("/api/books")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        }

        @Test
        void listAll_returnsEveryBook() throws Exception {
            createBook("Ficciones", "Jorge Luis Borges", ISBN);
            createBook("Rayuela", "Julio Cortazar", ISBN2);
            mvc.perform(get("/api/books")).andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)))
                    .andExpect(jsonPath("$[*].title", containsInAnyOrder("Ficciones", "Rayuela")))
                    .andExpect(jsonPath("$[*].isbn", containsInAnyOrder(ISBN, ISBN2)))
                    .andExpect(jsonPath("$[*].available", containsInAnyOrder(true, true)));
        }

        @Test
        void authorFilter_partialAndCaseInsensitive() throws Exception {
            createBook("Ficciones", "Jorge Luis Borges", ISBN);
            createBook("El Aleph", "Jorge Luis BORGES", ISBN3);
            createBook("Rayuela", "Julio Cortazar", ISBN2);
            mvc.perform(get("/api/books").param("author", "borges"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)))
                    .andExpect(jsonPath("$[*].title", containsInAnyOrder("Ficciones", "El Aleph")));
            mvc.perform(get("/api/books").param("author", "BoRg"))
                    .andExpect(jsonPath("$", hasSize(2)));
            mvc.perform(get("/api/books").param("author", "julio"))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].title").value("Rayuela"));
            mvc.perform(get("/api/books").param("author", "Jorge Luis Borges"))
                    .andExpect(jsonPath("$", hasSize(2)));
        }

        @Test
        void authorFilter_noMatch_returnsEmptyArray() throws Exception {
            createBook("Ficciones", "Jorge Luis Borges", ISBN);
            mvc.perform(get("/api/books").param("author", "Tolkien"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        }

        @Test
        void authorFilter_blank_returnsAll() throws Exception {
            createBook("Ficciones", "Jorge Luis Borges", ISBN);
            createBook("Rayuela", "Julio Cortazar", ISBN2);
            mvc.perform(get("/api/books").param("author", "")).andExpect(jsonPath("$", hasSize(2)));
        }

        @Test
        void authorFilter_100Chars_returns200() throws Exception {
            String author = "b".repeat(100);
            createBook("Long", author, ISBN);
            mvc.perform(get("/api/books").param("author", author))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)));
        }

        @Test
        void authorFilter_101Chars_returns400NamingAuthor() throws Exception {
            MvcResult r = mvc.perform(get("/api/books").param("author", "b".repeat(101))).andReturn();
            assertThat(assertErrorShape(r, 400, "Bad Request"))
                    .isEqualTo("Validation failed: author: author must be at most 100 characters");
        }

        @Test
        void authorFilter_sqlWildcardsAreLiteral() throws Exception {
            createBook("Ficciones", "Jorge Luis Borges", ISBN);
            mvc.perform(get("/api/books").param("author", "%")).andExpect(jsonPath("$", hasSize(0)));
            mvc.perform(get("/api/books").param("author", "_")).andExpect(jsonPath("$", hasSize(0)));
        }

        @Test
        void getById_returnsBook() throws Exception {
            long id = create(valid());
            mvc.perform(get("/api/books/" + id))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(id))
                    .andExpect(jsonPath("$.isbn").value(ISBN))
                    .andExpect(jsonPath("$.title").value("Ficciones"))
                    .andExpect(jsonPath("$.author").value("Jorge Luis Borges"))
                    .andExpect(jsonPath("$.publicationYear").value(1944))
                    .andExpect(jsonPath("$.available").value(true));
        }

        @Test
        void getById_missing_returns404WithSpecMessage() throws Exception {
            MvcResult r = mvc.perform(get("/api/books/99")).andReturn();
            assertErrorShape(r, 404, "Not Found");
            assertThat(message(r)).isEqualTo("No book found with id 99");
        }

        @Test
        void getById_negativeId_returns404() throws Exception {
            MvcResult r = mvc.perform(get("/api/books/-1")).andReturn();
            assertErrorShape(r, 404, "Not Found");
        }

        @Test
        void getById_nonNumeric_returns400Json() throws Exception {
            MvcResult r = mvc.perform(get("/api/books/abc")).andReturn();
            assertErrorShape(r, 400, "Bad Request");
        }
    }

    // ================= PUT =================

    @Nested
    class Update {

        @Test
        void fullUpdate_returns200AndPersists() throws Exception {
            long id = create(valid());
            Map<String, Object> b = body("El Aleph", "J. L. Borges", ISBN2, 1949);
            b.put("available", false);
            putJson(id, b)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(id))
                    .andExpect(jsonPath("$.title").value("El Aleph"))
                    .andExpect(jsonPath("$.author").value("J. L. Borges"))
                    .andExpect(jsonPath("$.isbn").value(ISBN2))
                    .andExpect(jsonPath("$.publicationYear").value(1949))
                    .andExpect(jsonPath("$.available").value(false));
            mvc.perform(get("/api/books/" + id))
                    .andExpect(jsonPath("$.title").value("El Aleph"))
                    .andExpect(jsonPath("$.available").value(false));
        }

        @Test
        void fullUpdate_omittedYear_clearsYear() throws Exception {
            long id = create(valid());
            putJson(id, body("Ficciones", "Borges", ISBN, null))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.publicationYear").doesNotExist());
        }

        @Test
        void sameIsbnOnSameBook_isAllowed() throws Exception {
            long id = create(valid());
            putJson(id, body("Ficciones (rev.)", "Borges", ISBN, 1944)).andExpect(status().isOk());
        }

        @Test
        void isbnOfAnotherBook_returns409() throws Exception {
            create(valid());
            long other = createBook("Rayuela", "Julio Cortazar", ISBN2);
            MvcResult r = putJson(other, body("Rayuela", "Julio Cortazar", ISBN, 1963)).andReturn();
            assertErrorShape(r, 409, "Conflict");
            mvc.perform(get("/api/books/" + other)).andExpect(jsonPath("$.isbn").value(ISBN2));
        }

        @Test
        void missingId_returns404() throws Exception {
            MvcResult r = putJson(99, valid()).andReturn();
            assertErrorShape(r, 404, "Not Found");
            assertThat(message(r)).isEqualTo("No book found with id 99");
            assertThat(repository.count()).as("PUT must not create (no upsert)").isZero();
        }

        @Test
        void availableOmitted_keepsCurrentValue() throws Exception {
            Map<String, Object> b = valid();
            b.put("available", false);
            long id = create(b);
            putJson(id, body("Ficciones", "Borges", ISBN, 1944))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.available").value(false));
            mvc.perform(get("/api/books/" + id)).andExpect(jsonPath("$.available").value(false));
        }

        @Test
        void changeIsbnToNewUnusedValue_whileOtherBooksExist_returns200() throws Exception {
            long id = create(valid());
            createBook("Rayuela", "Julio Cortazar", ISBN2);
            putJson(id, body("Ficciones", "Jorge Luis Borges", ISBN3, 1944))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.isbn").value(ISBN3));
            mvc.perform(get("/api/books/" + id)).andExpect(jsonPath("$.isbn").value(ISBN3));
            assertThat(repository.count()).isEqualTo(2);
        }

        @Test
        void nonNumericId_returns400Json() throws Exception {
            MvcResult r = mvc.perform(put("/api/books/abc").contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(valid()))).andReturn();
            assertThat(assertErrorShape(r, 400, "Bad Request")).contains("id");
        }

        @Test
        void emptyBody_returns400Json() throws Exception {
            long id = create(valid());
            assertErrorShape(putRaw(id, ""), 400, "Bad Request");
            mvc.perform(get("/api/books/" + id)).andExpect(jsonPath("$.title").value("Ficciones"));
        }

        @Test
        void currentYearFromClock_isAccepted_andNextYearRejected() throws Exception {
            long id = create(valid());
            putJson(id, body("Ficciones", "Borges", ISBN, CURRENT_YEAR)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.publicationYear").value(CURRENT_YEAR));
            assertThat(assertErrorShape(putJson(id, body("Ficciones", "Borges", ISBN, CURRENT_YEAR + 1)).andReturn(),
                    400, "Bad Request"))
                    .isEqualTo("Validation failed: publicationYear: publicationYear must be between 1450 and the current year");
        }

        @Test
        void otherBooksUnaffectedByUpdate() throws Exception {
            long a = create(valid());
            long b = createBook("Rayuela", "Julio Cortazar", ISBN2);
            putJson(a, body("Changed", "Someone", ISBN, 1944)).andExpect(status().isOk());
            mvc.perform(get("/api/books/" + b))
                    .andExpect(jsonPath("$.title").value("Rayuela"))
                    .andExpect(jsonPath("$.isbn").value(ISBN2));
        }

        @Test
        void invalidBody_returns400() throws Exception {
            long id = create(valid());
            MvcResult r = putJson(id, body("", "Borges", "123", 1944)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("title", "isbn");
            mvc.perform(get("/api/books/" + id)).andExpect(jsonPath("$.title").value("Ficciones"));
        }

        @Test
        void futureYear_returns400() throws Exception {
            long id = create(valid());
            MvcResult r = putJson(id, body("Ficciones", "Borges", ISBN, CURRENT_YEAR + 1)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("publicationYear");
        }

        @Test
        void year1449_returns400() throws Exception {
            long id = create(valid());
            MvcResult r = putJson(id, body("Ficciones", "Borges", ISBN, 1449)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
        }

        @Test
        void tooLongFields_return400() throws Exception {
            long id = create(valid());
            MvcResult r = putJson(id, body("a".repeat(201), "b".repeat(101), ISBN, 1944)).andReturn();
            assertErrorShape(r, 400, "Bad Request");
            assertThat(message(r)).contains("title", "author");
        }

        @Test
        void unsupportedMethodPatch_returnsErrorJson() throws Exception {
            long id = create(valid());
            MvcResult r = mvc.perform(patch("/api/books/" + id).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"title\":\"x\"}")).andReturn();
            assertErrorShape(r, 405, "Method Not Allowed");
        }
    }

    // ================= DELETE =================

    @Nested
    class Delete {

        @Test
        void existing_returns204AndRemoves() throws Exception {
            long id = create(valid());
            MvcResult r = mvc.perform(delete("/api/books/" + id)).andExpect(status().isNoContent()).andReturn();
            assertThat(r.getResponse().getContentAsString()).isEmpty();
            assertThat(repository.existsById(id)).isFalse();
            assertErrorShape(mvc.perform(get("/api/books/" + id)).andReturn(), 404, "Not Found");
        }

        @Test
        void missing_returns404() throws Exception {
            MvcResult r = mvc.perform(delete("/api/books/99")).andReturn();
            assertErrorShape(r, 404, "Not Found");
            assertThat(message(r)).isEqualTo("No book found with id 99");
        }

        @Test
        void nonNumericId_returns400Json() throws Exception {
            MvcResult r = mvc.perform(delete("/api/books/abc")).andReturn();
            assertThat(assertErrorShape(r, 400, "Bad Request")).contains("id");
        }

        @Test
        void twice_secondReturns404() throws Exception {
            long id = create(valid());
            mvc.perform(delete("/api/books/" + id)).andExpect(status().isNoContent());
            assertErrorShape(mvc.perform(delete("/api/books/" + id)).andReturn(), 404, "Not Found");
        }

        @Test
        void isbnReusableAfterDelete() throws Exception {
            long id = create(valid());
            mvc.perform(delete("/api/books/" + id)).andExpect(status().isNoContent());
            postJson(valid()).andExpect(status().isCreated());
        }
    }

    // ================= full CRUD walk-through =================

    @Test
    void fullCrudFlow() throws Exception {
        // create
        MvcResult created = postJson(valid())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.available").value(true))
                .andReturn();
        String location = created.getResponse().getHeader("Location");
        assertThat(location).startsWith("/api/books/");

        // read via Location
        mvc.perform(get(location)).andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Ficciones"));

        // list + filter
        mvc.perform(get("/api/books")).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/books").param("author", "luis")).andExpect(jsonPath("$", hasSize(1)));

        // update
        Map<String, Object> upd = new HashMap<>(valid());
        upd.put("title", "Ficciones (1956)");
        upd.put("publicationYear", 1956);
        upd.put("available", false);
        mvc.perform(put(location).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(upd)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Ficciones (1956)"))
                .andExpect(jsonPath("$.available").value(false));
        mvc.perform(get(location)).andExpect(jsonPath("$.publicationYear").value(1956));

        // delete
        mvc.perform(delete(location)).andExpect(status().isNoContent());
        mvc.perform(get(location))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", containsString("No book found with id")));
        mvc.perform(get("/api/books")).andExpect(jsonPath("$", hasSize(0)));
    }
}
