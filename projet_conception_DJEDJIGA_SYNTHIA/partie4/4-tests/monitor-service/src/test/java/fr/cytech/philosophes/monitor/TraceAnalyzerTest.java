package fr.cytech.philosophes.monitor;

import org.junit.jupiter.api.Tag;
import fr.cytech.philosophes.common.event.EventType;
import fr.cytech.philosophes.common.event.PhilosopherEvent;
import fr.cytech.philosophes.monitor.analysis.TraceAnalyzer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Tag("unit")
class TraceAnalyzerTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    private static void meal(List<PhilosopherEvent> out, int id, long clock, List<Integer> forks,
                             long hungryMs, long startMs, long endMs) {
        out.add(new PhilosopherEvent(id, EventType.HUNGRY, clock, T0.plusMillis(hungryMs), forks));
        out.add(new PhilosopherEvent(id, EventType.EATING, clock + 1, T0.plusMillis(startMs), forks));
        out.add(new PhilosopherEvent(id, EventType.DONE, clock + 2, T0.plusMillis(endMs), forks));
    }

    @Test
    void successiveMealsOnSameForkAreFine() {
        List<PhilosopherEvent> ev = new ArrayList<>();
        meal(ev, 0, 1, List.of(0, 1), 0, 10, 100);
        meal(ev, 1, 1, List.of(1, 2), 0, 100, 200);   // commence quand P0 finit
        assertTrue(TraceAnalyzer.violations(ev).isEmpty());
    }

    @Test
    void overlappingMealsOnSameForkAreViolations() {
        List<PhilosopherEvent> ev = new ArrayList<>();
        meal(ev, 0, 1, List.of(0, 1), 0, 10, 100);
        meal(ev, 1, 1, List.of(1, 2), 0, 50, 200);    // F1 utilisée par les deux entre 50 et 100
        List<TraceAnalyzer.Violation> v = TraceAnalyzer.violations(ev);
        assertEquals(1, v.size());
        assertEquals(1, v.get(0).fork());
        assertEquals(50, v.get(0).overlapMs());
    }

    @Test
    void overlappingMealsOnDifferentForksAreFine() {
        List<PhilosopherEvent> ev = new ArrayList<>();
        meal(ev, 0, 1, List.of(0, 1), 0, 10, 100);
        meal(ev, 2, 1, List.of(2, 3), 0, 10, 100);
        assertTrue(TraceAnalyzer.violations(ev).isEmpty());
    }

    @Test
    void statsComputeWaitingTime() {
        List<PhilosopherEvent> ev = new ArrayList<>();
        meal(ev, 0, 1, List.of(0, 1), 0, 30, 100);
        meal(ev, 0, 4, List.of(0, 1), 200, 210, 300);
        TraceAnalyzer.PhilosopherStats s = TraceAnalyzer.stats(ev).get(0);
        assertEquals(2, s.meals());
        assertEquals(20, s.avgWaitMs());
        assertEquals(30, s.maxWaitMs());
    }

    @Test
    void handoffIsCausalWhenClockFollowsTheToken() {
        List<PhilosopherEvent> ev = new ArrayList<>();
        meal(ev, 0, 1, List.of(0, 1), 0, 10, 100);    // DONE de P0 : horloge 3
        meal(ev, 1, 6, List.of(1, 2), 0, 110, 200);   // EATING de P1 : horloge 7 > 3 (a reçu le jeton)
        TraceAnalyzer.HandoffSummary h = TraceAnalyzer.handoffs(ev);
        assertEquals(1, h.handoffs());
        assertEquals(1, h.causal());
    }

    @Test
    void handoffWithoutClockPropagationIsDetected() {
        List<PhilosopherEvent> ev = new ArrayList<>();
        meal(ev, 0, 10, List.of(0, 1), 0, 10, 100);   // DONE de P0 : horloge 12
        meal(ev, 1, 1, List.of(1, 2), 0, 110, 200);   // EATING de P1 : horloge 2 (aucun message reçu)
        assertEquals(1, TraceAnalyzer.handoffs(ev).notCausal());
    }
}
