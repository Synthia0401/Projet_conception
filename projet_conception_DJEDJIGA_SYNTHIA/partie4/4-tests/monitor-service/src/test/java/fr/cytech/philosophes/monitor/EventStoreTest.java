package fr.cytech.philosophes.monitor;

import org.junit.jupiter.api.Tag;
import fr.cytech.philosophes.common.event.EventType;
import fr.cytech.philosophes.common.event.PhilosopherEvent;
import fr.cytech.philosophes.monitor.service.EventStore;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("unit")
class EventStoreTest {

    private static PhilosopherEvent ev(int id, EventType type, long ts) {
        return new PhilosopherEvent(id, type, ts, Instant.now());
    }

    @Test
    void storesReceivedEvents() {
        EventStore store = new EventStore();
        store.add(ev(0, EventType.HUNGRY, 1));
        assertEquals(1, store.rawEvents().size());
    }

    @Test
    void historyIsOrderedByLogicalClock() {
        EventStore store = new EventStore();
        // arrivés dans le désordre
        store.add(ev(0, EventType.DONE, 3));
        store.add(ev(0, EventType.HUNGRY, 1));
        store.add(ev(0, EventType.EATING, 2));

        List<EventType> types = store.history().stream().map(PhilosopherEvent::type).toList();
        assertEquals(List.of(EventType.HUNGRY, EventType.EATING, EventType.DONE), types);
    }

    @Test
    void sameTimestampIsOrderedByPhilosopherId() {
        EventStore store = new EventStore();
        store.add(ev(2, EventType.HUNGRY, 1));
        store.add(ev(0, EventType.HUNGRY, 1));
        store.add(ev(1, EventType.HUNGRY, 1));

        List<Integer> ids = store.history().stream().map(PhilosopherEvent::philosopherId).toList();
        assertEquals(List.of(0, 1, 2), ids);
    }

    @Test
    void currentStateIgnoresLateOldEvent() {
        EventStore store = new EventStore();
        store.add(ev(0, EventType.EATING, 2));
        store.add(ev(0, EventType.HUNGRY, 1)); // arrivé en retard
        assertEquals(EventType.EATING, store.currentStates().get(0));
    }
}
