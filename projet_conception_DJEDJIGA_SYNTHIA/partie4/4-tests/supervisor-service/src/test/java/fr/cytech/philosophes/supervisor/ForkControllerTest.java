package fr.cytech.philosophes.supervisor;

import fr.cytech.philosophes.supervisor.api.ApiErrorHandler;
import fr.cytech.philosophes.supervisor.api.ForkController;
import fr.cytech.philosophes.supervisor.service.ForkTable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Partie 4.1 – API REST du superviseur (attribution / libération des fourchettes, erreurs), MockMvc + Mockito. */
@Tag("unit")
@ExtendWith(MockitoExtension.class)
class ForkControllerTest {

    @Mock
    ForkTable forks;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new ForkController(forks)).setControllerAdvice(new ApiErrorHandler()).build();
    }

    @Test
    void availableForkIsGranted() throws Exception {
        when(forks.acquire(0, 1)).thenReturn(true);
        mvc.perform(post("/api/forks/0/acquire").param("philosopherId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.granted").value(true));
    }

    @Test
    void busyForkIsRefused() throws Exception {
        when(forks.acquire(0, 2)).thenReturn(false);
        mvc.perform(post("/api/forks/0/acquire").param("philosopherId", "2"))
                .andExpect(jsonPath("$.granted").value(false));
    }

    @Test
    void pairRequestIsDecodedFromJson() throws Exception {
        when(forks.acquirePair(4, 4, 0)).thenReturn(true);
        mvc.perform(post("/api/forks/pair/acquire").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"philosopherId\":4,\"leftFork\":4,\"rightFork\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.granted").value(true));
        verify(forks).acquirePair(4, 4, 0);
    }

    @Test
    void releaseIsForwarded() throws Exception {
        when(forks.release(3, 3)).thenReturn(true);
        mvc.perform(post("/api/forks/3/release").param("philosopherId", "3"))
                .andExpect(jsonPath("$.granted").value(true));
    }

    @Test
    void unknownForkGives400() throws Exception {
        when(forks.isAvailable(9)).thenThrow(new IllegalArgumentException("Fourchette inconnue : 9"));
        mvc.perform(get("/api/forks/9/available")).andExpect(status().isBadRequest());
    }

    @Test
    void missingParameterGives400() throws Exception {
        mvc.perform(post("/api/forks/0/acquire")).andExpect(status().isBadRequest());
        verifyNoInteractions(forks);
    }

    @Test
    void notImplementedOperationGives501() throws Exception {
        when(forks.acquirePair(anyInt(), anyInt(), anyInt())).thenThrow(new UnsupportedOperationException("TODO"));
        mvc.perform(post("/api/forks/pair/acquire").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"philosopherId\":0,\"leftFork\":0,\"rightFork\":1}"))
                .andExpect(status().isNotImplemented());
    }
}
