package fr.cytech.philosophes.supervisor;

import org.junit.jupiter.api.Tag;
import fr.cytech.philosophes.supervisor.service.ForkTable;
import fr.cytech.philosophes.supervisor.service.NaiveForkTable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Partie 3.1 : demande des deux fourchettes en une requête, SANS verrou.
 * - Ce qui est corrigé par rapport à la partie 2 : plus d'interblocage (tout ou rien).
 * - Ce qui reste cassé : la course critique sur la fourchette commune.
 */
@Tag("unit")
class NaivePairTest {

    private static final int N = 5;

    private static int left(int p) { return p; }
    private static int right(int p) { return (p + 1) % N; }

    @Nested
    @DisplayName("Tout ou rien : l'interblocage de la partie 2 disparaît")
    class AllOrNothing {

        @Test
        void pairIsGrantedWhenBothForksAreFree() {
            ForkTable t = new NaiveForkTable(N);
            assertTrue(t.acquirePair(0, 0, 1));
            assertEquals(0, t.snapshot().get(0));
            assertEquals(0, t.snapshot().get(1));
        }

        @Test
        void refusedRequestReservesNothing() {
            ForkTable t = new NaiveForkTable(N);
            t.acquirePair(1, 1, 2);                  // P1 mange avec F1 + F2
            assertFalse(t.acquirePair(0, 0, 1));     // P0 veut F0 + F1 : F1 prise
            assertTrue(t.isAvailable(0), "F0 n'a PAS été réservée pour P0 (pas de hold-and-wait)");
        }

        @Test
        void releasePairFreesBothForks() {
            ForkTable t = new NaiveForkTable(N);
            t.acquirePair(2, 2, 3);
            t.releasePair(2, 2, 3);
            assertTrue(t.isAvailable(2));
            assertTrue(t.isAvailable(3));
        }

        /**
         * Le scénario qui bloquait tout en partie 2 : les 5 philosophes ont faim en même temps.
         * Ici certains mangent, les autres n'ont rien pris : aucune attente circulaire.
         */
        @Test
        void everyoneHungryAtOnceIsNoLongerADeadlock() {
            ForkTable t = new NaiveForkTable(N);
            int eating = 0;
            for (int p = 0; p < N; p++) {
                if (t.acquirePair(p, left(p), right(p))) eating++;
            }
            assertEquals(2, eating, "avec 5 philosophes, 2 peuvent manger en même temps (P0 et P2)");
            // Ceux qui ont été refusés ne détiennent rien
            for (int p : new int[]{1, 3, 4}) {
                for (int f = 0; f < N; f++) assertFalse(t.snapshot().get(f) == p, "P" + p + " ne détient rien");
            }
            // Quand les mangeurs ont fini, les autres peuvent manger : le système progresse
            t.releasePair(0, 0, 1);
            t.releasePair(2, 2, 3);
            assertTrue(t.acquirePair(1, 1, 2));
            assertTrue(t.acquirePair(3, 3, 4));
        }

        @Test
        void sameForkTwiceIsRejected() {
            ForkTable t = new NaiveForkTable(N);
            assertThrows(IllegalArgumentException.class, () -> t.acquirePair(0, 1, 1));
            assertThrows(IllegalArgumentException.class, () -> t.acquirePair(0, 0, N));
        }
    }

    @Tag("concurrency")
    @Nested
    @DisplayName("Faille restante : course critique (pas de verrou)")
    class Race {

        /**
         * P0 demande F0 + F1, P1 demande F1 + F2, exactement en même temps.
         * Les deux threads voient F1 libre avant que l'autre ne l'écrive :
         * les deux demandes sont acceptées et F1 est utilisée par deux philosophes.
         */
        @Test
        void neighboursCanBothGetTheSharedFork() throws Exception {
            int raceWins = 0;
            for (int round = 0; round < 5; round++) {
                ForkTable t = new NaiveForkTable(N, 50);
                if (bothGranted(t)) raceWins++;
            }
            System.out.println("[3.1] F1 accordée à P0 ET à P1 dans " + raceWins + "/5 essais");
            assertTrue(raceWins > 0, "la course aurait dû se produire au moins une fois");
        }

        private boolean bothGranted(ForkTable t) throws Exception {
            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch start = new CountDownLatch(1);
            AtomicBoolean p0 = new AtomicBoolean(), p1 = new AtomicBoolean();
            Future<?> a = pool.submit(() -> { start.await(); p0.set(t.acquirePair(0, 0, 1)); return null; });
            Future<?> b = pool.submit(() -> { start.await(); p1.set(t.acquirePair(1, 1, 2)); return null; });
            start.countDown();
            a.get(5, TimeUnit.SECONDS);
            b.get(5, TimeUnit.SECONDS);
            pool.shutdown();
            return p0.get() && p1.get();
        }

        /** Conséquence : l'état final ment. F1 n'affiche qu'un seul détenteur alors que deux mangent. */
        @Test
        void stateHidesTheViolation() throws Exception {
            ForkTable t = new NaiveForkTable(N, 50);
            assertTrue(bothGranted(t));
            int ownerOfF1 = t.snapshot().get(1);
            assertTrue(ownerOfF1 == 0 || ownerOfF1 == 1);
            System.out.println("[3.1] F1 affichée chez P" + ownerOfF1 + " alors que P0 et P1 mangent tous les deux");
        }
    }
}
