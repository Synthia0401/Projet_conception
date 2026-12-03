package fr.cytech.philosophes.philosopher.token;

import org.junit.jupiter.api.Tag;
import fr.cytech.philosophes.common.clock.LamportClock;
import fr.cytech.philosophes.common.dto.TokenDone;
import fr.cytech.philosophes.common.dto.TokenRequest;
import fr.cytech.philosophes.common.dto.TokenTransfer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static fr.cytech.philosophes.philosopher.token.SimulatedNetworks.await;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Partie 4.1 – tests unitaires du protocole par jetons, règle par règle.
 * Un seul TokenProtocolService est testé ; le réseau est un faux qui enregistre les messages.
 */
@Tag("unit")
class TokenProtocolServiceTest {

    private final List<TokenProtocolService> created = new ArrayList<>();
    private final List<Thread> threads = new ArrayList<>();

    private TokenProtocolService node(int id, int n, SimulatedNetworks.Recording net, LamportClock clock) {
        TokenProtocolService s = new TokenProtocolService(id, n, ForkAssignment.neighbors(n), net, clock, 5_000, 20);
        created.add(s);
        return s;
    }

    /** Lance requestAndWait() dans un thread (c'est bloquant). */
    private Thread hungry(TokenProtocolService s) {
        Thread t = new Thread(() -> {
            try {
                s.requestAndWait();
            } catch (InterruptedException ignored) {
            }
        });
        t.start();
        threads.add(t);
        return t;
    }

    @AfterEach
    void cleanup() {
        threads.forEach(Thread::interrupt);
        created.forEach(TokenProtocolService::destroy);
    }

    @Nested
    @DisplayName("Jetons et demandes")
    class Basics {

        @Test
        void initiallyHoldsOwnForkToken() {
            TokenProtocolService p2 = node(2, 5, new SimulatedNetworks.Recording(), new LamportClock());
            assertEquals(Set.of(2), p2.heldTokens());
        }

        @Test
        void requestIsBroadcastToAllOthersWithOneLamportTimestamp() throws Exception {
            SimulatedNetworks.Recording net = new SimulatedNetworks.Recording();
            TokenProtocolService p0 = node(0, 5, net, new LamportClock());
            hungry(p0);
            await(() -> net.requests.size() == 4, 2000, "4 demandes");
            assertEquals(1, net.requests.stream().map(TokenRequest::timestamp).distinct().count(), "même horodatage");
            assertEquals(List.of(0, 1), net.requests.get(0).forkIds());
            assertEquals(List.of(0, 1), p0.currentForks());
        }

        @Test
        void requestIsRebroadcastWithSameTimestampWhileTokensAreMissing() throws Exception {
            SimulatedNetworks.Recording net = new SimulatedNetworks.Recording();
            TokenProtocolService p0 = new TokenProtocolService(0, 3, ForkAssignment.neighbors(3), net,
                    new LamportClock(), 50, 20);
            created.add(p0);
            hungry(p0);
            await(() -> net.requests.size() >= 6, 2000, "au moins 2 diffusions");
            assertEquals(1, net.requests.stream().map(TokenRequest::timestamp).distinct().count());
        }

        @Test
        void clockIsUpdatedOnReceive() {
            LamportClock clock = new LamportClock();
            TokenProtocolService p0 = node(0, 5, new SimulatedNetworks.Recording(), clock);
            p0.onRequest(new TokenRequest(3, 40, List.of(3, 4)));
            assertTrue(clock.current() > 40, "horloge = max(local, 40) + 1");
        }
    }

    @Nested
    @DisplayName("Règle de décision")
    class Decision {

        @Test
        void thinkingPhilosopherGivesTokenToRequester() throws Exception {
            SimulatedNetworks.Recording net = new SimulatedNetworks.Recording();
            TokenProtocolService p1 = node(1, 5, net, new LamportClock());
            p1.onRequest(new TokenRequest(0, 5, List.of(0, 1)));
            await(() -> net.transfers.size() == 1, 2000, "transfert");
            TokenTransfer t = net.transfers.get(0);
            assertEquals(1, t.forkId());
            assertEquals(0, t.toId());
            assertEquals(1, t.seq());
            assertTrue(p1.heldTokens().isEmpty(), "le jeton est retiré AVANT l'envoi");
        }

