package fr.cytech.philosophes.supervisor;

import org.junit.jupiter.api.Tag;
import fr.cytech.philosophes.supervisor.service.ForkTable;
import fr.cytech.philosophes.supervisor.service.LockedForkTable;
import fr.cytech.philosophes.supervisor.service.NaiveForkTable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Partie 3.2 : les scénarios qui cassaient la version naïve (NaivePairTest, NaiveForkTableTest)
 * ne doivent plus violer l'exclusion mutuelle.
 */
@Tag("unit")
class LockedForkTableTest {

    private static final int N = 5;

    @Tag("concurrency")
    @Nested
    @DisplayName("Section critique : plus de course")
    class NoRace {

        /** Le scénario exact de NaivePairTest$Race : ici F1 n'est jamais accordée deux fois. */
        @Test
        void neighboursNeverBothGetTheSharedFork() throws Exception {
            for (int round = 0; round < 5; round++) {
                ForkTable t = new LockedForkTable(N, 50);
                ExecutorService pool = Executors.newFixedThreadPool(2);
                CountDownLatch start = new CountDownLatch(1);
                AtomicBoolean p0 = new AtomicBoolean(), p1 = new AtomicBoolean();
                Future<?> a = pool.submit(() -> { start.await(); p0.set(t.acquirePair(0, 0, 1)); return null; });
                Future<?> b = pool.submit(() -> { start.await(); p1.set(t.acquirePair(1, 1, 2)); return null; });
                start.countDown();
                a.get(5, TimeUnit.SECONDS);
                b.get(5, TimeUnit.SECONDS);
                pool.shutdown();
                assertTrue(p0.get() ^ p1.get(), "exactement un des deux obtient F1 (tour " + round + ")");
            }
        }

        /** Le scénario de la faille 1 (partie 2) : 10 threads demandent F0, une seule attribution. */
        @Test
        void singleForkGrantedOnlyOnce() throws Exception {
            ForkTable t = new LockedForkTable(N, 20);
            ExecutorService pool = Executors.newFixedThreadPool(10);
            CountDownLatch start = new CountDownLatch(1);
            AtomicInteger granted = new AtomicInteger();
            List<Future<?>> fs = new ArrayList<>();
            for (int p = 0; p < 10; p++) {
                int id = p;
                fs.add(pool.submit(() -> { start.await(); if (t.acquire(0, id)) granted.incrementAndGet(); return null; }));
            }
            start.countDown();
            for (Future<?> f : fs) f.get(10, TimeUnit.SECONDS);
            pool.shutdown();
            assertEquals(1, granted.get());
        }

        /**
         * Test de stress : N philosophes (threads) mangent en boucle via acquirePair/releasePair.
         * Pendant chaque repas, on marque les fourchettes "en cours d'utilisation" ; si une fourchette
         * est déjà marquée, deux philosophes l'utilisent en même temps => violation.
         */
        @Test
        void stressNoForkEverUsedTwice() throws Exception {
            assertEquals(0, stress(new LockedForkTable(N), 300), "aucune violation avec le verrou");
        }

        /** Le même stress sur la version naïve sert de témoin : il doit trouver des violations. */
        @Test
        void sameStressBreaksTheNaiveVersion() throws Exception {
            int violations = stress(new NaiveForkTable(N, 1), 300);
            System.out.println("[3.2] témoin naïf : " + violations + " violations");
            assertTrue(violations > 0, "le test de stress doit être capable de détecter la course");
        }
    }

    /** @return nombre de violations détectées */
    static int stress(ForkTable t, int mealsPerPhilosopher) throws Exception {
        AtomicIntegerArray inUse = new AtomicIntegerArray(N);
        AtomicInteger violations = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(N);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> fs = new ArrayList<>();
        for (int p = 0; p < N; p++) {
            int id = p, l = p, r = (p + 1) % N;
            fs.add(pool.submit(() -> {
                start.await();
                int meals = 0;
                while (meals < mealsPerPhilosopher) {
                    if (!t.acquirePair(id, l, r)) { Thread.onSpinWait(); continue; }
                    if (!inUse.compareAndSet(l, 0, 1)) violations.incrementAndGet();
                    if (!inUse.compareAndSet(r, 0, 1)) violations.incrementAndGet();
                    Thread.yield();                     // "mange"
                    inUse.set(l, 0);
                    inUse.set(r, 0);
                    t.releasePair(id, l, r);
                    meals++;
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : fs) f.get(60, TimeUnit.SECONDS);
        pool.shutdown();
        return violations.get();
    }

    @Nested
    @DisplayName("Failles de la partie 2 corrigées")
    class Fixed {

        @Test
        void cannotReleaseSomeoneElsesFork() {
            ForkTable t = new LockedForkTable(N);
            t.acquire(0, 0);
            assertFalse(t.release(0, 3), "P3 ne détient pas F0");
            assertEquals(0, t.snapshot().get(0));
        }

        @Test
        void releasePairOnlyFreesOwnForks() {
            ForkTable t = new LockedForkTable(N);
            t.acquirePair(1, 1, 2);
            t.releasePair(0, 0, 1);                 // P0 ne détient rien
            assertEquals(1, t.snapshot().get(1));
            t.releasePair(1, 1, 2);
            assertTrue(t.isAvailable(1));
            assertTrue(t.isAvailable(2));
        }

        @Test
        void stillAllOrNothing() {
            ForkTable t = new LockedForkTable(N);
            t.acquirePair(1, 1, 2);
            assertFalse(t.acquirePair(0, 0, 1));
            assertTrue(t.isAvailable(0));
        }

        @Test
        void invalidPairsAreRejected() {
            ForkTable t = new LockedForkTable(N);
            assertThrows(IllegalArgumentException.class, () -> t.acquirePair(0, 2, 2));
            assertThrows(IllegalArgumentException.class, () -> t.acquirePair(0, -1, 0));
        }
    }

    @Nested
    @DisplayName("Ce que le verrou ne règle PAS")
    class Limits {

        /**
         * Équité : le verrou est équitable entre threads, mais l'attribution des fourchettes ne l'est pas.
         * Rien ne mémorise que P1 attend : P0 et P2 peuvent reprendre leurs fourchettes à chaque fois.
         */
        @Test
        void waitingPhilosopherCanStillBeOvertaken() {
            ForkTable t = new LockedForkTable(N);
            for (int round = 0; round < 100; round++) {
                assertTrue(t.acquirePair(0, 0, 1));
                assertFalse(t.acquirePair(1, 1, 2), "P1 refusé au tour " + round);
                t.releasePair(0, 0, 1);
            }
        }
    }
}
