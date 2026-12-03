package fr.cytech.philosophes.philosopher.token;

import org.junit.jupiter.api.Tag;
import fr.cytech.philosophes.common.clock.LamportClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Parties 4.2 / 4.3 / 4.4 – N philosophes complets (vrais TokenProtocolService, vrais threads,
 * horloges de Lamport séparées) reliés par un réseau simulé en mémoire.
 *
 * Chaque philosophe mange en boucle. Pendant un repas il "pose" ses fourchettes dans un tableau partagé
 * (compareAndSet libre -> lui) : si une fourchette est déjà posée par un autre, deux philosophes
 * l'utilisent en même temps => VIOLATION de l'exclusion mutuelle.
 *
 * Propriétés vérifiées :
 *  - sûreté      : 0 violation ;
 *  - vivacité    : tous les repas terminent avant le délai (pas d'interblocage) ;
 *  - équité      : en temps limité, chacun mange un nombre de fois comparable (pas de famine).
 */
@Tag("integration")
class TokenProtocolSimulationTest {

    record Result(int violations, boolean finished, long[] meals, long[] maxWaitMs, long messages, String dump) {
        long totalMeals() {
            return Arrays.stream(meals).sum();
        }
    }

    /**
     * @param mealsPerPhilosopher nombre de repas à faire (ou -1 : jusqu'à la fin de durationMs)
     */
    static Result simulate(int n, ForkAssignment rule, SimulatedNetworks.Simulated net, int mealsPerPhilosopher,
                           long durationMs, int maxThinkMs, int maxEatMs) throws InterruptedException {
        TokenProtocolService[] nodes = new TokenProtocolService[n];
        for (int i = 0; i < n; i++) {
            nodes[i] = new TokenProtocolService(i, n, rule, net, new LamportClock(), 100, 20);
        }
        net.nodes = nodes;

        AtomicIntegerArray inUse = new AtomicIntegerArray(n);
        for (int f = 0; f < n; f++) inUse.set(f, -1);
        AtomicInteger violations = new AtomicInteger();
        long[] meals = new long[n];
        AtomicLong[] maxWait = new AtomicLong[n];
        long stopAt = System.currentTimeMillis() + durationMs;
        List<Thread> threads = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            int id = i;
            maxWait[i] = new AtomicLong();
            Thread t = new Thread(() -> {
                Random rnd = new Random(id);
                try {
                    while (mealsPerPhilosopher < 0 ? System.currentTimeMillis() < stopAt : meals[id] < mealsPerPhilosopher) {
                        if (maxThinkMs > 0) Thread.sleep(rnd.nextInt(maxThinkMs + 1));        // penser
                        long hungry = System.currentTimeMillis();
                        nodes[id].requestAndWait();                                            // avoir faim
                        maxWait[id].accumulateAndGet(System.currentTimeMillis() - hungry, Math::max);
                        List<Integer> forks = nodes[id].currentForks();
                        for (int f : forks) {                                                  // manger
                            int other = inUse.getAndSet(f, id);
                            if (other != -1) violations.incrementAndGet();
                        }
                        if (maxEatMs > 0) Thread.sleep(rnd.nextInt(maxEatMs + 1));
                        for (int f : forks) inUse.compareAndSet(f, id, -1);
                        nodes[id].release();                                                   // rendre
                        meals[id]++;
                    }
                } catch (InterruptedException ignored) {
                }
            }, "sim-P" + id);
            threads.add(t);
            t.start();
        }

        long deadline = System.currentTimeMillis() + Math.max(durationMs, 1) + 60_000;
        boolean finished = true;
        for (Thread t : threads) {
            t.join(Math.max(1, deadline - System.currentTimeMillis()));
            if (t.isAlive()) finished = false;
        }
        StringBuilder dump = new StringBuilder();
        long messages = 0;
        for (TokenProtocolService s : nodes) {
            dump.append(s.state()).append('\n');
            messages += s.stats().values().stream().mapToLong(Long::longValue).sum()
                    - s.stats().get("failedSends") - s.stats().get("duplicatesIgnored") - s.stats().get("rebroadcasts");
        }
        threads.forEach(Thread::interrupt);
        for (TokenProtocolService s : nodes) s.destroy();
        long[] mw = Arrays.stream(maxWait).mapToLong(AtomicLong::get).toArray();
        return new Result(violations.get(), finished, meals, mw, messages, dump.toString());
    }

    private static void report(String name, Result r, SimulatedNetworks.Simulated net) {
        System.out.printf("[3.3] %-38s violations=%d terminé=%s repas=%s attente max=%s ms messages/repas=%.1f perdus=%d acquittements perdus=%d%n",
                name, r.violations(), r.finished(), Arrays.toString(r.meals()), Arrays.toString(r.maxWaitMs()),
                r.totalMeals() == 0 ? 0.0 : (double) r.messages() / r.totalMeals(), net.lost.get(), net.ackLost.get());
    }

    private static void assertSafeAndLive(Result r, int expectedMealsEach) {
        assertTrue(r.finished(), "interblocage ? tous les philosophes n'ont pas fini :\n" + r.dump());
        assertEquals(0, r.violations(), "exclusion mutuelle violée");
        if (expectedMealsEach > 0) {
            for (long m : r.meals()) assertEquals(expectedMealsEach, m);
        }
    }

    @Tag("concurrency")
    @Nested
    @DisplayName("Réseau fiable")
    class Reliable {

        @Test
        void fivePhilosophersNeighbours() throws Exception {
            SimulatedNetworks.Simulated net = new SimulatedNetworks.Simulated(2, 0, 0, 1);
            Result r = simulate(5, ForkAssignment.neighbors(5), net, 100, 0, 2, 2);
            report("voisins, 5 x 100 repas", r, net);
            assertSafeAndLive(r, 100);
        }

        /** Contention maximale : personne ne pense, tout le monde redemande immédiatement. */
        @Test
        void everybodyAlwaysHungry() throws Exception {
            SimulatedNetworks.Simulated net = new SimulatedNetworks.Simulated(1, 0, 0, 2);
            Result r = simulate(5, ForkAssignment.neighbors(5), net, 100, 0, 0, 1);
            report("faim permanente, 5 x 100 repas", r, net);
            assertSafeAndLive(r, 100);
        }

        /** Règle "deux fourchettes quelconques" : n'importe qui peut entrer en conflit avec n'importe qui. */
        @Test
        void randomForksAnyPair() throws Exception {
            SimulatedNetworks.Simulated net = new SimulatedNetworks.Simulated(2, 0, 0, 3);
            Result r = simulate(5, ForkAssignment.random(5), net, 100, 0, 2, 2);
            report("fourchettes quelconques, 5 x 100", r, net);
            assertSafeAndLive(r, 100);
        }

        @Test
        void eightPhilosophersRandomForks() throws Exception {
            SimulatedNetworks.Simulated net = new SimulatedNetworks.Simulated(2, 0, 0, 4);
            Result r = simulate(8, ForkAssignment.random(8), net, 60, 0, 2, 2);
            report("8 philosophes, fourchettes quelconques", r, net);
            assertSafeAndLive(r, 60);
        }
    }

    @Tag("resilience")
    @Nested
    @DisplayName("Réseau défaillant (résilience)")
    class Faulty {

        /** 20 % de messages perdus : la rediffusion des demandes et le renvoi des jetons compensent. */
        @Test
        void lostMessages() throws Exception {
            SimulatedNetworks.Simulated net = new SimulatedNetworks.Simulated(3, 0.2, 0, 5);
            Result r = simulate(5, ForkAssignment.neighbors(5), net, 50, 0, 2, 2);
            report("20 % de messages perdus", r, net);
            assertSafeAndLive(r, 50);
            assertTrue(net.lost.get() > 0);
        }

        /**
         * 30 % d'acquittements perdus : le message ARRIVE mais l'émetteur croit qu'il est perdu et le renvoie.
         * Pour un jeton, c'est le scénario de la duplication. Grâce à seq, les doublons sont ignorés.
         */
        @Test
        void lostAcknowledgementsDoNotDuplicateTokens() throws Exception {
            SimulatedNetworks.Simulated net = new SimulatedNetworks.Simulated(3, 0, 0.3, 6);
            Result r = simulate(5, ForkAssignment.random(5), net, 50, 0, 2, 2);
            report("30 % d'acquittements perdus", r, net);
            assertSafeAndLive(r, 50);
            assertTrue(net.ackLost.get() > 0);
        }

        @Test
        void slowNetwork() throws Exception {
            SimulatedNetworks.Simulated net = new SimulatedNetworks.Simulated(25, 0, 0, 7);
            Result r = simulate(5, ForkAssignment.neighbors(5), net, 20, 0, 5, 5);
            report("réseau lent (0-25 ms)", r, net);
            assertSafeAndLive(r, 20);
        }

        /**
         * Un philosophe devient injoignable pendant 1 s puis revient : les transferts vers lui sont
         * renvoyés jusqu'à ce qu'il réponde, ses voisins attendent mais rien n'est violé ni perdu.
         */
        @Test
        void temporarilyUnreachablePhilosopher() throws Exception {
            SimulatedNetworks.Simulated net = new SimulatedNetworks.Simulated(2, 0, 0, 8);
            Thread outage = new Thread(() -> {
                try {
                    Thread.sleep(300);
                    net.downNode = 2;
                    Thread.sleep(1000);
                    net.downNode = -1;
                } catch (InterruptedException ignored) {
                }
            });
            outage.start();
            Result r = simulate(5, ForkAssignment.neighbors(5), net, 40, 0, 2, 2);
            outage.join();
            report("P2 injoignable pendant 1 s", r, net);
            assertSafeAndLive(r, 40);
        }
    }

    @Tag("concurrency")
    @Nested
    @DisplayName("Équité")
    class Fairness {

        /** Pendant 3 s de faim permanente, chacun mange un nombre de fois comparable : pas de famine. */
        @Test
        void everyoneEatsComparably() throws Exception {
            SimulatedNetworks.Simulated net = new SimulatedNetworks.Simulated(1, 0, 0, 9);
            Result r = simulate(5, ForkAssignment.neighbors(5), net, -1, 3000, 0, 2);
            report("équité, 3 s de faim permanente", r, net);
            assertTrue(r.finished());
            assertEquals(0, r.violations());
            long min = Arrays.stream(r.meals()).min().orElse(0), max = Arrays.stream(r.meals()).max().orElse(0);
            assertTrue(min > 0, "personne n'est affamé");
            assertTrue(min >= max / 2, "écart raisonnable entre le plus et le moins servi : " + Arrays.toString(r.meals()));
        }
    }
}