        @Test
        void tokenIsKeptWhileEatingAndGivenAfterRelease() throws Exception {
            SimulatedNetworks.Recording net = new SimulatedNetworks.Recording();
            TokenProtocolService p0 = node(0, 2, net, new LamportClock());   // N=2 : P0 utilise F0 et F1
            Thread t = hungry(p0);
            await(() -> !net.requests.isEmpty(), 2000, "demande");
            p0.onToken(new TokenTransfer(1, 1, 0, 1, 1));                     // P1 lui donne F1
            t.join(2000);
            assertTrue(p0.isEating());

            p0.onRequest(new TokenRequest(1, 100, List.of(0, 1)));
            Thread.sleep(100);
            assertTrue(net.transfers.isEmpty(), "aucun jeton cédé pendant le repas");

            p0.release();
            await(() -> net.transfers.size() == 2, 2000, "2 transferts après le repas");
            assertEquals(Set.of(0, 1), new HashSet<>(net.transfers.stream().map(TokenTransfer::forkId).toList()));
        }

        @Test
        void hungryPhilosopherKeepsTokenAgainstYoungerRequest() throws Exception {
            SimulatedNetworks.Recording net = new SimulatedNetworks.Recording();
            TokenProtocolService p0 = node(0, 3, net, new LamportClock());
            hungry(p0);
            await(() -> !net.requests.isEmpty(), 2000, "demande");
            long myTs = net.requests.get(0).timestamp();
            p0.onRequest(new TokenRequest(2, myTs + 10, List.of(0, 2)));    // plus récente
            Thread.sleep(100);
            assertTrue(net.transfers.isEmpty());
            assertTrue(p0.heldTokens().contains(0));
        }

        @Test
        void hungryPhilosopherCedesTokenToOlderRequest() throws Exception {
            SimulatedNetworks.Recording net = new SimulatedNetworks.Recording();
            LamportClock clock = new LamportClock();
            clock.onReceive(20);                                             // ma demande sera @22
            TokenProtocolService p1 = node(1, 3, net, clock);                // P1 veut F1 et F2
            hungry(p1);
            await(() -> !net.requests.isEmpty(), 2000, "demande");
            p1.onRequest(new TokenRequest(0, 3, List.of(0, 1)));            // P0 @3 : plus ancienne
            await(() -> net.transfers.size() == 1, 2000, "cession");
            assertEquals(1, net.transfers.get(0).forkId());
            assertEquals(0, net.transfers.get(0).toId());
        }

        /** P3 mange (F3, F4). Pendant le repas : P4@7 veut F3+F4, P2@7 veut F2+F3. Égalité -> le plus petit id. */
        @Test
        void equalTimestampsAreOrderedById() throws Exception {
            SimulatedNetworks.Recording net = new SimulatedNetworks.Recording();
            TokenProtocolService p3 = node(3, 5, net, new LamportClock());
            Thread t = hungry(p3);
            await(() -> !net.requests.isEmpty(), 2000, "demande");
            p3.onToken(new TokenTransfer(4, 4, 3, 1, 1));
            t.join(2000);
            assertTrue(p3.isEating());
            p3.onRequest(new TokenRequest(4, 7, List.of(3, 4)));
            p3.onRequest(new TokenRequest(2, 7, List.of(2, 3)));
            p3.release();
            await(() -> net.transfers.size() == 2, 2000, "2 transferts");
            TokenTransfer f3 = net.transfers.stream().filter(x -> x.forkId() == 3).findFirst().orElseThrow();
            TokenTransfer f4 = net.transfers.stream().filter(x -> x.forkId() == 4).findFirst().orElseThrow();
            assertEquals(2, f3.toId(), "F3 : P2@7 passe avant P4@7 (id plus petit)");
            assertEquals(4, f4.toId(), "F4 : seul P4 la demande");
        }

        /** P0 mange (F0, F1). Pendant le repas : P2@50 veut F1+F2, puis P1@30 veut F0+F1. F1 va au plus ancien : P1. */
        @Test
        void oldestRequestIsServedFirstWhateverTheArrivalOrder() throws Exception {
            SimulatedNetworks.Recording net = new SimulatedNetworks.Recording();
            TokenProtocolService p0 = node(0, 5, net, new LamportClock());
            Thread t = hungry(p0);
            await(() -> !net.requests.isEmpty(), 2000, "demande");
            p0.onToken(new TokenTransfer(1, 1, 0, 1, 1));
            t.join(2000);
            assertTrue(p0.isEating());
            p0.onRequest(new TokenRequest(2, 50, List.of(1, 2)));          // arrive en premier
            p0.onRequest(new TokenRequest(1, 30, List.of(0, 1)));          // plus ancienne
            p0.release();
            await(() -> net.transfers.size() == 2, 2000, "2 transferts");
            assertTrue(net.transfers.stream().allMatch(x -> x.toId() == 1), "F0 et F1 vont à P1@30");
        }
    }

    @Nested
    @DisplayName("Messages perdus, doublons, erreurs")
    class Faults {

