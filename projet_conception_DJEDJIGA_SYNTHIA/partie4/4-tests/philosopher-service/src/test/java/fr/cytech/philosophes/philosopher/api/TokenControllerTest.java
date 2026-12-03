package fr.cytech.philosophes.philosopher.api;

import fr.cytech.philosophes.common.dto.TokenDone;
import fr.cytech.philosophes.common.dto.TokenRequest;
import fr.cytech.philosophes.common.dto.TokenTransfer;
import fr.cytech.philosophes.philosopher.token.TokenProtocolService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Set;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Partie 4.1 – couche HTTP du philosophe (TokenController) testée avec MockMvc (Spring) + Mockito :
 * conversion JSON -> objets, appel du protocole, codes HTTP, traitement des erreurs.
 * Le protocole est un mock : on teste uniquement le contrôleur.
 */
@Tag("unit")
@ExtendWith(MockitoExtension.class)
class TokenControllerTest {

    @Mock
    TokenProtocolService protocol;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new TokenController(protocol))
                .setControllerAdvice(new ApiErrorHandler())
                .build();
    }

    @Test
    void requestIsDecodedAndPassedToProtocol() throws Exception {
        mvc.perform(post("/api/token/request").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requesterId\":1,\"timestamp\":5,\"forkIds\":[0,1]}"))
                .andExpect(status().isAccepted());
        verify(protocol).onRequest(new TokenRequest(1, 5, List.of(0, 1)));
    }

    @Test
    void transferIsDecodedAndPassedToProtocol() throws Exception {
        when(protocol.onToken(any())).thenReturn(true);
        mvc.perform(post("/api/token/transfer").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"forkId\":1,\"fromId\":1,\"toId\":0,\"timestamp\":7,\"seq\":3}"))
                .andExpect(status().isAccepted());
        verify(protocol).onToken(new TokenTransfer(1, 1, 0, 7, 3));
    }

    @Test
    void duplicateTransferIsStillAcknowledged() throws Exception {
        when(protocol.onToken(any())).thenReturn(false);              // doublon : ignoré par le protocole
        mvc.perform(post("/api/token/transfer").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"forkId\":1,\"fromId\":1,\"toId\":0,\"timestamp\":7,\"seq\":3}"))
                .andExpect(status().isAccepted());                     // 202 : l'émetteur arrête de renvoyer
    }

    @Test
    void tokenForAnotherPhilosopherGives400() throws Exception {
        when(protocol.onToken(any())).thenThrow(new IllegalArgumentException("jeton destiné à P3"));
        mvc.perform(post("/api/token/transfer").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"forkId\":1,\"fromId\":1,\"toId\":3,\"timestamp\":7,\"seq\":3}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void malformedJsonGives400AndNeverReachesProtocol() throws Exception {
        mvc.perform(post("/api/token/request").contentType(MediaType.APPLICATION_JSON).content("{pas du json"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(protocol);
    }

    @Test
    void doneIsPassedToProtocol() throws Exception {
        mvc.perform(post("/api/token/done").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requesterId\":2,\"timestamp\":9}"))
                .andExpect(status().isAccepted());
        verify(protocol).onDone(new TokenDone(2, 9));
    }

    @Test
    void heldTokensAreReturnedAsJson() throws Exception {
        when(protocol.heldTokens()).thenReturn(Set.of(2));
        mvc.perform(get("/api/token/held"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value(2));
    }
}
