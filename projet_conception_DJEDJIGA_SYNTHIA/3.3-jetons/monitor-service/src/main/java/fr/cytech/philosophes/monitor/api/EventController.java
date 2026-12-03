package fr.cytech.philosophes.monitor.api;

import fr.cytech.philosophes.common.event.EventType;
import fr.cytech.philosophes.common.event.PhilosopherEvent;
import fr.cytech.philosophes.monitor.analysis.TraceAnalyzer;
import fr.cytech.philosophes.monitor.service.EventStore;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class EventController {

    private final EventStore store;

    public EventController(EventStore store) {
        this.store = store;
    }

    /** Appelé par les philosophes. */
    @PostMapping("/events")
    public ResponseEntity<Void> receive(@RequestBody PhilosopherEvent event) {
        store.add(event);
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/events")
    public List<PhilosopherEvent> raw() {
        return store.rawEvents();
    }

    @GetMapping("/history")
    public List<PhilosopherEvent> history() {
        return store.history();
    }

    @GetMapping("/states")
    public Map<Integer, EventType> states() {
        return store.currentStates();
    }

    /** Dernier événement de chaque philosophe (état + fourchettes) : utilisé par les contrôles du tableau de bord. */
    @GetMapping("/latest")
    public Map<Integer, PhilosopherEvent> latest() {
        return store.latestEvents();
    }

    /** Analyse exacte des traces : chevauchements de repas sur une même fourchette. */
    @GetMapping("/violations")
    public List<TraceAnalyzer.Violation> violations() {
        return TraceAnalyzer.violations(store.rawEvents());
    }

    /** Repas et temps d'attente par philosophe (équité / famine). */
    @GetMapping("/stats")
    public List<TraceAnalyzer.PhilosopherStats> stats() {
        return TraceAnalyzer.stats(store.rawEvents());
    }

    /** Partie 3.3 : passages de fourchette et ordre causal des horloges de Lamport. */
    @GetMapping("/handoffs")
    public TraceAnalyzer.HandoffSummary handoffs() {
        return TraceAnalyzer.handoffs(store.rawEvents());
    }

    @DeleteMapping("/events")
    public void clear() {
        store.clear();
    }
}
