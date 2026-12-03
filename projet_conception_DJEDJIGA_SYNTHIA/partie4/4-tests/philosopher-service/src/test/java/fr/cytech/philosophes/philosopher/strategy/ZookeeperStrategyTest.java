package fr.cytech.philosophes.philosopher.strategy;

import org.junit.jupiter.api.Tag;
import fr.cytech.philosophes.philosopher.token.ForkAssignment;
import org.apache.curator.test.TestingServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Partie 3.4 – verrous ZooKeeper, testés contre un VRAI serveur ZooKeeper embarqué (Curator TestingServer),
 * sans Docker. Même harnais que TokenProtocolSimulationTest pour pouvoir comparer.
 */
@Tag("integration")
class ZookeeperStrategyTest {

    private TestingServer zk;
    private final List<ZookeeperStrategy> clients = new ArrayList<>();

    @BeforeEach
    void startZooKeeper() throws Exception {
        zk = new TestingServer(true);
    }

    @AfterEach
    void stop() throws Exception {
        clients.forEach(ZookeeperStrategy::close);
        zk.close();
    }

    private ZookeeperStrategy philosopher(int id, ForkAssignment rule) throws InterruptedException {
        ZookeeperStrategy s = new ZookeeperStrategy(id, rule, zk.getConnectString());
        clients.add(s);
        assertTrue(s.awaitConnected(10), "connexion à ZooKeeper");
        return s;
    }

    /** @return {violations, repas total} */
    private long[] run(int n, ForkAssignment rule, int mealsEach) throws Exception {
        ZookeeperStrategy[] ps = new ZookeeperStrategy[n];
        for (int i = 0; i < n; i++) ps[i] = philosopher(i, rule);
        AtomicIntegerArray inUse = new AtomicIntegerArray(n);
        for (int f = 0; f < n; f++) inUse.set(f, -1);
        AtomicInteger violations = new AtomicInteger();
        long[] meals = new long[n];
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int id = i;
            Thread t = new Thread(() -> {
                Random rnd = new Random(id);
                try {
                    for (int m = 0; m < mealsEach; m++) {
                        Thread.sleep(rnd.nextInt(3));
                        ps[id].acquireForks();
                        for (int f : ps[id].forks()) if (inUse.getAndSet(f, id) != -1) violations.incrementAndGet();
                        Thread.sleep(rnd.nextInt(3));
                        for (int f : ps[id].forks()) inUse.compareAndSet(f, id, -1);
                        ps[id].releaseForks();
                        meals[id]++;
                    }
                } catch (InterruptedException ignored) {
                }
            });
            threads.add(t);
            t.start();
        }
        for (Thread t : threads) t.join(120_000);
        boolean finished = threads.stream().noneMatch(Thread::isAlive);
        threads.forEach(Thread::interrupt);
        System.out.println("[3.4] " + n + " philosophes, repas=" + Arrays.toString(meals) + " violations=" + violations.get());
        assertTrue(finished, "interblocage ?");
        return new long[]{violations.get(), Arrays.stream(meals).sum()};
    }

    @Test
    void fivePhilosophersNeighbours() throws Exception {
        long[] r = run(5, ForkAssignment.neighbors(5), 30);
        assertEquals(0, r[0]);
        assertEquals(150, r[1]);
    }

    @Test
    void randomForksAnyPair() throws Exception {
        long[] r = run(5, ForkAssignment.random(5), 30);
        assertEquals(0, r[0]);
        assertEquals(150, r[1]);
    }

    /**
     * Le cas qui bloquait tout en 3.3 : un philosophe meurt en détenant ses fourchettes.
     * Ici sa session ZooKeeper se termine, ses nœuds éphémères disparaissent, le voisin peut manger.
     */
    @Tag("resilience")
    @Test
    void crashedPhilosopherReleasesItsLocks() throws Exception {
        ZookeeperStrategy p0 = philosopher(0, ForkAssignment.neighbors(5));   // F0 + F1
        ZookeeperStrategy p1 = philosopher(1, ForkAssignment.neighbors(5));   // F1 + F2
        p0.acquireForks();
        CountDownLatch p1Ate = new CountDownLatch(1);
        Thread t = new Thread(() -> {
            try {
                p1.acquireForks();
                p1Ate.countDown();
            } catch (InterruptedException ignored) {
            }
        });
        t.start();
        assertFalse(p1Ate.await(500, TimeUnit.MILLISECONDS), "P1 attend F1 tenue par P0");
        p0.close();                                   // "panne" de P0 sans releaseForks()
        assertTrue(p1Ate.await(10, TimeUnit.SECONDS), "le verrou de P0 a été libéré par ZooKeeper");
        t.join(1000);
    }
}
