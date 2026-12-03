package fr.cytech.philosophes.philosopher.strategy;

import org.junit.jupiter.api.Tag;
import fr.cytech.philosophes.common.dto.ForkReply;
import fr.cytech.philosophes.philosopher.client.SupervisorClient;
import fr.cytech.philosophes.philosopher.config.Mode;
import fr.cytech.philosophes.philosopher.config.PhilosopherProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Partie 2, côté philosophe : le superviseur est simulé avec Mockito (pas de réseau). */
@Tag("unit")
@ExtendWith(MockitoExtension.class)
class SupervisorOneByOneStrategyTest {

    @Mock
    SupervisorClient supervisor;

    SupervisorOneByOneStrategy strategy;

    /** Philosophe 4 sur 5 : fourchettes 4 et 0 (cas du "tour de table"). */
    @BeforeEach
    void setUp() {
        PhilosopherProperties props = new PhilosopherProperties(
                4, 5, Mode.SUPERVISOR_ONE_BY_ONE, false,
                0, 0, 0, 0, "http://m", "http://s", List.of(), 1000, "zk", 1, 0, "NEIGHBORS", 2000, 500);
        strategy = new SupervisorOneByOneStrategy(props, supervisor);
    }

    @Test
    void forksAreComputedModuloN() {
        assertEquals(4, strategy.leftFork());
        assertEquals(0, strategy.rightFork());
    }

    @Test
    void asksThenTakesLeftThenRight() throws Exception {
        when(supervisor.isAvailable(anyInt())).thenReturn(true);
        when(supervisor.acquire(anyInt(), eq(4))).thenReturn(new ForkReply(true, "ok"));

        strategy.acquireForks();

        InOrder order = inOrder(supervisor);
        order.verify(supervisor).isAvailable(4);
        order.verify(supervisor).acquire(4, 4);
        order.verify(supervisor).isAvailable(0);
        order.verify(supervisor).acquire(0, 4);
    }

    @Test
    void retriesWhileForkIsBusy() throws Exception {
        when(supervisor.isAvailable(4)).thenReturn(false, false, true);
        when(supervisor.acquire(4, 4)).thenReturn(new ForkReply(true, "ok"));

        strategy.acquireOne(4);

        verify(supervisor, times(3)).isAvailable(4);
        verify(supervisor, times(1)).acquire(4, 4);
    }

    @Test
    void retriesWhenForkTakenBetweenQuestionAndRequest() throws Exception {
        when(supervisor.isAvailable(4)).thenReturn(true);
        when(supervisor.acquire(4, 4)).thenReturn(new ForkReply(false, "busy"), new ForkReply(true, "ok"));

        strategy.acquireOne(4);

        verify(supervisor, times(2)).acquire(4, 4);
    }

    @Test
    void releasesBothForks() {
        strategy.releaseForks();
        verify(supervisor).release(4, 4);
        verify(supervisor).release(0, 4);
    }

    /** Faille côté philosophe : sans timeout, il attend sa droite indéfiniment en gardant sa gauche. */
    @Test
    void keepsWaitingForeverIfRightForkNeverFrees() throws Exception {
        when(supervisor.isAvailable(4)).thenReturn(true);
        when(supervisor.acquire(4, 4)).thenReturn(new ForkReply(true, "ok"));
        when(supervisor.isAvailable(0)).thenReturn(false);

        Thread t = new Thread(() -> {
            try {
                strategy.acquireForks();
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        });
        t.start();
        t.join(300);
        boolean stillBlocked = t.isAlive();
        t.interrupt();
        t.join(1000);
        assertTrue(stillBlocked, "toujours bloqué sur F0");
        verify(supervisor, never()).release(anyInt(), anyInt()); // n'a jamais rendu F4 en attendant
    }
}
