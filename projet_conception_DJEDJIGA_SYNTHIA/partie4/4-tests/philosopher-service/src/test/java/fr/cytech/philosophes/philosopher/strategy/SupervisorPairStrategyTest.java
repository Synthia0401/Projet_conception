package fr.cytech.philosophes.philosopher.strategy;

import org.junit.jupiter.api.Tag;
import fr.cytech.philosophes.common.dto.ForkPairRequest;
import fr.cytech.philosophes.common.dto.ForkReply;
import fr.cytech.philosophes.philosopher.client.SupervisorClient;
import fr.cytech.philosophes.philosopher.config.Mode;
import fr.cytech.philosophes.philosopher.config.PhilosopherProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Partie 3, côté philosophe. Le superviseur est remplacé par un faux (sous-classe),
 * qui répond selon un scénario et enregistre les appels.
 */
@Tag("unit")
class SupervisorPairStrategyTest {

    /** Faux superviseur : réponses programmées, journal des appels. */
    static class FakeSupervisor extends SupervisorClient {
        final Queue<Boolean> answers = new LinkedList<>();
        final List<String> calls = new ArrayList<>();

        FakeSupervisor(PhilosopherProperties p) {
            super(p, new SimpleClientHttpRequestFactory());
        }

        @Override
        public ForkReply acquirePair(ForkPairRequest req) {
            calls.add("acquire " + req.leftFork() + "+" + req.rightFork());
            boolean ok = answers.isEmpty() || answers.poll();
            return new ForkReply(ok, ok ? "ok" : "refused");
        }

        @Override
        public void releasePair(ForkPairRequest req) {
            calls.add("release " + req.leftFork() + "+" + req.rightFork());
        }
    }

    PhilosopherProperties props;
    FakeSupervisor supervisor;
    SupervisorPairStrategy strategy;

    @BeforeEach
    void setUp() {
        // Philosophe 4 sur 5 : fourchettes 4 et 0
        props = new PhilosopherProperties(4, 5, Mode.SUPERVISOR_PAIR, false,
                0, 0, 0, 0, "http://m", "http://s", List.of(), 1000, "zk", 1, 0, "NEIGHBORS", 2000, 500);
        supervisor = new FakeSupervisor(props);
        strategy = new SupervisorPairStrategy(props, supervisor);
    }

    @Test
    void asksForBothForksInOneRequest() throws Exception {
        strategy.acquireForks();
        assertEquals(List.of("acquire 4+0"), supervisor.calls);
        assertEquals(List.of(4, 0), strategy.forks());
    }

    @Test
    void retriesUntilGranted() throws Exception {
        supervisor.answers.addAll(List.of(false, false, true));
        strategy.acquireForks();
        assertEquals(3, supervisor.calls.size());
    }

    @Test
    void releasesThePair() {
        strategy.releaseForks();
        assertEquals(List.of("release 4+0"), supervisor.calls);
    }
}
