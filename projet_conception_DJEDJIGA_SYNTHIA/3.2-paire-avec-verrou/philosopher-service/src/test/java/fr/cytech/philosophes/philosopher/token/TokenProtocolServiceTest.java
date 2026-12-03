package fr.cytech.philosophes.philosopher.token;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * Partie 4.1 : tests unitaires JUnit 5 + Mockito.
 * Mocker PeerClient (@Mock) pour vérifier QUELS messages sont envoyés sans réseau.
 */
@Disabled("À activer avec la partie 3.3")
class TokenProtocolServiceTest {

    @Test
    void initiallyHoldsOwnForkToken() {
        // TODO
    }

    @Test
    void requestIsBroadcastWithLogicalTimestamp() {
        // TODO verify(peerClient).broadcast(eq("/api/token/request"), any())
    }

    @Test
    void olderRequestHasPriority() {
        // TODO
    }

    @Test
    void tokenIsNotGivenAwayWhileEating() {
        // TODO
    }

    @Test
    void tokensArePassedToWaitingRequestersOnRelease() {
        // TODO
    }
}
