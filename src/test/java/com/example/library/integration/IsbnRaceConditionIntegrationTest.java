package com.example.library.integration;

import com.example.library.repository.BookRepository;
import com.example.library.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * Simulates a race on the real H2 database: the service's pre-check is forced to say "ISBN is free",
 * so only the uk_books_isbn unique constraint can catch the duplicate. The API must still answer
 * 409 with the error JSON and the same ISBN message as the pre-check.
 */
class IsbnRaceConditionIntegrationTest extends IntegrationTestBase {

    @MockitoSpyBean
    private BookRepository spiedRepository;

    @Test
    void createSameIsbnTwice_dbConstraintGives409WithIsbnMessage() throws Exception {
        doReturn(false).when(spiedRepository).existsByIsbn(any());
        create(valid());

        clearInvocations(spiedRepository);
        MvcResult r = postJson(body("Other", "Someone", ISBN, null)).andReturn();
        // proves the duplicate got past the (stubbed) pre-check and was caught by the DB constraint
        verify(spiedRepository).saveAndFlush(any());

        assertThat(assertErrorShape(r, 409, "Conflict")).isEqualTo("A book with ISBN " + ISBN + " already exists");
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void updateToTakenIsbn_dbConstraintGives409WithIsbnMessage() throws Exception {
        create(valid());
        long other = createBook("Rayuela", "Julio Cortazar", ISBN2);
        doReturn(false).when(spiedRepository).existsByIsbnAndIdNot(any(), anyLong());

        clearInvocations(spiedRepository);
        MvcResult r = putJson(other, body("Rayuela", "Julio Cortazar", ISBN, 1963)).andReturn();
        verify(spiedRepository).existsByIsbnAndIdNot(ISBN, other);
        verify(spiedRepository).saveAndFlush(any());

        assertThat(assertErrorShape(r, 409, "Conflict")).isEqualTo("A book with ISBN " + ISBN + " already exists");
        assertThat(repository.count()).isEqualTo(2);
        mvc.perform(get("/api/books/" + other)).andExpect(jsonPath("$.isbn").value(ISBN2));
    }

    @Test
    void afterRace_apiStillWorks() throws Exception {
        doReturn(false).when(spiedRepository).existsByIsbn(any());
        create(valid());
        postJson(body("Other", "Someone", ISBN, null)).andReturn();
        create(body("Rayuela", "Julio Cortazar", ISBN2, null));
        assertThat(repository.count()).isEqualTo(2);
    }
}
