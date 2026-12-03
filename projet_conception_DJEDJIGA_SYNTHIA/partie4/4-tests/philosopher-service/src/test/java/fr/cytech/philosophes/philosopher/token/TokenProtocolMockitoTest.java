package fr.cytech.philosophes.philosopher.token;

import org.junit.jupiter.api.Tag;
import fr.cytech.philosophes.common.clock.LamportClock;
import fr.cytech.philosophes.common.dto.TokenRequest;
import fr.cytech.philosophes.common.dto.TokenTransfer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Partie 4.1 – tests unitaires JUnit 5 + Mockito : le réseau (TokenNetwork) est un mock.
 * On vérifie QUELS messages le philosophe envoie, à QUI, avec QUEL contenu, et comment il réagit aux erreurs.
 * Les envois sont asynchrones : verify(..., timeout(ms)) attend qu'ils aient lieu.
 */
@Tag("unit")
@ExtendWith(MockitoExtension.class)
class TokenProtocolMockitoTest {

    @Mock
    TokenNetwork network;

    TokenProtocolService p0;   // philosophe 0 sur 5 : fourchettes F0 et F1
    TokenProtocolService p1;   // philosophe 1 sur 5 : fourchettes F1 et F2
    Thread hungry;

    @BeforeEach
    void setUp() {
        p0 = new TokenProtocolService(0, 5, ForkAssignment.neighbors(5), network, new LamportClock(), 5_000, 20);
        p1 = new TokenProtocolService(1, 5, ForkAssignment.neighbors(5), network, new LamportClock(), 5_000, 20);
    }

    @AfterEach
    void tearDown() {
        if (hungry != null) hungry.interrupt();
        p0.destroy();
        p1.destroy();
    }

    private void becomeHungry(TokenProtocolService p) {
        hungry = new Thread(() -> {
            try {
                p.requestAndWait();
            } catch (InterruptedException ignored) {
            }
        });
        hungry.start();
    }

    @Test
    void hungryPhilosopherBroadcastsOneTimestampedRequestToEachOtherPhilosopher() {
        lenient().when(network.sendRequest(anyInt(), any())).thenReturn(true);
        becomeHungry(p0);
        for (int to = 1; to <= 4; to++) {
            verify(network, timeout(1000)).sendRequest(eq(to),
                    argThat(r -> r.requesterId() == 0 && r.forkIds().equals(List.of(0, 1)) && r.timestamp() > 0));
        }
        verify(network, never()).sendRequest(eq(0), any());              // jamais à lui-même
    }

    @Test
    void tokenIsSentToTheRequesterWithSequenceNumber() {
        when(network.sendTransfer(anyInt(), any())).thenReturn(true);
        p1.onRequest(new TokenRequest(0, 3, List.of(0, 1)));             // P1 pense, détient F1
        verify(network, timeout(1000)).sendTransfer(eq(0),
                argThat(t -> t.forkId() == 1 && t.fromId() == 1 && t.toId() == 0 && t.seq() == 1));
        assertTrue(p1.heldTokens().isEmpty());
    }

    @Test
    void tokenOfAForkNobodyAsksForIsNeverSent() {
        p1.onRequest(new TokenRequest(3, 3, List.of(3, 4)));             // concerne F3, F4 : pas F1
        verify(network, after(200).never()).sendTransfer(anyInt(), any());
        assertEquals(java.util.Set.of(1), p1.heldTokens());
    }

    @Test
    void unacknowledgedTransferIsResentUntilAcknowledged() {
        when(network.sendTransfer(anyInt(), any())).thenReturn(false, false, true);
        p1.onRequest(new TokenRequest(0, 3, List.of(0, 1)));
        verify(network, timeout(2000).times(3)).sendTransfer(eq(0), argThat(t -> t.seq() == 1));
        verify(network, after(200).times(3)).sendTransfer(anyInt(), any());   // plus rien après l'acquittement
        assertTrue(p1.heldTokens().isEmpty(), "le jeton n'est pas remis localement pendant les essais");
    }

    @Test
    void networkExceptionIsTreatedAsAFailureAndRetried() {
        when(network.sendTransfer(anyInt(), any()))
                .thenThrow(new IllegalStateException("connexion refusée"))
                .thenReturn(true);
        p1.onRequest(new TokenRequest(0, 3, List.of(0, 1)));
        verify(network, timeout(2000).times(2)).sendTransfer(eq(0), any());
    }

    @Test
    void receivedTokenIsKeptWhenOwnRequestIsOlder() {
        lenient().when(network.sendRequest(anyInt(), any())).thenReturn(true);
        becomeHungry(p0);                                                 // P0@1 veut F0, F1
        verify(network, timeout(1000).times(4)).sendRequest(anyInt(), any());
        p0.onRequest(new TokenRequest(4, 50, List.of(0, 4)));            // P4@50, plus récent
        verify(network, after(200).never()).sendTransfer(anyInt(), any());
        assertTrue(p0.heldTokens().contains(0));
    }

    @Test
    void duplicateTokenIsAcknowledgedButIgnored() {
        TokenTransfer f1 = new TokenTransfer(1, 1, 0, 3, 1);
        assertTrue(p0.onToken(f1));
        assertFalse(p0.onToken(f1));
        verifyNoInteractions(network);                                    // rien à envoyer : personne ne demande
    }
}