        /** Le cas qui duplique un jeton dans un protocole naïf : le même transfert reçu deux fois. */
        @Test
        void duplicateTransferIsIgnored() throws Exception {
            SimulatedNetworks.Recording net = new SimulatedNetworks.Recording();
            TokenProtocolService p0 = node(0, 5, net, new LamportClock());
            TokenTransfer f1 = new TokenTransfer(1, 1, 0, 3, 1);
            assertTrue(p0.onToken(f1));
            // P0 donne F1 à P2
            p0.onRequest(new TokenRequest(2, 4, List.of(1, 2)));
            await(() -> net.transfers.size() == 1, 2000, "F1 vers P2");
            assertFalse(p0.heldTokens().contains(1));
            // Le doublon (retransmission de P1 dont l'acquittement s'est perdu) arrive en retard
            assertFalse(p0.onToken(f1), "doublon ignoré");
            assertFalse(p0.heldTokens().contains(1), "F1 n'est PAS recréée chez P0");
            assertEquals(1L, ((Map<?, ?>) p0.state().get("stats")).get("duplicatesIgnored"));
        }

        @Test
        void failedTransferIsRetriedAndTokenIsNotReinstated() throws Exception {
            SimulatedNetworks.Recording net = new SimulatedNetworks.Recording();
            net.transferFailuresLeft.set(3);
            TokenProtocolService p1 = node(1, 5, net, new LamportClock());
            p1.onRequest(new TokenRequest(0, 5, List.of(0, 1)));
            await(() -> net.transfers.size() == 4, 3000, "3 échecs + 1 succès");
            assertTrue(net.transfers.stream().allMatch(t -> t.seq() == 1), "même message renvoyé (même seq)");
            assertTrue(p1.heldTokens().isEmpty(), "jamais remis localement : pas de double exemplaire");
        }

        @Test
        void tokenForAnotherPhilosopherIsRejected() {
            TokenProtocolService p0 = node(0, 5, new SimulatedNetworks.Recording(), new LamportClock());
            assertThrows(IllegalArgumentException.class, () -> p0.onToken(new TokenTransfer(1, 1, 3, 1, 1)));
            assertFalse(p0.heldTokens().contains(1));
        }

        @Test
        void doneRemovesTheRequestFromQueues() {
            SimulatedNetworks.Recording net = new SimulatedNetworks.Recording();
            TokenProtocolService p0 = node(0, 5, net, new LamportClock());
            p0.onRequest(new TokenRequest(2, 5, List.of(2, 3)));
            assertFalse(((Map<?, ?>) p0.state().get("queues")).isEmpty());
            p0.onDone(new TokenDone(2, 5));
            assertTrue(((Map<?, ?>) p0.state().get("queues")).isEmpty());
        }

        @Test
        void requestArrivingAfterItsDoneIsIgnored() {
            TokenProtocolService p0 = node(0, 5, new SimulatedNetworks.Recording(), new LamportClock());
            p0.onDone(new TokenDone(2, 5));                                  // messages réordonnés
            p0.onRequest(new TokenRequest(2, 5, List.of(2, 3)));
            assertTrue(((Map<?, ?>) p0.state().get("queues")).isEmpty());
        }

        @Test
        void newerRequestReplacesOlderOne() {
            TokenProtocolService p0 = node(0, 5, new SimulatedNetworks.Recording(), new LamportClock());
            p0.onRequest(new TokenRequest(2, 5, List.of(2, 3)));
            p0.onRequest(new TokenRequest(2, 9, List.of(2, 3)));
            assertEquals(Map.of("F2", List.of("P2@9"), "F3", List.of("P2@9")), p0.state().get("queues"));
        }
    }

    @Nested
    @DisplayName("Règle d'attribution des fourchettes")
    class Assignment {

        @Test
        void neighborsWrapAround() {
            ForkAssignment a = ForkAssignment.neighbors(5);
            assertEquals(List.of(0, 1), a.forksFor(0, 1));
            assertEquals(List.of(0, 4), a.forksFor(4, 1));
        }

        @Test
        void randomGivesTwoDistinctValidForksAndIsReproducible() {
            ForkAssignment a = ForkAssignment.random(5);
            Set<List<Integer>> seen = new HashSet<>();
            for (int meal = 1; meal <= 200; meal++) {
                List<Integer> f = a.forksFor(3, meal);
                assertEquals(2, f.size());
                assertTrue(f.get(0) < f.get(1));
                assertTrue(f.get(0) >= 0 && f.get(1) < 5);
                assertEquals(f, a.forksFor(3, meal), "même graine -> même résultat");
                seen.add(f);
            }
            assertTrue(seen.size() >= 8, "plusieurs paires différentes (sans contrainte de voisinage)");
        }
    }
}
