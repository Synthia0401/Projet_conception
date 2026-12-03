package fr.cytech.philosophes.supervisor;

import org.junit.jupiter.api.Tag;
import fr.cytech.philosophes.supervisor.service.ForkTable;
import fr.cytech.philosophes.supervisor.service.NaiveForkTable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Partie 2 : comportement du superviseur naïf.
 *
 * "Fonctionnement normal" vérifie ce qu'il fait correctement.
 * "Failles" contient des tests qui PASSENT quand la faille existe : chacun documente
 * un scénario qui viole une propriété attendue (exclusion mutuelle, absence
 * d'interblocage, équité...). Ils serviront de référence pour la partie 3.
 */
@Tag("unit")
class NaiveForkTableTest {

    private static final int N = 5;

    @Nested
    @DisplayName("Fonctionnement normal (un seul thread)")
    class Normal {

        @Test
        void freeForkIsGranted() {
            ForkTable t = new NaiveForkTable(N);
            assertTrue(t.isAvailable(0));
            assertTrue(t.acquire(0, 0));
            assertFalse(t.isAvailable(0));
            assertEquals(0, t.snapshot().get(0));
        }

        @Test
        void busyForkIsRefused() {
            ForkTable t = new NaiveForkTable(N);
            t.acquire(1, 0);
            assertFalse(t.acquire(1, 1));
            assertEquals(0, t.snapshot().get(1));
        }

        @Test
        void releasedForkBecomesAvailable() {
            ForkTable t = new NaiveForkTable(N);
            t.acquire(2, 2);
            assertTrue(t.release(2, 2));
            assertTrue(t.isAvailable(2));
        }

        @Test
        void unknownForkIsRejected() {
            ForkTable t = new NaiveForkTable(N);
            assertThrows(IllegalArgumentException.class, () -> t.acquire(N, 0));
            assertThrows(IllegalArgumentException.class, () -> t.isAvailable(-1));
        }
    }

    @Nested
    @DisplayName("Failles de la version naïve")
    class Failles {

        /**
         * FAILLE 1 – Course critique (check-then-act non atomique).
         * Plusieurs threads HTTP lisent "libre" avant que l'un d'eux n'écrive "prise" :
         * la même fourchette est accordée à plusieurs philosophes => exclusion mutuelle violée.
         * raceDelayMs élargit la fenêtre pour rendre le test reproductible ; sans elle la faille
         * existe toujours mais apparaît rarement.
         */
        @Tag("concurrency")
        @Test
        void sameForkGrantedToSeveralPhilosophers() throws Exception {
            ForkTable t = new NaiveForkTable(N, 50);
            int threads = 10;
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch start = new CountDownLatch(1);
            AtomicInteger granted = new AtomicInteger();

            List<Future<?>> futures = new ArrayList<>();
            for (int p = 0; p < threads; p++) {
                int philosopher = p;
                futures.add(pool.submit(() -> {
                    start.await();
                    if (t.acquire(0, philosopher)) granted.incrementAndGet();
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> f : futures) f.get(5, TimeUnit.SECONDS);
            pool.shutdown();

            System.out.println("[Faille 1] F0 accordée " + granted.get() + " fois pour " + threads + " demandes");
            assertTrue(granted.get() > 1, "la fourchette aurait dû être accordée plusieurs fois");
        }

        /**
         * FAILLE 2 – Interblocage.
         * Chaque philosophe prend sa fourchette gauche (accordée), puis demande la droite :
         * elle est tenue par son voisin. Personne ne peut manger ni ne relâche => attente circulaire.
         * Le superviseur ne le détecte pas puisqu'il ne raisonne que fourchette par fourchette.
         */
        @Test
        void everyoneTakesLeftForkThenNobodyCanEat() {
            ForkTable t = new NaiveForkTable(N);
            for (int p = 0; p < N; p++) {
                assertTrue(t.acquire(p, p), "P" + p + " obtient sa gauche");
            }
            for (int p = 0; p < N; p++) {
                int right = (p + 1) % N;
                assertFalse(t.isAvailable(right));
                assertFalse(t.acquire(right, p), "P" + p + " ne peut pas obtenir sa droite");
            }
            // Aucune fourchette libre, chaque philosophe attend son voisin : cycle P0->P1->...->P4->P0
            for (int f = 0; f < N; f++) assertFalse(t.isAvailable(f));
        }

        /**
         * FAILLE 3 – Libération par un non-détenteur.
         * P3 "rend" la fourchette de P0 : acceptée. P1 la prend alors que P0 croit toujours l'avoir
         * => deux philosophes utilisent F0 => exclusion mutuelle violée.
         */
        @Test
        void forkCanBeReleasedByWrongPhilosopher() {
            ForkTable t = new NaiveForkTable(N);
            t.acquire(0, 0);
            assertTrue(t.release(0, 3), "libération acceptée alors que P3 ne détient pas F0");
            assertTrue(t.acquire(0, 1));
            assertEquals(1, t.snapshot().get(0)); // P0 pense encore la détenir
        }

        /**
         * FAILLE 4 – Aucun contrôle de cohérence sur QUI demande QUOI.
         * P0 ne devrait utiliser que F0 et F1 ; il obtient F3, et peut accaparer toutes les fourchettes.
         */
        @Test
        void philosopherCanTakeForksThatAreNotHis() {
            ForkTable t = new NaiveForkTable(N);
            for (int f = 0; f < N; f++) {
                assertTrue(t.acquire(f, 0));
            }
            for (int f = 0; f < N; f++) assertEquals(0, t.snapshot().get(f));
        }

        /**
         * FAILLE 5 – Réponse périmée (TOCTOU côté protocole).
         * isAvailable() puis acquire() sont deux requêtes HTTP séparées : la réponse "disponible"
         * peut être fausse au moment de la demande. Ici c'est rattrapé par le refus, mais le
         * philosophe a fait un aller-retour inutile, et la faille 1 montre que ce n'est pas toujours rattrapé.
         */
        @Test
        void availabilityAnswerCanBeOutdated() {
            ForkTable t = new NaiveForkTable(N);
            assertTrue(t.isAvailable(1), "P0 apprend que F1 est libre");
            t.acquire(1, 1);                       // P1 la prend entre-temps
            assertFalse(t.acquire(1, 0), "la demande de P0 échoue malgré la réponse positive");
        }

        /**
         * FAILLE 6 – Pas d'équité (risque de famine).
         * Le superviseur ne mémorise pas les demandes en attente. P1 attend F1 ; dès que P0 la rend,
         * P0 peut la reprendre avant P1. Rien n'empêche ce scénario de se répéter indéfiniment.
         */
        @Test
        void noQueueSoWaitingPhilosopherCanBeOvertaken() {
            ForkTable t = new NaiveForkTable(N);
            t.acquire(1, 0);
            for (int round = 0; round < 100; round++) {
                assertFalse(t.acquire(1, 1), "P1 refusé au tour " + round);
                t.release(1, 0);
                assertTrue(t.acquire(1, 0), "P0 repasse devant P1");
            }
        }
    }
}
